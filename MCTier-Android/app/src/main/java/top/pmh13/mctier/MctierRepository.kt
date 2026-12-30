package top.pmh13.mctier

import top.pmh13.mctier.data.messagePreview
import top.pmh13.mctier.data.BuiltinEmojiMessage
import top.pmh13.mctier.data.lobbyMutesWithoutHost
import top.pmh13.mctier.data.isMutedByLobbyHost

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.content.ContentValues
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import top.pmh13.mctier.network.LobbyAddress
import top.pmh13.mctier.network.PeerKey
import top.pmh13.mctier.network.PeerQuality
import top.pmh13.mctier.network.peerKey
import top.pmh13.mctier.network.peerQuality
import top.pmh13.mctier.network.probeLobbyPeers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.pmh13.mctier.data.AppConnectionState
import top.pmh13.mctier.data.ChatMessage
import top.pmh13.mctier.data.ChatImageMaxBytes
import top.pmh13.mctier.data.CustomEmojiItem
import top.pmh13.mctier.data.EmojiCategory
import top.pmh13.mctier.data.imageExtension
import top.pmh13.mctier.data.sniffChatImageMime
import top.pmh13.mctier.data.removedCustomEmojiReferences
import top.pmh13.mctier.data.updatedCustomEmojiItems
import top.pmh13.mctier.data.ChatPeerIdentity
import top.pmh13.mctier.data.ChatTokenHexLength
import top.pmh13.mctier.data.ChatWireMessage
import top.pmh13.mctier.data.ChatAttachmentMeta
import top.pmh13.mctier.data.ChatMaxAttachmentBytes
import top.pmh13.mctier.data.chatAttachmentMime
import top.pmh13.mctier.data.validChatAttachment
import top.pmh13.mctier.data.CommunityNodeAddressMaxLen
import top.pmh13.mctier.data.CommunityNodeNameMaxLen
import top.pmh13.mctier.data.AppClientVersion
import top.pmh13.mctier.data.AvailableUpdate
import top.pmh13.mctier.data.DefaultSignalingServer
import top.pmh13.mctier.data.RemovedQingyunNode
import top.pmh13.mctier.data.MctierJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import top.pmh13.mctier.data.MctierWireJson
import top.pmh13.mctier.data.Lobby
import top.pmh13.mctier.data.Player
import top.pmh13.mctier.data.ScreenShareInfo
import top.pmh13.mctier.data.orderedChatMessages
import top.pmh13.mctier.data.recordUnread
import top.pmh13.mctier.data.readConversation
import top.pmh13.mctier.data.SharedFolder
import top.pmh13.mctier.data.SignalingEnvelope
import top.pmh13.mctier.data.UserSettings
import top.pmh13.mctier.network.AndroidRtcController
import top.pmh13.mctier.network.BuiltinEmojiCache
import top.pmh13.mctier.network.ImageOptimizer
import top.pmh13.mctier.network.ChatAuth
import top.pmh13.mctier.network.ChatP2PClient
import top.pmh13.mctier.network.ConnectArgs
import top.pmh13.mctier.network.FileShareHttpServer
import top.pmh13.mctier.network.NetworkController
import top.pmh13.mctier.network.RemoteFileClient
import top.pmh13.mctier.network.ScreenShareQuality
import top.pmh13.mctier.network.ScreenShareController
import top.pmh13.mctier.network.LobbyInviteCodec
import top.pmh13.mctier.service.ScreenCaptureService
import top.pmh13.mctier.network.SignalingClient
import top.pmh13.mctier.data.FileShareWire
import top.pmh13.mctier.data.RemoteFileInfo
import top.pmh13.mctier.data.RemoteShareEntry
import top.pmh13.mctier.data.FavoriteLobby
import top.pmh13.mctier.data.CustomNode
import top.pmh13.mctier.data.TodoItem
import top.pmh13.mctier.data.PublicLobbyWire
import top.pmh13.mctier.ui.L
import top.pmh13.mctier.data.RecentLobby
import top.pmh13.mctier.data.RecentPlayer
import top.pmh13.mctier.network.PublicLobbyClient
import top.pmh13.mctier.network.UpdateChecker
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer


import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.UUID

private const val MCTIER_DOWNLOAD_WEBSITE = "https://mctier.pmhs.top"

private fun readLimited(input: java.io.InputStream, maximum: Int): ByteArray {
    val output = ByteArrayOutputStream(minOf(maximum, 64 * 1024))
    val buffer = ByteArray(8192)
    while (output.size() <= maximum) {
        val count = input.read(buffer, 0, minOf(buffer.size, maximum + 1 - output.size()))
        if (count < 0) break
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}

data class MctierUiState(
    val state: AppConnectionState = AppConnectionState.Idle,
    val error: String? = null,
    val playerId: String = "android-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(8)}",
    val settings: UserSettings = UserSettings(),
    val lobby: Lobby? = null,
    val players: List<Player> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val chatReady: Boolean = false,
    val chatConnectionError: String? = null,
    val unreadChatMessages: Map<String, String> = emptyMap(),
    val peerPreferences: Map<String, top.pmh13.mctier.data.PeerPreference> = emptyMap(),
    val sharedFolders: List<SharedFolder> = emptyList(),
    val remoteShares: List<top.pmh13.mctier.data.RemoteShareEntry> = emptyList(),
    val screenShares: List<ScreenShareInfo> = emptyList(),
    val micEnabled: Boolean = false,
    val globalMuted: Boolean = false,
    val playerVolumes: Map<String, Float> = emptyMap(),
    val hostId: String? = null,
    val maxPlayers: Int? = null,
    val isPublicLobby: Boolean = false,
    val mutedPlayers: Set<String> = emptySet(),
    val favorites: List<top.pmh13.mctier.data.FavoriteLobby> = emptyList(),
    val recentLobbies: List<top.pmh13.mctier.data.RecentLobby> = emptyList(),
    val recentPlayers: List<top.pmh13.mctier.data.RecentPlayer> = emptyList(),
    val favoritePlayers: List<String> = emptyList(),
    val publicLobbies: List<top.pmh13.mctier.data.PublicLobbyWire> = emptyList(),
    val publicLoading: Boolean = false,
    val communityNodes: List<top.pmh13.mctier.data.CommunityNodeWire> = emptyList(),
    val communityNodesLoading: Boolean = false,
    val communityNodeSubmitting: Boolean = false,
    val showOnboarding: Boolean = false,
    val viewingShareId: String? = null,
    // 仅“单个应用”采集有意义：被采集的应用退到后台时系统停止投帧（Android 14+）。
    // 整屏采集始终为 true。用于把“没有画面”的原因说清楚，见 issue #44。
    val capturedContentVisible: Boolean = true,
    val customNodes: List<top.pmh13.mctier.data.CustomNode> = emptyList(),
    val todos: List<top.pmh13.mctier.data.TodoItem> = emptyList(),
    val countdownRemaining: Int = 0,
    val countdownRunning: Boolean = false,
    val downloadedFiles: List<String> = emptyList(),
    val downloadProgress: Map<String, Int> = emptyMap(), // 文件名 -> 下载进度(0~100)
    val peerSamples: Map<PeerKey, PeerQuality> = emptyMap(),
    val versionError: top.pmh13.mctier.data.VersionAlert? = null, // 服务器要求最低版本不满足，强制更新并禁止建/进大厅
    val startupUpdateChecked: Boolean = false, // 完成、失败或超时后才放行启动赞助提示
    val updateAvailable: AvailableUpdate? = null, // Gitee 检测到的新版本号和更新日志（可选更新）
    val reconnecting: Boolean = false, // 信令断线重连中（顶部显示"重连中…"）
    val announcement: String = "", // 大厅公告（房主设置，新人进入即见）
    val myVoiceGroup: Int = 0, // 我的语音小队（0=大厅公共，1~4=小队）
    val playerVoiceGroups: Map<String, Int> = emptyMap(), // 各玩家的语音小队
    val pendingJoin: top.pmh13.mctier.data.DeepLinkJoin? = null, // deep link 预填加入信息
    // 远程控制（电脑控制本机手机）
    val remoteControlRequest: top.pmh13.mctier.data.RemoteControlRequest? = null, // 收到的待确认控制请求
    val remoteControlActiveBy: String? = null, // 正在被谁远程控制（控制端名字）
    val remoteControllingPeer: String? = null, // 本机正在远程控制的对方设备名（控制端视角）
    val emojiCategories: List<EmojiCategory> = emptyList(),
    val customEmojiItems: List<CustomEmojiItem> = emptyList(),
    val recentEmojiIds: List<String> = emptyList(),
    val emojiBuiltinSyncing: Boolean = false,
    val emojiBuiltinError: String? = null,
    val emojiBuiltinDownloaded: Int = 0,
    val emojiBuiltinTotal: Int = 0,
) {
    fun qualityFor(player: Player): PeerQuality? = player.peerKey()?.let { peerSamples[it] }
}

enum class RecallChatResult { Success, Expired, Unavailable }

class MctierRepository(private val context: Context) {
    companion object {
        private const val TAG = "MctierRepository"
        private const val MaxPlayerNameLength = 8
        private const val RecallWindowMs = 2 * 60 * 1000L
        private const val SecureAutoLobbyPasswordKey = "secure_autoLobbyPassword"
        private const val SecureFavoritesKey = "secure_favorites"
        private const val SecureRecentLobbiesKey = "secure_recentLobbies"
        private const val LegacyAutoLobbyPasswordKey = "autoLobbyPassword"
        private const val LegacyFavoritesKey = "favorites"
        private const val LegacyRecentLobbiesKey = "recentLobbies"
        private const val EmojiCategoriesKey = "emojiCategoriesV1"
        private const val EmojiItemsKey = "emojiItemsV1"
        private const val RecentEmojiKey = "recentEmojiV1"

        private fun normalizePlayerName(name: String): String =
            name.replace(Regex("\\s+"), "").take(MaxPlayerNameLength)

        @Volatile
        private var INSTANCE: MctierRepository? = null

        /** 进程级单例：避免 Activity 重建(如横竖屏切换)时重新创建导致组网状态丢失、界面退回首页 */
        fun get(context: Context): MctierRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: MctierRepository(context.applicationContext).also { INSTANCE = it }
            }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("mctier", Context.MODE_PRIVATE)
    private val securePrefs = SecurePreferenceStore(prefs)
    private val networkController = NetworkController(context)
    private val signalingClient = SignalingClient()
    private val rtcController = AndroidRtcController(context)
    private var fileServer: FileShareHttpServer? = null
    private var chatClient: ChatP2PClient? = null
    private var chatLobbyId: String? = null
    private var chatToken: String? = null
    private var chatTokenEpoch: Long = 0L
    private val pendingChatRecalls = mutableMapOf<String, String>()
    private val remoteFileClient = RemoteFileClient(context)
    private val downloadJobs = ConcurrentHashMap<String, Job>()
    private val downloadCancelers = ConcurrentHashMap<String, () -> Unit>()
    private val canceledDownloads = ConcurrentHashMap.newKeySet<String>()
    private val publicLobbyClient = PublicLobbyClient()
    private val communityNodeClient = top.pmh13.mctier.network.CommunityNodeClient()
    private val updateChecker = UpdateChecker(context)
    private val startupUpdateStarted = java.util.concurrent.atomic.AtomicBoolean(false)
    private val soundManager = top.pmh13.mctier.network.SoundManager(context)
    private val builtinEmojiCache = BuiltinEmojiCache(context)
    private val cachedBuiltinEmojiItems = builtinEmojiCache.cachedItems()
    @Volatile private var builtinEmojiIndex = cachedBuiltinEmojiItems.associateBy { it.id }
    private var builtinEmojiSyncJob: Job? = null
    private var reconnectNoticeJob: Job? = null
    private var lastShareSignalRequestAt: Long = 0L
    private val pendingPlayerLeaveJobs = mutableMapOf<String, Job>()
    private val announcedScreenShares = mutableSetOf<String>()
    private var playersSnapshotVersion = 0L

    @Volatile
    private var activeChatConversation: String? = null
    fun setChatConversation(conversation: String?) {
        activeChatConversation = conversation
        if (appForeground && conversation?.startsWith("private:") == true) {
            val id = conversation.removePrefix("private:")
            _state.value.peerPreferences[id]?.takeIf { it.markedUnread }?.let { setPeerPreference(id, it.copy(markedUnread = false)) }
        }
        if (appForeground) _state.update { it.copy(unreadChatMessages = readConversation(it.unreadChatMessages, conversation)) }
    }

    fun setPeerPreference(id: String, value: top.pmh13.mctier.data.PeerPreference): Boolean {
        return runCatching {
            val updated = top.pmh13.mctier.data.updatePeerPreference(_state.value.peerPreferences, id, value)
            check(prefs.edit().putString("private_peer_preferences_v1", Json.encodeToString(updated)).commit())
            _state.update { it.copy(peerPreferences = updated) }
            true
        }.getOrElse {
            _state.update { it.copy(error = L("无法保存私信设置", "Unable to save conversation preference")) }
            false
        }
    }

    private fun localChatIdentity(): ChatAuth.ChatSigner? = runCatching {
        val key = "chat_identity_p256_v1"
        if (prefs.contains(key)) {
            val saved = org.json.JSONObject(securePrefs.getString(key) ?: error("Identity unavailable"))
            ChatAuth.ChatSigner.restore(saved.getString("privateKey"), saved.getString("publicKey")) ?: error("Invalid identity")
        } else {
            val signer = ChatAuth.ChatSigner.generate() ?: error("Key generation failed")
            val saved = org.json.JSONObject().put("privateKey", signer.privateKeyBase64()).put("publicKey", signer.publicKeyBase64()).toString()
            check(securePrefs.putString(key, saved)) { "Cannot save identity" }
            signer
        }
    }.getOrNull()

    /** 返回当前进程最近的 Logcat 内容，供用户反馈问题时查看或分享。 */
    suspend fun readApplicationLogs(): String = withContext(Dispatchers.IO) {
        val command = arrayOf(
            "logcat", "-d", "-t", "2000", "--pid", android.os.Process.myPid().toString(),
        )
        runCatching {
            val process = Runtime.getRuntime().exec(command)
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            output.takeLast(512 * 1024).ifBlank {
                L("暂时没有可用的应用日志", "No application logs are available yet")
            }
        }.getOrElse { error ->
            L("读取日志失败：${error.message ?: "未知错误"}", "Failed to read logs: ${error.message ?: "Unknown error"}")
        }
    }

    /** App 是否处于前台：用于弹幕判定——挂后台(玩游戏)时即使在聊天室界面也应显示弹幕 */
    @Volatile
    private var appForeground = true
    fun setAppForeground(value: Boolean) {
        appForeground = value
        if (value) setChatConversation(activeChatConversation)
        updateMicKeepAlive()
    }

    /**
     * 麦克风后台保活：当 App 处于后台且正在语音大厅时，显示 1×1 全透明保活悬浮窗，
     * 让系统持续允许后台麦克风采集，避免切到后台数秒后语音被系统切断。
     * 回到前台或离开大厅时移除。
     */
    private fun updateMicKeepAlive() {
        val active = !appForeground && _state.value.state == AppConnectionState.InLobby && rtcController.micEnabled.value
        runCatching {
            if (active) top.pmh13.mctier.ui.MicKeepAliveOverlay.show(appContext)
            else top.pmh13.mctier.ui.MicKeepAliveOverlay.hide()
        }
    }
    var screenController: ScreenShareController? = null
        private set
    private var remoteControlController: top.pmh13.mctier.network.RemoteControlController? = null
    /** 供 UI 访问远程控制控制器（渲染对方屏幕、发送触摸输入） */
    val remoteControl: top.pmh13.mctier.network.RemoteControlController? get() = remoteControlController
    // 暂存待接受的控制请求（用于 UI 拿到 MediaProjection 授权后调用 accept）
    private var pendingRcRequest: top.pmh13.mctier.data.RemoteControlRequest? = null
    private val appContext = context
    private var screenCaptureStartJob: Job? = null
    private var screenCaptureGeneration = 0L
    private var remoteControlAcceptJob: Job? = null
    private var remoteControlAcceptGeneration = 0L
    /** Local lifecycle generation; stale join/capture callbacks cannot mutate a newer lobby. */
    @Volatile
    private var lobbyLifecycleGeneration = 0L
    private var lobbyLifecycleJob: Job? = null
    private val lobbyLifecycleMutex = Mutex()
    @Volatile
    private var serverSessionGeneration: Long? = null

    private fun invalidatePendingRemoteControlAccept() {
        remoteControlAcceptGeneration += 1
        if (remoteControlAcceptJob != null) {
            remoteControlAcceptJob?.cancel()
            ScreenCaptureService.stop(appContext)
        }
        remoteControlAcceptJob = null
        pendingRcRequest = null
    }

    private fun isCurrentLobbyGeneration(generation: Long): Boolean =
        generation == lobbyLifecycleGeneration

    private fun nextLobbyLifecycleGeneration(): Long = synchronized(this) {
        lobbyLifecycleGeneration += 1
        lobbyLifecycleGeneration
    }

    private val _state = MutableStateFlow(
        MctierUiState(
            peerPreferences = runCatching { Json.decodeFromString<Map<String, top.pmh13.mctier.data.PeerPreference>>(prefs.getString("private_peer_preferences_v1", "{}") ?: "{}")
                .filterKeys { it.matches(Regex("[a-f0-9]{64}")) } }.getOrDefault(emptyMap()),
            settings = loadSettings(),
            favorites = loadFavorites(),
            recentLobbies = loadRecentLobbies(),
            recentPlayers = loadRecentPlayers(),
            favoritePlayers = loadFavoritePlayers(),
            showOnboarding = !prefs.getBoolean("onboarded", false),
            customNodes = loadCustomNodes(),
            todos = loadTodos(),
            emojiCategories = loadEmojiCategories(),
            customEmojiItems = cachedBuiltinEmojiItems + loadEmojiItems(),
            recentEmojiIds = loadRecentEmojiIds(),
        ),
    )
    val state: StateFlow<MctierUiState> = _state.asStateFlow()

    init {
        syncBuiltinEmoji()
        clearAvatarCacheOnStartup()
        scope.launch { signalingClient.events.collect { handleSignal(it) } }
        // 应用已保存的音效/免打扰设置
        soundManager.applySettings(_state.value.settings)
        // 应用弹幕配置
        runCatching {
            val s = _state.value.settings
            top.pmh13.mctier.ui.DanmakuOverlay.applyConfig(
                context, s.danmakuEnabled, s.danmakuFontSize.toFloat(),
                s.danmakuSpeed.toFloat(), s.danmakuOpacity, s.danmakuTracks,
                parseDanmakuColor(s.danmakuColor), s.danmakuColor.equals("rainbow", true),
            )
        }
        // 应用变声器音色
        top.pmh13.mctier.network.VoiceProcessor.preset = _state.value.settings.voicePreset
        // 启动时检测 Gitee 上是否有新版本（可选更新提示）
        if (top.pmh13.mctier.ui.ConsentStore.isAgreed(context)) checkUpdateOnStart()
        // 周期性测量与各玩家的延迟（在大厅内时）
        ioScope.launch {
            while (true) {
                delay(5000)
                val generation = lobbyLifecycleGeneration
                val st = _state.value
                if (st.state != AppConnectionState.InLobby) continue
                val peers = st.players.filter { it.id != st.playerId }.mapNotNull { it.peerKey() }
                val probes = probeLobbyPeers(peers.map { it.ip })
                if (!isCurrentLobbyGeneration(generation)) continue
                val routes = if (peers.isEmpty()) emptyMap() else networkController.peerRoutes()
                val samples = peers.associateWith { key ->
                    peerQuality(routes[key.ip], probes[key.ip], st.peerSamples[key])
                }
                _state.update { latest ->
                    if (!isCurrentLobbyGeneration(generation) || latest.state != AppConnectionState.InLobby ||
                        latest.lobby?.id != st.lobby?.id || latest.lobby?.virtualIp != st.lobby?.virtualIp ||
                        latest.playerId != st.playerId) latest
                    else {
                        val active = latest.players.mapNotNull { it.peerKey() }.toSet()
                        latest.copy(peerSamples = samples.filterKeys { it in active })
                    }
                }
            }
        }
        scope.launch { rtcController.micEnabled.collect { enabled -> _state.update { it.copy(micEnabled = enabled) } } }
        scope.launch {
            signalingClient.connectionError.collect { error ->
                _state.update { it.copy(chatConnectionError = error) }
            }
        }
        // 监听信令连接状态：断线后重连时，重置所有语音连接并重发共享，避免重连后语音/共享失效
        scope.launch {
            var wasConnected = false
            signalingClient.connected.collect { connected ->
                // 顶部"重连中"提示：在大厅内且信令断开时显示
                reconnectNoticeJob?.cancel()
                if (connected) {
                    _state.update { it.copy(reconnecting = false) }
                } else if (_state.value.state == AppConnectionState.InLobby) {
                    _state.update { it.copy(chatReady = false) }
                    invalidatePendingRemoteControlAccept()
                    remoteControlController?.handleSignalingDisconnected()
                    reconnectNoticeJob = scope.launch {
                        delay(3500)
                        if (!signalingClient.connected.value && _state.value.state == AppConnectionState.InLobby) {
                            _state.update { it.copy(reconnecting = true) }
                        }
                    }
                }
                if (connected && !wasConnected && _state.value.state == AppConnectionState.InLobby) {
                    Log.i(TAG, "信令重连成功，重置语音连接并重发共享")
                    rtcController.resetPeers()
                    // 重新与现有玩家建立语音
                    val others = _state.value.players.map { it.id }.filter { it != _state.value.playerId }
                    rtcController.connectToPlayers(others)
                    // 重发自己的共享，确保对端在我“重新加入”后仍能看到
                    // 重新请求他人的共享列表
                    signalingClient.send(SignalingEnvelope(type = "file-share-list-request", from = _state.value.playerId))
                }
                wasConnected = connected
            }
        }
        scope.launch {
            rtcController.speakingPlayers.collect { speaking ->
                _state.update { st -> st.copy(players = st.players.map { it.copy(speaking = speaking.contains(it.id)) }) }
            }
        }
    }

    private fun clearAvatarCacheOnStartup() {
        runCatching {
            val cacheDir = java.io.File(context.cacheDir, "avatar-cache")
            if (cacheDir.exists() && !cacheDir.deleteRecursively()) {
                L("清理头像缓存失败", "Failed to clear avatar cache")
            }
        }.onFailure { error ->
            L(
                "清理头像缓存失败：${error.message ?: "未知错误"}",
                "Failed to clear avatar cache: ${error.message ?: "Unknown error"}",
            )
        }
    }

    fun updateSettings(settings: UserSettings) {
        val normalizedSettings = settings.copy(playerName = normalizePlayerName(settings.playerName))
        saveSecurePreference(SecureAutoLobbyPasswordKey, LegacyAutoLobbyPasswordKey, normalizedSettings.autoLobbyPassword)
        prefs.edit {
            putString("playerName", normalizedSettings.playerName)
            putString("avatarData", normalizedSettings.avatarData)
            putString("fileShareDownloadTreeUri", normalizedSettings.fileShareDownloadTreeUri)
            putString("preferredServer", settings.preferredServer)
            putString("signalingServer", settings.signalingServer)
            if (settings.preferredVirtualIpHost == null) remove("preferredVirtualIpHost") else putInt("preferredVirtualIpHost", settings.preferredVirtualIpHost)
            putBoolean("useDomain", settings.useDomain)
            putString("virtualDomain", settings.virtualDomain)
            putBoolean("autoLobbyEnabled", settings.autoLobbyEnabled)
            putString("autoLobbyName", settings.autoLobbyName)
            putBoolean("enableExitNode", settings.enableExitNode)
            putBoolean("enableAsExitNode", settings.enableAsExitNode)
            putString("proxyCidrs", settings.proxyCidrs)
            putString("exitNodes", settings.exitNodes)
            putInt("mtu", settings.mtu)
            putBoolean("latencyFirst", settings.latencyFirst)
            putBoolean("multiThread", settings.multiThread)
            putBoolean("useSmoltcp", settings.useSmoltcp)
            putBoolean("enableUdpFec", settings.enableUdpFec)
            putBoolean("allowUpnp", settings.allowUpnp)
            putBoolean("enableKcpProxy", settings.enableKcpProxy)
            putBoolean("enableQuicProxy", settings.enableQuicProxy)
            putBoolean("disableP2p", settings.disableP2p)
            putBoolean("disableUdpHolePunching", settings.disableUdpHolePunching)
            putBoolean("relayAllPeerRpc", settings.relayAllPeerRpc)
            putBoolean("compressionZstd", settings.compressionZstd)
            putBoolean("privateMode", settings.privateMode)
            putBoolean("lobbyUseGlobalConfig", settings.lobbyUseGlobalConfig)
            putString("customSoundMsg", settings.customSoundMsg)
            putString("customSoundJoin", settings.customSoundJoin)
            putString("customSoundLeave", settings.customSoundLeave)
            putBoolean("soundMuted", settings.soundMuted)
            putBoolean("soundMutedMsg", settings.soundMutedMsg)
            putBoolean("soundMutedJoin", settings.soundMutedJoin)
            putBoolean("soundMutedLeave", settings.soundMutedLeave)
            putFloat("soundVolume", settings.soundVolume)
            putBoolean("dndEnabled", settings.dndEnabled)
            putInt("dndStartMinutes", settings.dndStartMinutes)
            putInt("dndEndMinutes", settings.dndEndMinutes)
            putString("themeMode", settings.themeMode)
            putString("themePrimary", settings.themePrimary)
            putString("language", settings.language)
            putBoolean("danmakuEnabled", settings.danmakuEnabled)
            putInt("danmakuFontSize", settings.danmakuFontSize)
            putInt("danmakuSpeed", settings.danmakuSpeed)
            putFloat("danmakuOpacity", settings.danmakuOpacity)
            putInt("danmakuTracks", settings.danmakuTracks)
            putString("danmakuColor", settings.danmakuColor)
            putString("voicePreset", settings.voicePreset)
        }
        _state.update { it.copy(settings = normalizedSettings) }
        // 同步音量/自定义音到 SoundManager
        soundManager.applySettings(normalizedSettings)
        // 同步变声器音色
        top.pmh13.mctier.network.VoiceProcessor.preset = normalizedSettings.voicePreset
        // 同步弹幕配置
        top.pmh13.mctier.ui.DanmakuOverlay.applyConfig(
            context,
            normalizedSettings.danmakuEnabled,
            normalizedSettings.danmakuFontSize.toFloat(),
            normalizedSettings.danmakuSpeed.toFloat(),
            normalizedSettings.danmakuOpacity,
            normalizedSettings.danmakuTracks,
            parseDanmakuColor(normalizedSettings.danmakuColor),
            normalizedSettings.danmakuColor.equals("rainbow", true),
        )
    }

    fun updateAvatar(uri: Uri) {
        ioScope.launch {
            runCatching {
                val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    ?: error("头像格式无效")
                val scale = minOf(1f, 256f / maxOf(bitmap.width, bitmap.height).toFloat())
                val target = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true) else bitmap
                val output = ByteArrayOutputStream()
                var quality = 82
                do {
                    output.reset()
                    target.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, output)
                    quality -= 8
                } while (output.size() > 120_000 && quality >= 42)
                if (output.size() > 120_000) error("头像文件过大，请选择更小的图片")
                if (target !== bitmap) target.recycle()
                val data = "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                val current = _state.value.settings
                updateSettings(current.copy(avatarData = data))
                _state.update { state -> state.copy(players = state.players.map { player -> if (player.id == state.playerId) player.copy(avatarData = data) else player }) }
                chatClient?.sendAvatar(data)
            }.onFailure { error ->
                Log.w(TAG, "头像更新失败: ${error.message}")
            }
        }
    }

    fun clearAvatar() {
        val current = _state.value.settings
        updateSettings(current.copy(avatarData = null))
        _state.update { state ->
            state.copy(players = state.players.map { player -> if (player.id == state.playerId) player.copy(avatarData = null) else player })
        }
        chatClient?.sendAvatar(null)
    }

    fun previewSound(kind: String) {
        when (kind) {
            "message" -> soundManager.previewMessage()
            "join" -> soundManager.previewPlayerJoin()
            "leave" -> soundManager.previewPlayerLeave()
        }
    }

    fun createOrJoinLobby(
        lobbyName: String,
        password: String,
        nodeOverride: String? = null,
        signalingOverride: String? = null,
        addressAttempt: Int = 0,
        entryMode: String = "join",
    ) {
        val safeLobbyName = lobbyName.trim()
        val safePassword = LobbyInviteCodec.resolveLobbyPassword(password)?.trim()
        if (safePassword == null || !LobbyInviteCodec.isValidLobbyName(safeLobbyName) || !LobbyInviteCodec.isValidLobbyPassword(safePassword)) {
            _state.update { it.copy(error = L("大厅名称或密码格式无效", "Invalid lobby name or password")) }
            return
        }
        val current = _state.value
        val settings = current.settings
        val signer = localChatIdentity()
        if (signer == null) {
            _state.update { it.copy(error = L("无法生成信令身份密钥", "Unable to generate signaling identity key")) }
            return
        }
        val identityId = signer.identityId()
        val generation = nextLobbyLifecycleGeneration()
        lobbyLifecycleJob?.cancel()
        val effectiveNode = nodeOverride?.takeIf { it.isNotBlank() } ?: settings.preferredServer
        val effectiveSignaling = signalingOverride?.takeIf { it.isNotBlank() } ?: settings.signalingServer.ifBlank { DefaultSignalingServer }
        if (!LobbyInviteCodec.isValidEasyTierNode(effectiveNode) || !LobbyInviteCodec.isValidSignalingServer(effectiveSignaling)) {
            _state.update { it.copy(error = L("节点或信令服务器地址无效", "Invalid node or signaling server address")) }
            return
        }
        lobbyLifecycleJob = scope.launch {
            lobbyLifecycleMutex.withLock {
                if (!isCurrentLobbyGeneration(generation)) return@launch
                stopLobbyResources()
                if (!isCurrentLobbyGeneration(generation)) return@launch
                _state.update { it.copy(state = AppConnectionState.Connecting, error = null, playerId = identityId, peerSamples = emptyMap()) }
                runCatching {
                    LobbyAddress.recover(addressAttempt, preferredHost = settings.preferredVirtualIpHost) { attempt ->
                        var accepted = false
                        try {
                            val session = networkController.startEasyTier(
                                safeLobbyName, safePassword, settings.playerName, effectiveNode,
                                mtu = settings.mtu.takeIf { it in 500..1500 } ?: 1420,
                                latencyFirst = settings.latencyFirst,
                                proxyCidrs = settings.proxyCidrs.split('\n', ',').map { it.trim() }.filter { it.isNotBlank() },
                                exitNodes = if (settings.enableExitNode) settings.exitNodes.split('\n', ',').map { it.trim() }.filter { it.isNotBlank() } else emptyList(),
                                asExitNode = settings.enableAsExitNode,
                                multiThread = settings.multiThread,
                                useSmoltcp = settings.useSmoltcp,
                                enableUdpFec = settings.enableUdpFec,
                                allowUpnp = settings.allowUpnp,
                                enableKcpProxy = settings.enableKcpProxy,
                                enableQuicProxy = settings.enableQuicProxy,
                                disableP2p = settings.disableP2p,
                                disableUdpHolePunching = settings.disableUdpHolePunching,
                                relayAllPeerRpc = settings.relayAllPeerRpc,
                                compressionZstd = settings.compressionZstd,
                                privateMode = settings.privateMode,
                                // Android uses virtual IPs only; Magic DNS is desktop-only.
                                useDomain = false,
                                identityId = identityId,
                                addressAttempt = attempt,
                                preferredVirtualIpHost = settings.preferredVirtualIpHost,
                            )
                            if (!isCurrentLobbyGeneration(generation)) throw CancellationException("Lobby session superseded")
                            val lobby = Lobby(
                                id = "",
                                name = safeLobbyName,
                                password = safePassword,
                                createdAt = System.currentTimeMillis(),
                                virtualIp = session.virtualIp,
                                virtualDomain = ChatAuth.virtualDomainForIdentityId(identityId),
                                useDomain = false,
                                signalingServer = effectiveSignaling,
                                serverNode = effectiveNode,
                                addressAttempt = attempt,
                            )
                            fileServer = FileShareHttpServer(context, identityId, session.virtualIp).also { it.start(5_000, false) }
                            // 启动 P2P 聊天（与桌面端 14540 互通）
                            chatClient = ChatP2PClient(identityId, ioScope, session.virtualIp, { wire -> onIncomingChat(wire) }, java.io.File(context.cacheDir, "chat-attachments"), signer)
                            screenController = ScreenShareController(appContext, identityId) { signalingClient.send(it) }.also { controller ->
                                val callbackGeneration = generation
                                controller.onViewingError = { shareId, error ->
                                    if (isCurrentLobbyGeneration(callbackGeneration)) {
                                        _state.update { state ->
                                            if (state.viewingShareId == shareId) state.copy(viewingShareId = null, error = error) else state
                                        }
                                    }
                                }
                                controller.onViewerCountChanged = { shareId, count ->
                                    if (isCurrentLobbyGeneration(callbackGeneration)) {
                                        _state.update { state ->
                                            state.copy(screenShares = state.screenShares.map { share ->
                                                if (share.id == shareId) share.copy(viewerCount = count) else share
                                            })
                                        }
                                    }
                                }
                                controller.onCaptureStopped = { shareId ->
                                    if (isCurrentLobbyGeneration(callbackGeneration)) {
                                        scope.launch { handleLocalCaptureStopped(shareId) }
                                    }
                                }
                                controller.onCaptureVisibilityChanged = { _, isVisible ->
                                    if (isCurrentLobbyGeneration(callbackGeneration)) {
                                        _state.update { it.copy(capturedContentVisible = isVisible) }
                                    }
                                }
                            }
                            remoteControlController = top.pmh13.mctier.network.RemoteControlController(appContext, identityId) { signalingClient.send(it) }.also { rc ->
                                val callbackGeneration = generation
                                rc.onRequest = { sid, fromId, fromName ->
                                    if (isCurrentLobbyGeneration(callbackGeneration)) {
                                        invalidatePendingRemoteControlAccept()
                                        _state.update { it.copy(remoteControlRequest = top.pmh13.mctier.data.RemoteControlRequest(sid, fromId, fromName)) }
                                    }
                                }
                                rc.onActive = { name ->
                                    if (isCurrentLobbyGeneration(callbackGeneration)) {
                                        _state.update { it.copy(remoteControlActiveBy = name, remoteControlRequest = null) }
                                    }
                                }
                                rc.onEnded = {
                                    if (isCurrentLobbyGeneration(callbackGeneration)) {
                                        invalidatePendingRemoteControlAccept()
                                        _state.update { it.copy(remoteControlActiveBy = null, remoteControlRequest = null, remoteControllingPeer = null) }
                                    }
                                }
                                rc.onControllerActive = { name ->
                                    if (isCurrentLobbyGeneration(callbackGeneration)) {
                                        _state.update { it.copy(remoteControllingPeer = name) }
                                    }
                                }
                                rc.onRejected = { reason ->
                                    if (isCurrentLobbyGeneration(callbackGeneration)) {
                                        _state.update { it.copy(remoteControllingPeer = null) }
                                    }
                                }
                            }
                            rtcController.initialize(identityId) { signalingClient.send(it) }
                            // 【麦克风按需占用】不再进大厅自动启动麦克风前台服务（修复隐私指示灯常亮），
                            // 改为用户开麦时按需启动、闭麦时立即释放。拒绝权限后仍可先加入大厅，
                            // 稍后通过大厅里的"重新申请麦克风权限"入口恢复语音。
                            // 聊天签名公钥必须在注册时就带上：信令会把它绑定到本连接的 playerId
                            // 再分发给其他成员，成员因此无法替他人发布公钥。
                            val chatPublicKey = chatClient?.ensureSigningKey()
                            if (chatPublicKey == null) {
                                error(L("无法生成聊天签名密钥", "Unable to generate chat signing key"))
                            }
                            val activeSigner = chatClient?.signingSigner() ?: error("Chat signer unavailable")
                            if (!isCurrentLobbyGeneration(generation)) throw CancellationException("Lobby session superseded")
                            serverSessionGeneration = null
                            // Publish the local lobby before asynchronous registration callbacks.
                            _state.update { it.copy(playerId = identityId, lobby = lobby, chatReady = false, chatConnectionError = null,
                                players = listOf(Player(id = identityId, name = settings.playerName, avatarData = it.settings.avatarData,
                                    virtualIp = lobby.virtualIp, virtualDomain = lobby.virtualDomain, useDomain = lobby.useDomain))) }
                            signalingClient.connectAndAwaitRegistration(
                                ConnectArgs(
                                    url = lobby.signalingServer,
                                    identityId = identityId,
                                    playerName = settings.playerName,
                                    lobbyName = lobby.name,
                                    lobbyPassword = lobby.password,
                                    virtualIp = lobby.virtualIp,
                                    signer = activeSigner,
                                    useDomain = lobby.useDomain,
                                    entryMode = entryMode,
                                ),
                            )
                            if (!isCurrentLobbyGeneration(generation)) throw CancellationException("Lobby session superseded")
                            _state.update {
                                it.copy(
                                    playerId = identityId,
                                    state = AppConnectionState.InLobby,
                                    lobby = it.lobby ?: lobby,
                                )
                            }
                            recordRecentLobby(lobby.name, lobby.password, effectiveNode, effectiveSignaling)
                            statsStartSession()
                            accepted = true
                        } finally {
                            if (!accepted) withContext(NonCancellable) { stopLobbyResources() }
                        }
                    }
                }.onFailure { e ->
                    if (e !is CancellationException && isCurrentLobbyGeneration(generation)) {
                        _state.update { it.copy(state = AppConnectionState.Error, lobby = null, players = emptyList(), chatReady = false, error = e.message ?: L("加入大厅失败", "Failed to join lobby")) }
                    }
                }
            }
        }
    }

    // The lifecycle mutex keeps an old teardown from stopping a replacement VPN.
    private suspend fun stopLobbyResources() {
        chatClient?.let { runCatching { it.stop() } }
        chatClient = null
        chatLobbyId = null
        chatToken = null
        chatTokenEpoch = 0L
        serverSessionGeneration = null
        runCatching { signalingClient.close() }
        runCatching { rtcController.cleanup() }
        runCatching { top.pmh13.mctier.service.VoiceForegroundService.stop(appContext) }
        runCatching { top.pmh13.mctier.ui.MicKeepAliveOverlay.hide() }
        runCatching { screenController?.release() }
        screenController = null
        runCatching { remoteControlController?.release() }
        remoteControlController = null
        runCatching { ScreenCaptureService.stop(appContext) }
        runCatching { fileServer?.stop() }
        fileServer = null
        runCatching { networkController.stopEasyTier() }
    }

    fun leaveLobby() {
        val generation = nextLobbyLifecycleGeneration()
        lobbyLifecycleJob?.cancel()
        lobbyLifecycleJob = null
        val leaving = _state.value
        invalidatePendingScreenCapture()
        invalidatePendingRemoteControlAccept()
        val leavingChatClient = chatClient
        fileServer?.clearLobbyToken()
        chatClient = null
        chatLobbyId = null
        chatToken = null
        chatTokenEpoch = 0L
        serverSessionGeneration = null
        pendingChatRecalls.clear()
        runCatching { leavingChatClient?.stop() }
        pendingPlayerLeaveJobs.values.forEach { it.cancel() }
        pendingPlayerLeaveJobs.clear()
        announcedScreenShares.clear()
        playersSnapshotVersion = 0L
        runCatching { signalingClient.send(SignalingEnvelope(type = "leave", clientId = leaving.playerId)) }
        _state.update {
            it.copy(
                state = AppConnectionState.Idle,
                lobby = null,
                players = emptyList(),
                chatMessages = emptyList(),
                peerSamples = emptyMap(),
                chatReady = false,
                chatConnectionError = null,
                unreadChatMessages = emptyMap(),
                sharedFolders = emptyList(),
                remoteShares = emptyList(),
                screenShares = emptyList(),
                viewingShareId = null,
                micEnabled = false,
                hostId = null,
                maxPlayers = null,
                isPublicLobby = false,
                announcement = "",
                myVoiceGroup = 0,
                playerVoiceGroups = emptyMap(),
            )
        }
        scope.launch {
            runCatching { statsEndSession(leaving.hostId == leaving.playerId) }
            lobbyLifecycleMutex.withLock {
                if (isCurrentLobbyGeneration(generation)) stopLobbyResources()
            }
        }
    }

    /** 重载大厅：用当前大厅名/密码与最新配置重新组网（修改动态配置后调用，等价于"自动重新加入"） */
    fun reloadLobby() {
        val lobby = _state.value.lobby ?: return
        val name = lobby.name
        val pw = lobby.password
        leaveLobby()
        scope.launch {
            kotlinx.coroutines.delay(1200)
            createOrJoinLobby(name, pw, lobby.serverNode, lobby.signalingServer, entryMode = "auto")
        }
    }

    fun toggleMic() {
        // 被房主禁言时不允许开麦
        val st = _state.value
        if (isMutedByLobbyHost(st.playerId, st.hostId, st.mutedPlayers) && !st.micEnabled) {
            return
        }
        if (st.micEnabled) {
            // ==========【麦克风按需占用】闭麦时完全释放麦克风==========
            rtcController.setMicEnabled(false)
            runCatching { top.pmh13.mctier.service.VoiceForegroundService.stop(appContext) }
            updateMicKeepAlive()
        } else {
            // 开麦前检测：麦克风是否被其他应用占用
            if (isMicrophoneOccupiedByOthers()) {
                // 安全兜底：若 UI 层已启动前台服务，这里立即停止
                runCatching { top.pmh13.mctier.service.VoiceForegroundService.stop(appContext) }
                // 麦克风被占用：弹小字提醒，保持 UI 闭麦状态
                runCatching {
                    android.widget.Toast.makeText(
                        appContext,
                        L("麦克风正被其他应用占用，请关闭占用麦克风的应用后重试", "Microphone is in use by another app. Close it and try again"),
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
                return
            }
            // 麦克风可用：按需占用——启动前台服务并开麦
            runCatching { top.pmh13.mctier.service.VoiceForegroundService.start(appContext) }
            rtcController.setMicEnabled(true)
            updateMicKeepAlive()
        }
    }

    /** 【麦克风按需占用】被房主禁言 / 强制关麦时，与用户主动闭麦走同一套释放逻辑，
     *  避免只调 setMicEnabled(false) 导致前台服务通知与保活悬浮窗残留。 */
    private fun releaseMicAfterForcedMute() {
        rtcController.setMicEnabled(false)
        runCatching { top.pmh13.mctier.service.VoiceForegroundService.stop(appContext) }
        updateMicKeepAlive()
    }

    /**
     * 【麦克风按需占用】检测麦克风是否被其他应用占用。
     * 通过 AudioManager.getActiveRecordingConfigurations() 判断是否有其他应用正在录音。
     */
    private fun isMicrophoneOccupiedByOthers(): Boolean {
        // getActiveRecordingConfigurations 需要 API 24+
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.N) return false
        return runCatching {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            // 注意：AudioRecordingConfiguration 的 clientUid/clientPackageName 是系统隐藏接口
            // （需要 MODIFY_AUDIO_ROUTING 系统权限），普通应用拿不到，无法按 uid 过滤。
            // 但开麦这一刻本应用自身必然不持有活动录音（闭麦时 ADM 已 stopRecording，
            // 语音消息/试听等场景与开麦按钮无法同时操作），因此：
            // 「活动录音配置列表非空」== 有其他应用正在占用麦克风。
            am.activeRecordingConfigurations.isNotEmpty()
        }.getOrDefault(false)
    }

    // ==================== 房主管理 ====================
    fun kickPlayer(targetId: String) {
        signalingClient.send(SignalingEnvelope(type = "kick-player", from = _state.value.playerId, target = targetId))
    }

    fun transferHost(targetId: String) {
        signalingClient.send(SignalingEnvelope(type = "transfer-host", from = _state.value.playerId, target = targetId))
    }

    fun setPlayerMuted(targetId: String, muted: Boolean) {
        signalingClient.send(SignalingEnvelope(type = "mute-player", from = _state.value.playerId, target = targetId, muted = muted))
    }

    val isHost: Boolean get() = _state.value.hostId != null && _state.value.hostId == _state.value.playerId

    fun toggleGlobalMute() {
        val newMuted = !_state.value.globalMuted
        rtcController.setGlobalMute(newMuted)
        _state.update { it.copy(globalMuted = newMuted) }
    }

    /**
     * 语音重连：只重建与指定玩家的语音链路，不影响大厅与其他人的语音。
     *
     * 适用于「联机与信令都正常，但听不到某一个人说话且长时间不恢复」的场景，
     * 免去整个大厅退出重进。会先通知对端拆掉旧连接（双端同拆同建），
     * 再由本机强制发起 Offer 完成重建。
     */
    fun reconnectPlayerVoice(targetId: String) {
        val selfId = _state.value.playerId
        if (targetId.isBlank() || targetId == selfId) return
        rtcController.reconnectPeer(targetId)
    }

    /** 设置某玩家音量（0.0~1.0），并记忆到状态 */
    fun setPlayerVolume(playerId: String, volume: Float) {
        _state.update { it.copy(playerVolumes = it.playerVolumes + (playerId to volume)) }
        applyVoiceGroupRouting()
    }

    /** 设置/清空大厅公告（仅房主）：保存到状态并通过 P2P 聊天通道广播给所有成员 */
    fun setAnnouncement(text: String) {
        val cur = _state.value
        _state.update { it.copy(announcement = text.trim()) }
        val client = chatClient ?: return
        client.sendAnnounce(cur.settings.playerName, text.trim())
    }

    /** 设置自己的语音小队（0=大厅公共，1~4=小队），广播给所有成员并重算听音范围 */
    fun setMyVoiceGroup(group: Int) {
        val cur = _state.value
        _state.update { it.copy(myVoiceGroup = group, playerVoiceGroups = it.playerVoiceGroups + (cur.playerId to group)) }
        chatClient?.sendVoiceGroup(cur.settings.playerName, group)
        applyVoiceGroupRouting()
    }

    /**
     * 语音小队听音路由：
     * - 我在公共频道(0)：听所有人；
     * - 我在某小队(非0)：只听同小队成员，其余静音。
     * 通过已验证的 setPlayerVolume 机制实现（音量 0=静音，1=正常）。
     */
    private fun applyVoiceGroupRouting() {
        val st = _state.value
        val myGroup = st.myVoiceGroup
        st.players.filter { it.id != st.playerId }.forEach { p ->
            val theirGroup = st.playerVoiceGroups[p.id] ?: 0
            val shouldHear = theirGroup == myGroup
            // 不覆盖用户手动设为 0 的禁音：仅在分组要求静音、或需恢复时调整。默认听筒音量 50%
            val target = if (shouldHear) (st.playerVolumes[p.id] ?: 0.5f) else 0f
            rtcController.setPlayerVolume(p.id, target.toDouble())
        }
    }

    fun sendChat(content: String, recipientId: String? = null): Boolean {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return false
        val current = _state.value
        val client = chatClient
        if (client == null || !current.chatReady || !client.isReady()) return false
        val wire = runCatching { client.sendText(current.settings.playerName, trimmed, recipientId) }.getOrNull() ?: return false
        val message = ChatMessage(wire.id, current.playerId, current.settings.playerName, trimmed, wire.timestamp * 1000, mine = true, recipientId = recipientId)
        _state.update { it.copy(chatMessages = orderedChatMessages(it.chatMessages + message)) }
        return true
    }

    fun suspendLobbyVoiceForRecording(): () -> Unit = rtcController.suspendLobbyVoice()

    fun sendVoiceChat(bytes: ByteArray, duration: Double, recipientId: String?, mime: String = "audio/wav") {
        val current = _state.value
        val client = chatClient
        if (client == null || !current.chatReady || !client.isReady()) {
            _state.update { it.copy(error = L("语音发送失败：聊天连接尚未就绪", "Voice message failed: chat is not connected")) }
            return
        }
        val pending = ChatMessage("local-${UUID.randomUUID()}", current.playerId, current.settings.playerName,
            org.json.JSONObject().put("mime", mime).put("duration", duration).toString(), System.currentTimeMillis(),
            mine = true, type = "voice", imageBase64 = "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP), recipientId = recipientId, delivery = "sending")
        _state.update { it.copy(chatMessages = orderedChatMessages(it.chatMessages + pending)) }
        ioScope.launch {
            val encoded = if (mime == "audio/wav") runCatching { top.pmh13.mctier.audio.VoiceMessageEncoder.compress(context, bytes) }
                .getOrElse { top.pmh13.mctier.audio.EncodedVoice(bytes, mime) }
                else top.pmh13.mctier.audio.EncodedVoice(bytes, mime)
            if (chatClient !== client || _state.value.lobby?.id != current.lobby?.id || _state.value.playerId != current.playerId) return@launch
            val wire = runCatching { client.sendVoice(current.settings.playerName, encoded.bytes, duration, recipientId, encoded.mime) }.getOrNull()
            if (wire == null) {
                _state.update { it.copy(chatMessages = it.chatMessages.map { m -> if (m.id == pending.id) m.copy(delivery = "failed") else m }, error = L("语音发送失败，请检查大厅连接后重试", "Voice message failed. Check the lobby connection and retry")) }
                return@launch
            }
            val data = "data:${encoded.mime};base64," + Base64.encodeToString(encoded.bytes, Base64.NO_WRAP)
            val message = ChatMessage(wire.id, current.playerId, current.settings.playerName, wire.content, wire.timestamp * 1000, mine = true, type = "voice", imageBase64 = data, recipientId = recipientId)
            _state.update { if (it.lobby?.id != current.lobby?.id || it.playerId != current.playerId) it else it.copy(chatMessages = orderedChatMessages(it.chatMessages.map { m -> if (m.id == pending.id) message else m })) }
        }
    }

    fun recallChat(messageId: String, recipientId: String? = null): RecallChatResult {
        val current = _state.value
        val target = current.chatMessages.firstOrNull { it.id == messageId } ?: return RecallChatResult.Unavailable
        if (!target.mine || target.recalled) return RecallChatResult.Unavailable
        if (System.currentTimeMillis() - target.timestamp > RecallWindowMs) return RecallChatResult.Expired
        chatClient?.sendRecall(current.settings.playerName, messageId, recipientId) ?: return RecallChatResult.Unavailable
        _state.update { state ->
            state.copy(chatMessages = state.chatMessages.map { message ->
                if (message.id == messageId) message.copy(content = "", type = "text", imageBase64 = null, recalled = true)
                else message
            })
        }
        return RecallChatResult.Success
    }

    fun deleteChat(messageId: String) {
        _state.update { state ->
            state.copy(chatMessages = state.chatMessages.filterNot { it.id == messageId }, unreadChatMessages = state.unreadChatMessages - messageId)
        }
    }

    /** 无损优化后发送，保留尺寸、透明度和动画；大图走附件通道。 */
    fun sendImageChat(uri: Uri, recipientId: String? = null) {
        val sendingClient = chatClient
        val sendingLobbyId = _state.value.lobby?.id
        ioScope.launch {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { readLimited(it, ImageOptimizer.MaxSourceBytes) } ?: error("无法读取图片")
                check(sendingClient === chatClient && sendingLobbyId == _state.value.lobby?.id) { "聊天会话已变化，请重新发送" }
                check(sendImageBytes(bytes, recipientId)) { "图片发送失败，请检查格式、大小或聊天连接" }
            }.onFailure { error -> _state.update { it.copy(error = error.message) } }
        }
    }

    fun sendFileChat(uri: Uri, recipientId: String? = null, onResult: (Boolean) -> Unit = {}) {
        val sendingState = _state.value
        val sendingClient = chatClient
        if (sendingClient == null || !sendingState.chatReady || !sendingClient.isReady()) { onResult(false); return }
        val pending = ChatMessage("local-${UUID.randomUUID()}", sendingState.playerId, sendingState.settings.playerName,
            L("正在准备附件…", "Preparing attachment…"), System.currentTimeMillis(), mine = true, type = "file", recipientId = recipientId, delivery = "sending")
        _state.update { it.copy(chatMessages = orderedChatMessages(it.chatMessages + pending)) }
        ioScope.launch {
            val result = runCatching {
                var displayName = "file-${System.currentTimeMillis()}"
                var declaredSize = -1L
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { displayName = cursor.getString(it) ?: displayName }
                        cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { declaredSize = cursor.getLong(it) }
                    }
                }
                displayName = displayName.substringAfterLast('/').substringAfterLast('\\').take(180)
                require(displayName.isNotBlank() && displayName.none { it.isISOControl() || it in "\\/:" })
                require(declaredSize <= ChatMaxAttachmentBytes || declaredSize < 0)
                val id = "att-${UUID.randomUUID()}"
                val directory = java.io.File(context.cacheDir, "chat-attachments").also { it.mkdirs() }
                val extension = displayName.substringAfterLast('.', "bin").takeIf { it.matches(Regex("[A-Za-z0-9]{1,16}")) } ?: "bin"
                var target = java.io.File(directory, "$id.$extension")
                var size = 0L
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            size += count
                            require(size <= ChatMaxAttachmentBytes)
                            output.write(buffer, 0, count)
                        }
                    }
                } ?: error("无法读取文件")
                require(size > 0 && (declaredSize < 0 || declaredSize == size))
                var resolvedMime = context.contentResolver.getType(uri)?.takeIf { it.matches(Regex("[A-Za-z0-9.+-]+/[A-Za-z0-9.+-]+")) } ?: chatAttachmentMime(displayName)
                ImageOptimizer.optimizeFile(target)?.let { imageMime ->
                    val optimizedExtension = imageExtension(imageMime)
                    if (extension.lowercase() != optimizedExtension) {
                        displayName = displayName.substringBeforeLast('.', displayName).take(170) + "." + optimizedExtension
                        val renamed = java.io.File(directory, "$id.$optimizedExtension")
                        check(target.renameTo(renamed)) { "无法缓存优化图片" }
                        target = renamed
                    }
                    resolvedMime = imageMime
                    size = target.length()
                }
                val meta = ChatAttachmentMeta(id, displayName, resolvedMime, size)
                require(validChatAttachment(meta))
                check(sendingClient === chatClient && _state.value.lobby?.id == sendingState.lobby?.id) { "聊天会话已变化，请重新发送" }
                val current = sendingState
                val wire = sendingClient?.sendFile(current.settings.playerName, meta, target, recipientId) ?: error("聊天未连接")
                ChatMessage(wire.id, current.playerId, current.settings.playerName, wire.content, wire.timestamp * 1000, mine = true, type = "file", recipientId = recipientId, attachment = meta, attachmentPath = target.absolutePath)
            }
            result.onSuccess { message -> _state.update {
                if (sendingClient !== chatClient || it.lobby?.id != sendingState.lobby?.id) it
                else it.copy(chatMessages = orderedChatMessages(it.chatMessages.map { m -> if (m.id == pending.id) message else m }))
            } }
                .onFailure {
                    Log.w(TAG, "发送文件失败: ${it.message}")
                    _state.update { state -> state.copy(chatMessages = state.chatMessages.map { m -> if (m.id == pending.id) m.copy(delivery = "failed") else m }) }
                }
            withContext(Dispatchers.Main) { onResult(result.isSuccess) }
        }
    }

    fun fetchChatAttachment(message: ChatMessage, onResult: (java.io.File?) -> Unit) {
        val meta = message.attachment ?: run { onResult(null); return }
        message.attachmentPath?.let { java.io.File(it).takeIf(java.io.File::isFile) }?.let { onResult(it); return }
        ioScope.launch {
            val file = chatClient?.fetchAttachment(message.playerId, meta)
            if (file != null) _state.update { state -> state.copy(chatMessages = state.chatMessages.map { if (it.id == message.id) it.copy(attachmentPath = file.absolutePath) else it }) }
            scope.launch { onResult(file) }
        }
    }

    fun saveChatAttachment(message: ChatMessage, onResult: (Boolean) -> Unit) {
        fetchChatAttachment(message) { source ->
            if (source == null) { onResult(false); return@fetchChatAttachment }
            ioScope.launch {
                val ok = runCatching {
                    val meta = message.attachment ?: error("附件元数据缺失")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, meta.name)
                            put(MediaStore.Downloads.MIME_TYPE, meta.mime)
                            put(MediaStore.Downloads.RELATIVE_PATH, "Download/MCTier")
                        }
                        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("无法创建下载文件")
                        context.contentResolver.openOutputStream(uri)?.use { output -> source.inputStream().use { it.copyTo(output) } } ?: error("无法写入下载文件")
                    } else {
                        val directory = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                        source.copyTo(java.io.File(directory, meta.name), overwrite = true)
                    }
                }.isSuccess
                scope.launch { onResult(ok) }
            }
        }
    }

    private fun sendImageBytes(source: ByteArray, recipientId: String? = null, content: String = "[图片]"): Boolean {
        if (source.isEmpty() || source.size > ImageOptimizer.MaxSourceBytes) return false
        val current = _state.value
        val client = chatClient ?: return false
        val originalMime = sniffChatImageMime(source) ?: return false
        val pending = ChatMessage("local-${UUID.randomUUID()}", current.playerId, current.settings.playerName, content,
            System.currentTimeMillis(), mine = true, type = "image", recipientId = recipientId, delivery = "sending",
            imageBase64 = if (source.size <= ChatImageMaxBytes) "data:$originalMime;base64," + Base64.encodeToString(source, Base64.NO_WRAP) else null)
        _state.update { it.copy(chatMessages = orderedChatMessages(it.chatMessages + pending)) }
        var sent = false
        try {
            val bytes = ImageOptimizer.optimize(source)
            val mime = sniffChatImageMime(bytes) ?: return false
            if (client !== chatClient || _state.value.lobby?.id != current.lobby?.id) return false
            val message = if (bytes.size > ChatImageMaxBytes) {
                val id = "att-${UUID.randomUUID()}"
                val extension = imageExtension(mime)
                val target = java.io.File(context.cacheDir, "chat-attachments/$id.$extension")
                target.parentFile?.mkdirs(); target.writeBytes(bytes)
                val meta = ChatAttachmentMeta(id, "image.$extension", mime, bytes.size.toLong())
                val wire = client.sendFile(current.settings.playerName, meta, target, recipientId) ?: return false
                ChatMessage(wire.id, current.playerId, current.settings.playerName, wire.content, wire.timestamp * 1000,
                    mine = true, type = "file", recipientId = recipientId, attachment = meta, attachmentPath = target.absolutePath)
            } else {
                val wire = client.sendImage(current.settings.playerName, bytes.map { it.toInt() and 255 }, recipientId, content) ?: return false
                ChatMessage(wire.id, current.playerId, current.settings.playerName, content, wire.timestamp * 1000,
                    mine = true, type = "image", imageBase64 = "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP), recipientId = recipientId)
            }
            _state.update {
                if (client !== chatClient || it.lobby?.id != current.lobby?.id) it
                else it.copy(chatMessages = orderedChatMessages(it.chatMessages.map { m -> if (m.id == pending.id) message else m }))
            }
            sent = true
            return true
        } finally {
            if (!sent) _state.update { it.copy(chatMessages = it.chatMessages.map { m -> if (m.id == pending.id) m.copy(delivery = "failed") else m }) }
        }
    }

    /** 收到他人聊天消息（来自 P2P 聊天客户端，已去重并排除自己） */
    private fun onIncomingChat(wire: ChatWireMessage) {
        if (wire.messageType == "avatar") {
            _state.update { state ->
                state.copy(players = state.players.map { player ->
                    if (player.id == wire.playerId) player.copy(avatarData = wire.content.ifBlank { null }) else player
                })
            }
            return
        }
        // 公告控制消息：更新公告横幅，不计入聊天、不播放提示音
        if (wire.messageType == "announce") {
            _state.update { it.copy(announcement = wire.content) }
            return
        }
        // 语音小队控制消息：更新该玩家组别并重算语音听音范围
        if (wire.messageType == "voicegroup") {
            val g = wire.content.trim().toIntOrNull() ?: 0
            _state.update { it.copy(playerVoiceGroups = it.playerVoiceGroups + (wire.playerId to g)) }
            applyVoiceGroupRouting()
            return
        }
        // 多人协同待办控制消息：内容为待办列表 JSON，收到后覆盖本地（后写覆盖），实现全队同步
        if (wire.messageType == "todo") {
            runCatching {
                val list = MctierJson.decodeFromString(ListSerializer(TodoItem.serializer()), wire.content)
                saveTodos(list)
                _state.update { it.copy(todos = list) }
            }
            return
        }
        if (wire.messageType == "recall") {
            val targetId = wire.content
            var applied = false
            var targetExists = false
            _state.update { state ->
                val target = state.chatMessages.firstOrNull { it.id == targetId }
                targetExists = target != null
                if (target == null || target.playerId != wire.playerId || target.recalled || System.currentTimeMillis() - target.timestamp > RecallWindowMs) state
                else {
                    applied = true
                    state.copy(unreadChatMessages = state.unreadChatMessages - targetId, chatMessages = state.chatMessages.map { message ->
                        if (message.id == targetId) message.copy(content = "", type = "text", imageBase64 = null, recalled = true)
                        else message
                    })
                }
            }
            if (!applied && !targetExists) pendingChatRecalls[targetId] = wire.playerId
            return
        }
        val base64 = wire.imageData?.let { data ->
            val bytes = ByteArray(data.size) { i -> data[i].toByte() }
            val mime = if (wire.messageType == "voice") runCatching { org.json.JSONObject(wire.content).getString("mime") }.getOrDefault("audio/wav") else sniffChatImageMime(bytes) ?: return@let null
            "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
        val attachment = if (wire.messageType == "file") runCatching {
            MctierJson.decodeFromString(ChatAttachmentMeta.serializer(), wire.content)
        }.getOrNull()?.takeIf(::validChatAttachment) else null
        if (wire.messageType == "file" && attachment == null) return
        // 桌面端发送时 player_name 可能为空（其前端按 player_id 在玩家列表里查名显示），
        // 这里同样在 playerName 为空时用 playerId 解析真实昵称，避免显示成"玩家"
        val resolvedName = wire.playerName.ifBlank {
            _state.value.players.firstOrNull { it.id == wire.playerId }?.name ?: L("玩家", "Player")
        }
        val message = ChatMessage(
            id = wire.id,
            playerId = wire.playerId,
            playerName = resolvedName,
            content = wire.content,
            timestamp = wire.timestamp * 1000,
            mine = false,
            type = wire.messageType,
            imageBase64 = base64,
            recipientId = wire.recipientId,
            attachment = attachment,
        )
        val finalMessage = if (pendingChatRecalls.remove(message.id) == message.playerId && System.currentTimeMillis() - message.timestamp <= RecallWindowMs) {
            message.copy(content = "", type = "text", imageBase64 = null, recalled = true)
        } else message
        _state.update {
            if (it.chatMessages.any { m -> m.id == finalMessage.id }) it
            else {
                val messages = orderedChatMessages(it.chatMessages + finalMessage)
                val retainedIds = messages.map { m -> m.id }.toSet()
                it.copy(chatMessages = messages, unreadChatMessages = recordUnread(
                    it.unreadChatMessages, finalMessage, it.playerId,
                    if (appForeground) activeChatConversation else null,
                ).filterKeys { id -> id in retainedIds })
            }
        }
        val isUnread = finalMessage.id in _state.value.unreadChatMessages &&
            !(finalMessage.recipientId != null && _state.value.peerPreferences[finalMessage.playerId]?.muted == true)
        // 弹幕：他人消息以弹幕飘过屏幕（含游戏中）。
        // 仅当(不在聊天室界面) 或 (App 挂在后台)时才弹幕——已在聊天室且在前台能直接看到消息，无需再弹幕
        if (isUnread) {
            runCatching {
                val preview = messagePreview(finalMessage)
                if (finalMessage.recalled) return@runCatching
                val builtinId = if (finalMessage.type == "text") BuiltinEmojiMessage.decode(finalMessage.content) else null
                // Save the original attachment/GIF, not the small notification thumbnail.
                val imageAction = if (preview.kind == "image" || finalMessage.type == "file") top.pmh13.mctier.ui.DanmakuOverlay.Action(L("下载附件", "Download attachment")) {
                    val onResult: (Boolean) -> Unit = { ok ->
                        android.widget.Toast.makeText(context, if (ok) L("已保存到下载目录或相册", "Saved to Downloads or Pictures") else L("下载失败，请在聊天室重试", "Download failed. Try in chat"), android.widget.Toast.LENGTH_SHORT).show()
                    }
                    if (_state.value.chatMessages.none { it.id == finalMessage.id && !it.recalled }) onResult(false)
                    else if (builtinId != null) saveBuiltinEmojiToGallery(builtinId, onResult)
                    else if (finalMessage.type == "file") saveChatAttachment(finalMessage, onResult)
                    else saveChatImageToGallery(base64, onResult)
                } else null
                if (builtinId != null) {
                    ioScope.launch {
                        builtinEmojiSyncJob?.join()
                        if (_state.value.chatMessages.none { it.id == finalMessage.id && !it.recalled } ||
                            (finalMessage.recipientId != null && _state.value.peerPreferences[finalMessage.playerId]?.muted == true)) return@launch
                        val file = builtinEmojiFile(builtinId)
                        if (file != null) top.pmh13.mctier.ui.DanmakuOverlay.pushMediaFile("$resolvedName:", file, preview, imageAction)
                        else top.pmh13.mctier.ui.DanmakuOverlay.pushCard("$resolvedName:", preview, imageAction)
                    }
                } else if (preview.kind == "image" && base64 != null) {
                    top.pmh13.mctier.ui.DanmakuOverlay.pushImage("$resolvedName:", base64, action = imageAction)
                } else if (wire.messageType == "file" && preview.kind in setOf("image", "video")) {
                    val sessionClient = chatClient
                    ioScope.launch {
                        val file = runCatching { attachment?.let { sessionClient?.fetchAttachment(wire.playerId, it) } }.getOrNull()
                        if (sessionClient !== chatClient || _state.value.chatMessages.none { it.id == finalMessage.id && !it.recalled } ||
                            (finalMessage.recipientId != null && _state.value.peerPreferences[finalMessage.playerId]?.muted == true)) return@launch
                        if (file != null) top.pmh13.mctier.ui.DanmakuOverlay.pushMediaFile("$resolvedName:", file, preview, imageAction)
                        else top.pmh13.mctier.ui.DanmakuOverlay.pushCard("$resolvedName:", preview.copy(detail = "${preview.detail} · 预览暂不可用"), imageAction)
                    }
                } else if (preview.kind != "text") {
                    top.pmh13.mctier.ui.DanmakuOverlay.pushCard("$resolvedName:", preview, action = imageAction, voiceData = if (preview.kind == "voice") base64 else null)
                } else {
                    val visibleContent = preview.text
                    val dm = "$resolvedName: $visibleContent"
                    top.pmh13.mctier.ui.DanmakuOverlay.push(dm, copyText = visibleContent)
                }
            }
        }
        // 仅当不在聊天室界面时才播放提示音(在聊天室内能直接看到，无需提示)
        if (isUnread) soundManager.message()
    }
    fun addSharedFolder(uri: Uri, displayName: String, password: String?) {
        val current = _state.value
        val folder = SharedFolder(
            id = "share-${current.playerId}-${System.currentTimeMillis()}",
            name = displayName.ifBlank { "Android共享文件夹" },
            uri = uri.toString(),
            password = password?.takeIf { it.isNotBlank() },
            ownerId = current.playerId,
        )
        val server = ensureFileServer() ?: run {
            Log.e(TAG, "Unable to start file share server for ${folder.id}")
            return
        }
        server.addFolder(folder)
        // 共享列表以状态为准（即使文件服务器异常也能让自己看到已共享的文件夹）
        val newList = current.sharedFolders.filterNot { it.id == folder.id } + folder
        _state.update { it.copy(sharedFolders = newList) }
        // 主动向大厅广播自己的共享列表，让其他玩家（含电脑端）立即看到我的共享
        broadcastMyShares()
    }

    /** 玩家列表更新后，回填此前 ownerIp 为空的远端共享（修“共享时有时无”） */
    private fun backfillRemoteShareIps() {
        val players = _state.value.players
        val updated = _state.value.remoteShares.map { entry ->
            if (entry.ownerIp.isBlank()) {
                val ip = players.firstOrNull { it.id == entry.ownerId }?.virtualIp
                if (!ip.isNullOrBlank()) entry.copy(ownerIp = ip) else entry
            } else entry
        }
        if (updated != _state.value.remoteShares) {
            _state.update { it.copy(remoteShares = updated) }
        }
    }

    /** 广播自己当前的文件共享列表（新增/移除共享后调用）：仅向每个其他玩家"定向"发送(带 to)，
     *  与桌面端行为完全一致。绝不发送无 to 的广播——信令服务器会把"无 to 的 file-share-list-response"
     *  判定为协议异常并关闭连接，进而引发断线重连抖动。 */
    private fun broadcastMyShares() {
        Log.i(TAG, "File share signaling broadcast skipped; shares are discovered over HTTP")
    }

    fun removeSharedFolder(id: String) {
        fileServer?.removeFolder(id)
        val remaining = _state.value.sharedFolders.filterNot { it.id == id }
        _state.update { it.copy(sharedFolders = remaining) }
        // Do not leave the file-share listener around after the last share is
        // removed. The chat server on 14540 is independent and stays running.
        if (remaining.isEmpty()) {
            runCatching { fileServer?.clearLobbyToken() }
            runCatching { fileServer?.stop() }
            fileServer = null
        }
        broadcastMyShares()
    }

    /** Recreate the file server lazily after the last share was removed. */
    private fun ensureFileServer(): FileShareHttpServer? {
        fileServer?.let { return it }
        val current = _state.value
        val virtualIp = current.lobby?.virtualIp?.takeIf { it.isNotBlank() } ?: return null
        val server = runCatching {
            FileShareHttpServer(context, current.playerId, virtualIp).also { it.start(5_000, false) }
        }.onFailure { Log.e(TAG, "Failed to start file share server", it) }.getOrNull() ?: return null
        val token = chatToken
        if (token != null && chatTokenEpoch > 0L && !server.configureLobbyToken(token, chatTokenEpoch)) {
            runCatching { server.stop() }
            return null
        }
        fileServer = server
        return server
    }

    // ==================== 远端文件共享（浏览/下载电脑端等其他玩家的共享） ====================
    fun refreshRemoteShares() {
        refreshRemoteSharesByHttp()
    }

    private fun refreshRemoteSharesByHttp() {
        val cur = _state.value
        val lobbyToken = chatToken ?: return
        val peers = cur.players.filter { it.id != cur.playerId && !it.virtualIp.isNullOrBlank() }
        if (peers.isEmpty()) return
        ioScope.launch {
            val routedPeers = runCatching { networkController.peerConnectionTypes().keys }.getOrDefault(emptySet())
            val entries = mutableListOf<RemoteShareEntry>()
            val successOwners = mutableSetOf<String>()
            peers.filter { p ->
                val ip = p.virtualIp.orEmpty()
                ip in routedPeers && chatClient?.isAuthoritativePeer(p.id, ip) == true
            }.forEach { p ->
                var shares: List<top.pmh13.mctier.data.FileShareWire>? = null
                var lastError: Throwable? = null
                for (attempt in 0 until 3) {
                    if (shares != null) break
                    runCatching { remoteFileClient.listShares(p.virtualIp!!, lobbyToken) }
                        .onSuccess { result -> shares = result }
                        .onFailure { error ->
                            lastError = error
                            if (attempt < 2) Thread.sleep(250L * (attempt + 1))
                        }
                }
                val resolved = shares
                if (resolved != null) {
                    successOwners += p.id
                    entries += resolved.map { w ->
                        RemoteShareEntry(
                            shareId = w.shareId,
                            shareName = w.shareName,
                            ownerId = p.id,
                            ownerName = w.playerName.ifBlank { p.name },
                            ownerIp = p.virtualIp.orEmpty(),
                            hasPassword = w.hasPassword,
                        )
                    }
                    Log.i(TAG, "远端共享列表同步成功 owner=${p.id} count=${resolved.size}")
                } else {
                    Log.w(TAG, "远端共享列表同步失败 owner=${p.id}: ${lastError?.message ?: "unknown"}")
                }
            }
            if (successOwners.isNotEmpty()) {
                scope.launch {
                    _state.update {
                        it.copy(remoteShares = it.remoteShares.filterNot { e -> e.ownerId in successOwners } + entries)
                    }
                }
            }
        }
    }

    /** 把任意 Bitmap 保存到系统相册(Pictures/MCTier)，回调在主线程返回是否成功 */
    fun saveBitmapToGallery(bitmap: android.graphics.Bitmap, onResult: (Boolean) -> Unit) {
        ioScope.launch {
            val ok = runCatching {
                val baos = ByteArrayOutputStream()
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, baos)
                val bytes = baos.toByteArray()
                val name = "MCTier_QR_${System.currentTimeMillis()}.png"
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MCTier")
                    }
                    val uri = context.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@runCatching false
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return@runCatching false
                    true
                } else {
                    val dir = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "MCTier")
                    dir.mkdirs()
                    java.io.File(dir, name).outputStream().use { it.write(bytes) }
                    true
                }
            }.getOrDefault(false)
            scope.launch { onResult(ok) }
        }
    }

    /** 把聊天图片保存到系统相册(Pictures/MCTier)，回调在主线程返回是否成功 */
    fun saveChatImageToGallery(imageBase64: String?, onResult: (Boolean) -> Unit) {
        if (imageBase64.isNullOrBlank()) { onResult(false); return }
        ioScope.launch {
            val ok = runCatching {
                val raw = imageBase64.substringAfter("base64,", imageBase64)
                val bytes = Base64.decode(raw, Base64.DEFAULT)
                val mime = sniffChatImageMime(bytes) ?: return@runCatching false
                val name = "MCTier_${System.currentTimeMillis()}.${imageExtension(mime)}"
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(android.provider.MediaStore.Images.Media.MIME_TYPE, mime)
                        put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MCTier")
                    }
                    val uri = context.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@runCatching false
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return@runCatching false
                    true
                } else {
                    val dir = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "MCTier")
                    dir.mkdirs()
                    java.io.File(dir, name).outputStream().use { it.write(bytes) }
                    true
                }
            }.getOrDefault(false)
            scope.launch { onResult(ok) }
        }
    }

    fun browseRemoteFiles(
        entry: RemoteShareEntry,
        path: String,
        password: String?,
        onResult: (List<RemoteFileInfo>) -> Unit,
        onError: (String) -> Unit,
    ) {
        ioScope.launch {
            if (!isAuthorizedRemoteShare(entry)) {
                scope.launch { onError(L("目标已不在当前大厅", "The target is no longer in the current lobby")) }
                return@launch
            }
            val lobbyToken = chatToken
            if (lobbyToken == null) {
                scope.launch { onError(L("文件认证会话尚未就绪", "File authentication session is not ready")) }
                return@launch
            }
            runCatching { remoteFileClient.listFiles(entry.ownerIp, entry.shareId, path, password, lobbyToken) }
                .onSuccess { files -> scope.launch { onResult(files) } }
                .onFailure { e -> scope.launch { onError(e.message ?: L("浏览失败", "Browse failed")) } }
        }
    }

    fun clearDownloadedFiles() {
        _state.update { it.copy(downloadedFiles = emptyList()) }
    }

    /** 扫描大厅内各玩家虚拟 IP 上开放的 Minecraft 世界（默认端口 25565） */
    fun scanMinecraftWorlds(port: Int, onResult: (List<top.pmh13.mctier.network.DiscoveredWorld>) -> Unit) {
        val st = _state.value
        val ipToName = LinkedHashMap<String, String>()
        st.lobby?.virtualIp?.let { ip -> if (ip.isNotBlank()) ipToName[ip] = "${st.settings.playerName}（我）" }
        st.players.forEach { p ->
            val ip = p.virtualIp
            if (!ip.isNullOrBlank()) {
                ipToName[ip] = if (p.id == st.playerId) "${p.name}（我）" else p.name
            }
        }
        ioScope.launch {
            val worlds = runCatching { top.pmh13.mctier.network.MinecraftScanner.scan(ipToName, port) }.getOrDefault(emptyList())
            scope.launch { onResult(worlds) }
        }
    }

    // ==================== 版本检测与客户端内更新 ====================
    fun checkUpdateOnStart() {
        // Activity recreation and first-consent callbacks share one check per process.
        if (!top.pmh13.mctier.ui.ConsentStore.isAgreed(context) || !startupUpdateStarted.compareAndSet(false, true)) return
        updateChecker.check { update ->
            scope.launch { _state.update { it.copy(updateAvailable = update, startupUpdateChecked = true) } }
        }
    }

    fun dismissUpdateAvailable() { _state.update { it.copy(updateAvailable = null) } }

    fun clearVersionError() { _state.update { it.copy(versionError = null) } }

    /** 打开官网下载页，由用户从夸克网盘手动下载安装包。 */
    fun openUpdateWebsite(onError: (String) -> Unit = {}) {
        updateChecker.openDownloadWebsite { e -> scope.launch { onError(e) } }
        dismissUpdateAvailable()
    }

    fun downloadRemoteFile(
        entry: RemoteShareEntry,
        file: RemoteFileInfo,
        password: String?,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        val key = downloadKey(entry, file)
        if (downloadJobs[key]?.isActive == true) return
        canceledDownloads.remove(key)

        val job = ioScope.launch {
            runCatching {
                if (!isAuthorizedRemoteShare(entry)) {
                    error(L("目标已不在当前大厅", "The target is no longer in the current lobby"))
                }
                val lobbyToken = chatToken
                    ?: error(L("文件认证会话尚未就绪", "File authentication session is not ready"))
                remoteFileClient.download(entry.ownerIp, entry.shareId, file.path, file.name, password,
                    lobbyToken = lobbyToken,
                    downloadTreeUri = _state.value.settings.fileShareDownloadTreeUri,
                    expectedSize = file.size,
                    onProgress = { downloaded, total ->
                    val pct = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else -1
                    scope.launch { _state.update { it.copy(downloadProgress = it.downloadProgress + (key to pct)) } }
                }, isCanceled = { key in canceledDownloads || downloadJobs[key]?.isCancelled == true },
                    onCall = { call -> downloadCancelers[key] = { call.cancel() } })
            }
                .onSuccess { savedPath ->
                    downloadJobs.remove(key)
                    downloadCancelers.remove(key)
                    canceledDownloads.remove(key)
                    scope.launch {
                        // 持久记录下载路径，供文件页常驻展示（最多保留最近 20 条）
                        _state.update { s ->
                            s.copy(
                                downloadedFiles = (listOf(savedPath) + s.downloadedFiles).distinct().take(20),
                                downloadProgress = s.downloadProgress - key,
                            )
                        }
                        onResult(savedPath)
                    }
                }
                .onFailure { e ->
                    val wasCanceled = key in canceledDownloads || e is CancellationException
                    downloadJobs.remove(key)
                    downloadCancelers.remove(key)
                    canceledDownloads.remove(key)
                    scope.launch { _state.update { it.copy(downloadProgress = it.downloadProgress - key) } }
                    scope.launch {
                        onError(if (wasCanceled) "Download canceled. Tap again to resume." else e.message ?: "Download failed")
                    }
                }
        }
        downloadJobs[key] = job
        _state.update { it.copy(downloadProgress = it.downloadProgress + (key to -1)) }
    }

    fun downloadRemoteFiles(
        entry: RemoteShareEntry,
        files: List<RemoteFileInfo>,
        password: String?,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        files.filterNot { it.isDir }.forEach { file ->
            downloadRemoteFile(entry, file, password, onResult, onError)
        }
    }

    fun cancelRemoteDownload(entry: RemoteShareEntry, file: RemoteFileInfo) {
        val key = downloadKey(entry, file)
        canceledDownloads.add(key)
        downloadCancelers.remove(key)?.invoke()
        downloadJobs[key]?.cancel(CancellationException("Download canceled"))
        _state.update { it.copy(downloadProgress = it.downloadProgress - key) }
    }

    fun downloadKey(entry: RemoteShareEntry, file: RemoteFileInfo): String =
        "${entry.ownerId}:${entry.shareId}:${file.path}"

    fun startViewingScreen(share: ScreenShareInfo, password: String?) {
        val current = _state.value
        val started = if (share.playerId == current.playerId) {
            screenController?.startViewingLocal(share.id) == true
        } else {
            screenController?.startViewing(share.id, share.playerId, current.settings.playerName, password)
            true
        }
        if (started) _state.update { it.copy(viewingShareId = share.id) }
    }

    fun stopViewingScreen() {
        screenController?.stopViewing(notify = true)
        _state.update { it.copy(viewingShareId = null) }
    }

    private fun invalidatePendingScreenCapture() {
        screenCaptureGeneration += 1
        screenCaptureStartJob?.cancel()
        screenCaptureStartJob = null
    }

    private fun isCurrentScreenCaptureStart(generation: Long, shareId: String, playerId: String): Boolean =
        generation == screenCaptureGeneration &&
            _state.value.state == AppConnectionState.InLobby &&
            _state.value.screenShares.any { it.id == shareId && it.playerId == playerId }

    private fun handleLocalCaptureStopped(shareId: String) {
        val playerId = _state.value.playerId
        if (!_state.value.screenShares.any { it.id == shareId && it.playerId == playerId } && shareId !in announcedScreenShares) return
        invalidatePendingScreenCapture()
        val shouldAnnounceStop = announcedScreenShares.remove(shareId)
        if (shouldAnnounceStop) {
            signalingClient.send(SignalingEnvelope(type = "screen-share-stop", from = playerId, shareId = shareId))
        }
        if (_state.value.viewingShareId == shareId) {
            screenController?.stopViewing(notify = false)
        }
        ScreenCaptureService.stop(appContext)
        _state.update { state ->
            state.copy(
                screenShares = state.screenShares.filterNot { it.id == shareId && it.playerId == playerId },
                viewingShareId = state.viewingShareId?.takeUnless { it == shareId },
                capturedContentVisible = true,
            )
        }
    }

    /** 开始共享自己的屏幕（需传入 MediaProjection 授权数据） */
    fun screenShareQuality() = ScreenShareQuality(
        prefs.getInt("screenResolution", 1080), prefs.getInt("screenFrameRate", 30), prefs.getInt("screenBitrateMbps", 0),
    ).normalized()

    fun startScreenCapture(data: Intent, requirePassword: Boolean, password: String?, quality: ScreenShareQuality = screenShareQuality()) {
        if (requirePassword && password?.trim().isNullOrEmpty()) {
            _state.update { it.copy(error = L("请设置屏幕共享密码", "Set a screen sharing password")) }
            return
        }
        invalidatePendingScreenCapture()
        val generation = screenCaptureGeneration
        val playerId = _state.value.playerId
        val playerName = _state.value.settings.playerName
        val shareId = "share-$playerId-${System.currentTimeMillis()}"
        val previousShare = _state.value.screenShares.firstOrNull { it.playerId == playerId }
        if (previousShare != null && announcedScreenShares.remove(previousShare.id)) {
            signalingClient.send(SignalingEnvelope(type = "screen-share-stop", from = playerId, shareId = previousShare.id))
        }
        // 先在本地显示"正在共享"
        val share = ScreenShareInfo(shareId, playerId, playerName, requirePassword)
        _state.update { it.copy(screenShares = it.screenShares.filterNot { s -> s.playerId == playerId } + share) }
        // 启动前台服务（mediaProjection 类型）
        ScreenCaptureService.start(appContext)
        // 【关键修复】前台服务是异步启动的，必须等它就绪后再获取 MediaProjection 采集，
        // 否则 Android 10+/14 会抛"需要 mediaProjection 前台服务"异常导致采集起不来、对方看不到画面。
        // 采集就绪后再向大厅通告，避免观看者过早发起 offer 时本机尚未在共享。
        screenCaptureStartJob = scope.launch {
            try {
                delay(800)
                if (!isCurrentScreenCaptureStart(generation, shareId, playerId)) return@launch
                val selectedQuality = quality.normalized()
                val started = screenController?.startSharing(shareId, data, password, selectedQuality) == true
                if (started) prefs.edit {
                    putInt("screenResolution", selectedQuality.resolution)
                    putInt("screenFrameRate", selectedQuality.frameRate)
                    putInt("screenBitrateMbps", selectedQuality.bitrateMbps)
                }
                if (!isCurrentScreenCaptureStart(generation, shareId, playerId)) return@launch
                if (!started) {
                    ScreenCaptureService.stop(appContext)
                    announcedScreenShares.remove(shareId)
                    _state.update { state -> state.copy(screenShares = state.screenShares.filterNot { it.id == shareId }) }
                    return@launch
                }
                delay(400)
                if (!isCurrentScreenCaptureStart(generation, shareId, playerId)) return@launch
                if (screenController?.isSharing != true) {
                    ScreenCaptureService.stop(appContext)
                    announcedScreenShares.remove(shareId)
                    _state.update { state -> state.copy(screenShares = state.screenShares.filterNot { it.id == shareId }) }
                    return@launch
                }
                announcedScreenShares += shareId
                signalingClient.send(
                    SignalingEnvelope(
                        type = "screen-share-start", from = playerId, shareId = shareId,
                        playerName = playerName, hasPassword = requirePassword, password = password?.takeIf { it.isNotBlank() },
                    ),
                )
            } finally {
                if (screenCaptureGeneration == generation) screenCaptureStartJob = null
            }
        }
    }

    fun stopScreenCapture() {
        invalidatePendingScreenCapture()
        val playerId = _state.value.playerId
        val myShare = _state.value.screenShares.firstOrNull { it.playerId == playerId }
        if (myShare != null && _state.value.viewingShareId == myShare.id) {
            screenController?.stopViewing(notify = false)
        }
        screenController?.stopSharing()
        ScreenCaptureService.stop(appContext)
        if (myShare != null && announcedScreenShares.remove(myShare.id)) {
            signalingClient.send(SignalingEnvelope(type = "screen-share-stop", from = playerId, shareId = myShare.id))
        }
        _state.update {
            it.copy(
                screenShares = it.screenShares.filterNot { share -> share.playerId == playerId },
                viewingShareId = it.viewingShareId?.takeUnless { id -> id == myShare?.id },
                capturedContentVisible = true,
            )
        }
    }

    // ========================= 远程控制（被控端） =========================
    /** 拒绝当前收到的远程控制请求 */
    fun rejectRemoteControl() {
        val req = _state.value.remoteControlRequest ?: pendingRcRequest ?: return
        remoteControlController?.reject(req.sessionId, req.fromId)
        invalidatePendingRemoteControlAccept()
        _state.update { it.copy(remoteControlRequest = null) }
    }

    /** 开始接受流程：暂存请求并关闭弹窗，返回请求供 UI 去申请 MediaProjection 授权 */
    fun beginAcceptRemoteControl(): top.pmh13.mctier.data.RemoteControlRequest? {
        val req = _state.value.remoteControlRequest ?: return null
        invalidatePendingRemoteControlAccept()
        pendingRcRequest = req
        _state.update { it.copy(remoteControlRequest = null) }
        return req
    }

    /** 拿到 MediaProjection 授权后真正接受：启动前台服务→采集屏幕→发送 accept */
    fun acceptRemoteControl(projectionData: Intent) {
        val req = pendingRcRequest ?: return
        remoteControlAcceptJob?.cancel()
        val generation = ++remoteControlAcceptGeneration
        remoteControlAcceptJob = scope.launch {
            try {
                ScreenCaptureService.start(appContext)
                delay(800)
                if (generation != remoteControlAcceptGeneration || pendingRcRequest != req || _state.value.state != AppConnectionState.InLobby) return@launch
                pendingRcRequest = null
                remoteControlController?.accept(projectionData, req.sessionId, req.fromId, req.fromName, screenShareQuality())
            } finally {
                if (generation == remoteControlAcceptGeneration) remoteControlAcceptJob = null
            }
        }
    }

    /** 停止被远程控制 */
    fun stopRemoteControl() {
        invalidatePendingRemoteControlAccept()
        remoteControlController?.stop(notify = true)
        ScreenCaptureService.stop(appContext)
    }

    /** 发起远程控制对方设备（本机作为控制端） */
    fun requestRemoteControl(targetId: String, targetName: String) {
        remoteControlController?.localPlayerName = _state.value.settings.playerName.ifBlank { "玩家" }
        remoteControlController?.requestControl(targetId, targetName)
    }

    fun announceScreenShare(requirePassword: Boolean, password: String?) {
        if (requirePassword && password?.trim().isNullOrEmpty()) {
            _state.update { it.copy(error = L("请设置屏幕共享密码", "Set a screen sharing password")) }
            return
        }
        val current = _state.value
        val share = ScreenShareInfo("share-${current.playerId}-${System.currentTimeMillis()}", current.playerId, current.settings.playerName, requirePassword)
        _state.update { it.copy(screenShares = it.screenShares + share) }
        signalingClient.send(
            SignalingEnvelope(
                type = "screen-share-start",
                from = current.playerId,
                shareId = share.id,
                playerName = current.settings.playerName,
                hasPassword = requirePassword,
                password = password?.takeIf { it.isNotBlank() },
            ),
        )
    }

    private fun sendMyScreenShareTo(targetId: String) {
        val current = _state.value
        val share = current.screenShares.firstOrNull { it.playerId == current.playerId } ?: return
        signalingClient.send(
            SignalingEnvelope(
                type = "screen-share-list-response",
                from = current.playerId,
                to = targetId,
                shareId = share.id,
                playerName = share.playerName,
                hasPassword = share.requirePassword,
                viewerId = share.viewerId,
                viewerName = share.viewerName,
                viewerCount = share.viewerCount,
            ),
        )
    }

    private fun isKnownLobbyPeer(playerId: String, state: MctierUiState = _state.value): Boolean =
        playerId == state.playerId || state.players.any { it.id == playerId }

    private fun isScreenShareMessageForLocal(message: SignalingEnvelope, state: MctierUiState = _state.value): Boolean =
        message.to == state.playerId

    private fun isValidScreenShareViewer(
        ownerId: String,
        viewerId: String?,
        state: MctierUiState = _state.value,
    ): Boolean = viewerId == null || (viewerId != ownerId && isKnownLobbyPeer(viewerId, state))

    private fun schedulePlayerLeaveConfirmation(playerId: String): Boolean {
        pendingPlayerLeaveJobs.remove(playerId)?.cancel()
        pendingPlayerLeaveJobs[playerId] = scope.launch {
            delay(3_000)
            if (_state.value.state != AppConnectionState.InLobby || _state.value.players.none { it.id == playerId }) {
                pendingPlayerLeaveJobs.remove(playerId)
                return@launch
            }

            val snapshotBefore = playersSnapshotVersion
            if (!signalingClient.refreshRegistration()) {
                pendingPlayerLeaveJobs.remove(playerId)
                schedulePlayerLeaveConfirmation(playerId)
                return@launch
            }

            repeat(60) {
                if (playersSnapshotVersion > snapshotBefore) {
                    pendingPlayerLeaveJobs.remove(playerId)
                    return@launch
                }
                delay(100)
            }

            pendingPlayerLeaveJobs.remove(playerId)
            schedulePlayerLeaveConfirmation(playerId)
        }
        return true
    }

    private fun currentChatPeers(excludedIds: Set<String> = emptySet()): List<ChatPeerIdentity> {
        val state = _state.value
        return state.players.asSequence()
            .filter { player ->
                player.id != state.playerId && player.id !in excludedIds &&
                    player.sessionGeneration != null && !player.virtualIp.isNullOrBlank()
            }
            .map { player ->
                ChatPeerIdentity(player.id, player.name, player.virtualIp!!.trim(), player.chatPublicKey)
            }
            .distinctBy { it.playerId }
            .toList()
    }

    private fun isAuthorizedRemoteShare(entry: RemoteShareEntry): Boolean {
        val player = _state.value.players.singleOrNull { it.id == entry.ownerId } ?: return false
        val ip = player.virtualIp?.takeIf { it == entry.ownerIp } ?: return false
        if (chatClient?.isAuthoritativePeer(entry.ownerId, ip) != true) return false
        return runCatching { ip in networkController.peerConnectionTypes() }.getOrDefault(false)
    }

    private fun isValidChatToken(token: String?): Boolean {
        val value = token ?: return false
        return value.length == ChatTokenHexLength && value.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
    }

    private fun configureAuthenticatedChat(): Boolean {
        val client = chatClient ?: run {
            Log.e(TAG, "认证聊天初始化失败: chatClient=null")
            return false
        }
        val token = chatToken ?: run {
            Log.e(TAG, "认证聊天初始化失败: chatToken=null")
            return false
        }
        val epoch = chatTokenEpoch
        if (epoch <= 0L) {
            Log.e(TAG, "认证聊天初始化失败: tokenEpoch=$epoch")
            return false
        }
        val state = _state.value
        val peers = currentChatPeers()
        if (!client.setPeers(peers)) {
            Log.e(TAG, "认证聊天初始化失败: setPeers rejected count=${peers.size}")
            return false
        }
        if (!client.configureSession(token, epoch, state.settings.playerName, state.hostId)) {
            Log.e(TAG, "认证聊天初始化失败: configureSession rejected epoch=$epoch host=${state.hostId} ip=${state.lobby?.virtualIp}")
            return false
        }
        if (!client.start()) {
            Log.e(TAG, "认证聊天初始化失败: HTTP server start rejected")
            return false
        }
        client.sendAvatar(state.settings.avatarData)
        _state.update { it.copy(chatReady = true, chatConnectionError = null) }
        return true
    }

    private fun rejectChatProtocol(reason: String) {
        Log.e("MctierRepository", "Rejecting chat protocol state: $reason")
        _state.update { it.copy(error = reason, chatReady = false) }
        scope.launch { leaveLobby() }
    }

    private fun handleSignal(message: SignalingEnvelope) {
        // player-left 必须先由权威成员快照确认，避免旧信令连接的延迟事件拆掉已恢复的语音链路。
        if (message.type != "player-left") rtcController.handleSignal(message)
        when (message.type) {
            "register-error" -> {
                val detail = message.message ?: L("加入大厅失败", "Failed to join lobby")
                val lobby = _state.value.lobby
                if (detail == LobbyAddress.Conflict && lobby != null && lobby.addressAttempt < 253) {
                    createOrJoinLobby(lobby.name, lobby.password, lobby.serverNode, lobby.signalingServer, lobby.addressAttempt + 1, entryMode = "auto")
                } else {
                    leaveLobby()
                    _state.update { it.copy(state = AppConnectionState.Error, error = detail) }
                }
            }
            "version-too-old" -> {
                // 服务器判定客户端版本过低：拦截、退出大厅并要求强制更新
                val alert = top.pmh13.mctier.data.VersionAlert(
                    current = message.currentVersion ?: AppClientVersion,
                    minimum = message.minimumVersion ?: "",
                    downloadUrl = MCTIER_DOWNLOAD_WEBSITE,
                )
                _state.update { it.copy(versionError = alert, state = AppConnectionState.Error, error = L("客户端版本过低，请更新后再使用", "Client version too low, please update")) }
                scope.launch { runCatching { leaveLobby() } }
            }
            "register-success" -> {
                val lobbyId = message.lobbyId
                val token = message.chatToken
                val epoch = message.chatTokenEpoch ?: 0L
                val registeredId = message.clientId
                val sessionGeneration = message.sessionGeneration
                if (lobbyId.isNullOrBlank() || registeredId != _state.value.playerId ||
                    sessionGeneration == null || sessionGeneration <= 0L ||
                    !isValidChatToken(token) || epoch <= 0L
                ) {
                    rejectChatProtocol(L("聊天认证信息无效", "Invalid chat authentication state"))
                    return
                }
                if (chatLobbyId != null && chatLobbyId != lobbyId) {
                    Log.i(TAG, "信令注册返回了新的大厅会话，重建聊天认证基线")
                }
                // register-success has already passed the signed v3 handshake in
                // SignalingClient. It is the new transport's authority even when
                // a restarted in-memory server resets its token epoch to 1.
                chatClient?.resetAuthBaseline()
                fileServer?.clearLobbyToken()
                chatLobbyId = lobbyId
                chatToken = token
                chatTokenEpoch = epoch
                serverSessionGeneration = sessionGeneration
                if (fileServer != null && fileServer?.configureLobbyToken(token!!, epoch) != true) {
                    rejectChatProtocol(L("无法配置文件认证凭据", "Unable to configure file authentication token"))
                    return
                }
                _state.update { state ->
                    state.copy(
                        lobby = state.lobby?.copy(
                            id = lobbyId,
                            virtualDomain = null,
                            useDomain = false,
                        ),
                        hostId = message.hostId,
                        maxPlayers = message.maxPlayers,
                        isPublicLobby = message.isPublic ?: false,
                        mutedPlayers = lobbyMutesWithoutHost(message.mutedPlayers?.toSet() ?: state.mutedPlayers, message.hostId),
                        players = state.players.map { player ->
                            if (player.id == registeredId) {
                                player.copy(
                                    sessionGeneration = sessionGeneration,
                                    chatPublicKey = chatClient?.ensureSigningKey(),
                                )
                            } else player
                        },
                    )
                }
                val registeredState = _state.value
                if (isMutedByLobbyHost(registeredState.playerId, registeredState.hostId, registeredState.mutedPlayers)) {
                    releaseMicAfterForcedMute()
                }
                // Install the authenticated HTTP session for every member
                // immediately. Non-hosts previously waited for players-list,
                // so the first request from the host could arrive while the
                // Android service still had no token and return HTTP 401.
                if (!configureAuthenticatedChat()) {
                    rejectChatProtocol(L("无法启动认证聊天服务", "Unable to start authenticated chat service"))
                    return
                }
                // 请求大厅内其他玩家的文件共享列表
                refreshRemoteSharesByHttp()
                signalingClient.send(SignalingEnvelope(type = "screen-share-list-request", from = _state.value.playerId))
            }
            "chat-token-rotated" -> {
                val lobbyId = message.lobbyId
                val token = message.chatToken
                val epoch = message.chatTokenEpoch ?: 0L
                if (lobbyId != chatLobbyId || !isValidChatToken(token) || epoch <= 0L) {
                    rejectChatProtocol(L("聊天令牌轮换信息无效", "Invalid chat token rotation"))
                    return
                }
                if (epoch < chatTokenEpoch) return
                if (epoch == chatTokenEpoch) {
                    if (token != chatToken) {
                        rejectChatProtocol(L("同一聊天版本收到不同令牌", "Conflicting token for the same chat epoch"))
                    }
                    return
                }
                val client = chatClient
                if (client?.isReady() == true && !client.rotateToken(token!!, epoch)) {
                    rejectChatProtocol(L("聊天令牌轮换被拒绝", "Chat token rotation was rejected"))
                    return
                }
                if (fileServer != null && fileServer?.configureLobbyToken(token!!, epoch) != true) {
                    rejectChatProtocol(L("文件认证凭据轮换被拒绝", "File authentication token rotation was rejected"))
                    return
                }
                chatToken = token
                chatTokenEpoch = epoch
            }
            "players-list" -> {
                val selfId = _state.value.playerId
                val selfIp = _state.value.lobby?.virtualIp
                val remotes = message.players.orEmpty().map {
                    Player(
                        it.playerId,
                        it.playerName,
                        it.virtualIp,
                        null,
                        false,
                        chatPublicKey = it.chatPublicKey,
                        sessionGeneration = it.sessionGeneration?.takeIf { generation -> generation > 0L },
                    )
                }.filter { player ->
                    player.id != selfId && player.sessionGeneration != null &&
                        (selfIp.isNullOrBlank() || player.virtualIp.isNullOrBlank() || player.virtualIp != selfIp)
                }
                playersSnapshotVersion += 1
                remotes.forEach { pendingPlayerLeaveJobs.remove(it.id)?.cancel() }
                // 【幽灵玩家清理】players-list 是服务器在持有大厅读锁时构建的权威全量列表（不含自己），
                // 与 player-joined 广播互斥一致。断线重连期间已离开的成员不会出现在其中，
                // 据此移除本地残留，避免"幽灵玩家"永久停留在列表里。始终保留自己。
                val allowedIds = remotes.map { it.id }.toSet() + selfId
                val ghosts = _state.value.players.map { it.id }.filter { it !in allowedIds }
                val ghostSet = ghosts.toSet()
                ghosts.forEach {
                    pendingPlayerLeaveJobs.remove(it)?.cancel()
                    rtcController.removePeer(it)
                    screenController?.handlePlayerLeft(it)
                }
                _state.update { st ->
                    val merged = mergePlayers(st.players, remotes)
                    val removedShareIds = st.screenShares
                        .filter { it.playerId in ghostSet }
                        .mapTo(mutableSetOf()) { it.id }
                    st.copy(
                        players = merged.filter { it.id in allowedIds },
                        unreadChatMessages = ghosts.fold(st.unreadChatMessages) { unread, id ->
                            readConversation(unread, "private:$id")
                        },
                        screenShares = st.screenShares.filterNot { it.playerId in ghostSet },
                        viewingShareId = st.viewingShareId?.takeUnless { it in removedShareIds },
                    )
                }
                if (ghosts.isNotEmpty()) soundManager.playerLeave()
                recordRecentPlayers(remotes.map { it.name })
                backfillRemoteShareIps()
                // 与所有其他玩家建立语音连接（发起规则由 RtcController 内部按 ID 字典序决定）
                val others = remotes.map { it.id }.filter { it != selfId }
                rtcController.connectToPlayers(others)
                // 更新 P2P 聊天 peer 列表
                if (!configureAuthenticatedChat()) {
                    rejectChatProtocol(L("无法应用聊天成员快照", "Unable to apply chat member snapshot"))
                    return
                }
                // 玩家列表变化后，主动重发一次自己的共享，确保新加入/刚获取 IP 的玩家能看到
                if (_state.value.sharedFolders.isNotEmpty()) broadcastMyShares()
            }
            "player-joined" -> {
                val id = message.playerId ?: return
                val selfIp = _state.value.lobby?.virtualIp
                if (id == _state.value.playerId || (!selfIp.isNullOrBlank() && message.virtualIp == selfIp)) return
                val incomingGeneration = message.sessionGeneration?.takeIf { it > 0L } ?: return
                val existing = _state.value.players.firstOrNull { it.id == id }
                if (existing?.sessionGeneration?.let { incomingGeneration <= it } == true) return
                val alreadyKnown = _state.value.players.any { it.id == id }
                pendingPlayerLeaveJobs.remove(id)?.cancel()
                val name = message.playerName ?: L("未知玩家", "Unknown player")
                val joined = Player(
                    id,
                    name,
                    message.virtualIp,
                    null,
                    false,
                    chatPublicKey = message.chatPublicKey,
                    sessionGeneration = incomingGeneration,
                )
                _state.update { it.copy(players = mergePlayers(it.players, listOf(joined))) }
                if (alreadyKnown) {
                    if (id != _state.value.playerId) rtcController.connectToPlayer(id)
                    backfillRemoteShareIps()
                    if (chatClient?.isReady() == true && chatClient?.setPeers(currentChatPeers()) != true) {
                        rejectChatProtocol(L("聊天成员身份无效", "Invalid chat member identity"))
                        return
                    }
                    chatClient?.sendAvatar(_state.value.settings.avatarData)
                    return
                }
                if (id != _state.value.playerId) {
                    // 该玩家可能是断线重连后“重新加入”，先移除可能存在的旧连接再重建，避免悬空连接导致语音失效
                    rtcController.removePeer(id)
                    rtcController.connectToPlayer(id)
                }
                backfillRemoteShareIps()
                if (chatClient?.isReady() == true && chatClient?.setPeers(currentChatPeers()) != true) {
                    rejectChatProtocol(L("聊天成员身份无效", "Invalid chat member identity"))
                    return
                }
                // The initial avatar announcement can race the first roster.
                // Re-announce after a peer is installed so desktop clients that
                // joined just before this callback always receive the current avatar.
                chatClient?.sendAvatar(_state.value.settings.avatarData)
                if (id != _state.value.playerId) {
                    soundManager.playerJoin()
                    // 有新玩家加入时，把自己的文件共享列表推送给对方，确保对方能看到我的共享
                    if (_state.value.sharedFolders.isNotEmpty()) broadcastMyShares()
                    sendMyScreenShareTo(id)
                    // 房主把当前公告补发给新加入者，确保新人进来即见
                    if (isHost && _state.value.announcement.isNotBlank()) {
                        scope.launch {
                            delay(1500)
                            chatClient?.sendAnnounce(_state.value.settings.playerName, _state.value.announcement)
                        }
                    }
                    // 把自己的语音小队组别告知新加入者，确保小队听音一致
                    if (_state.value.myVoiceGroup != 0) {
                        scope.launch {
                            delay(1800)
                            chatClient?.sendVoiceGroup(_state.value.settings.playerName, _state.value.myVoiceGroup)
                        }
                    }
                    // 房主补发当前待办清单，让新加入者立即看到已有的协同待办（与桌面端一致）
                    if (isHost && _state.value.todos.isNotEmpty()) {
                        scope.launch {
                            delay(2000)
                            runCatching {
                                val json = MctierWireJson.encodeToString(ListSerializer(TodoItem.serializer()), _state.value.todos)
                                chatClient?.sendTodo(_state.value.settings.playerName, json)
                            }
                        }
                    }
                }
            }
            "player-left" -> {
                val id = message.playerId ?: return
                if (id != _state.value.playerId) remoteControlController?.handlePeerLeft(id)
                if (chatClient?.isReady() == true) {
                    if (_state.value.hostId == id) chatClient?.updateHostId(null)
                    if (chatClient?.setPeers(currentChatPeers(setOf(id))) != true) {
                        rejectChatProtocol(L("无法撤销离开玩家的聊天权限", "Unable to revoke the leaving chat peer"))
                        return
                    }
                }
                if (id != _state.value.playerId && _state.value.players.any { it.id == id }) {
                    schedulePlayerLeaveConfirmation(id)
                }
            }
            "status-update" -> {
                val id = message.clientId ?: message.playerId ?: message.from ?: return
                _state.update { it.copy(players = it.players.map { player -> if (player.id == id) player.copy(micEnabled = message.micEnabled ?: false) else player }) }
            }
            "chat-message" -> {
                // 已废弃：聊天改为 P2P（14540）传输，不再走信令
            }
            "host-changed" -> {
                val hostId = message.hostId ?: return
                _state.update { it.copy(hostId = hostId, mutedPlayers = lobbyMutesWithoutHost(it.mutedPlayers, hostId)) }
                val client = chatClient
                if (client?.isReady() == true && !client.updateHostId(hostId) && !configureAuthenticatedChat()) {
                    rejectChatProtocol(L("无法更新聊天房主身份", "Unable to update chat host identity"))
                }
            }
            "player-mute-changed" -> {
                val id = message.playerId ?: return
                val muted = message.muted == true && id != _state.value.hostId
                _state.update {
                    val set = it.mutedPlayers.toMutableSet().apply { if (muted) add(id) else remove(id) }
                    it.copy(mutedPlayers = set)
                }
                // 自己被禁言：强制关麦
                if (id == _state.value.playerId && muted) {
                    releaseMicAfterForcedMute()
                }
            }
            "kicked" -> {
                _state.update { it.copy(error = message.reason ?: message.content ?: L("你已被房主移出大厅", "You have been removed from the lobby by the host")) }
                leaveLobby()
            }
            "lobby-options-changed" -> _state.update { it.copy(maxPlayers = message.maxPlayers, isPublicLobby = message.isPublic ?: it.isPublicLobby) }
            "screen-share-start" -> {
                val from = message.from ?: return
                val state = _state.value
                val shareId = message.shareId?.takeIf { it.isNotBlank() } ?: return
                if (from == state.playerId || !isKnownLobbyPeer(from, state)) return
                val existing = state.screenShares.firstOrNull { it.id == shareId }
                // A share id is owned by the first authenticated owner that
                // announced it; another member cannot replace that owner.
                if (existing != null && existing.playerId != from) return
                val ownerName = state.players.firstOrNull { it.id == from }?.name
                    ?: message.playerName
                    ?: L("未知玩家", "Unknown player")
                val share = ScreenShareInfo(shareId, from, ownerName, message.hasPassword ?: false)
                _state.update { current ->
                    if (current.screenShares.any { it.id == share.id && it.playerId != from }) current
                    else current.copy(screenShares = current.screenShares.filterNot { it.playerId == from || it.id == share.id } + share)
                }
            }
            "screen-share-list-request" -> {
                val requesterId = message.from ?: return
                val state = _state.value
                if (requesterId != state.playerId && isKnownLobbyPeer(requesterId, state) &&
                    (message.to == null || message.to == state.playerId)
                ) {
                    sendMyScreenShareTo(requesterId)
                }
            }
            "screen-share-list-response" -> {
                val ownerId = message.from ?: return
                val state = _state.value
                if (ownerId == state.playerId || !isScreenShareMessageForLocal(message, state) || !isKnownLobbyPeer(ownerId, state)) return
                val shareId = message.shareId?.takeIf { it.isNotBlank() } ?: return
                val existing = state.screenShares.firstOrNull { it.id == shareId }
                if (existing != null && existing.playerId != ownerId) return
                val viewerId = message.viewerId
                if (!isValidScreenShareViewer(ownerId, viewerId, state)) return
                val viewerCount = message.viewerCount ?: if (viewerId != null) 1 else 0
                if (viewerCount < 0 || viewerCount > state.players.count { it.id != ownerId }) return
                val share = ScreenShareInfo(
                    id = shareId,
                    playerId = ownerId,
                    playerName = state.players.firstOrNull { it.id == ownerId }?.name
                        ?: message.playerName
                        ?: L("未知玩家", "Unknown player"),
                    requirePassword = message.hasPassword ?: false,
                    viewerId = viewerId,
                    viewerName = viewerId?.let { id -> state.players.firstOrNull { it.id == id }?.name ?: message.viewerName },
                    viewerCount = viewerCount,
                )
                _state.update { state ->
                    if (state.screenShares.any { it.id == share.id && it.playerId != ownerId }) state
                    else state.copy(screenShares = state.screenShares.filterNot { it.id == share.id || it.playerId == ownerId } + share)
                }
            }
            "screen-share-stop" -> {
                val state = _state.value
                val shareId = message.shareId?.takeIf { it.isNotBlank() } ?: return
                val ownerId = message.from ?: return
                if (message.to != null && message.to != state.playerId) return
                val share = state.screenShares.firstOrNull { it.id == shareId } ?: return
                if (share.playerId != ownerId) return
                _state.update { it.copy(screenShares = it.screenShares.filterNot { screen -> screen.id == shareId }) }
                if (state.viewingShareId == shareId) {
                    screenController?.stopViewing(notify = false)
                    _state.update { it.copy(viewingShareId = null) }
                }
            }
            "screen-share-answer", "screen-share-ice-candidate", "screen-share-offer", "screen-share-viewer-left", "screen-share-relay" -> screenController?.handleSignal(message)
            "screen-share-update" -> {
                val state = _state.value
                val shareId = message.shareId?.takeIf { it.isNotBlank() } ?: return
                val ownerId = message.from ?: return
                if (message.to != null && message.to != state.playerId) return
                val share = state.screenShares.firstOrNull { it.id == shareId } ?: return
                if (share.playerId != ownerId) return
                val viewerId = message.viewerId
                if (!isValidScreenShareViewer(ownerId, viewerId, state)) return
                val viewerCount = message.viewerCount ?: if (viewerId != null) 1 else 0
                if (viewerCount < 0 || viewerCount > state.players.count { it.id != ownerId }) return
                _state.update { current ->
                    current.copy(screenShares = current.screenShares.map { currentShare ->
                        if (currentShare.id == shareId && currentShare.playerId == ownerId) {
                            currentShare.copy(
                                viewerId = viewerId,
                                viewerName = viewerId?.let { id -> current.players.firstOrNull { it.id == id }?.name ?: message.viewerName },
                                viewerCount = viewerCount,
                            )
                        } else currentShare
                    })
                }
            }
            "remote-control-request", "remote-control-offer", "remote-control-ice", "remote-control-stop", "remote-control-accept", "remote-control-answer", "remote-control-reject" -> remoteControlController?.handleSignal(message)
            "screen-share-error" -> {
                val state = _state.value
                val shareId = message.shareId ?: return
                val share = state.screenShares.firstOrNull { it.id == shareId } ?: return
                if (isScreenShareMessageForLocal(message, state) && share.playerId == message.from && state.viewingShareId == shareId) {
                    screenController?.stopViewing(notify = false)
                    _state.update { it.copy(viewingShareId = null, error = message.error ?: L("无法观看该屏幕", "Cannot view this screen")) }
                }
            }
            "file-share-list-request" -> {
                Log.i(TAG, "File share signaling request ignored; shares are discovered over HTTP")
                return
                val requester = message.from ?: return
                if (requester == _state.value.playerId) return
                // 回应自己的共享列表
                val myShares = _state.value.sharedFolders.map {
                    FileShareWire(
                        shareId = it.id,
                        shareName = it.name,
                        playerName = _state.value.settings.playerName,
                        hasPassword = it.password != null,
                    )
                }
                signalingClient.send(
                    SignalingEnvelope(
                        type = "file-share-list-response",
                        from = _state.value.playerId,
                        to = requester,
                        shares = myShares,
                    ),
                )
            }
            "file-share-list-response" -> {
                val from = message.from ?: return
                if (from == _state.value.playerId) return
                val ownerIp = _state.value.players.firstOrNull { it.id == from }?.virtualIp ?: ""
                val ownerName = _state.value.players.firstOrNull { it.id == from }?.name ?: message.playerName ?: L("玩家", "Player")
                val entries = message.shares.orEmpty().map { w ->
                    RemoteShareEntry(
                        shareId = w.shareId,
                        shareName = w.shareName,
                        ownerId = from,
                        ownerName = w.playerName.ifBlank { ownerName },
                        ownerIp = ownerIp,
                        hasPassword = w.hasPassword,
                    )
                }
                Log.i(TAG, "收到文件共享列表 from=$from ownerIp=$ownerIp 共 ${entries.size} 项")
                _state.update {
                    val others = it.remoteShares.filterNot { e -> e.ownerId == from }
                    it.copy(remoteShares = others + entries)
                }
            }
        }
    }

    private fun mergePlayers(existing: List<Player>, incoming: List<Player>): List<Player> {
        val map = linkedMapOf<String, Player>()
        existing.forEach { map[it.id] = it }
        incoming.forEach { player ->
            val previous = map[player.id]
            // 头像与聊天签名公钥都只在部分事件里出现，缺失时保留上一次学到的值，
            // 避免 player-joined 之类的精简事件把已知公钥清空导致签名校验失败。
            var merged = player
            if (merged.avatarData == null && previous?.avatarData != null) {
                merged = merged.copy(avatarData = previous.avatarData)
            }
            val knownKey = previous?.chatPublicKey
            if (merged.chatPublicKey.isNullOrBlank() && !knownKey.isNullOrBlank()) {
                merged = merged.copy(chatPublicKey = knownKey)
            }
            val previousGeneration = previous?.sessionGeneration
            if (previousGeneration != null &&
                (merged.sessionGeneration == null || merged.sessionGeneration < previousGeneration)
            ) {
                merged = merged.copy(sessionGeneration = previousGeneration)
            }
            map[player.id] = merged
        }
        return map.values.toList()
    }

    // ==================== 自定义节点管理（增/删/改） ====================
    fun addCustomNode(name: String, address: String) {
        if (name.isBlank() || address.isBlank()) return
        if (!Regex("^(tcp|udp|ws|wss|txt)://.+").matches(address.trim())) return
        val node = CustomNode(name.trim(), address.trim())
        val list = _state.value.customNodes.filterNot { it.address == node.address } + node
        saveCustomNodes(list)
        _state.update { it.copy(customNodes = list) }
    }

    fun removeCustomNode(address: String) {
        val list = _state.value.customNodes.filterNot { it.address == address }
        saveCustomNodes(list)
        _state.update { it.copy(customNodes = list) }
    }

    fun editCustomNode(oldAddress: String, name: String, address: String) {
        if (name.isBlank() || address.isBlank()) return
        val list = _state.value.customNodes.map {
            if (it.address == oldAddress) CustomNode(name.trim(), address.trim()) else it
        }
        saveCustomNodes(list)
        _state.update { it.copy(customNodes = list) }
    }

    private fun loadCustomNodes(): List<CustomNode> = runCatching {
        prefs.getString("customNodes", null)?.let { MctierJson.decodeFromString(ListSerializer(CustomNode.serializer()), it) }
    }.getOrNull().orEmpty()

    private fun saveCustomNodes(list: List<CustomNode>) {
        prefs.edit { putString("customNodes", MctierJson.encodeToString(ListSerializer(CustomNode.serializer()), list)) }
    }

    /**
     * 轻量提示。
     *
     * 共享节点的投稿/拉取都是异步网络操作，结果可能在用户已经离开该页面后才回来，
     * 用 Toast 而不是 state.error：后者是常驻状态行，会把一次性的网络提示长期挂在界面上。
     * 统一切到 Main 派发，避免从 OkHttp 回调线程直接弹 Toast。
     */
    private fun toast(msg: String) {
        scope.launch {
            runCatching {
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ==================== 用户共享节点（社区投稿） ====================
    //
    // 节点存活探测与「失效超过 1 天自动移除」都由信令服务器负责，
    // 客户端只负责拉列表、投稿，以及把中意的节点保存到本地自定义节点。

    /** 拉取共享节点列表 */
    fun fetchCommunityNodes() {
        val url = _state.value.settings.signalingServer.ifBlank { DefaultSignalingServer }
        _state.update { it.copy(communityNodesLoading = true) }
        communityNodeClient.fetch(
            url,
            onResult = { list ->
                scope.launch { _state.update { it.copy(communityNodes = list, communityNodesLoading = false) } }
            },
            onError = { msg ->
                scope.launch {
                    _state.update { it.copy(communityNodesLoading = false) }
                    toast(L("获取共享节点失败：", "Failed to fetch shared nodes: ") + msg)
                }
            },
        )
    }

    /**
     * 投稿一个共享节点。
     *
     * 地址格式先本地校验一遍，减少一次无效往返；服务器还会再做一次校验并探测可达性。
     */
    fun submitCommunityNode(name: String, address: String, submitter: String?) {
        val trimmedName = name.trim()
        val trimmedAddress = address.trim()
        if (trimmedName.isBlank()) {
            toast(L("请输入节点名称", "Please enter a node name"))
            return
        }
        if (!Regex("^(tcp|udp|ws|wss)://\\S+").matches(trimmedAddress)) {
            toast(L("节点地址必须以 tcp:// udp:// ws:// wss:// 开头", "Node address must start with tcp://, udp://, ws:// or wss://"))
            return
        }
        if (_state.value.communityNodeSubmitting) return

        val url = _state.value.settings.signalingServer.ifBlank { DefaultSignalingServer }
        _state.update { it.copy(communityNodeSubmitting = true) }
        communityNodeClient.submit(
            url,
            trimmedName,
            trimmedAddress,
            submitter,
            onResult = { result ->
                scope.launch {
                    _state.update { it.copy(communityNodeSubmitting = false) }
                    toast(result.message.ifBlank { if (result.ok) L("投稿成功", "Submitted") else L("投稿失败", "Submission failed") })
                    if (result.ok) fetchCommunityNodes()
                }
            },
            onError = { msg ->
                scope.launch {
                    _state.update { it.copy(communityNodeSubmitting = false) }
                    toast(L("投稿失败：", "Submission failed: ") + msg)
                }
            },
        )
    }

    /**
     * 把共享节点保存进本地自定义节点，之后即可在节点列表中选用。
     *
     * 列表内容来自信令服务器（且任何人都能投稿），属于跨信任边界数据：
     * 名称会渲染到界面、地址会进入 EasyTier 启动参数，因此这里先按与桌面端
     * 一致的规则清洗与限长，再决定是否落盘。
     */
    fun adoptCommunityNode(node: top.pmh13.mctier.data.CommunityNodeWire) {
        val safeName = sanitizeCommunityText(node.name, CommunityNodeNameMaxLen)
        val safeAddress = node.address.trim()
        if (safeName.isBlank()) {
            toast(L("该节点名称无效", "This node name is invalid"))
            return
        }
        if (!isSafeCommunityNodeAddress(safeAddress)) {
            toast(L("该节点地址无效", "This node address is invalid"))
            return
        }
        val known = top.pmh13.mctier.data.BuiltinNodes.map { it.address } +
            _state.value.customNodes.map { it.address }
        if (safeAddress in known) {
            toast(L("该节点已在你的节点列表中", "This node is already in your node list"))
            return
        }
        addCustomNode(safeName, safeAddress)
        toast(L("已添加到我的节点：", "Added to your nodes: ") + safeName)
    }

    /** 清洗共享节点的展示文本：去掉控制字符并限长（与信令服务器规则一致） */
    private fun sanitizeCommunityText(raw: String, maxLen: Int): String =
        raw.trim().filterNot { it.isISOControl() }.take(maxLen).trim()

    /**
     * 校验共享节点地址是否可安全使用。
     *
     * 只接受 EasyTier 支持的协议 + 非空主机，且不允许出现空白/控制字符与
     * URL 凭据（user:pass@），避免把恶意地址塞进启动参数。
     */
    private fun isSafeCommunityNodeAddress(address: String): Boolean {
        if (address.isBlank() || address.length > CommunityNodeAddressMaxLen) return false
        if (address.any { it.isWhitespace() || it.isISOControl() }) return false
        val match = Regex("^(tcp|udp|ws|wss)://(.+)$").find(address) ?: return false
        val hostPart = match.groupValues[2].substringBefore('/')
        if (hostPart.isBlank() || hostPart.contains('@')) return false
        return true
    }

    // ==================== 新手引导 / 自动大厅 ====================
    fun dismissOnboarding() {
        prefs.edit { putBoolean("onboarded", true) }
        _state.update { it.copy(showOnboarding = false) }
    }

    private var autoJoinTried = false
    fun maybeAutoJoin() {
        if (autoJoinTried) return
        autoJoinTried = true
        val s = _state.value.settings
        // 复用与手动创建/加入完全相同的校验，避免两套规则各自漂移。
        // 此前这里额外写死「密码至少 8 位」，于是配了无密码自动大厅的用户开关打开却毫无反应，
        // 且没有任何提示——属于最难自查的静默失败（issue #42）。
        // 留空表示无密码大厅，与输入框文案一致；非空时仍由 codec 施加强度要求。
        if (s.autoLobbyEnabled &&
            LobbyInviteCodec.isValidLobbyName(s.autoLobbyName) &&
            LobbyInviteCodec.isValidLobbyPassword(s.autoLobbyPassword)
        ) {
            createOrJoinLobby(s.autoLobbyName, s.autoLobbyPassword, entryMode = "auto")
        }
    }

    // ==================== 公开广场 / 收藏 / 最近 / 大厅设置 ====================
    fun fetchPublicLobbies() {
        val url = _state.value.settings.signalingServer.ifBlank { DefaultSignalingServer }
        _state.update { it.copy(publicLoading = true) }
        publicLobbyClient.fetch(
            url,
            onResult = { list -> scope.launch { _state.update { it.copy(publicLobbies = list, publicLoading = false) } } },
            onError = { scope.launch { _state.update { it.copy(publicLoading = false) } } },
        )
    }

    fun setLobbyOptions(maxPlayers: Int?, isPublic: Boolean, description: String) {
        if (isPublic && !_state.value.lobby?.password.isNullOrEmpty()) {
            _state.update {
                it.copy(
                    isPublicLobby = false,
                    error = L("公开大厅必须不设密码", "Public lobbies must not have a password"),
                )
            }
            return
        }
        signalingClient.send(
            SignalingEnvelope(
                type = "set-lobby-options",
                from = _state.value.playerId,
                maxPlayers = maxPlayers,
                isPublic = isPublic,
                description = description.ifBlank { null },
                // 公开时附带房主使用的节点地址，供广场加入者自动同步
                serverNode = if (isPublic) _state.value.lobby?.serverNode?.takeIf { it.isNotBlank() } else null,
            ),
        )
        _state.update { it.copy(maxPlayers = maxPlayers, isPublicLobby = isPublic) }
    }

    fun addFavorite(name: String, password: String, note: String = "", serverNode: String? = null, signalingServer: String? = null) {
        if (name.isBlank()) return
        val fav = FavoriteLobby(name.trim(), password, note, serverNode = serverNode, signalingServer = signalingServer)
        val list = (_state.value.favorites.filterNot { it.name == fav.name && it.password == fav.password } + fav)
        saveFavorites(list)
        _state.update { it.copy(favorites = list) }
    }

    fun removeFavorite(name: String, password: String) {
        val list = _state.value.favorites.filterNot { it.name == name && it.password == password }
        saveFavorites(list)
        _state.update { it.copy(favorites = list) }
    }

    /** 使用某收藏时记一次（次数+1、更新时间），用于按最近使用排序 */
    fun touchFavorite(name: String, password: String) {
        val now = System.currentTimeMillis()
        val list = _state.value.favorites.map {
            if (it.name == name && it.password == password) it.copy(useCount = it.useCount + 1, lastUsedAt = now) else it
        }
        saveFavorites(list)
        _state.update { it.copy(favorites = list) }
    }

    fun clearRecentLobbies() {
        saveRecentLobbies(emptyList())
        _state.update { it.copy(recentLobbies = emptyList()) }
    }

    fun clearRecentPlayers() {
        saveRecentPlayers(emptyList())
        _state.update { it.copy(recentPlayers = emptyList()) }
    }

    private fun recordRecentLobby(name: String, password: String, serverNode: String?, signalingServer: String?) {
        val entry = RecentLobby(name, password, System.currentTimeMillis(), serverNode, signalingServer)
        val list = (listOf(entry) + _state.value.recentLobbies.filterNot { it.name == name && it.password == password }).take(20)
        saveRecentLobbies(list)
        _state.update { it.copy(recentLobbies = list) }
    }

    private fun recordRecentPlayers(names: List<String>) {
        if (names.isEmpty()) return
        val now = System.currentTimeMillis()
        val map = LinkedHashMap<String, RecentPlayer>()
        _state.value.recentPlayers.forEach { map[it.name] = it }
        names.filter { it.isNotBlank() }.forEach { n ->
            val prev = map[n]
            map[n] = RecentPlayer(n, now, (prev?.count ?: 0) + 1)
        }
        val list = map.values.sortedByDescending { it.lastSeen }.take(50)
        saveRecentPlayers(list)
        _state.update { it.copy(recentPlayers = list) }
    }

    private fun loadFavorites(): List<FavoriteLobby> = runCatching {
        readSecurePreference(SecureFavoritesKey, LegacyFavoritesKey)
            ?.let { MctierJson.decodeFromString(ListSerializer(FavoriteLobby.serializer()), it) }
    }.getOrNull().orEmpty()

    private fun saveFavorites(list: List<FavoriteLobby>) {
        saveSecurePreference(
            SecureFavoritesKey,
            LegacyFavoritesKey,
            MctierJson.encodeToString(ListSerializer(FavoriteLobby.serializer()), list),
        )
    }

    private fun loadRecentLobbies(): List<RecentLobby> = runCatching {
        readSecurePreference(SecureRecentLobbiesKey, LegacyRecentLobbiesKey)
            ?.let { MctierJson.decodeFromString(ListSerializer(RecentLobby.serializer()), it) }
    }.getOrNull().orEmpty()

    private fun saveRecentLobbies(list: List<RecentLobby>) {
        saveSecurePreference(
            SecureRecentLobbiesKey,
            LegacyRecentLobbiesKey,
            MctierJson.encodeToString(ListSerializer(RecentLobby.serializer()), list),
        )
    }

    private fun loadRecentPlayers(): List<RecentPlayer> = runCatching {
        prefs.getString("recentPlayers", null)?.let { MctierJson.decodeFromString(ListSerializer(RecentPlayer.serializer()), it) }
    }.getOrNull().orEmpty()

    private fun saveRecentPlayers(list: List<RecentPlayer>) {
        prefs.edit { putString("recentPlayers", MctierJson.encodeToString(ListSerializer(RecentPlayer.serializer()), list)) }
    }

    /** Read a protected value and migrate the legacy plaintext value once, if present. */
    private fun readSecurePreference(secureKey: String, legacyKey: String): String? {
        securePrefs.getString(secureKey)?.let { return it }
        val legacy = prefs.getString(legacyKey, null) ?: return null
        if (securePrefs.putStringRemoving(secureKey, legacy, legacyKey)) {
            return legacy
        }
        Log.w(TAG, "Secure preference migration failed")
        // Preserve the original until Keystore is available for a retry.
        return null
    }

    /** Never write plaintext or delete the last saved value on encryption failure. */
    private fun saveSecurePreference(secureKey: String, legacyKey: String, value: String) {
        if (!securePrefs.putStringRemoving(secureKey, value, legacyKey)) {
            Log.w(TAG, "Secure preference write failed")
        }
    }

    // ==================== 收藏队友（本地存储，按名字） ====================
    fun toggleFavoritePlayer(name: String) {
        if (name.isBlank()) return
        val list = if (_state.value.favoritePlayers.contains(name))
            _state.value.favoritePlayers - name
        else _state.value.favoritePlayers + name
        prefs.edit { putString("favoritePlayers", MctierJson.encodeToString(ListSerializer(String.serializer()), list)) }
        _state.update { it.copy(favoritePlayers = list) }
    }

    private fun loadFavoritePlayers(): List<String> = runCatching {
        prefs.getString("favoritePlayers", null)?.let { MctierJson.decodeFromString(ListSerializer(String.serializer()), it) }
    }.getOrNull().orEmpty()

    // ==================== 房间工具：待办 + 倒计时 ====================
    /** 提交并广播待办列表（后写覆盖），全队同步 */
    private fun commitTodos(list: List<TodoItem>) {
        saveTodos(list)
        _state.update { it.copy(todos = list) }
        // 多人协同：把最新待办列表通过 P2P 聊天通道广播给同大厅成员（含桌面端），实现实时同步。
        // 用 MctierWireJson(encodeDefaults=true) 保证 done/assignee/ts 等默认值字段也被序列化，桌面端才能完整解析。
        val client = chatClient ?: return
        runCatching {
            val json = MctierWireJson.encodeToString(ListSerializer(TodoItem.serializer()), list)
            client.sendTodo(_state.value.settings.playerName, json)
        }
    }

    fun addTodo(text: String) {
        if (text.isBlank()) return
        val item = TodoItem(
            id = "todo-${_state.value.playerId}-${System.currentTimeMillis()}",
            text = text.trim(),
            creator = _state.value.settings.playerName,
            ts = System.currentTimeMillis(),
        )
        commitTodos(_state.value.todos + item)
    }

    fun toggleTodo(id: String) {
        commitTodos(_state.value.todos.map { if (it.id == id) it.copy(done = !it.done) else it })
    }

    fun removeTodo(id: String) {
        commitTodos(_state.value.todos.filterNot { it.id == id })
    }

    fun clearDoneTodos() {
        commitTodos(_state.value.todos.filterNot { it.done })
    }

    // ==================== 房间工具：共享剪贴板 ====================
    // ==================== 邀请 Deep Link ====================
    /** 解析 deep link 并预填加入信息（仅填表，不自动连接） */
    fun applyDeepLink(name: String, pwd: String, serverNode: String? = null, signalingServer: String? = null) {
        if (name.isBlank()) return
        _state.update {
            it.copy(
                pendingJoin = top.pmh13.mctier.data.DeepLinkJoin(
                    name.trim(),
                    pwd,
                    serverNode?.trim()?.takeIf { value -> value.isNotEmpty() },
                    signalingServer?.trim()?.takeIf { value -> value.isNotEmpty() },
                )
            )
        }
    }

    /** 消费预填加入信息（UI 填好后调用，避免重复预填） */
    fun consumePendingJoin() {
        _state.update { it.copy(pendingJoin = null) }
    }

    // ==================== 房间工具：共享白板 ====================
    // ==================== 数据统计（纯本地） ====================
    private fun bucketOf(ts: Long): Int {
        val h = java.util.Calendar.getInstance().apply { timeInMillis = ts }.get(java.util.Calendar.HOUR_OF_DAY)
        return when { h < 6 -> 0; h < 12 -> 1; h < 18 -> 2; else -> 3 }
    }

    private fun statsStartSession() {
        val now = System.currentTimeMillis()
        prefs.edit {
            if (prefs.getLong("stats_firstUse", 0L) == 0L) putLong("stats_firstUse", now)
            putInt("stats_joinCount", prefs.getInt("stats_joinCount", 0) + 1)
            val b = bucketOf(now)
            putInt("stats_bucket_$b", prefs.getInt("stats_bucket_$b", 0) + 1)
            putLong("stats_sessionStart", now)
        }
    }

    private fun statsEndSession(isHost: Boolean) {
        val start = prefs.getLong("stats_sessionStart", 0L)
        if (start <= 0L) return
        val now = System.currentTimeMillis()
        val dur = now - start
        prefs.edit {
            if (dur > 0) {
                putLong("stats_total", prefs.getLong("stats_total", 0L) + dur)
                if (dur > prefs.getLong("stats_maxSession", 0L)) putLong("stats_maxSession", dur)
            }
            if (isHost) putInt("stats_hostCount", prefs.getInt("stats_hostCount", 0) + 1)
            else putInt("stats_memberCount", prefs.getInt("stats_memberCount", 0) + 1)
            putLong("stats_lastOnline", now)
            putLong("stats_sessionStart", 0L)
        }
        // 记录一场开黑（时长 >= 30 秒才算有效，最多保留 50 场）
        if (dur >= 30000) {
            val rec = top.pmh13.mctier.data.SessionRecord(start, dur, isHost)
            val list = (listOf(rec) + getSessions()).take(50)
            runCatching {
                prefs.edit { putString("stats_sessions", MctierJson.encodeToString(ListSerializer(top.pmh13.mctier.data.SessionRecord.serializer()), list)) }
            }
        }
    }

    /** 读取开黑记录（最新在前） */
    fun getSessions(): List<top.pmh13.mctier.data.SessionRecord> = runCatching {
        val raw = prefs.getString("stats_sessions", null) ?: return emptyList()
        MctierJson.decodeFromString(ListSerializer(top.pmh13.mctier.data.SessionRecord.serializer()), raw)
    }.getOrNull().orEmpty()

    fun getStats(): top.pmh13.mctier.data.LocalStats {
        val total = prefs.getLong("stats_total", 0L)
        val joinCount = prefs.getInt("stats_joinCount", 0)
        val firstUse = prefs.getLong("stats_firstUse", 0L)
        val buckets = (0..3).map { prefs.getInt("stats_bucket_$it", 0) }
        var mostBucket = -1; var maxB = 0
        buckets.forEachIndexed { i, v -> if (v > maxB) { maxB = v; mostBucket = i } }
        val partners = _state.value.recentPlayers.sortedByDescending { it.count }
        val usedDays = if (firstUse > 0) maxOf(1, Math.ceil((System.currentTimeMillis() - firstUse) / 86400000.0).toInt()) else 0
        return top.pmh13.mctier.data.LocalStats(
            totalOnlineMs = total,
            joinCount = joinCount,
            hostCount = prefs.getInt("stats_hostCount", 0),
            memberCount = prefs.getInt("stats_memberCount", 0),
            maxSessionMs = prefs.getLong("stats_maxSession", 0L),
            avgSessionMs = if (joinCount > 0) total / joinCount else 0L,
            firstUseTs = firstUse,
            lastOnlineTs = prefs.getLong("stats_lastOnline", 0L),
            usedDays = usedDays,
            buckets = buckets,
            mostActiveBucket = mostBucket,
            partners = partners,
            uniquePartners = partners.size,
            hasData = joinCount > 0 || total > 0 || partners.isNotEmpty(),
        )
    }

    fun clearStats() {
        prefs.edit {
            remove("stats_total"); remove("stats_joinCount"); remove("stats_hostCount")
            remove("stats_memberCount"); remove("stats_maxSession"); remove("stats_firstUse")
            remove("stats_lastOnline"); remove("stats_sessionStart")
            remove("stats_sessions")
            (0..3).forEach { remove("stats_bucket_$it") }
        }
        clearRecentPlayers()
    }

    private var countdownJob: kotlinx.coroutines.Job? = null
    fun startCountdown(seconds: Int) {
        if (seconds <= 0) return
        countdownJob?.cancel()
        _state.update { it.copy(countdownRemaining = seconds, countdownRunning = true) }
        countdownJob = scope.launch {
            var remain = seconds
            while (remain > 0 && _state.value.countdownRunning) {
                kotlinx.coroutines.delay(1000)
                remain -= 1
                _state.update { it.copy(countdownRemaining = remain) }
            }
            if (remain <= 0) {
                _state.update { it.copy(countdownRunning = false) }
                playBeeps()
            }
        }
    }

    fun stopCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _state.update { it.copy(countdownRunning = false, countdownRemaining = 0) }
    }

    private fun playBeeps() {
        ioScope.launch {
            runCatching {
                val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 100)
                repeat(3) {
                    tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 250)
                    kotlinx.coroutines.delay(400)
                }
                kotlinx.coroutines.delay(300)
                tone.release()
            }
        }
    }

    private fun loadTodos(): List<TodoItem> = runCatching {
        prefs.getString("todos", null)?.let { MctierJson.decodeFromString(ListSerializer(TodoItem.serializer()), it) }
    }.getOrNull().orEmpty()

    private fun saveTodos(list: List<TodoItem>) {
        prefs.edit { putString("todos", MctierJson.encodeToString(ListSerializer(TodoItem.serializer()), list)) }
    }

    private fun defaultEmojiCategories() = listOf(
        EmojiCategory("recent", "最近", true),
        EmojiCategory("builtin", "内置", true),
        EmojiCategory("custom", "自定义", true),
    )

    private fun loadEmojiCategories(): List<EmojiCategory> {
        val custom = runCatching {
            prefs.getString(EmojiCategoriesKey, null)?.let { MctierJson.decodeFromString(ListSerializer(EmojiCategory.serializer()), it) }
        }.getOrNull().orEmpty().filterNot { it.id in setOf("recent", "builtin", "custom") }
        return defaultEmojiCategories() + custom
    }

    private fun loadEmojiItems(): List<CustomEmojiItem> = runCatching {
        prefs.getString(EmojiItemsKey, null)?.let { MctierJson.decodeFromString(ListSerializer(CustomEmojiItem.serializer()), it) }
    }.getOrNull().orEmpty().filter {
        it.categoryId != "builtin" && java.io.File(context.filesDir, "emoji-library-v1/${it.fileName}").isFile
    }

    private fun loadRecentEmojiIds(): List<String> = runCatching {
        prefs.getString(RecentEmojiKey, null)?.let { MctierJson.decodeFromString(ListSerializer(String.serializer()), it) }
    }.getOrNull().orEmpty().take(32)

    private fun saveEmojiState(categories: List<EmojiCategory> = _state.value.emojiCategories, items: List<CustomEmojiItem> = _state.value.customEmojiItems, recent: List<String> = _state.value.recentEmojiIds) {
        prefs.edit {
            putString(EmojiCategoriesKey, MctierJson.encodeToString(ListSerializer(EmojiCategory.serializer()), categories.filterNot { it.builtin }))
            putString(EmojiItemsKey, MctierJson.encodeToString(ListSerializer(CustomEmojiItem.serializer()), items.filterNot { it.categoryId == "builtin" }))
            putString(RecentEmojiKey, MctierJson.encodeToString(ListSerializer(String.serializer()), recent.take(32)))
        }
    }

    fun createEmojiCategory(name: String): Boolean {
        val clean = name.trim().take(20)
        if (clean.isBlank() || _state.value.emojiCategories.any { it.name.equals(clean, true) }) return false
        val categories = _state.value.emojiCategories + EmojiCategory("category-${UUID.randomUUID()}", clean)
        _state.update { it.copy(emojiCategories = categories) }
        saveEmojiState(categories = categories)
        return true
    }

    fun renameEmojiCategory(id: String, name: String): Boolean {
        val clean = name.trim().take(20)
        val current = _state.value
        if (clean.isBlank() || current.emojiCategories.none { it.id == id && !it.builtin } || current.emojiCategories.any { it.id != id && it.name.equals(clean, true) }) return false
        val categories = current.emojiCategories.map { if (it.id == id) it.copy(name = clean) else it }
        _state.update { it.copy(emojiCategories = categories) }
        saveEmojiState(categories = categories)
        return true
    }

    fun deleteEmojiCategory(id: String): Boolean {
        val current = _state.value
        if (current.emojiCategories.none { it.id == id && !it.builtin }) return false
        val categories = current.emojiCategories.filterNot { it.id == id }
        val items = current.customEmojiItems.map { if (it.categoryId == id) it.copy(categoryId = "custom") else it }
        _state.update { it.copy(emojiCategories = categories, customEmojiItems = items) }
        saveEmojiState(categories = categories, items = items)
        return true
    }

    fun updateCustomEmoji(id: String, name: String, categoryId: String): Boolean {
        val current = _state.value
        val items = updatedCustomEmojiItems(current.customEmojiItems, current.emojiCategories, id, name, categoryId) ?: return false
        _state.update { it.copy(customEmojiItems = items) }
        saveEmojiState(items = items)
        return true
    }

    fun deleteCustomEmoji(id: String): Boolean {
        val current = _state.value
        val target = current.customEmojiItems.firstOrNull { it.id == id && it.categoryId != "builtin" } ?: return false
        val resourceRemoved = runCatching {
            val root = java.io.File(context.filesDir, "emoji-library-v1").canonicalFile
            val resource = java.io.File(root, target.fileName).canonicalFile
            resource.parentFile == root && (!resource.exists() || resource.delete())
        }.getOrDefault(false)
        if (!resourceRemoved) return false
        val result = removedCustomEmojiReferences(current.customEmojiItems, current.recentEmojiIds, id) ?: return false
        _state.update { it.copy(customEmojiItems = result.items, recentEmojiIds = result.recentIds) }
        saveEmojiState(items = result.items, recent = result.recentIds)
        return true
    }

    fun importEmojiUris(uris: List<Uri>, categoryId: String = "custom", onResult: (Int, Int) -> Unit = { _, _ -> }) {
        ioScope.launch {
            val directory = java.io.File(context.filesDir, "emoji-library-v1").apply { mkdirs() }
            val items = _state.value.customEmojiItems.toMutableList()
            var customCount = items.count { it.categoryId != "builtin" }
            var imported = 0
            uris.forEach { uri ->
                if (customCount >= 300) return@forEach
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { input -> readLimited(input, 2 * 1024 * 1024) } ?: return@runCatching
                    if (bytes.isEmpty() || bytes.size > 2 * 1024 * 1024) return@runCatching
                    val mime = sniffChatImageMime(bytes) ?: return@runCatching
                    val id = "emoji-${UUID.randomUUID()}"
                    val fileName = "$id.${imageExtension(mime)}"
                    java.io.File(directory, fileName).writeBytes(bytes)
                    items += CustomEmojiItem(id, categoryId, fileName, mime, fileName, System.currentTimeMillis())
                    customCount += 1
                    imported += 1
                }
            }
            val result = items.sortedByDescending { it.createdAt }
            withContext(Dispatchers.Main) {
                _state.update { it.copy(customEmojiItems = result) }
                saveEmojiState(items = result)
                onResult(imported, uris.size - imported)
            }
        }
    }

    fun addChatImageAsEmoji(imageData: String, categoryId: String = "custom", onResult: (Boolean) -> Unit = {}) {
        ioScope.launch {
            val added = runCatching {
                val bytes = Base64.decode(imageData.substringAfter("base64,", imageData), Base64.DEFAULT)
                if (bytes.isEmpty() || bytes.size > 2 * 1024 * 1024 || _state.value.customEmojiItems.count { it.categoryId != "builtin" } >= 300) return@runCatching false
                val mime = sniffChatImageMime(bytes) ?: return@runCatching false
                val id = "emoji-${UUID.randomUUID()}"
                val fileName = "$id.${imageExtension(mime)}"
                java.io.File(context.filesDir, "emoji-library-v1").apply { mkdirs() }.resolve(fileName).writeBytes(bytes)
                val items = listOf(CustomEmojiItem(id, categoryId, fileName, mime, fileName, System.currentTimeMillis())) + _state.value.customEmojiItems
                withContext(Dispatchers.Main) { _state.update { it.copy(customEmojiItems = items) }; saveEmojiState(items = items) }
                true
            }.getOrDefault(false)
            withContext(Dispatchers.Main) { onResult(added) }
        }
    }

    fun addChatAttachmentAsEmoji(message: ChatMessage, categoryId: String = "custom", onResult: (Boolean) -> Unit = {}) {
        val meta = message.attachment ?: run { onResult(false); return }
        if (top.pmh13.mctier.data.chatAttachmentKind(meta) != "image") { onResult(false); return }
        fetchChatAttachment(message) { file ->
            if (file == null) { onResult(false); return@fetchChatAttachment }
            ioScope.launch {
                val added = runCatching {
                    val bytes = file.inputStream().use { readLimited(it, ChatImageMaxBytes) }
                    if (bytes.isEmpty() || bytes.size > ChatImageMaxBytes || _state.value.customEmojiItems.count { it.categoryId != "builtin" } >= 300) return@runCatching false
                    val mime = sniffChatImageMime(bytes) ?: return@runCatching false
                    val id = "emoji-${UUID.randomUUID()}"
                    val fileName = "$id.${imageExtension(mime)}"
                    java.io.File(context.filesDir, "emoji-library-v1").apply { mkdirs() }.resolve(fileName).writeBytes(bytes)
                    val items = listOf(CustomEmojiItem(id, categoryId, meta.name.take(80), mime, fileName, System.currentTimeMillis())) + _state.value.customEmojiItems
                    withContext(Dispatchers.Main) { _state.update { it.copy(customEmojiItems = items) }; saveEmojiState(items = items) }
                    true
                }.getOrDefault(false)
                withContext(Dispatchers.Main) { onResult(added) }
            }
        }
    }

    fun sendEmoji(item: CustomEmojiItem, recipientId: String? = null, onResult: (Boolean) -> Unit = {}) {
        ioScope.launch {
            val sent = if (item.categoryId == "builtin") {
                // Send only a known bundled ID through the existing encrypted text channel.
                builtinEmojiFile(item.id) != null && sendChat(BuiltinEmojiMessage.encode(item.id), recipientId)
            } else {
                val bytes = runCatching { java.io.File(context.filesDir, "emoji-library-v1/${item.fileName}").readBytes() }.getOrNull()
                bytes != null && sendImageBytes(bytes, recipientId, "[表情]")
            }
            if (!sent) {
                withContext(Dispatchers.Main) { onResult(false) }
                return@launch
            }
            val recent = listOf(item.id) + _state.value.recentEmojiIds.filterNot { it == item.id }
            withContext(Dispatchers.Main) {
                _state.update { it.copy(recentEmojiIds = recent.take(32)) }
                saveEmojiState(recent = recent)
                onResult(true)
            }
        }
    }

    fun ensureBuiltinEmoji() = syncBuiltinEmoji()

    fun builtinEmojiFile(id: String): java.io.File? {
        if (runCatching { BuiltinEmojiMessage.encode(id) }.isFailure) return null
        val item = builtinEmojiIndex[id] ?: return null
        return java.io.File(context.filesDir, "emoji-library-v3/${item.fileName}")
    }

    fun retryBuiltinEmojiSync() = syncBuiltinEmoji()

    fun saveBuiltinEmojiToGallery(id: String, onResult: (Boolean) -> Unit) {
        ioScope.launch {
            val encoded = runCatching {
                val file = builtinEmojiFile(id) ?: return@runCatching null
                val bytes = file.inputStream().use { readLimited(it, ChatImageMaxBytes) }
                if (bytes.size > ChatImageMaxBytes || sniffChatImageMime(bytes) != "image/gif") return@runCatching null
                "data:image/gif;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            }.getOrNull()
            withContext(Dispatchers.Main) { saveChatImageToGallery(encoded, onResult) }
        }
    }

    private fun syncBuiltinEmoji() {
        if (builtinEmojiSyncJob?.isActive == true) return
        _state.update { it.copy(emojiBuiltinSyncing = true, emojiBuiltinError = null, emojiBuiltinDownloaded = 0, emojiBuiltinTotal = 0) }
        builtinEmojiSyncJob = ioScope.launch {
            runCatching { builtinEmojiCache.sync { downloaded, total ->
                _state.update { it.copy(emojiBuiltinDownloaded = downloaded, emojiBuiltinTotal = total) }
            } }
                .onSuccess { builtin ->
                    builtinEmojiIndex = builtin.associateBy { it.id }
                    withContext(Dispatchers.Main) {
                        _state.update { current ->
                            current.copy(
                                customEmojiItems = builtin + current.customEmojiItems.filterNot { it.categoryId == "builtin" },
                                emojiBuiltinSyncing = false,
                                emojiBuiltinError = null,
                            )
                        }
                    }
                }
                .onFailure { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    Log.w(TAG, "Built-in emoji extraction failed", error)
                    val available = builtinEmojiCache.cachedItems()
                    builtinEmojiIndex = available.associateBy { it.id }
                    withContext(Dispatchers.Main) {
                        _state.update {
                            it.copy(
                                customEmojiItems = available + it.customEmojiItems.filterNot { emoji -> emoji.categoryId == "builtin" },
                                emojiBuiltinSyncing = false,
                                emojiBuiltinError = error.message ?: "内置表情解压失败",
                            )
                        }
                    }
                }
        }
    }

    private fun defaultDevicePlayerName(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val name = when {
            model.isBlank() -> manufacturer
            manufacturer.isBlank() -> model
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }.trim()
        return normalizePlayerName(name.ifBlank { UserSettings().playerName })
    }

    private fun storedPlayerNameOrDeviceName(): String {
        val saved = prefs.getString("playerName", null)?.trim()
        val oldDefault = UserSettings().playerName
        return if (saved.isNullOrBlank() || saved == oldDefault || saved == "Android 玩家") {
            defaultDevicePlayerName()
        } else {
            normalizePlayerName(saved)
        }
    }

    private fun loadSettings(): UserSettings = UserSettings(
        playerName = storedPlayerNameOrDeviceName(),
        avatarData = prefs.getString("avatarData", null),
        fileShareDownloadTreeUri = prefs.getString("fileShareDownloadTreeUri", null).orEmpty(),
        preferredServer = prefs.getString("preferredServer", null)
            ?.takeUnless { it == RemovedQingyunNode }
            ?: UserSettings().preferredServer,
        signalingServer = prefs.getString("signalingServer", null) ?: UserSettings().signalingServer,
        preferredVirtualIpHost = prefs.getInt("preferredVirtualIpHost", 0).takeIf { it in 1..254 },
        useDomain = prefs.getBoolean("useDomain", false),
        virtualDomain = prefs.getString("virtualDomain", null).orEmpty(),
        autoLobbyEnabled = prefs.getBoolean("autoLobbyEnabled", false),
        autoLobbyName = prefs.getString("autoLobbyName", null).orEmpty(),
        autoLobbyPassword = readSecurePreference(SecureAutoLobbyPasswordKey, LegacyAutoLobbyPasswordKey).orEmpty(),
        enableExitNode = prefs.getBoolean("enableExitNode", false),
        enableAsExitNode = prefs.getBoolean("enableAsExitNode", false),
        proxyCidrs = prefs.getString("proxyCidrs", null).orEmpty(),
        exitNodes = prefs.getString("exitNodes", null).orEmpty(),
        mtu = prefs.getInt("mtu", 1420),
        latencyFirst = prefs.getBoolean("latencyFirst", true),
        multiThread = prefs.getBoolean("multiThread", true),
        useSmoltcp = prefs.getBoolean("useSmoltcp", false),
        enableUdpFec = prefs.getBoolean("enableUdpFec", false),
        allowUpnp = prefs.getBoolean("allowUpnp", false),
        enableKcpProxy = prefs.getBoolean("enableKcpProxy", false),
        enableQuicProxy = prefs.getBoolean("enableQuicProxy", false),
        disableP2p = prefs.getBoolean("disableP2p", false),
        disableUdpHolePunching = prefs.getBoolean("disableUdpHolePunching", false),
        relayAllPeerRpc = prefs.getBoolean("relayAllPeerRpc", false),
        compressionZstd = prefs.getBoolean("compressionZstd", false),
        privateMode = prefs.getBoolean("privateMode", false),
        lobbyUseGlobalConfig = prefs.getBoolean("lobbyUseGlobalConfig", true),
        customSoundMsg = prefs.getString("customSoundMsg", null).orEmpty(),
        customSoundJoin = prefs.getString("customSoundJoin", null).orEmpty(),
        customSoundLeave = prefs.getString("customSoundLeave", null).orEmpty(),
        soundMuted = prefs.getBoolean("soundMuted", false),
        soundMutedMsg = prefs.getBoolean("soundMutedMsg", prefs.getBoolean("soundMuted", false)),
        soundMutedJoin = prefs.getBoolean("soundMutedJoin", prefs.getBoolean("soundMuted", false)),
        soundMutedLeave = prefs.getBoolean("soundMutedLeave", prefs.getBoolean("soundMuted", false)),
        soundVolume = prefs.getFloat("soundVolume", 1.0f),
        dndEnabled = prefs.getBoolean("dndEnabled", false),
        dndStartMinutes = prefs.getInt("dndStartMinutes", 22 * 60),
        dndEndMinutes = prefs.getInt("dndEndMinutes", 8 * 60),
        themeMode = prefs.getString("themeMode", null) ?: "dark",
        themePrimary = prefs.getString("themePrimary", null).orEmpty(),
        language = prefs.getString("language", null).orEmpty(),
        danmakuEnabled = prefs.getBoolean("danmakuEnabled", true),
        danmakuFontSize = prefs.getInt("danmakuFontSize", 20),
        danmakuSpeed = prefs.getInt("danmakuSpeed", 130),
        danmakuOpacity = prefs.getFloat("danmakuOpacity", 0.9f),
        danmakuTracks = prefs.getInt("danmakuTracks", 4),
        danmakuColor = prefs.getString("danmakuColor", null) ?: "#FFFFFF",
        voicePreset = prefs.getString("voicePreset", null) ?: "none",
    )
}

/** 解析弹幕颜色字符串（如 #FFFFFF），失败回退为白色 */
private fun parseDanmakuColor(s: String): Int =
    runCatching { android.graphics.Color.parseColor(s) }.getOrDefault(android.graphics.Color.WHITE)
