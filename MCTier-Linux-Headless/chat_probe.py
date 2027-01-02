#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
chat_probe.py — 聊天探测端口（14540）最小实现

MCTier GUI 的"可达/不可达"判定机制（源码 minecraft_discovery.rs measure_one）：
  measure_peers_latency() → TCP connect 到每个成员虚拟 IP:14540（800ms 超时）
    连接成功   → 可达（记录 RTT）
    连接被拒   → 也算可达（端口未开但主机活着，仍记录 RTT）
    800ms 超时 → 不可达 ✗（SYN 被吞，连 RST 都没有）
  MiniWindow.tsx: failures >= 3 → 'unreachable'（连续 3 轮失败 = 不可达）

GUI 自带聊天服务器（chat_service.rs，axum，绑定虚拟 IP:14540）回应探测。
此模块提供等效的最小 TCP 监听器，使 GUI 延迟探测成功 → 显示"可达"。

端口: 14540 = CHAT_SERVER_PORT（chat_service.rs 源码确认）
绑定: 仅虚拟 IP（不绑 0.0.0.0，对齐原项目"仅绑定虚拟网卡 IP"）
"""

from __future__ import annotations

import logging
import socket
import threading
import time

log = logging.getLogger("mctier")

CHAT_SERVER_PORT = 14540  # chat_service.rs: pub const CHAT_SERVER_PORT: u16 = 14540


def start_chat_probe(ip: str, bind_timeout: float = 15.0) -> threading.Thread:
    """在 <虚拟IP>:14540 启动最小 TCP 监听器。

    等 TUN 就绪后绑定（对齐 Rust 侧 retry_chat_bind，5-15s 重试窗口）。
    探测只需 TCP connect 成功，故 accept 后回一个最小 HTTP 200 即可。
    """
    ip = ip.split("/")[0]  # 去掉 /24 后缀
    stop_event = threading.Event()  # 停止信号：换址重启时回收旧监听器

    def _serve():
        deadline = time.monotonic() + bind_timeout
        srv: socket.socket | None = None
        while time.monotonic() < deadline:
            try:
                srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
                srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
                srv.bind((ip, CHAT_SERVER_PORT))
                srv.listen(64)
                break
            except OSError:
                if srv:
                    srv.close()
                srv = None
                time.sleep(0.5)

        if srv is None:
            log.error("聊天探测端口绑定失败: %s:%d（TUN 未就绪?）", ip, CHAT_SERVER_PORT)
            return

        log.info("聊天探测端口已监听: %s:%d（GUI 延迟探测将据此判定可达）", ip, CHAT_SERVER_PORT)

        # accept 设超时，便于周期性检查 stop_event 及时退出（换址重启时回收）
        try:
            srv.settimeout(0.5)
        except Exception:
            pass
        while not stop_event.is_set():
            try:
                conn, _addr = srv.accept()
                try:
                    conn.settimeout(2.0)
                    conn.recv(4096)  # 读探测请求（内容不重要）
                    conn.sendall(
                        b"HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\n{}"
                    )
                except Exception:
                    pass
                finally:
                    conn.close()
            except socket.timeout:
                continue  # 周期性唤醒，检查 stop_event
            except Exception as exc:
                if stop_event.is_set():
                    break
                log.debug("chat_probe accept 异常: %s", exc)
                time.sleep(0.1)
        try:
            srv.close()
        except Exception:
            pass

    t = threading.Thread(target=_serve, daemon=True, name="mctier-chat-probe")
    t.stop_event = stop_event  # 附加停止接口，供换址重启时回收旧监听器
    t.start()
    return t