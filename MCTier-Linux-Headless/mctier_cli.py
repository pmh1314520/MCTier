#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
mctier_cli.py — MCTier 纯命令行客户端（无图形界面）

基于开源项目 MCTier (github.com/pmh1314520/MCTier) 的信令协议 v3 独立实现，
不依赖任何 GUI 组件（原项目是 Tauri + WebKitGTK，必须有桌面才能跑，
故按其协议抽取为独立 CLI，行为与官方客户端一致）。

功能：
  * 模式：--create 创建大厅（entryMode=create，注册成功即为房主，默认 IP 自动
    candidate 分配）；默认 join 加入已有大厅
  * 组网层：启动 easytier-core，用 --peer 指定的 TCP 节点加入虚拟局域网，
    虚拟 IP 支持固定指定或自动分配（10.126.126.0/24）
  * 应用层：连接信令服务器完成 register-v3 注册，在 GUI 玩家的成员列表中可见
  * 只发不收：仅主动发送注册消息和每 15 秒一次的 ping；下行的语音、控屏、
    屏幕共享、聊天文字等消息一律读出后直接丢弃，不处理、不响应、不记录
    （仅 DEBUG 级别会显示被丢弃的消息类型）
  * 自动重连（--auto-reconnect 开启 = 自定义模式）：被踢/断线/被拒后固定 6s 重试；
    大厅被房主关闭则转为创建接管、创建时被抢则改为加入；服务器宕机（TCP 节点与
    信令缺一不可）每 120s 探测，恢复立即重连。
    --no-auto-reconnect 关闭时 = 原项目语义：断线线性退避 1→5s、初始注册 8 次/75s
    预算内指数退避（6s 封顶），被踢或不可重试拒绝直接退出。
  * IP 冲突自动换址：信令返回「虚拟 IP 已被占用」时按原项目 candidate 算法
    自动换同网段空闲地址（最多 254 次/60 秒窗口），与原开源项目行为一致
  * 日志极简：INFO 级别只记生命周期事件（启动/注册/被踢/重连/换址/错误），
    不记录 ping、成员列表等周期性内容

依赖：
  pip3 install websockets cryptography

用法示例：
  # 加入大厅
  python3 mctier_cli.py \
      --lobby QQ123 --password 12345678a \
      --signaling wss://yun123.dns.navy:8446 \
      --peer tcp://yun123.dns.navy:11010

  # 创建大厅（成为房主，虚拟 IP 自动分配）
  python3 mctier_cli.py --create \
      --lobby MyLobby --password 12345678a \
      --signaling wss://host:8446 --peer tcp://host:11010

  # 后台运行 + 指定固定虚拟 IP + 关闭自动重连
  python3 mctier_cli.py ... --daemon --ipv4 10.126.126.200 --no-auto-reconnect

  # 仅测试信令（不启动 easytier-core）
  python3 mctier_cli.py ... --skip-network
"""

from __future__ import annotations

import argparse
import asyncio
import base64
import hashlib
import json
import logging
import os
import random
import re
import shutil
import signal
import socket
import subprocess
import sys
import time

import websockets

# WebRTC 应答器（2026-12-25 补丁：让对端 GUI 显示"可达"）
try:
    from webrtc_reply import WebRTCResponder, AIORTC_OK
except ImportError:
    AIORTC_OK = False
    WebRTCResponder = None

# 聊天探测端口（2026-12-25 补丁：GUI 的"可达"判定 = TCP connect 虚拟IP:14540）
try:
    from chat_probe import start_chat_probe
except ImportError:
    start_chat_probe = None
from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives.serialization import Encoding, PublicFormat

# ---- 协议常量（与 MCTier src-tauri/src/modules/chat_auth.rs 完全一致） ----
PROTOCOL_VERSION = 3
CANONICAL_DOMAIN = "MCTIER-SIGNALING-V3"
DEFAULT_CLIENT_VERSION = "3.11.0"
PING_INTERVAL = 15.0  # 秒，与官方客户端一致
PONG_TIMEOUT = 5.0  # 秒，ping 后未收到任何服务器消息的超时（原项目 websocketPongTimeout）
STABLE_RESET = 6.0  # 秒，连接稳定多久后重连计数归零（原项目 websocketStableTimer）
# 关闭开关时的原项目退避参数（registrationRecovery.ts / WebRTCClient.ts）
REGISTRATION_ATTEMPTS = 8  # 次，初始注册阶段的重试上限（原项目 REGISTRATION_ATTEMPTS）
REGISTRATION_BUDGET = 75.0  # 秒，初始注册阶段总时间预算（原项目 REGISTRATION_BUDGET_MS = 75_000）
# ---- 自定义重连（仅 --auto-reconnect 开启时生效；关闭时走原项目逻辑） ----
REJOIN_INTERVAL = 6  # 秒，固定重连间隔（被踢/断线/大厅被抢，统一 6s 一次）
SERVER_PROBE_INTERVAL = 120  # 秒，服务器宕机后的探测间隔，恢复后立即重连
# 信令拒绝文案标记（与真实服务器返回文本对应）
LOBBY_GONE_MARK = "大厅不存在"      # 大厅已被房主关闭（原文："大厅不存在或已关闭…"）
LOBBY_TAKEN_MARK = "大厅名称已被占用"  # 创建时被他人抢先建了同名大厅
RETRYABLE_MARK = "客户端身份已在使用中"  # 原项目 registrationRecovery：旧会话清理竞态，可重试

# MCTier 大厅固定网段（lobby_address.rs SUBNET_PREFIX）
SUBNET_PREFIX = "10.126.126."
# 冲突重试上限（原项目 lobby_address.rs / virtualAddressRecovery.ts：254 次 / 60 秒）
MAX_IP_ATTEMPTS = 254
IP_CONFLICT_WINDOW = 60.0
# 信令拒绝注册时的冲突判定串（virtualAddressRecovery.ts isVirtualIpConflict）
IP_CONFLICT_MARK = "已被大厅内其他成员使用"
# 原项目 lobby_manager.rs validate_password：留空=无密码大厅；非空 8-32 字节、含字母和数字。
# 注意 Rust 语义：str.len() 是 UTF-8 字节数、is_alphabetic()/is_numeric() 是 Unicode 判定，
# 此处用 len(pw.encode())/str.isalpha()/str.isnumeric() 对齐。
def validate_password(password: str) -> str | None:
    """与原项目 lobby_manager.rs validate_password 逐行对齐，返回错误信息或 None。"""
    pw = password.strip()
    if not pw:
        return None  # 留空表示无密码大厅，直接放行
    n = len(pw.encode("utf-8"))  # Rust str.len() = UTF-8 字节长度
    if n < 8:
        return "密码至少需要 8 个字符"
    if n > 32:
        return "密码最多 32 个字符"
    if not any(c.isalpha() for c in pw):  # Rust is_alphabetic()（含中文等）
        return "密码必须包含至少一个字母"
    if not any(c.isnumeric() for c in pw):  # Rust is_numeric()
        return "密码必须包含至少一个数字"
    return None

log = logging.getLogger("mctier")

# 测试开关：SIGUSR1 会记录"已触发"并跳过重连等待（正常踢出/断线仍按退避等）
_state_test: dict = {"skip_wait": False}


def _on_sigusr1(signum, frame):
    """测试钩子：断开当前信令连接并立即重连（跳过退避等待）。"""
    _state_test["skip_wait"] = True
    log.info("SIGUSR1 已触发（测试：断开连接并立即重连）")
    loop = _state_test.get("loop")
    ws = _state_test.get("ws")
    if loop is not None and ws is not None:
        try:
            loop.call_soon_threadsafe(asyncio.ensure_future, ws.close(1000, "test"))
        except Exception:
            pass


def candidate_ip(lobby: str, identity: str, attempt: int) -> str:
    """原项目 lobby_address.rs candidate() 的逐行移植。

    identity = 客户端 clientId（公钥 SHA-256），lobby = 不带前缀的大厅名。
    已用官方测试向量校验：candidate("room", "alice", 0) == "10.126.126.227"，
    且 0..253 次覆盖 10.126.126.1~254 全部地址、互不重复。
    """
    if attempt >= MAX_IP_ATTEMPTS:
        raise ValueError("大厅虚拟 IP 地址已耗尽")
    digest = hashlib.sha256(f"{identity}\n{lobby}".encode()).digest()
    seed = int.from_bytes(digest[:4], "big")
    first = 2 + seed % 253
    host = 1 + (first - 1 + attempt) % 254
    return f"{SUBNET_PREFIX}{host}"


def sign_registration(key, challenge: str, lobby: str, virtual_ip: str) -> str:
    """P-256 ECDSA-SHA256 签名规范串：域\n版本\nchallenge\n大厅名\n虚拟IP"""
    canonical = "\n".join(
        [CANONICAL_DOMAIN, str(PROTOCOL_VERSION), challenge, lobby, virtual_ip]
    ).encode()
    sig = key.sign(canonical, ec.ECDSA(hashes.SHA256()))
    return base64.b64encode(sig).decode()


async def signaling_session(args, key, identity_pub: str, client_id: str, state: dict) -> str:
    """一次完整的信令会话。

    只主动发两类消息：register-v3（注册）和 ping（保活）。
    下行消息除会话控制类（注册结果/被踢/pong）外一律丢弃。

    返回值：
      'kicked'  - 被房主踢出
      'fatal'   - 注册被拒绝或协议不匹配（不可重试）
      （正常情况下不返回，直到连接中断抛异常）
    """
    # 原项目 challengeTimeout：从发起连接起，连接+challenge+签名+注册结果
    # 共享同一 15s 预算；帧上限对齐 MAX_SIGNALING_FRAME_BYTES（256KB）
    t0 = time.monotonic()
    async with websockets.connect(
        args.signaling, open_timeout=15, close_timeout=3, max_size=256 * 1024
    ) as ws:
        _state_test["loop"] = asyncio.get_running_loop()
        _state_test["ws"] = ws
        # 1. 等服务器 challenge（与连接耗时共享同一 15s 预算）
        remain = t0 + 15.0 - time.monotonic()
        if remain <= 0:
            log.warning("信令握手超时（15s 未收到 challenge），断开重连")
            return "offline"
        raw = await asyncio.wait_for(ws.recv(), timeout=remain)
        hello = json.loads(raw)
        if hello.get("type") != "server-challenge":
            log.error("信令首条消息异常: type=%s", hello.get("type"))
            return "fatal"
        if hello.get("protocolVersion") != PROTOCOL_VERSION or hello.get("lobbyEntryModes") is not True:
            log.error(
                "信令协议不匹配: protocolVersion=%s lobbyEntryModes=%s",
                hello.get("protocolVersion"),
                hello.get("lobbyEntryModes"),
            )
            return "fatal"
        # 原项目 isServerChallenge：challenge 必须是 64 位小写十六进制
        challenge = hello.get("challenge")
        if not (isinstance(challenge, str) and re.fullmatch(r"[0-9a-f]{64}", challenge)):
            log.error("信令服务器返回了无效的协议 v3 challenge")
            return "fatal"

        # 2. 发送 register-v3（签名注册）
        payload = {
            "type": "register-v3",
            "protocolVersion": PROTOCOL_VERSION,
            "playerName": args.player_name,
            "virtualIp": args.ip,
            "lobbyName": args.lobby,
            "lobbyPassword": args.password,
            "entryMode": args.entry_mode,  # 'create'=创建（成为房主）/ 'join'=加入
            "clientVersion": args.client_version,
            "useDomain": False,
            "identityPublicKey": identity_pub,
            "challengeSignature": sign_registration(key, hello["challenge"], args.lobby, args.ip),
        }
        await ws.send(json.dumps(payload, ensure_ascii=False))
        log.debug("register-v3 已发送")

        # ---- WebRTC 应答器（2026-12-25：响应 GUI 的 offer/ice-candidate，使对端显示"可达"）----
        async def _send_json(obj: dict):
            await ws.send(json.dumps(obj, ensure_ascii=False))
        if AIORTC_OK and WebRTCResponder:
            webrtc = WebRTCResponder(send_json=_send_json, my_id=client_id)
            log.info("WebRTC 应答器已启用（aiortc），将自动回应 offer/ice-candidate")
        else:
            webrtc = None
            log.warning("aiortc 未安装，WebRTC 应答器不可用（pip install aiortc）")

        # 3. 主循环：定时 ping + 丢弃一切下行消息
        # 注册结果与 challenge/连接共享同一 15s 握手预算（原项目 challengeTimeout），
        # 超时视为连接失败（可重试），避免服务器不回复时永久卡死
        reg_deadline = t0 + 15.0
        next_ping = time.monotonic() + PING_INTERVAL
        ping_sent_at = 0.0
        while True:
            if not state["registered"] and time.monotonic() > reg_deadline:
                log.warning("信令注册超时（15s 未收到注册结果），断开重连")
                return "offline"
            # 原项目 websocketPongTimeout：ping 发出 5s 内未收到任何服务器消息
            # 视为连接死亡，主动断开走重连（TCP 半开连接也能检测到）
            if ping_sent_at and time.monotonic() - ping_sent_at > PONG_TIMEOUT:
                log.warning("心跳超时（%ds 未收到 pong），主动断开重连", PONG_TIMEOUT)
                return "offline"
            timeout = max(0.2, next_ping - time.monotonic())
            try:
                raw = await asyncio.wait_for(ws.recv(), timeout=timeout)
            except asyncio.TimeoutError:
                await ws.send(json.dumps({"type": "ping"}))
                ping_sent_at = time.monotonic()
                next_ping = time.monotonic() + PING_INTERVAL
                log.debug("ping")
                continue
            # 收到任意服务器消息 = 连接存活（原项目 handleWebSocketPong 同语义）
            ping_sent_at = 0.0
            try:
                msg = json.loads(raw)
            except (json.JSONDecodeError, UnicodeDecodeError):
                log.debug("收到无法解析的帧，已丢弃")
                continue

            mtype = msg.get("type")
            if mtype == "register-success":
                if not state["registered"]:
                    state["registered"] = True
                    state["ever_connected"] = True  # 已成功进入过大厅
                    state["recovery_started"] = 0.0  # 注册成功重置换址窗口（原项目 connected 时重置）
                    state["ip_attempt"] = 0  # 注册成功同时重置换址计数（与窗口语义一致）
                    state["stable_since"] = time.monotonic()  # 原项目 websocketStableTimer：稳定 6s 后重连计数归零
                    state.pop("last_error", None)  # 注册成功，重置日志去重标记
                    state.pop("last_exc", None)
                    state.pop("last_why", None)
                    if args.auto_reconnect:
                        state["attempts"] = 0  # 自定义模式：重试计数按事件重置（日志不跨事件累计）
                    is_host = args.entry_mode == "create" and msg.get("hostId") == client_id
                    log.info(
                        "注册成功: %s (clientId=%s) — 已在大厅成员列表中%s",
                        args.player_name,
                        str(msg.get("clientId") or client_id)[:16],
                        "，房主确认(hostId 匹配)" if is_host else "",
                    )
                    # 原项目 WebRTCClient.ts：注册成功后 this.entryMode = 'auto'。
                    # 重连时必须以 auto 重新注册（同一 clientId 恢复原会话），
                    # 否则 create 会被服务器按"大厅名称已被占用"拒绝、join 语义也会偏移。
                    args.entry_mode = "auto"
            elif mtype == "register-error":
                msg_text = str(msg.get("message") or mtype)
                if IP_CONFLICT_MARK in msg_text:
                    # 信令层 IP 冲突（原项目 virtualAddressRecovery 的判定条件）
                    return "ip-conflict"
                if LOBBY_GONE_MARK in msg_text and args.entry_mode != "join":
                    # 恢复(auto)/创建的大厅已被房主关闭（房主踢人后立刻关房的场景）
                    # → 主循环转 create 接管。
                    # join 模式下"大厅不存在"= 要加入的厅还没建，按普通拒绝处理，
                    # 绝不擅自替用户创建（原项目 join 被拒即失败）。
                    return "lobby-gone"
                if LOBBY_TAKEN_MARK in msg_text and args.entry_mode != "join":
                    # 创建/接管时被他人抢先建了同名大厅 → 6s 后改为加入该大厅
                    return "lobby-taken"
                # 其余注册拒绝：同因重复只打一次日志（注册成功时重置）
                if state.get("last_error") != msg_text:
                    log.error("注册被拒绝: %s", msg_text)
                    state["last_error"] = msg_text
                # 原项目 registrationRejection：仅"身份已在使用中"竞态 retryable=True，
                # 关闭开关时按原项目 registrationRecovery 有限重试（REGISTRATION_ATTEMPTS 次）
                if RETRYABLE_MARK in msg_text:
                    return "retryable"
                return "rejected"
            elif mtype == "version-too-old":
                log.error("客户端版本过低: %s", str(msg.get("message") or mtype))
                return "fatal"
            elif mtype == "kicked":
                log.warning("被踢出大厅: %s", msg.get("reason") or "-")
                return "kicked"
            elif mtype == "pong":
                pass  # 心跳响应，不记录
            elif mtype == "offer" and webrtc is not None:
                await webrtc.handle_offer(msg)   # WebRTC 应答（回 answer + ICE）
            elif mtype == "ice-candidate" and webrtc is not None:
                await webrtc.handle_ice(msg)     # WebRTC ICE 候选交换
            elif mtype == "answer" and webrtc is not None:
                pass  # 本端不主动 offer，answer 无需处理
            else:
                # 语音/控屏/屏幕共享/聊天文字/成员列表等：读出即丢，不处理不响应
                log.debug("丢弃下行消息: %s", mtype)


def default_hostname() -> str:
    name = re.sub(r"[^A-Za-z0-9-]", "-", socket.gethostname())[:63].strip("-")
    return name or "mctier-cli"


def _parse_endpoint(url: str):
    """从 tcp://host:port / wss://host:port 提取 (host, port)，失败返回 None。"""
    m = re.match(r"^[a-z]+://([^/:]+)(?::(\d+))?", url or "")
    if not m:
        return None
    host = m.group(1)
    if m.group(2):
        return host, int(m.group(2))
    scheme = url.split("://", 1)[0]
    default_port = {"wss": 443, "https": 443, "ws": 80, "http": 80, "tcp": 11010}.get(scheme)
    return (host, default_port) if default_port else None


def _tcp_reachable(endpoint: str, timeout: float = 5.0) -> bool:
    """TCP 层可达性探测（服务器宕机时 connect 会失败/超时）。"""
    ep = _parse_endpoint(endpoint)
    if not ep:
        return False
    try:
        with socket.create_connection(ep, timeout=timeout):
            return True
    except OSError:
        return False


def _servers_ready(args) -> bool:
    """TCP 节点与信令服务器均为必需：两者都可用才允许重连（原项目两者缺一不可）。"""
    return _tcp_reachable(args.peer) and _tcp_reachable(args.signaling)


def _probe_port(kind: str) -> int:
    """探测一个可用端口（与原项目 find_available_rpc_port_randomized 同思路）。"""
    s = socket.socket(
        socket.AF_INET, socket.SOCK_DGRAM if kind == "udp" else socket.SOCK_STREAM
    )
    try:
        s.bind(("127.0.0.1" if kind == "tcp" else "0.0.0.0", 0))
        return s.getsockname()[1]
    finally:
        s.close()


def build_easytier_cmd(args, path: str) -> list:
    """构建 easytier-core 命令行，1:1 复刻原项目 network_service.rs（2026-12-25 图形客户端实测对齐）：

      * --ipv4 用最终确定的 args.ip（不是原始 --ipv4 参数；自动分配模式下原始参数为空）
      * --dhcp false（原项目 lobby_address.rs 恒为静态地址，dhcp=false）
      * --rpc-portal 127.0.0.1:<可用端口>（原项目显式探测，避免多实例端口冲突）
      * --listeners udp://0.0.0.0:<可用端口> + --default-protocol udp
        （原项目：非 ws/wss 节点时为 udp 监听 + udp 默认协议）
      * --encryption-algorithm aes-256-gcm（原项目强制开启，源码注释：
        "Never allow a saved legacy setting to disable encryption."
        漏掉此项会导致与开启加密的对端协商失败，P2P 打洞失败降级为中继）
      * --latency-first true（延迟优先选路，中继→P2P 自动升级的关键开关）
      * --multi-thread true --multi-thread-count 2（原项目默认性能配置）
      * --dev-name MCTier_Net（TUN 网卡名，与 Windows/Linux 客户端一致）
      * --instance-name mctier-<unix秒>-<u32随机数>（原项目唯一实例名格式）
      * --config-dir <运行目录>/config_<实例名>（原项目每实例独立配置目录）
      * 强制 TUN 模式（不带 --no-tun，2026-12-24 实测决策）：
        必须 root 运行（start_easytier 入口已强制检查），创建 tun 网卡
        并绑定虚拟 IP，宿主机可直接 ping 通（与原项目 Tauri 客户端一致）。
    """
    ipv4 = args.ip if "/" in args.ip else f"{args.ip}/24"
    # 实例名/配置目录：与 network_service.rs 一致（mctier-{unix秒}-{u32随机数}）
    instance_name = getattr(args, "instance_name", None)
    if not instance_name:
        instance_name = f"mctier-{int(time.time())}-{random.randint(0, 2**32 - 1)}"
        args.instance_name = instance_name
    config_dir = getattr(args, "config_dir", None)
    if not config_dir:
        # 建在【脚本自身目录】而非 easytier 二进制目录（二进制常装在系统只读路径
        # /usr/bin 会 PermissionError）、也非 cwd（systemd 服务 cwd=/ 会污染根目录）。
        # __file__ 缺失时（如嵌入/测试环境）回退 cwd。
        script_dir = (
            os.path.dirname(os.path.abspath(__file__))
            if "__file__" in globals()
            else os.getcwd()
        )
        config_dir = os.path.join(script_dir, f"config_{instance_name}")
        args.config_dir = config_dir
    os.makedirs(config_dir, exist_ok=True)
    cmd = [
        path,
        "--network-name", f"MCTier-{args.lobby}",
        "--network-secret", args.password,
        "--peers", args.peer,
        "--ipv4", ipv4,
        "--dhcp", "false",
        "--hostname", args.hostname,
        "--instance-name", instance_name,
        "--config-dir", config_dir,
        "--rpc-portal", f"127.0.0.1:{_probe_port('tcp')}",
        "--listeners", f"udp://0.0.0.0:{_probe_port('udp')}",
        "--default-protocol", "udp",
        "--encryption-algorithm", getattr(args, "encryption_algorithm", None) or "aes-256-gcm",
        "--multi-thread", "true" if getattr(args, "multi_thread", True) else "false",
        "--multi-thread-count", str(getattr(args, "multi_thread_count", None) or 2),
        "--latency-first", "true" if getattr(args, "latency_first", True) else "false",
        "--dev-name", getattr(args, "dev_name", None) or "MCTier_Net",
    ]
    # ---- 出口节点（2026-12-25 补丁：1:1 复刻 network_service.rs "出口节点"段，默认全关） ----
    # if config.enable_as_exit_node { cmd.arg("--enable-exit-node"); }
    # for node in &config.exit_nodes { cmd.arg("--exit-nodes").arg(node); }
    # for network in &config.proxy_networks { cmd.arg("--proxy-networks").arg(network); }
    if getattr(args, "as_exit_node", False):
        cmd += ["--enable-exit-node"]
    for node in (getattr(args, "exit_nodes", None) or []):
        if str(node).strip():
            cmd += ["--exit-nodes", str(node).strip()]
    for cidr in (getattr(args, "proxy_networks", None) or []):
        if str(cidr).strip():
            cmd += ["--proxy-networks", str(cidr).strip()]
    # ---- 代理和转发（2026-12-25 补丁：1:1 复刻 network_service.rs "代理和转发"段，默认全关） ----
    # if config.enable_socks5 { cmd.arg("--socks5").arg(port); }
    # for rule in &config.port_forward_rules { cmd.arg("--port-forward").arg("proto://bind/dst"); }
    # if config.proxy_forward_by_system { cmd.arg("--proxy-forward-by-system"); }
    socks5_port = getattr(args, "socks5_port", None)
    if socks5_port:
        cmd += ["--socks5", str(int(socks5_port))]
    for rule in (getattr(args, "port_forward", None) or []):
        if str(rule).strip():
            cmd += ["--port-forward", str(rule).strip()]
    if getattr(args, "proxy_forward_by_system", False):
        cmd += ["--proxy-forward-by-system"]
    return cmd


def start_easytier(args):
    """启动 easytier-core 子进程。找不到二进制、非 root 或启动失败返回 None。"""
    # 强制 root：TUN 网卡需 CAP_NET_ADMIN，非 root 必报
    # "tun device error Operation not permitted" 秒退（实测），这里提前拦下并给明确指引
    if os.geteuid() != 0:
        log.error(
            "组网层需要 root 权限（创建 TUN 网卡），请用 sudo 运行；"
            "如只需信令功能，加 --skip-network 可免 root"
        )
        return None
    binary = args.easytier_bin
    path = shutil.which(binary)
    if path is None and os.path.isfile(binary):
        path = binary
    if path is None:
        log.error(
            "找不到 easytier-core: %s（可用 --easytier-bin 指定路径，或 --skip-network 仅运行信令）",
            binary,
        )
        return None

    cmd = build_easytier_cmd(args, path)
    # 日志中隐藏密码
    log.info(
        "组网: %s --network-name MCTier-%s --network-secret *** --peers %s --ipv4 %s --hostname %s",
        path, args.lobby, args.peer, args.ip, args.hostname,
    )
    out = None if log.isEnabledFor(logging.DEBUG) else subprocess.DEVNULL
    try:
        proc = subprocess.Popen(cmd, stdout=out, stderr=out)
    except OSError as exc:
        log.error("easytier-core 启动失败: %s", exc)
        return None
    log.info("easytier-core 已启动 pid=%d", proc.pid)
    return proc


def restart_easytier(args, proc):
    """IP 冲突换址时重启组网层（原项目 virtualAddressRecovery：先停 rejected session 再 restart）。"""
    if proc is not None and proc.poll() is None:
        proc.terminate()
        try:
            proc.wait(timeout=5)
        except subprocess.TimeoutExpired:
            proc.kill()
    if args.skip_network:
        return proc  # 组网层不存在，保持原状（None），不算失败
    return start_easytier(args)


def _read_identity_file(path):
    """读取身份文件为 P-256 密钥。

    空文件（O_EXCL 刚创建、写入未完成）短暂重试；非空但非 32 字节视为损坏返回 None。
    """
    for _ in range(40):  # 最多等 ~2s，覆盖并发创建者的写入窗口
        try:
            with open(path, "rb") as f:
                raw = f.read()
        except OSError:
            return None
        if len(raw) == 32:
            try:
                return ec.derive_private_key(int.from_bytes(raw, "big"), ec.SECP256R1())
            except ValueError:
                return None
        if len(raw) > 0:
            return None  # 长度不对 → 损坏
        time.sleep(0.05)  # 空文件：对方正在写入
    return None


def _identity_parts(key):
    der = key.public_key().public_bytes(Encoding.DER, PublicFormat.SubjectPublicKeyInfo)
    return key, der, base64.b64encode(der).decode(), hashlib.sha256(der).hexdigest()


def load_or_create_identity(args):
    """加载或创建持久化身份（对齐原项目 chat_auth.rs local_identity）。

    原项目把 P-256 私钥存进 OS keyring（Entry::new("MCTier", "chat-identity-p256-v1")），
    每次启动复用同一密钥 → clientId 恒定 → candidate(lobby, clientId) 算出的虚拟 IP 恒定。
    这里用本地身份文件等价实现：同机同文件永远是同一个身份。

    并发安全：O_CREAT|O_EXCL 独占创建，抢不到的一方转为读取获胜者写入的密钥，
    保证多进程/多线程同时首启也只产生一个身份。
    返回 (key, der, identity_pub, client_id)。
    """
    path = args.identity_file
    if not path:
        return _identity_parts(ec.generate_private_key(ec.SECP256R1()))

    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)

    if os.path.exists(path):
        key = _read_identity_file(path)
        if key is not None:
            return _identity_parts(key)
        # 损坏：原子覆盖重建（tmp + replace，避免并发读者看到半截内容）
        log.warning("身份文件损坏，重新生成: %s", path)
        key = ec.generate_private_key(ec.SECP256R1())
        try:
            tmp = f"{path}.{os.getpid()}.tmp"
            with open(tmp, "wb") as f:
                f.write(key.private_numbers().private_value.to_bytes(32, "big"))
            os.replace(tmp, path)
        except OSError as exc:
            log.warning("身份文件写入失败（本次为临时身份）: %s: %s", path, exc)
        return _identity_parts(key)

    # 文件不存在：独占创建。自己创建成功则写入；被别人抢先则读对方的密钥
    mine = ec.generate_private_key(ec.SECP256R1())
    for _ in range(40):
        try:
            fd = os.open(path, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
        except FileExistsError:
            other = _read_identity_file(path)
            if other is not None:
                return _identity_parts(other)
            time.sleep(0.05)  # 对方刚创建还没写完，稍后再读
            continue
        except OSError as exc:
            log.warning("身份文件创建失败（本次为临时身份）: %s: %s", path, exc)
            break
        try:
            os.write(fd, mine.private_numbers().private_value.to_bytes(32, "big"))
        finally:
            os.close(fd)
        return _identity_parts(mine)

    # 极端兜底：文件系统不支持 O_EXCL 等，若文件此刻已存在则读它
    if os.path.exists(path):
        other = _read_identity_file(path)
        if other is not None:
            return _identity_parts(other)
    return _identity_parts(mine)


def run(args) -> int:
    proc = None
    probe_thread = None  # 聊天探测线程引用，换址重启时回收旧监听器
    # 首选 IP 从不参与重试：未指定 --ipv4 时 attempt=0 用 candidate(lobby, clientId, 0)，
    # 指定时用用户地址；冲突后 attempt+1 走 candidate 换址
    state = {
        "registered": False, "attempts": 0, "ip_attempt": 0,
        "recovery_started": 0.0, "stable_since": 0.0,
        "ever_connected": False,  # 是否曾注册成功（关闭开关时决定退避机制）
        "reg_started": time.monotonic(),  # 初始注册预算起点（原项目 REGISTRATION_BUDGET_MS）
        "last_why": "",  # 上次重试原因（日志去重用）
    }
    try:
        # 先加载持久化身份、确定最终 IP，再启动组网（candidate 需要 clientId）
        # 对齐原项目：同机复用同一密钥 → clientId 恒定 → 不指定 --ipv4 时 IP 恒定
        key, der, identity_pub, client_id = load_or_create_identity(args)
        identity = client_id  # candidate 算法的 identity 分量

        # 未指定固定 IP → 与原项目 lobby_address.rs configuration() 一致：
        # 创建与加入都用 candidate(lobby, clientId, 0)（attempt=0）自动分配
        if not args.ipv4:
            args.ip = candidate_ip(args.lobby, identity, 0)

        # --ipv4 网段校验（原项目 lobby_address.rs configured_host：不在固定网段直接拒绝）
        if args.ip and not args.ip.startswith(SUBNET_PREFIX):
            log.error(
                "虚拟 IP %s 必须位于固定网段 %s0/24（与原 MCTier 客户端校验一致）",
                args.ip, SUBNET_PREFIX,
            )
            return 1
        host_part = args.ip[len(SUBNET_PREFIX):] if args.ip.startswith(SUBNET_PREFIX) else ""
        if host_part and not (1 <= int(host_part) <= 254):
            log.error("虚拟 IP 主机位必须是 1 到 254（与原 MCTier 客户端校验一致）")
            return 1

        if not args.skip_network:
            proc = start_easytier(args)
            if proc is None:
                return 1

        # 启动聊天探测端口（虚拟IP:14540）：GUI 的"可达/不可达"判定 =
        # TCP connect 聊天端口 14540（800ms 超时），连续 3 轮失败显示"不可达"。
        # 对齐 GUI 的 chat_service.rs（axum 绑定虚拟 IP:14540）。
        # 注意：--skip-network 不建虚拟网卡，本机无 args.ip，绑定必然失败白等 15s，故跳过。
        if not args.skip_network and start_chat_probe is not None and args.ip:
            probe_thread = start_chat_probe(args.ip)

        log.info(
            "启动: 模式=%s 大厅=%s 玩家=%s 虚拟IP=%s(%s) 信令=%s 节点=%s 自动重连=%s",
            "创建" if args.entry_mode == "create" else "加入",
            args.lobby, args.player_name, args.ip,
            "指定" if args.ipv4 else "自动分配",  # 未指定 --ipv4 时均由 candidate 分配
            args.signaling, args.peer,
            "开" if args.auto_reconnect else "关",
        )

        while True:
            if proc is not None and proc.poll() is not None:
                log.error("easytier-core 已退出(code=%s)，停止", proc.returncode)
                return 1
            try:
                outcome = asyncio.run(
                    signaling_session(args, key, identity_pub, client_id, state)
                )
            except KeyboardInterrupt:
                log.info("收到中断信号，退出")
                return 0
            except Exception as exc:
                log.warning("信令连接中断: %s: %s", type(exc).__name__, exc)
                outcome = "offline"
            finally:
                _state_test["loop"] = None
                _state_test["ws"] = None

            if outcome == "fatal":
                return 1

            if outcome == "ip-conflict":
                # ---- 冲突自动换址（原项目 virtualAddressRecovery 语义） ----
                # 窗口：自第一次冲突起 60 秒，注册成功时重置（state["recovery_started"]=0）
                now = time.monotonic()
                if state["recovery_started"] == 0.0:
                    state["recovery_started"] = now  # 开启新窗口
                state["ip_attempt"] += 1
                if (
                    state["ip_attempt"] >= MAX_IP_ATTEMPTS
                    or now - state["recovery_started"] >= IP_CONFLICT_WINDOW
                ):
                    log.error(
                        "虚拟 IP 冲突自动换址失败（%d 次尝试 / 60s 窗口），退出",
                        state["ip_attempt"],
                    )
                    return 1
                try:
                    new_ip = candidate_ip(args.lobby, identity, state["ip_attempt"])
                except ValueError as exc:
                    log.error("%s，退出", exc)
                    return 1
                log.warning(
                    "虚拟 IP %s 被占用，自动换址为 %s（第 %d 次尝试）",
                    args.ip, new_ip, state["ip_attempt"],
                )
                args.ip = new_ip
                args.ipv4 = new_ip
                proc = restart_easytier(args, proc)
                if not args.skip_network and proc is None:
                    log.error("换址后组网重启失败，退出")
                    return 1
                # 换址后为新 IP 重启聊天探测端口（GUI 延迟探测打到新地址）
                # 先回收旧监听器（stop_event），避免旧线程+旧 socket 无限累积
                if probe_thread is not None and getattr(probe_thread, "stop_event", None):
                    probe_thread.stop_event.set()
                if not args.skip_network and start_chat_probe is not None:
                    probe_thread = start_chat_probe(args.ip)
                # 冲突路径快速重试：不做退避等待、不计断线重连次数
                state["attempts"] = 0
                continue

            if not args.auto_reconnect:
                # ==== 开关关闭：原项目语义（WebRTCClient.ts / registrationRecovery.ts） ====
                if outcome == "kicked":
                    log.info("已被踢出大厅，退出（原项目：被踢不重连）")
                    return 0
                if outcome in ("lobby-gone", "lobby-taken", "rejected"):
                    # 原项目 registrationRejection：retryable=False → 注册失败即结束
                    log.info("注册被拒绝且不可重试，退出（不再返回大厅）")
                    return 0

                # 普通断线（offline）与可重试注册拒绝：按原项目三套退避机制之一处理
                state["registered"] = False
                if state.get("stable_since") and time.monotonic() - state["stable_since"] >= STABLE_RESET:
                    state["attempts"] = 0  # 原项目 websocketStableTimer：稳定 6s 归零
                state["attempts"] += 1

                if not state.get("ever_connected"):
                    # 机制1（初始注册阶段，connectToSignalingServerWithRetry）：
                    # 最多 8 次尝试 + 75s 总预算 + 指数退避 6s 封顶，超限退出（原项目 failed）
                    if state["attempts"] >= REGISTRATION_ATTEMPTS:
                        log.error("注册重试超过 %d 次，退出", REGISTRATION_ATTEMPTS)
                        return 1
                    delay = min(1000 * 2 ** (state["attempts"] - 1), 6000) / 1000
                    if time.monotonic() - state["reg_started"] + delay >= REGISTRATION_BUDGET:
                        log.error("注册重试超过 %.0fs 总预算，退出", REGISTRATION_BUDGET)
                        return 1
                    why = "连接信令失败" if outcome == "offline" else "注册被拒（可重试）"
                elif outcome == "retryable":
                    # 机制3（已连接后的可重试拒绝，reconnectWebSocket catch）：
                    # 指数退避 10s 封顶、不封次数（稳定 6s 归零计数）
                    delay = min(1000 * 2 ** (state["attempts"] - 1), 10000) / 1000
                    why = "注册被拒（可重试）"
                else:
                    # 机制2（已连接后的普通断线，onclose）：线性退避 1→5s、不退出
                    delay = min(1000 * state["attempts"], 5000) / 1000
                    why = "连接断开"
                if _state_test.pop("skip_wait", False):
                    delay = 1
                # 日志精简：有限重试路径全记；无限路径仅记首次/原因变化/每 20 次
                if (not state.get("ever_connected")
                        or state["attempts"] <= 2 or why != state.get("last_why")
                        or state["attempts"] % 20 == 0):
                    log.info("%s，%ds 后重连（第 %d 次）", why, int(delay), state["attempts"])
                state["last_why"] = why
                time.sleep(delay)
                continue  # 开关关：处理完本事件即回到循环头，不会落入下方 ON 分支

            # ==== 开关开启：自定义重连（固定 6s 间隔，非原项目退避） ====
            state["attempts"] += 1
            state["registered"] = False  # 重连后重新等待并打印 register-success

            if outcome == "lobby-gone":
                # 原大厅已被房主关闭（房主踢人后立刻关房的场景）→ 转为创建模式接管：
                # 用同一身份 candidate 重算 IP，6s 后以 entryMode=create 尝试创建
                args.entry_mode = "create"
                why = "原大厅已关闭，将尝试创建大厅"
            elif outcome == "lobby-taken":
                # 创建时被他人抢先建了同名大厅 → 不抢不退，6s 后改为【加入】该大厅；
                # 若对方随后关房（lobby-gone）则切回 create 接管，6s 交替直到成功
                args.entry_mode = "join"
                why = "大厅已被他人创建，将尝试加入"
            elif outcome == "kicked":
                why = "被踢出大厅"
            elif outcome in ("rejected", "retryable"):
                why = "注册被拒绝"
            else:
                why = "连接断开"

            delay = REJOIN_INTERVAL
            if _state_test.pop("skip_wait", False):
                delay = 1  # 测试钩子：SIGUSR1 触发时仅等 1 秒
            # 日志精简（日志尽量少记）：仅记首次、原因变化或每 20 次（约 2 分钟）一次
            if (state["attempts"] <= 2 or why != state.get("last_why")
                    or state["attempts"] % 20 == 0):
                log.info("%s，%ds 后重试（第 %d 次）", why, delay, state["attempts"])
            state["last_why"] = why
            time.sleep(delay)

            if outcome == "offline":
                # 服务器可能宕机（TCP 节点与信令都是必需的）：每 120s 探测一次信令，
                # 恢复后立即重连（不继续等固定间隔）
                log.info("检测服务器状态（TCP 节点 + 信令）...")
                while not _servers_ready(args):
                    log.warning("服务器仍不可用，%ds 后重试探测", SERVER_PROBE_INTERVAL)
                    time.sleep(SERVER_PROBE_INTERVAL)
                log.info("服务器已恢复，立即重连")
    finally:
        if proc is not None and proc.poll() is None:
            proc.terminate()
            try:
                proc.wait(timeout=5)
            except subprocess.TimeoutExpired:
                proc.kill()
                log.warning("easytier-core 未响应终止，已强制结束")


def daemonize(log_file) -> None:
    """双 fork 转入后台；log_file 为 None 时输出进 /dev/null（不落盘）。"""
    pid = os.fork()
    if pid > 0:
        dest = f"，日志: {log_file}" if log_file else "（后台静默，未写日志文件）"
        print(f"已在后台运行 pid={pid}{dest}", flush=True)
        sys.exit(0)
    os.setsid()
    if os.fork() > 0:
        os._exit(0)
    devnull = os.open(os.devnull, os.O_RDWR)
    os.dup2(devnull, 0)
    if log_file:
        # 日志文件打不开时回退到 /dev/null，避免子进程崩溃（父进程已报"已在后台运行"）
        try:
            fd = os.open(log_file, os.O_WRONLY | os.O_CREAT | os.O_APPEND, 0o644)
        except OSError:
            fd = devnull
    else:
        fd = devnull  # 默认：仅后台运行，不写日志文件到硬盘
    os.dup2(fd, 1)
    os.dup2(fd, 2)


def setup_logging(level_name: str, log_file) -> None:
    root = logging.getLogger()
    root.setLevel(getattr(logging, level_name))
    # 幂等：先清掉已有 handler，避免 daemon 分支预配置后再次添加导致重复输出
    for h in list(root.handlers):
        root.removeHandler(h)
        h.close()
    fmt = logging.Formatter("%(asctime)s %(levelname)-7s %(message)s", datefmt="%H:%M:%S")
    sh = logging.StreamHandler(sys.stderr)
    sh.setFormatter(fmt)
    root.addHandler(sh)
    if log_file:
        fh = logging.FileHandler(log_file, encoding="utf-8")
        fh.setFormatter(fmt)
        root.addHandler(fh)


def parse_args(argv=None) -> argparse.Namespace:
    p = argparse.ArgumentParser(
        prog="mctier_cli",
        description="MCTier 纯命令行客户端：EasyTier 组网 + 信令注册（无 GUI，只发不收）",
    )
    p.add_argument("--lobby", required=True, help="大厅名称（不带 MCTier- 前缀）")
    p.add_argument("--password", default="", help="大厅密码；留空表示无密码大厅（与原项目一致），非空须 8-32 字节且同时含字母和数字")
    p.add_argument(
        "--create", action="store_true",
        help="创建大厅（成为房主，entryMode=create；默认为加入已有大厅）",
    )
    p.add_argument(
        "--signaling", "--signaling-server", dest="signaling", required=True,
        help="信令服务器地址，如 wss://host:8446",
    )
    p.add_argument(
        "--peer", "--tcp-server", dest="peer", required=True,
        help="EasyTier TCP 节点地址，如 tcp://host:11010",
    )
    p.add_argument("--player-name", default="服务器", help="大厅成员列表中显示的名字")
    p.add_argument(
        "--ipv4", default="",
        help="指定固定虚拟 IP（10.126.126.0/24，可带 /24 后缀）；留空则按原项目 "
             "candidate(大厅名, 客户端ID, 0) 自动分配（创建与加入一致）",
    )
    p.add_argument("--hostname", default=None, help="EasyTier 主机名，默认取本机主机名")
    # ---- 以下为与官方图形客户端 1:1 对齐的 easytier-core 参数（2026-12-25 实测） ----
    p.add_argument(
        "--encryption-algorithm", default="aes-256-gcm",
        choices=["aes-256-gcm", "none"],
        help="传输加密算法（官方客户端强制 aes-256-gcm，none 仅调试用）",
    )
    p.add_argument(
        "--latency-first", action=argparse.BooleanOptionalAction, default=True,
        help="延迟优先选路（官方默认开启，中继→P2P 自动升级）",
    )
    p.add_argument(
        "--multi-thread", action=argparse.BooleanOptionalAction, default=True,
        help="多线程转发（官方默认开启）",
    )
    p.add_argument("--multi-thread-count", type=int, default=2, help="多线程线程数（官方默认 2）")
    p.add_argument("--dev-name", default="MCTier_Net", help="TUN 网卡名（官方默认 MCTier_Net）")
    p.add_argument("--instance-name", default=None, help="实例名，默认 mctier-<unix秒>-<随机数>（官方格式）")
    p.add_argument("--config-dir", default=None, help="easytier 独立配置目录，默认 config_<实例名>（官方格式）")
    # ---- 出口节点（2026-12-25 补丁：对齐官方 GUI"出口节点"高级配置，默认全关） ----
    p.add_argument(
        "--as-exit-node", action="store_true", default=False,
        help="作为出口节点：允许其他节点通过本机访问网络（easytier --enable-exit-node，默认关）",
    )
    p.add_argument(
        "--exit-nodes", nargs="*", default=[], metavar="IP",
        help="出口节点虚拟 IP 列表，如 --exit-nodes 10.126.126.1（easytier --exit-nodes，默认空）",
    )
    p.add_argument(
        "--proxy-networks", nargs="*", default=[], metavar="CIDR",
        help="子网代理 CIDR 列表（共享本地局域网），如 --proxy-networks 192.168.1.0/24（easytier --proxy-networks，默认空）",
    )
    # ---- 代理和转发（2026-12-25 补丁：对齐官方 GUI"代理和转发"面板，默认全关） ----
    p.add_argument(
        "--socks5", dest="socks5_port", type=int, default=None, metavar="PORT",
        help="SOCKS5 代理端口，如 --socks5 1080（easytier --socks5，配合出口节点用，默认关）",
    )
    p.add_argument(
        "--port-forward", nargs="*", default=[], metavar="RULE",
        help="端口转发规则，格式 proto://bind/dst，如 tcp://0.0.0.0:5678/10.126.126.1:5678（easytier --port-forward，默认空）",
    )
    p.add_argument(
        "--proxy-forward-by-system", action="store_true", default=False,
        help="通过系统内核转发子网代理数据包（easytier --proxy-forward-by-system，默认关）",
    )
    p.add_argument(
        "--auto-reconnect", action=argparse.BooleanOptionalAction, default=True,
        help="被踢出或断线后是否自动重新加入大厅",
    )
    p.add_argument("--skip-network", action="store_true", help="不启动 easytier-core，仅运行信令（调试用）")
    p.add_argument("--easytier-bin", default="easytier-core", help="easytier-core 路径或 PATH 命令名")
    p.add_argument("--client-version", default=DEFAULT_CLIENT_VERSION, help="上报的客户端版本号")
    p.add_argument(
        "--log-level", default="INFO",
        choices=["ERROR", "WARNING", "INFO", "DEBUG"],
        help="日志级别（INFO 只记生命周期事件，量极少）",
    )
    p.add_argument(
        "--log-file", default=None,
        help="日志文件路径；默认不落盘（前台仅终端输出，--daemon 仅后台静默），"
             "显式指定后才写入硬盘",
    )
    p.add_argument(
        "--identity-file",
        default=os.path.join(os.path.expanduser("~"), ".mctier_cli", "identity.key"),
        help="身份密钥文件（对齐原项目 OS keyring：持久化保存，"
             "同机复用同一身份 → 同一大厅虚拟 IP 恒定不变）",
    )
    p.add_argument("--daemon", action="store_true", help="转入后台运行")
    return p.parse_args(argv)


def main(argv=None) -> int:
    args = parse_args(argv)
    args.entry_mode = "create" if args.create else "join"

    # --ipv4 支持带 /24 后缀；未指定时留空，由 run() 按原项目 candidate(lobby, clientId, 0)
    # 自动分配（创建与加入一致，与 lobby_address.rs configuration() 对齐）
    if args.ipv4:
        ip_part = args.ipv4.split("/", 1)[0]
        if not ip_part.startswith(SUBNET_PREFIX):
            log.error(
                "虚拟 IP %s 必须位于固定网段 %s0/24（与原 MCTier 客户端校验一致）",
                ip_part, SUBNET_PREFIX,
            )
            return 1
        host = ip_part[len(SUBNET_PREFIX):]
        try:
            host_num = int(host)
        except ValueError:
            log.error("虚拟 IP 主机位必须是 1 到 254（与原 MCTier 客户端校验一致）")
            return 1
        if not (1 <= host_num <= 254):
            log.error("虚拟 IP 主机位必须是 1 到 254（与原 MCTier 客户端校验一致）")
            return 1
        args.ip = f"{SUBNET_PREFIX}{host_num}"
    else:
        args.ip = ""  # run() 中按 candidate(lobby, clientId, 0) 填充
    args.hostname = args.hostname or default_hostname()
    if args.daemon:
        log_file = args.log_file  # 默认 None：仅后台运行，不写日志文件到硬盘
        # 先打日志再 fork：daemonize 内部会打印"已在后台运行"，此时输出还没重定向
        setup_logging(args.log_level, None)
        daemonize(log_file)
        args.log_file = None  # stdout/stderr 已指向目标，避免重复写
    setup_logging(args.log_level, args.log_file)

    # 密码预检（与原项目 lobby_manager.rs validate_password 一致：留空放行，非空 8-32 字节+字母数字）
    pw_err = validate_password(args.password)
    if pw_err is not None:
        log.error("%s（与原 MCTier 客户端校验一致）", pw_err)
        return 1

    # SIGTERM 干净退出（顺带清理 easytier-core 子进程）；SIGUSR1 为测试钩子
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(143))
    signal.signal(signal.SIGUSR1, _on_sigusr1)
    # 可能继承自父运行时的阻塞掩码会把 SIGUSR1 永久挂起，需显式解除
    signal.pthread_sigmask(signal.SIG_UNBLOCK, {signal.SIGUSR1})
    return run(args)


if __name__ == "__main__":
    sys.exit(main())