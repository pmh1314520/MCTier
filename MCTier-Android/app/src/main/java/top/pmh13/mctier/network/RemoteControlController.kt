package top.pmh13.mctier.network

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.util.Log
import org.json.JSONArray
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoSink
import org.webrtc.VideoTrack
import top.pmh13.mctier.data.IcePayload
import top.pmh13.mctier.data.SdpPayload
import top.pmh13.mctier.data.SignalingEnvelope
import top.pmh13.mctier.service.MctierAccessibilityService
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * 远程控制（被控端 = 手机）。
 * 控制端(电脑)发来 remote-control-request → UI 弹窗 → 用户接受后采集屏幕(MediaProjection)
 * 并经 WebRTC 把画面发给电脑；电脑通过 rc-input 数据通道发来归一化指针事件，
 * 本端映射为屏幕像素并经无障碍服务注入为点击/滑动手势。
 *
 * 信令复用现有 WebSocket，类型：remote-control-request/accept/reject/offer/answer/ice/stop。
 */
class RemoteControlController(
    private val context: Context,
    private val localPlayerId: String,
    private val sendSignal: (SignalingEnvelope) -> Unit,
) {
    private data class PendingControlRequest(
        val sessionId: String,
        val controllerId: String,
        val controllerName: String,
    )

    val eglBase: EglBase = EglBase.create()
    private val factory: PeerConnectionFactory

    private var pc: PeerConnection? = null
    private var captureQuality = ScreenShareQuality()
    private var capturer: ScreenCapturerAndroid? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var surfaceHelper: SurfaceTextureHelper? = null

    private var sessionId: String? = null
    private var controllerId: String? = null
    private var controllerName: String? = null
    private var pendingRequest: PendingControlRequest? = null

    // 角色：idle / controlled(本机被控) / controller(本机去控制别人)
    private var role: String = "idle"
    /** 本机玩家名（作为控制端发起请求时告知对方） */
    var localPlayerName: String = "玩家"
    // 控制端：对端 id/名、收到的远端屏幕轨、输入数据通道
    private var peerId: String? = null
    private var peerName: String? = null
    private var inputChannelOut: DataChannel? = null
    private var controllerVideoTrack: VideoTrack? = null
    private var firstFrameProbe: VideoSink? = null
    private var hasControllerFrame = false
    var onControllerVideoTrack: ((VideoTrack?) -> Unit)? = null
        set(value) {
            field = value
            value?.invoke(controllerVideoTrack)
        }
    var onControllerActive: ((peerName: String) -> Unit)? = null
    var onRejected: ((reason: String) -> Unit)? = null
    private val pendingIce = BoundedIceCache<String, IceCandidate>(
        maxEntries = MAX_PENDING_ICE_ENTRIES,
        maxBytes = MAX_PENDING_ICE_BYTES,
        maxEntriesPerPeer = MAX_PENDING_ICE_PER_PEER,
        ttlMillis = PENDING_ICE_TTL_MILLIS,
        peerOf = ::icePeer,
        bytesOf = ::iceCandidateBytes,
    )

    // 真实屏幕尺寸（把归一化坐标 0..1 映射为像素）
    @Volatile private var displaySize = 1080 to 1920
    private var stopDisplayWatch: (() -> Unit)? = null
    private val resizeHandler = android.os.Handler(android.os.Looper.getMainLooper())

    // 触摸手势状态
    private var isDown = false
    private var downButton = 0
    private var downTime = 0L
    private val pathPoints = ArrayList<Pair<Float, Float>>()

    // 看门狗：若发起请求/接受后迟迟未建立连接(pc 仍为空)，自动复位，避免卡在"忙碌"状态
    private val watchdog = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var stopping = false
    private fun armWatchdog(ms: Long, waitForFrame: Boolean = false) {
        watchdog.removeCallbacksAndMessages(null)
        val expectedSessionId = sessionId
        watchdog.postDelayed({
            if (sessionId == expectedSessionId && (pc == null || (waitForFrame && !hasControllerFrame))) {
                Log.w(TAG, "远程控制连接或首帧超时")
                stop(notify = true)
            }
        }, ms)
    }
    private fun cancelWatchdog() { watchdog.removeCallbacksAndMessages(null) }

    private fun isCurrentPeerMessage(message: SignalingEnvelope): Boolean {
        val expectedPeer = if (role == "controller") peerId else controllerId
        return role != "idle"
            && message.to == localPlayerId
            && message.sessionId != null
            && message.sessionId == sessionId
            && message.from != null
            && message.from == expectedPeer
    }

    private fun isCurrentConnection(expectedSessionId: String, expectedPeerId: String, expectedPc: PeerConnection): Boolean {
        return role != "idle"
            && sessionId == expectedSessionId
            && (if (role == "controller") peerId else controllerId) == expectedPeerId
            && pc === expectedPc
    }

    private fun pendingIceKey(expectedSessionId: String, expectedPeerId: String): String =
        "$expectedSessionId|$expectedPeerId"

    var onRequest: ((sessionId: String, fromId: String, fromName: String) -> Unit)? = null
    var onActive: ((controllerName: String) -> Unit)? = null
    var onEnded: (() -> Unit)? = null

    val isActive: Boolean get() = sessionId != null

    /** 与语音一致的 ICE 配置：带 STUN，便于在 EasyTier host 候选之外也能用反射候选连通 */
    private fun rtcConfig(): PeerConnection.RTCConfiguration {
        // 同一 EasyTier 虚拟子网内靠 host 候选即可直连；仅保留可达的国内 STUN 兜底，
        // 移除被墙的 Google STUN（否则每次 ICE 收集都要等它超时，拖慢远控画面建立）
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.qq.com:3478").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.miwifi.com:3478").createIceServer(),
        )
        return PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
        }
    }

    init {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .setEnableInternalTracer(false)
                .setFieldTrials("WebRTC-BindUsingInterfaceName/Enabled/")
                .createInitializationOptions(),
        )
        val pcOptions = PeerConnectionFactory.Options().apply { networkIgnoreMask = 0 }
        factory = PeerConnectionFactory.builder()
            .setOptions(pcOptions)
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .createPeerConnectionFactory()
    }

    // ========================= 信令路由 =========================
    fun handleSignal(message: SignalingEnvelope) {
        when (message.type) {
            "remote-control-request" -> {
                if (message.to != localPlayerId) return
                val from = message.from ?: return
                val sid = message.sessionId ?: return
                if (from == localPlayerId || sid.isBlank()) return
                val name = message.fromName ?: message.playerName ?: "玩家"
                Log.i(TAG, "收到控制请求 from=$from active=$isActive")
                if (isActive) {
                    sendSignal(SignalingEnvelope(type = "remote-control-reject", from = localPlayerId, to = from, sessionId = sid, reason = "busy"))
                    return
                }
                if (pendingRequest != null) {
                    sendSignal(SignalingEnvelope(type = "remote-control-reject", from = localPlayerId, to = from, sessionId = sid, reason = "busy"))
                    return
                }
                pendingRequest = PendingControlRequest(sid, from, name)
                onRequest?.invoke(sid, from, name)
            }
            "remote-control-offer" -> {
                val from = message.from ?: return
                val sid = message.sessionId ?: return
                val offer = message.offer ?: return
                Log.i(TAG, "收到 offer from=$from sid匹配=${sid == sessionId}")
                if (role != "controlled" || !isCurrentPeerMessage(message)) return
                handleOffer(from, sid, offer.sdp)
            }
            "remote-control-accept" -> {
                val sid = message.sessionId ?: return
                Log.i(TAG, "收到 accept role=$role sid匹配=${sid == sessionId}")
                if (role == "controller" && isCurrentPeerMessage(message)) handleAccept(sid)
            }
            "remote-control-answer" -> {
                val sid = message.sessionId ?: return
                val answer = message.answer ?: return
                val expectedPeerId = message.from ?: return
                val connection = pc ?: return
                if (role == "controller" && isCurrentPeerMessage(message)
                    && connection.signalingState() == PeerConnection.SignalingState.HAVE_LOCAL_OFFER
                    && isCurrentConnection(sid, expectedPeerId, connection)
                ) {
                    connection.setRemoteDescription(object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            if (isCurrentConnection(sid, expectedPeerId, connection)) flushPendingIce(sid, expectedPeerId, connection)
                        }

                        override fun onSetFailure(error: String) {
                            if (isCurrentConnection(sid, expectedPeerId, connection)) stop(notify = true)
                        }
                    }, SessionDescription(SessionDescription.Type.ANSWER, answer.sdp))
                }
            }
            "remote-control-reject" -> {
                if (role == "controller" && isCurrentPeerMessage(message)) {
                    onRejected?.invoke(message.reason ?: "rejected")
                    stop(notify = false)
                }
            }
            "remote-control-ice" -> {
                val c = message.candidate ?: return
                if (!isCurrentPeerMessage(message)) return
                val ice = IceCandidate(c.sdpMid, c.sdpMLineIndex ?: 0, c.candidate)
                val conn = pc
                val expectedPeerId = message.from ?: return
                if (conn != null && isCurrentConnection(message.sessionId ?: return, expectedPeerId, conn) && conn.remoteDescription != null) {
                    conn.addIceCandidate(ice)
                } else {
                    val key = pendingIceKey(message.sessionId ?: return, expectedPeerId)
                    if (!pendingIce.add(key, ice)) Log.w(TAG, "丢弃超出限制的待处理远控 ICE")
                }
            }
            "remote-control-stop" -> {
                val pending = pendingRequest
                if (role == "idle" && pending != null
                    && message.to == localPlayerId
                    && message.from == pending.controllerId
                    && message.sessionId == pending.sessionId
                ) {
                    pendingRequest = null
                    onEnded?.invoke()
                } else if (isCurrentPeerMessage(message)) {
                    stop(notify = false)
                }
            }
        }
    }

    private fun flushPendingIce(expectedSessionId: String, expectedPeerId: String, expectedPc: PeerConnection) {
        if (!isCurrentConnection(expectedSessionId, expectedPeerId, expectedPc)) return
        val key = pendingIceKey(expectedSessionId, expectedPeerId)
        val list = pendingIce.remove(key)
        list.forEach {
            if (isCurrentConnection(expectedSessionId, expectedPeerId, expectedPc)) {
                runCatching { expectedPc.addIceCandidate(it) }
            }
        }
    }

    // ========================= 控制端（本机去控制对方设备） =========================
    /** 发起远程控制请求 */
    fun requestControl(targetId: String, targetName: String) {
        if (isActive || targetId.isBlank() || targetId == localPlayerId) return
        val nextSessionId = "rc-$localPlayerId-${UUID.randomUUID()}"
        role = "controller"
        sessionId = nextSessionId
        peerId = targetId
        peerName = targetName
        sendSignal(SignalingEnvelope(type = "remote-control-request", from = localPlayerId, to = targetId, sessionId = sessionId, fromName = localPlayerName))
        armWatchdog(95000)
    }

    /** 控制端：对方接受后建立连接并发 offer（接收对方屏幕 + 建输入数据通道） */
    private fun handleAccept(sid: String) {
        val expectedSessionId = sid
        val expectedPeerId = peerId ?: return
        if (role != "controller" || sessionId != expectedSessionId || pc != null) return

        var expectedPc: PeerConnection? = null
        fun currentConnection(): PeerConnection? = expectedPc?.takeIf {
            isCurrentConnection(expectedSessionId, expectedPeerId, it)
        }

        val connection = factory.createPeerConnection(
            rtcConfig(),
            object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) {
                    val callbackPc = currentConnection() ?: return
                    sendSignal(SignalingEnvelope(type = "remote-control-ice", from = localPlayerId, to = expectedPeerId, sessionId = expectedSessionId, candidate = IcePayload(candidate.sdp, candidate.sdpMLineIndex, candidate.sdpMid)))
                }
                override fun onSignalingChange(s: PeerConnection.SignalingState) {
                    if (currentConnection() == null) return
                }
                override fun onIceConnectionChange(s: PeerConnection.IceConnectionState) {
                    val callbackPc = currentConnection() ?: return
                    Log.i(TAG, "控制端 ICE: $s")
                    if (s == PeerConnection.IceConnectionState.FAILED) {
                        watchdog.post {
                            if (isCurrentConnection(expectedSessionId, expectedPeerId, callbackPc)) {
                                stop(notify = true)
                            }
                        }
                    }
                }
                override fun onIceConnectionReceivingChange(b: Boolean) {
                    if (currentConnection() == null) return
                }
                override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {
                    if (currentConnection() == null) return
                }
                override fun onIceCandidatesRemoved(c: Array<out IceCandidate>) {
                    if (currentConnection() == null) return
                }
                override fun onAddStream(s: org.webrtc.MediaStream) {
                    if (currentConnection() == null) return
                }
                override fun onRemoveStream(s: org.webrtc.MediaStream) {
                    if (currentConnection() == null) return
                }
                override fun onRenegotiationNeeded() {
                    if (currentConnection() == null) return
                }
                override fun onDataChannel(d: DataChannel) {
                    if (currentConnection() == null) {
                        d.close()
                        return
                    }
                    d.close()
                }
                override fun onAddTrack(receiver: org.webrtc.RtpReceiver, streams: Array<out org.webrtc.MediaStream>) {
                    val callbackPc = currentConnection() ?: return
                    val track = receiver.track()
                    if (track is VideoTrack) {
                        firstFrameProbe?.let { controllerVideoTrack?.removeSink(it) }
                        controllerVideoTrack = track
                        hasControllerFrame = false
                        val probe = VideoSink {
                            watchdog.post {
                                if (isCurrentConnection(expectedSessionId, expectedPeerId, callbackPc) && controllerVideoTrack === track) {
                                    hasControllerFrame = true
                                    cancelWatchdog()
                                    firstFrameProbe?.let { track.removeSink(it) }
                                    firstFrameProbe = null
                                }
                            }
                        }
                        firstFrameProbe = probe
                        track.addSink(probe)
                        onControllerVideoTrack?.invoke(track)
                    }
                }
            },
        ) ?: return
        expectedPc = connection
        if (role != "controller" || sessionId != expectedSessionId || peerId != expectedPeerId || pc != null) {
            connection.close()
            return
        }
        pc = connection
        if (currentConnection() == null) {
            if (pc === connection) pc = null
            connection.close()
            return
        }
        // 接收对方屏幕视频
        connection.addTransceiver(
            org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
            org.webrtc.RtpTransceiver.RtpTransceiverInit(org.webrtc.RtpTransceiver.RtpTransceiverDirection.RECV_ONLY),
        )
        // 输入数据通道（控制端→被控端）
        val ch = connection.createDataChannel("rc-input", DataChannel.Init().apply { ordered = true })
        if (currentConnection() == null) {
            ch.close()
            return
        }
        inputChannelOut = ch
        connection.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription) {
                val callbackPc = currentConnection() ?: run {
                    connection.close()
                    return
                }
                callbackPc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        if (!isCurrentConnection(expectedSessionId, expectedPeerId, callbackPc)) {
                            callbackPc.close()
                            return
                        }
                        sendSignal(SignalingEnvelope(type = "remote-control-offer", from = localPlayerId, to = expectedPeerId, sessionId = expectedSessionId, offer = SdpPayload(desc.type.canonicalForm(), desc.description)))
                        if (!isCurrentConnection(expectedSessionId, expectedPeerId, callbackPc)) return
                        onControllerActive?.invoke(peerName ?: "")
                        if (isCurrentConnection(expectedSessionId, expectedPeerId, callbackPc)) armWatchdog(30_000, waitForFrame = true)
                    }

                    override fun onSetFailure(error: String) {
                        if (isCurrentConnection(expectedSessionId, expectedPeerId, callbackPc)) {
                            stop(notify = true)
                        } else {
                            callbackPc.close()
                        }
                    }
                }, desc)
            }

            override fun onCreateFailure(error: String) {
                val callbackPc = expectedPc ?: return
                if (isCurrentConnection(expectedSessionId, expectedPeerId, callbackPc)) {
                    stop(notify = true)
                } else {
                    callbackPc.close()
                }
            }
        }, MediaConstraints())
    }

    /** 控制端：发送一批输入事件（归一化坐标） */
    fun sendInput(jsonArray: String) {
        val ch = inputChannelOut ?: return
        if (ch.state() != DataChannel.State.OPEN) return
        runCatching {
            val bytes = jsonArray.toByteArray(StandardCharsets.UTF_8)
            ch.send(DataChannel.Buffer(java.nio.ByteBuffer.wrap(bytes), false))
        }
    }

    /** 拒绝控制请求 */
    fun reject(sid: String, fromId: String) {
        val pending = pendingRequest ?: return
        if (pending.sessionId != sid || pending.controllerId != fromId) return
        sendSignal(SignalingEnvelope(type = "remote-control-reject", from = localPlayerId, to = fromId, sessionId = sid, reason = "rejected"))
        pendingRequest = null
    }

    /** 用户接受（被控端）：启动屏幕采集并发送 accept，等待控制端 offer */
    fun accept(
        projectionData: Intent, sid: String, fromId: String, _fromName: String,
        quality: ScreenShareQuality = ScreenShareQuality(),
    ) {
        val pending = pendingRequest ?: return
        if (pending.sessionId != sid || pending.controllerId != fromId || role != "idle") return
        pendingRequest = null
        role = "controlled"
        sessionId = sid
        controllerId = fromId
        controllerName = pending.controllerName
        captureQuality = quality.normalized()
        startCapture(projectionData, sid)
        if (localVideoTrack == null) {
            stop(notify = true)
            return
        }
        sendSignal(SignalingEnvelope(type = "remote-control-accept", from = localPlayerId, to = fromId, sessionId = sid))
        armWatchdog(40000)
    }

    private fun startCapture(permissionData: Intent, expectedSessionId: String) {
        runCatching {
            val quality = captureQuality
            val display = context.screenPixels()
            displaySize = display
            val (width, height) = quality.dimensions(display.first, display.second)
            val helper = SurfaceTextureHelper.create("MCTierRcCapture", eglBase.eglBaseContext)
            surfaceHelper = helper
            val source = factory.createVideoSource(true)
            source.adaptOutputFormat(width, height, quality.frameRate)
            videoSource = source
            var format = width to height
            fun resize(w: Int, h: Int) {
                if (sessionId != expectedSessionId || role != "controlled" || videoSource !== source || w <= 0 || h <= 0) return
                displaySize = context.screenPixels()
                val next = quality.dimensions(w, h)
                if (next == format) return
                runCatching {
                    capturer?.changeCaptureFormat(next.first, next.second, quality.frameRate)
                    source.adaptOutputFormat(next.first, next.second, quality.frameRate)
                    format = next
                }.onFailure { Log.w(TAG, "Remote screen resize failed", it) }
            }
            val cap = ScreenCapturerAndroid(permissionData, object : MediaProjection.Callback() {
                override fun onCapturedContentResize(contentWidth: Int, contentHeight: Int) {
                    // Watchdog cancellation must not discard an orientation update.
                    resizeHandler.post { resize(contentWidth, contentHeight) }
                }

                override fun onStop() {
                    Log.i(TAG, "MediaProjection 已停止")
                    if (role == "controlled" && sessionId == expectedSessionId) stop(notify = true)
                }
            })
            capturer = cap
            cap.initialize(helper, context, source.capturerObserver)
            cap.startCapture(width, height, quality.frameRate)
            stopDisplayWatch = context.watchLegacyScreenSize(display, ::resize)
            localVideoTrack = factory.createVideoTrack("rc-screen-$localPlayerId", source)
            Log.i(TAG, "远控屏幕采集已启动 ${width}x$height")
        }.onFailure { Log.e(TAG, "远控屏幕采集失败: ${it.message}", it) }
    }

    private fun handleOffer(from: String, sid: String, sdp: String) {
        val expectedSessionId = sid
        val expectedControllerId = from
        if (role != "controlled" || sessionId != expectedSessionId || controllerId != expectedControllerId || pc != null) return
        val track = localVideoTrack ?: run { Log.w(TAG, "无屏幕轨，无法应答"); return }

        var expectedPc: PeerConnection? = null
        fun currentConnection(): PeerConnection? = expectedPc?.takeIf {
            isCurrentConnection(expectedSessionId, expectedControllerId, it)
        }

        val connection = factory.createPeerConnection(
            rtcConfig(),
            object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) {
                    val callbackPc = currentConnection() ?: return
                    sendSignal(SignalingEnvelope(type = "remote-control-ice", from = localPlayerId, to = expectedControllerId, sessionId = expectedSessionId, candidate = IcePayload(candidate.sdp, candidate.sdpMLineIndex, candidate.sdpMid)))
                }
                override fun onSignalingChange(s: PeerConnection.SignalingState) {
                    if (currentConnection() == null) return
                }
                override fun onIceConnectionChange(s: PeerConnection.IceConnectionState) {
                    val callbackPc = currentConnection() ?: return
                    Log.i(TAG, "被控端 ICE: $s")
                    if (s == PeerConnection.IceConnectionState.FAILED) {
                        watchdog.post {
                            if (isCurrentConnection(expectedSessionId, expectedControllerId, callbackPc)) {
                                stop(notify = true)
                            }
                        }
                    }
                }
                override fun onIceConnectionReceivingChange(b: Boolean) {
                    if (currentConnection() == null) return
                }
                override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {
                    if (currentConnection() == null) return
                }
                override fun onIceCandidatesRemoved(c: Array<out IceCandidate>) {
                    if (currentConnection() == null) return
                }
                override fun onAddStream(s: org.webrtc.MediaStream) {
                    if (currentConnection() == null) return
                }
                override fun onRemoveStream(s: org.webrtc.MediaStream) {
                    if (currentConnection() == null) return
                }
                override fun onRenegotiationNeeded() {
                    if (currentConnection() == null) return
                }
                override fun onAddTrack(receiver: org.webrtc.RtpReceiver, streams: Array<out org.webrtc.MediaStream>) {
                    if (currentConnection() == null) return
                }
                override fun onDataChannel(channel: DataChannel) {
                    val callbackPc = currentConnection() ?: run {
                        channel.close()
                        return
                    }
                    if (channel.label() == "rc-input") {
                        registerInputChannel(channel, expectedSessionId, expectedControllerId, callbackPc)
                    } else {
                        channel.close()
                    }
                }
            },
        ) ?: return
        expectedPc = connection
        if (role != "controlled" || sessionId != expectedSessionId || controllerId != expectedControllerId || pc != null) {
            connection.close()
            return
        }
        pc = connection
        if (currentConnection() == null) {
            if (pc === connection) pc = null
            connection.close()
            return
        }
        val screenSender = connection.addTrack(track, listOf("rc-stream-$localPlayerId"))
        connection.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                val callbackPc = currentConnection() ?: run {
                    connection.close()
                    return
                }
                flushPendingIce(expectedSessionId, expectedControllerId, callbackPc)
                if (!isCurrentConnection(expectedSessionId, expectedControllerId, callbackPc)) return
                callbackPc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription) {
                        if (!isCurrentConnection(expectedSessionId, expectedControllerId, callbackPc)) {
                            callbackPc.close()
                            return
                        }
                        callbackPc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                if (!isCurrentConnection(expectedSessionId, expectedControllerId, callbackPc)) {
                                    callbackPc.close()
                                    return
                                }
                                screenSender?.configureScreenVideo(captureQuality)
                                sendSignal(SignalingEnvelope(type = "remote-control-answer", from = localPlayerId, to = expectedControllerId, sessionId = expectedSessionId, answer = SdpPayload(desc.type.canonicalForm(), desc.description)))
                                if (!isCurrentConnection(expectedSessionId, expectedControllerId, callbackPc)) return
                                onActive?.invoke(controllerName ?: "")
                                if (isCurrentConnection(expectedSessionId, expectedControllerId, callbackPc)) cancelWatchdog()
                            }

                            override fun onSetFailure(error: String) {
                                if (isCurrentConnection(expectedSessionId, expectedControllerId, callbackPc)) {
                                    stop(notify = true)
                                } else {
                                    callbackPc.close()
                                }
                            }
                        }, desc)
                    }

                    override fun onCreateFailure(error: String) {
                        if (isCurrentConnection(expectedSessionId, expectedControllerId, callbackPc)) {
                            stop(notify = true)
                        } else {
                            callbackPc.close()
                        }
                    }
                }, MediaConstraints())
            }

            override fun onSetFailure(error: String) {
                val callbackPc = expectedPc ?: return
                if (isCurrentConnection(expectedSessionId, expectedControllerId, callbackPc)) {
                    stop(notify = true)
                } else {
                    callbackPc.close()
                }
            }
        }, SessionDescription(SessionDescription.Type.OFFER, sdp))
    }

    private fun registerInputChannel(
        channel: DataChannel,
        expectedSessionId: String,
        expectedControllerId: String,
        expectedPc: PeerConnection,
    ) {
        channel.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit
            override fun onStateChange() = Unit
            override fun onMessage(buffer: DataChannel.Buffer) {
                if (!isCurrentConnection(expectedSessionId, expectedControllerId, expectedPc)) return
                val bytes = ByteArray(buffer.data.remaining())
                buffer.data.get(bytes)
                val text = String(bytes, StandardCharsets.UTF_8)
                runCatching { handleInputBatch(text) }
            }
        })
    }

    // ========================= 输入注入 =========================
    private fun handleInputBatch(json: String) {
        if (json.length > 64 * 1024) return
        val arr = JSONArray(json)
        for (i in 0 until arr.length()) {
            val ev = arr.optJSONObject(i) ?: continue
            when (ev.optString("kind")) {
                "down" -> {
                    isDown = true
                    downButton = ev.optInt("button", 0)
                    downTime = System.currentTimeMillis()
                    pathPoints.clear()
                    pathPoints.add(px(ev))
                }
                "move" -> if (isDown) pathPoints.add(px(ev))
                "up" -> {
                    if (isDown) {
                        pathPoints.add(px(ev))
                        finishGesture()
                    }
                    isDown = false
                }
                "wheel" -> {
                    val dy = ev.optDouble("dy", 0.0).toFloat()
                    injectScroll(dy)
                }
                // 文本输入（软键盘）：注入到当前聚焦的可编辑控件
                "text" -> {
                    val t = ev.optString("text", "")
                    if (t.isNotEmpty()) MctierAccessibilityService.instance?.inputText(t)
                }
                // 命名特殊键
                "key" -> when (ev.optString("key")) {
                    "back" -> MctierAccessibilityService.instance?.goBack()
                    "home" -> MctierAccessibilityService.instance?.goHome()
                    "recents" -> MctierAccessibilityService.instance?.recents()
                    "enter" -> MctierAccessibilityService.instance?.imeEnter()
                    "backspace", "delete" -> MctierAccessibilityService.instance?.backspace()
                }
                // 兼容电脑控制端发来的 VK 键码
                "keyup" -> {
                    when (ev.optInt("code", -1)) {
                        27 -> MctierAccessibilityService.instance?.goBack()   // ESC
                        13 -> MctierAccessibilityService.instance?.imeEnter() // Enter
                        8 -> MctierAccessibilityService.instance?.backspace() // Backspace
                    }
                }
            }
        }
    }

    private fun px(ev: org.json.JSONObject): Pair<Float, Float> {
        val (width, height) = displaySize
        val x = ev.optDouble("x", 0.0).toFloat().coerceIn(0f, 1f) * (width - 1)
        val y = ev.optDouble("y", 0.0).toFloat().coerceIn(0f, 1f) * (height - 1)
        return x to y
    }

    private fun finishGesture() {
        val svc = MctierAccessibilityService.instance ?: return
        if (pathPoints.isEmpty()) return
        val start = pathPoints.first()
        val end = pathPoints.last()
        val dist = Math.hypot((end.first - start.first).toDouble(), (end.second - start.second).toDouble())
        val elapsed = (System.currentTimeMillis() - downTime).coerceAtLeast(1)
        when {
            // 右键：映射为长按（呼出上下文菜单）
            downButton == 2 && dist < 24 -> svc.longPress(start.first, start.second)
            dist < 16 && elapsed < 350 -> svc.tap(start.first, start.second)
            dist < 16 -> svc.longPress(start.first, start.second)
            else -> svc.gesturePath(pathPoints.toList(), elapsed.coerceIn(50, 8000))
        }
        pathPoints.clear()
    }

    private fun injectScroll(dy: Float) {
        val svc = MctierAccessibilityService.instance ?: return
        val (screenW, screenH) = displaySize
        val cx = screenW / 2f
        val cy = screenH / 2f
        // 滚轮向上(dy>0)看上方内容 → 手指下滑；向下 → 手指上滑
        val amount = (dy * 220f).coerceIn(-screenH / 2f, screenH / 2f)
        svc.gesturePath(listOf(cx to cy, cx to (cy + amount)), 260)
    }

    // ========================= 停止 =========================
    fun stop(notify: Boolean = true) {
        if (stopping) return // 防止 close() 同步回调 onIceConnectionChange(CLOSED) 重入导致无限递归崩溃
        stopping = true
        cancelWatchdog()
        val other = controllerId ?: peerId
        val sid = sessionId
        if (notify && other != null && sid != null) {
            sendSignal(SignalingEnvelope(type = "remote-control-stop", from = localPlayerId, to = other, sessionId = sid))
        }
        firstFrameProbe?.let { probe -> runCatching { controllerVideoTrack?.removeSink(probe) } }
        firstFrameProbe = null
        controllerVideoTrack = null
        hasControllerFrame = false
        runCatching { onControllerVideoTrack?.invoke(null) }
        runCatching { inputChannelOut?.close() }
        inputChannelOut = null
        runCatching { pc?.close() }
        pc = null
        stopDisplayWatch?.invoke()
        stopDisplayWatch = null
        resizeHandler.removeCallbacksAndMessages(null)
        runCatching { capturer?.stopCapture() }
        runCatching { capturer?.dispose() }
        capturer = null
        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { surfaceHelper?.dispose() }
        surfaceHelper = null
        sessionId = null
        controllerId = null
        controllerName = null
        peerId = null
        peerName = null
        pendingRequest = null
        role = "idle"
        pendingIce.clear()
        isDown = false
        pathPoints.clear()
        onEnded?.invoke()
        stopping = false
    }

    fun handlePeerLeft(playerId: String) {
        var hadPending = false
        if (pendingRequest?.controllerId == playerId) {
            pendingRequest = null
            hadPending = true
        }
        if (role != "idle" && (controllerId == playerId || peerId == playerId)) {
            stop(notify = false)
        } else if (hadPending) {
            onEnded?.invoke()
        }
    }

    fun handleSignalingDisconnected() {
        val hadPending = pendingRequest != null
        pendingRequest = null
        if (isActive) {
            stop(notify = false)
        } else if (hadPending) {
            onEnded?.invoke()
        }
    }

    fun release() {
        stop(notify = false)
        runCatching { eglBase.release() }
    }

    private companion object {
        private const val TAG = "RemoteControlController"
        private const val MAX_PENDING_ICE_ENTRIES = 128
        private const val MAX_PENDING_ICE_BYTES = 128 * 1024
        private const val MAX_PENDING_ICE_PER_PEER = 32
        private const val PENDING_ICE_TTL_MILLIS = 15_000L

        private fun iceCandidateBytes(candidate: IceCandidate): Int =
            candidate.sdp.toByteArray(Charsets.UTF_8).size +
                (candidate.sdpMid?.toByteArray(Charsets.UTF_8)?.size ?: 0) + 16

        private fun icePeer(key: String): String = key.substringAfter('|')
    }
}
