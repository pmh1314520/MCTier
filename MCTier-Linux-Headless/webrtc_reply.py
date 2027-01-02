#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
webrtc_reply.py — WebRTC 应答器（让 mctier_cli 能响应 GUI 的 offer/ice-candidate）

背景：Windows GUI 用 WebRTC DataChannel 判断对端"可达/不可达"。
GUI 发 offer + ice-candidate，若对端回 answer 并完成 ICE 握手 → 显示"可达"。
mctier_cli 原设计"只发不收"直接丢弃 offer/ice → 永远"不可达"。
本模块用 aiortc 实现应答侧 WebRTC，补上这个缺口。

依赖: pip install aiortc  (需系统装 libopus-dev libsrtp2-dev)

协议格式（与 MCTier WebRTCClient.ts 一致）：
  收: {"type":"offer",  "from":<peer>, "to":<me>, "offer":{"type":"offer","sdp":"..."}}
  发: {"type":"answer", "from":<me>,   "to":<peer>, "answer":{"type":"answer","sdp":"..."}}
  收/发: {"type":"ice-candidate", "from":<peer>, "to":<me>, "candidate":{"candidate":"...","sdpMid":"0","sdpMLineIndex":0}}
"""

from __future__ import annotations

import asyncio
import logging

try:
    from aiortc import RTCPeerConnection, RTCSessionDescription
    from aiortc.sdp import candidate_from_sdp
    AIORTC_OK = True
    _IMPORT_ERR = ""
except ImportError as _e:
    AIORTC_OK = False
    _IMPORT_ERR = str(_e)

log = logging.getLogger("mctier")


class WebRTCResponder:
    """响应入站 WebRTC 信令：offer → 回 answer，ice-candidate → 双向交换。

    只完成连接建立（使对端显示"可达"），不主动发语音/视频/数据。
    """

    def __init__(self, send_json, my_id: str):
        self._send = send_json       # async callable(dict) -> None
        self._my_id = my_id          # 本端 clientId
        self._pcs: dict = {}         # peer_id -> RTCPeerConnection
        self._pending_ice: dict = {} # peer_id -> [cand_dict, ...]
        self._health_tasks: dict = {}  # peer_id -> set[asyncio.Task]（泄漏修复：跟踪健康包任务）

    # ---- 入口：信令循环调用 ----

    async def handle_offer(self, msg: dict):
        peer_id = msg.get("from", "")
        sdp = (msg.get("offer") or {}).get("sdp", "")
        if not peer_id or not sdp:
            log.warning("WebRTC offer 缺少 from/sdp，忽略")
            return

        # 同一 peer 重新 offer 时先拆旧连接（对齐原项目 voice-reconnect 语义）
        await self._close_peer(peer_id)

        pc = RTCPeerConnection()
        self._pcs[peer_id] = pc

        @pc.on("datachannel")
        def on_dc(ch):
            log.debug("WebRTC datachannel[%s]: %s", peer_id[:8], ch.label)
            if ch.label == "mctier-voice-health-v1":
                # 定期回健康包 {"v":1,"packets":N}，防止 GUI 判定语音链路失联→voice-reconnect
                import asyncio as _aio
                counter = {"n": 0}
                async def _health_loop():
                    while True:
                        try:
                            # 泄漏修复：通道已关闭则退出，防止 while True 死循环持有整条 WebRTC 栈
                            if ch.readyState != "open":
                                break
                            counter["n"] += 1
                            ch.send('{"v":1,"packets":%d}' % counter["n"])
                        except Exception:
                            break
                        await _aio.sleep(2)
                try:
                    t = _aio.get_event_loop().create_task(_health_loop())
                    self._health_tasks.setdefault(peer_id, set()).add(t)
                    t.add_done_callback(self._health_tasks.get(peer_id, set()).discard)
                except Exception:
                    pass
            elif ch.label == "status":
                # status 通道：回 pong 保活
                @ch.on("message")
                def _on_status(msg):
                    try:
                        ch.send('{"type":"pong"}')
                    except Exception:
                        pass

        @pc.on("connectionstatechange")
        def on_state():
            log.info("WebRTC[%s] 连接状态: %s", peer_id[:8], pc.connectionState)

        try:
            await pc.setRemoteDescription(
                RTCSessionDescription(sdp=sdp, type="offer")
            )
            answer = await pc.createAnswer()
            await pc.setLocalDescription(answer)

            # 等 ICE 收集完成（host 候选几乎即时，最多等 5s）
            for _ in range(50):
                if pc.iceGatheringState == "complete":
                    break
                await asyncio.sleep(0.1)

            await self._send({
                "type": "answer",
                "from": self._my_id,
                "to": peer_id,
                "answer": {"type": "answer", "sdp": pc.localDescription.sdp},
            })
            log.info(
                "WebRTC answer 已发送 -> %s (%d bytes SDP)",
                peer_id[:8], len(pc.localDescription.sdp),
            )

            # 补发 offer 到达后缓存的 ICE 候选
            for cand in self._pending_ice.pop(peer_id, []):
                await self._add_ice(pc, cand)

        except Exception as exc:
            log.warning("WebRTC offer 处理失败: %s", exc)
            await self._close_peer(peer_id)

    async def handle_ice(self, msg: dict):
        peer_id = msg.get("from", "")
        cand = msg.get("candidate") or {}
        if not peer_id or not cand.get("candidate"):
            return
        pc = self._pcs.get(peer_id)
        if pc is None:
            # offer 尚未到达，先缓存（设上限，防止异常对端只发 ICE 不发 offer 撑爆内存）
            q = self._pending_ice.setdefault(peer_id, [])
            if len(q) < 256:
                q.append(cand)
            return
        await self._add_ice(pc, cand)

    # ---- 内部工具 ----

    async def _add_ice(self, pc, cand_dict: dict):
        try:
            c = candidate_from_sdp(cand_dict.get("candidate", ""))
            c.sdpMid = cand_dict.get("sdpMid", "0")
            c.sdpMLineIndex = cand_dict.get("sdpMLineIndex", 0)
            await pc.addIceCandidate(c)
        except Exception as exc:
            log.debug("addIceCandidate 异常: %s", exc)

    async def _close_peer(self, peer_id: str):
        # 泄漏修复：先杀健康包任务，断开引用链（task→闭包→ch→transport→pc 对象图）
        for t in list(self._health_tasks.pop(peer_id, set())):
            t.cancel()
        pc = self._pcs.pop(peer_id, None)
        self._pending_ice.pop(peer_id, None)
        if pc:
            try:
                await pc.close()
            except Exception:
                pass

    async def close_all(self):
        for pid in list(self._pcs):
            await self._close_peer(pid)
