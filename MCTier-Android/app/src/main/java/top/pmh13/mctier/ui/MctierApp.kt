package top.pmh13.mctier.ui
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.rounded.Videocam

import top.pmh13.mctier.network.ScreenShareQuality
import top.pmh13.mctier.data.BuiltinEmojiMessage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Intent
import android.net.Uri
import android.media.MediaPlayer
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.security.SecureRandom
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import top.pmh13.mctier.R
import top.pmh13.mctier.data.PeerPreference
import top.pmh13.mctier.data.sortPrivatePeers
import top.pmh13.mctier.data.notificationUnreadCount
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.NotificationsOff
import top.pmh13.mctier.network.LobbyInviteCodec
import top.pmh13.mctier.network.LobbyInviteData
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.HomeRepairService
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import top.pmh13.mctier.MctierRepository
import top.pmh13.mctier.MctierUiState
import top.pmh13.mctier.RecallChatResult
import top.pmh13.mctier.data.AppConnectionState
import top.pmh13.mctier.data.AppClientVersion
import top.pmh13.mctier.data.AvailableUpdate
import top.pmh13.mctier.data.BuiltinNodes
import top.pmh13.mctier.data.ChatMessage
import top.pmh13.mctier.data.ChatAttachmentMeta
import top.pmh13.mctier.data.ChatMaxAttachmentBytes
import top.pmh13.mctier.data.chatAttachmentKind
import top.pmh13.mctier.data.CustomEmojiItem
import top.pmh13.mctier.data.EmojiCategory
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import top.pmh13.mctier.data.CommunityNodeMaxOfflineSecs
import top.pmh13.mctier.data.RemoteFileInfo
import top.pmh13.mctier.data.RemoteShareEntry
import top.pmh13.mctier.data.ScreenShareInfo
import top.pmh13.mctier.data.SharedFolder
import top.pmh13.mctier.data.UserSettings
import top.pmh13.mctier.network.UpdateChecker

// —— 主题调色板：用 mutableStateOf 支持的顶层 var，组合内读取后随主题切换实时重组 ——
internal var GrassGreen by mutableStateOf(Color(0xFF52C41A))
internal var GrassGreenDark by mutableStateOf(Color(0xFF3C9A12))
internal var OnAccent by mutableStateOf(Color.Black)
internal var ChatSendFill by mutableStateOf(Color(0xFF327D1C))
internal var AccentText by mutableStateOf(Color(0xFF86DD5F))
internal var DirtBrown by mutableStateOf(Color(0xFFB07C46))
internal var DirtBrownDeep by mutableStateOf(Color(0xFF8C5A2B))
internal val DangerRed = Color(0xFFE5484D)
internal var PageBgTop by mutableStateOf(Color(0xFF1C1C2A))
internal var PageBg by mutableStateOf(Color(0xFF121220))
internal var Panel by mutableStateOf(Color(0xFF20202F))
internal var PanelHigh by mutableStateOf(Color(0xFF2B2B40))
internal var Hairline by mutableStateOf(Color(0x1FFFFFFF))
/** 主文本/图标颜色：深色主题=白，浅色主题=近黑（取代原先硬编码的 Color.White） */
internal var TextPrimary by mutableStateOf(Color(0xFFFFFFFF))

private fun foregroundOn(fill: Color) = Color(foregroundArgb(fill.toArgb()))
private fun readableAccent(accent: Color, surfaces: List<Color>) =
    Color(readableAccentArgb(accent.toArgb(), surfaces.map { it.toArgb() }))

// —— 界面语言：顶层 var，切换后所有读取 L(...) 的组合实时重组 ——
internal var appLang by mutableStateOf("zh")

private const val ChatRecallWindowMs = 2 * 60 * 1000L

private fun fuzzyChatMatch(value: String, query: String): Boolean {
    val haystack = value.lowercase()
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return false
    if (haystack.contains(needle)) return true
    var index = 0
    haystack.forEach { if (index < needle.length && it == needle[index]) index += 1 }
    return index == needle.length
}

@Composable
private fun rememberAnimatedImageLoader(): ImageLoader {
    val context = LocalContext.current
    return remember(context) {
        ImageLoader.Builder(context).components {
            if (android.os.Build.VERSION.SDK_INT >= 28) add(AnimatedImageDecoder.Factory()) else add(GifDecoder.Factory())
        }.build()
    }
}

/** 双语取词：根据当前语言返回中文或英文 */
internal fun L(zh: String, en: String): String = if (appLang == "en") en else zh

/** 应用语言设置（""=跟随系统，匹配不到回退中文） */
fun applyAppLanguage(lang: String) {
    appLang = when (lang) {
        "en" -> "en"
        "zh" -> "zh"
        else -> if (java.util.Locale.getDefault().language.lowercase().startsWith("zh")) "zh" else "en"
    }
}

/** 解析主色十六进制（空=默认绿） */
private fun parseAccent(hex: String): Color =
    if (hex.isBlank()) Color(0xFF52C41A)
    else runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFF52C41A))

/** 把主色调暗一档，用于渐变/按下态 */
private fun darken(c: Color, f: Float = 0.78f): Color =
    Color(c.red * f, c.green * f, c.blue * f, c.alpha)

/**
 * 应用主题：实时改写全局调色板 var，所有组合中的颜色随之重组。
 * @param mode "light" 或 "dark"
 * @param primaryHex 自定义主色十六进制（空=默认绿）
 */
fun applyAppTheme(mode: String, primaryHex: String) {
    val accent = parseAccent(primaryHex).copy(alpha = 1f)
    GrassGreen = accent
    GrassGreenDark = darken(accent)
    if (mode == "light") {
        PageBgTop = Color(0xFFF7F8FC)
        PageBg = Color(0xFFEDEFF5)
        Panel = Color(0xFFFFFFFF)
        PanelHigh = Color(0xFFE9ECF3)
        Hairline = Color(0x14000000)
        TextPrimary = Color(0xFF1A1B22)
        DirtBrown = Color(0xFF9A6A38)
        DirtBrownDeep = Color(0xFF7C5226)
    } else {
        PageBgTop = Color(0xFF1C1C2A)
        PageBg = Color(0xFF121220)
        Panel = Color(0xFF20202F)
        PanelHigh = Color(0xFF2B2B40)
        Hairline = Color(0x1FFFFFFF)
        TextPrimary = Color(0xFFFFFFFF)
        DirtBrown = Color(0xFFB07C46)
        DirtBrownDeep = Color(0xFF8C5A2B)
    }
    OnAccent = foregroundOn(accent)
    // Send keeps a white icon; darken bright custom accents instead of tinting the icon black.
    ChatSendFill = readableAccent(accent, listOf(Color.White))
    AccentText = readableAccent(accent, listOf(Panel, PanelHigh, PageBg, PageBgTop))
}

@Composable
fun MctierApp(repository: MctierRepository, onConsentGranted: () -> Unit = {}) {
    val state by repository.state.collectAsState()
    val consentCtx = androidx.compose.ui.platform.LocalContext.current
    var agreed by remember { mutableStateOf(ConsentStore.isAgreed(consentCtx)) }
    val versionStage = startupVersionStage(state.versionError != null, state.startupUpdateChecked, state.updateAvailable != null)
    var quarkBlocking by remember { mutableStateOf(true) }
    var showQuarkSupport by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // An external invite launches the activity and leaves a pending join form. Do not
    // connect to the separately saved auto-join lobby in the same startup pass.
    LaunchedEffect(agreed) {
        if (agreed && state.pendingJoin == null) repository.maybeAutoJoin()
    }
    // 主题：根据设置实时应用（深/浅色 + 自定义主色），切换即重组整个界面
    LaunchedEffect(state.settings.themeMode, state.settings.themePrimary) {
        applyAppTheme(state.settings.themeMode, state.settings.themePrimary)
    }
    // 语言：根据设置实时应用，切换即重组整个界面
    LaunchedEffect(state.settings.language) {
        applyAppLanguage(state.settings.language)
    }
    var booting by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(1300); booting = false }
    val accent = AccentText
    val isLight = state.settings.themeMode == "light"
    val scheme = if (isLight) lightColorScheme(
        primary = accent, onPrimary = foregroundOn(accent), secondary = DirtBrown,
        primaryContainer = PanelHigh, onPrimaryContainer = TextPrimary,
        secondaryContainer = PanelHigh, onSecondaryContainer = TextPrimary,
        surfaceContainer = Panel, surfaceContainerHigh = PanelHigh,
        surfaceContainerLow = Panel, surfaceContainerLowest = PageBg, surfaceContainerHighest = PanelHigh,
        surfaceDim = PageBg, surfaceBright = Panel, surfaceTint = accent,
        onSecondary = foregroundOn(DirtBrown),
        background = PageBg, surface = Panel, surfaceVariant = PanelHigh,
        onBackground = TextPrimary, onSurface = TextPrimary,
        onSurfaceVariant = TextPrimary.copy(alpha = 0.7f), error = DangerRed,
    ) else darkColorScheme(
        primary = accent, onPrimary = foregroundOn(accent), secondary = DirtBrown,
        primaryContainer = PanelHigh, onPrimaryContainer = TextPrimary,
        secondaryContainer = PanelHigh, onSecondaryContainer = TextPrimary,
        surfaceContainer = Panel, surfaceContainerHigh = PanelHigh,
        surfaceContainerLow = Panel, surfaceContainerLowest = PageBg, surfaceContainerHighest = PanelHigh,
        surfaceDim = PageBg, surfaceBright = Panel, surfaceTint = accent,
        onSecondary = foregroundOn(DirtBrown),
        background = PageBg, surface = Panel, surfaceVariant = PanelHigh,
        onBackground = TextPrimary, onSurface = TextPrimary,
        onSurfaceVariant = TextPrimary.copy(alpha = 0.7f), error = DangerRed,
    )
    MaterialTheme(
        colorScheme = scheme,
    ) {
        if (!agreed) {
            // 首次启动：必须同意隐私政策与用户协议方可使用；不同意则退出
            ConsentScreen(
                onAgree = {
                    ConsentStore.setAgreed(consentCtx, true)
                    agreed = true
                    onConsentGranted()
                },
                onDisagree = {
                    (consentCtx as? android.app.Activity)?.finishAffinity()
                },
            )
            return@MaterialTheme
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(PageBgTop, PageBg))),
        ) {
            AnimatedContent(
                targetState = state.state == AppConnectionState.InLobby && state.lobby != null,
                transitionSpec = {
                    val dur = 320
                    (fadeIn(animationSpec = androidx.compose.animation.core.tween(dur)) +
                        androidx.compose.animation.scaleIn(initialScale = 0.96f, animationSpec = androidx.compose.animation.core.tween(dur)) +
                        androidx.compose.animation.slideInHorizontally(animationSpec = androidx.compose.animation.core.tween(dur)) { if (targetState) it / 8 else -it / 8 }) togetherWith
                        fadeOut(animationSpec = androidx.compose.animation.core.tween(220))
                },
                label = "mctier-root",
            ) { inLobby ->
                if (inLobby) LobbyScreen(state, repository) else HomeScreen(state, repository, onQuarkSupport = { showQuarkSupport = true })
            }
            if (state.showOnboarding && !booting && !quarkBlocking && !showQuarkSupport && versionStage == StartupVersionStage.Ready) OnboardingDialog { repository.dismissOnboarding() }
            // 启动加载动画（淡出）
            androidx.compose.animation.AnimatedVisibility(
                visible = booting,
                enter = fadeIn(),
                exit = fadeOut(),
            ) { SplashScreen() }
            StartupPrompts(
                state, repository, booting, showQuarkSupport,
                onSupportChange = { showQuarkSupport = it },
                onBlockingChange = { quarkBlocking = it },
            )
            // 远程控制（电脑控制本机手机）：请求弹窗 + 被控横幅
            RemoteControlGate(state, repository)
            // 高风险功能一次性同意门控宿主
            FeatureGateHost()
        }
    }
}

/** One host for startup prompts, also preempting an already-open sponsor panel on server rejection. */
@Composable
internal fun StartupPrompts(
    state: MctierUiState,
    repository: MctierRepository,
    booting: Boolean,
    showQuarkSupport: Boolean,
    onSupportChange: (Boolean) -> Unit,
    onBlockingChange: (Boolean) -> Unit,
) {
    val versionStage = startupVersionStage(state.versionError != null, state.startupUpdateChecked, state.updateAvailable != null)
    QuarkStartupPrompt(
        blocked = showQuarkSupport || booting || versionStage != StartupVersionStage.Ready,
        onBlockingChange = onBlockingChange,
        onSupport = { onSupportChange(true) },
    )
    if (showQuarkSupport && versionStage == StartupVersionStage.Ready) QuarkSupportDialog { onSupportChange(false) }
    // 版本过低（信令服务器要求）：强制更新，阻断使用
    state.versionError?.let { VersionErrorDialog(it, repository) }
    // Gitee 检测到新版本：可选更新提示（无强制更新弹窗时才显示）
    if (versionStage == StartupVersionStage.Optional) {
        state.updateAvailable?.let { UpdateAvailableDialog(it, repository) }
    }
}

@Composable
private fun RemoteControlGate(state: MctierUiState, repository: MctierRepository) {
    val ctx = LocalContext.current
    val req = state.remoteControlRequest
    // MediaProjection 授权回调：拿到授权后真正接受控制
    val projectionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data != null) {
            repository.acceptRemoteControl(result.data!!)
        } else {
            android.widget.Toast.makeText(ctx, L("已取消：未授予屏幕录制权限", "Cancelled: screen capture permission not granted"), android.widget.Toast.LENGTH_SHORT).show()
            repository.rejectRemoteControl()
        }
    }

    // 收到控制请求：弹窗确认
    if (req != null) {
        AlertDialog(
            onDismissRequest = { repository.rejectRemoteControl() },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    if (top.pmh13.mctier.service.ScreenRecordingService.state.value.phase != "idle") {
                        android.widget.Toast.makeText(ctx, L("请先停止屏幕录制，再接受远程控制", "Stop recording before accepting remote control"), android.widget.Toast.LENGTH_LONG).show()
                        return@TextButton
                    }
                    // 需先开启无障碍服务才能注入触摸
                    if (!top.pmh13.mctier.service.MctierAccessibilityService.isEnabledInSettings(ctx)) {
                        android.widget.Toast.makeText(ctx, L("请先开启 MCTier 无障碍服务以允许远程操作", "Please enable MCTier accessibility service first"), android.widget.Toast.LENGTH_LONG).show()
                        runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        return@TextButton
                    }
                    // 暂存请求并请求 MediaProjection 授权
                    if (repository.beginAcceptRemoteControl() != null) {
                        val mpm = ctx.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
                        projectionLauncher.launch(mpm.createScreenCaptureIntent())
                    }
                }) { Text(L("接受", "Accept"), color = GrassGreen, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { repository.rejectRemoteControl() }) {
                    Text(L("拒绝", "Reject"), color = TextPrimary.copy(alpha = 0.7f))
                }
            },
            title = { Text(L("远程控制请求", "Remote Control Request"), color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    L(
                        "「${req.fromName}」请求远程控制你的手机。\n\n· 用途：接受后对方可实时看到你的屏幕画面，并对你的手机进行点击/滑动等操作，需开启无障碍权限与屏幕录制权限。\n· 你的控制权：控制期间顶部会显示横幅，你可随时点「停止」结束，或关闭无障碍/录屏权限立即终止。\n· 风险提示：请仅在你信任的人之间使用，避免在屏幕上展示银行、验证码、隐私等敏感信息。\n· 禁止用途：严禁用于偷窥、窃取信息、非法控制等行为，否则相关责任由控制方承担并可能触犯法律。\n\n确认要接受吗？",
                        "\"${req.fromName}\" requests to remotely control your phone.\n\n- Purpose: they will see your screen in real time and can tap/swipe on your phone; accessibility and screen-capture permissions are required.\n- Your control: a banner stays on top during the session; tap \"Stop\" anytime, or revoke accessibility/capture permission to end it immediately.\n- Risk: use only with people you trust; avoid showing bank info, verification codes or private data on screen.\n- Prohibited: spying, stealing information or unauthorized control are strictly forbidden and may violate the law.\n\nAccept?",
                    ),
                    color = TextPrimary.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 19.sp,
                )
            },
            containerColor = PanelHigh,
        )
    }

    // 正在被控制：顶部横幅 + 停止按钮
    val activeBy = state.remoteControlActiveBy
    if (activeBy != null) {
        Box(
            Modifier.fillMaxWidth().statusBarsPadding().padding(10.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).background(DangerRed.copy(alpha = 0.92f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(L("正在被「$activeBy」远程控制", "Being controlled by \"$activeBy\""), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.25f))
                        .clickable { repository.stopRemoteControl() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) { Text(L("停止", "Stop"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }

    // 本机正在远程控制对方设备：全屏查看器（渲染对方屏幕 + 触摸操作）
    val controllingPeer = state.remoteControllingPeer
    if (controllingPeer != null) {
        RemoteControlControllerView(repository, controllingPeer)
    }
}

@Composable
private fun RcToolBtn(icon: ImageVector, desc: String, active: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.padding(horizontal = 3.dp).size(34.dp).clip(RoundedCornerShape(8.dp))
            .background(if (active) GrassGreen.copy(alpha = 0.28f) else PanelHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = if (active) GrassGreen else TextPrimary.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun RemoteControlControllerView(repository: MctierRepository, peerName: String) {
    val controller = repository.remoteControl
    val ctx = LocalContext.current
    var track by remember { mutableStateOf<VideoTrack?>(null) }
    val boundTrack = remember(controller) { arrayOfNulls<VideoTrack>(1) }
    var frameRendered by remember(controller) { mutableStateOf(false) }
    var frameW by remember { mutableStateOf(0) }
    var frameH by remember { mutableStateOf(0) }
    var viewW by remember { mutableStateOf(1) }
    var viewH by remember { mutableStateOf(1) }
    var rightClick by remember { mutableStateOf(false) }
    var showKeyboard by remember { mutableStateOf(false) }
    var kbText by remember { mutableStateOf("") }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    DisposableEffect(controller) {
        controller?.onControllerVideoTrack = { t -> mainHandler.post { track = t } }
        onDispose { controller?.onControllerVideoTrack = null }
    }

    // 沉浸式全屏 + 根据对方屏幕宽高比自动选择横屏/竖屏，最大化利用屏幕
    val activity = ctx as? android.app.Activity
    DisposableEffect(activity) {
        val original = activity?.requestedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val win = activity?.window
        val insetsController = win?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) }
        insetsController?.let {
            it.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            activity?.requestedOrientation = original
            insetsController?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }
    // 对方屏幕为横向(宽>高)则本机横屏，否则竖屏；分辨率到达后再决定
    LaunchedEffect(frameW, frameH) {
        if (frameW > 0 && frameH > 0) {
            activity?.requestedOrientation = if (frameW > frameH)
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
    }

    fun sendRaw(json: String) {
        repository.remoteControl?.sendInput(json)
    }
    fun sendEvent(kind: String, xPx: Float, yPx: Float) {
        val fw = if (frameW > 0) frameW.toFloat() else viewW.toFloat()
        val fh = if (frameH > 0) frameH.toFloat() else viewH.toFloat()
        val scale = minOf(viewW / fw, viewH / fh)
        val contentW = fw * scale
        val contentH = fh * scale
        val offX = (viewW - contentW) / 2f
        val offY = (viewH - contentH) / 2f
        val nx = ((xPx - offX) / contentW).coerceIn(0f, 1f)
        val ny = ((yPx - offY) / contentH).coerceIn(0f, 1f)
        // 右键模式：本次按下/抬起用 button=2（电脑→右键，手机→长按），抬起后自动复位
        val btn = if (rightClick) 2 else 0
        val json = "[{\"kind\":\"$kind\",\"button\":$btn,\"x\":$nx,\"y\":$ny}]"
        sendRaw(json)
        if (kind == "up" && rightClick) rightClick = false
    }
    fun jsonEscape(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")

    Box(Modifier.fillMaxSize().background(Color.Black).zIndex(50f)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().background(Panel).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.SettingsRemote, null, tint = GrassGreen, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(L("控制「$peerName」", "Controlling \"$peerName\""), color = TextPrimary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                // 工具栏：键盘 / 右键 / 返回 / 主页 / 最近
                RcToolBtn(Icons.Rounded.Edit, L("键盘", "Keyboard"), active = showKeyboard) { showKeyboard = !showKeyboard }
                RcToolBtn(Icons.Rounded.Mouse, L("右键", "Right-click"), active = rightClick) { rightClick = !rightClick }
                RcToolBtn(Icons.Rounded.Home, L("主页", "Home")) { sendRaw("[{\"kind\":\"key\",\"key\":\"home\"}]") }
                RcToolBtn(Icons.Rounded.Apps, L("最近", "Recents")) { sendRaw("[{\"kind\":\"key\",\"key\":\"recents\"}]") }
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(DangerRed)
                        .clickable { repository.stopRemoteControl() }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) { Text(L("结束", "End"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            }
            // 软键盘输入行：输入文本即时发送到被控端聚焦的输入框
            if (showKeyboard) {
                Row(
                    Modifier.fillMaxWidth().background(PanelHigh).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = kbText,
                        onValueChange = { new ->
                            // 追加的字符立即作为 text 发送；退格作为 backspace 键
                            if (new.length > kbText.length) {
                                val added = new.substring(kbText.length)
                                sendRaw("[{\"kind\":\"text\",\"text\":\"${jsonEscape(added)}\"}]")
                            } else if (new.length < kbText.length) {
                                repeat(kbText.length - new.length) { sendRaw("[{\"kind\":\"keyup\",\"code\":8}]") }
                            }
                            kbText = new
                        },
                        placeholder = { Text(L("在此输入，实时发送到对方", "Type here, sent live"), fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = fieldColors(),
                    )
                    Spacer(Modifier.width(6.dp))
                    // 退格按钮：向被控端发送 Backspace，而不是提交/回车。
                    RcToolBtn(Icons.AutoMirrored.Rounded.ArrowBack, L("退格", "Backspace")) {
                        sendRaw("[{\"kind\":\"key\",\"key\":\"backspace\"}]")
                    }
                }
            }
            Box(
                Modifier.fillMaxWidth().weight(1f).background(Color.Black)
                    .onSizeChanged { viewW = it.width.coerceAtLeast(1); viewH = it.height.coerceAtLeast(1) }
                    .pointerInteropFilter { ev ->
                        when (ev.actionMasked) {
                            android.view.MotionEvent.ACTION_DOWN -> sendEvent("down", ev.x, ev.y)
                            android.view.MotionEvent.ACTION_MOVE -> sendEvent("move", ev.x, ev.y)
                            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> sendEvent("up", ev.x, ev.y)
                        }
                        true
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (controller != null) {
                    AndroidView(
                        factory = { c ->
                            SurfaceViewRenderer(c).apply {
                                init(controller.eglBase.eglBaseContext, object : RendererCommon.RendererEvents {
                                    override fun onFirstFrameRendered() { mainHandler.post { frameRendered = true } }
                                    override fun onFrameResolutionChanged(w: Int, h: Int, rotation: Int) {
                                        mainHandler.post {
                                            if (rotation % 180 == 0) { frameW = w; frameH = h } else { frameW = h; frameH = w }
                                        }
                                    }
                                })
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                                setEnableHardwareScaler(true)
                            }
                        },
                        update = { view ->
                            if (boundTrack[0] !== track) {
                                boundTrack[0]?.let { it.removeSink(view) }
                                boundTrack[0] = track
                                track?.addSink(view)
                            }
                        },
                        // The AndroidView owns the EGL renderer. A DisposableEffect
                        // keyed by mutable renderer state can release the newly
                        // created renderer during its first recomposition.
                        onRelease = { view ->
                            boundTrack[0]?.let { it.removeSink(view) }
                            boundTrack[0] = null
                            view.release()
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (!frameRendered) {
                    Text(L("等待对方接受并共享屏幕…", "Waiting for the other side to accept and share..."), color = TextPrimary.copy(alpha = 0.5f))
                }
            }
        }
    }
}

@Composable
private fun VersionErrorDialog(alert: top.pmh13.mctier.data.VersionAlert, repository: MctierRepository) {
    var progress by remember { mutableIntStateOf(-1) }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { /* 强制更新，不可关闭 */ },
        containerColor = Panel,
        title = { Text(L("需要更新 MCTier", "Update Required"), color = DangerRed, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(L("当前客户端版本过低，已被服务器拒绝。请更新到最新版后再创建或加入大厅。", "Your client version is too old and was rejected by the server. Please update before creating or joining a lobby."), color = TextPrimary.copy(alpha = 0.85f), fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Text(L("当前版本：", "Current: ") + alert.current, color = TextPrimary.copy(alpha = 0.7f), fontSize = 12.sp)
                Text(L("最低要求：", "Minimum: ") + alert.minimum, color = GrassGreen, fontSize = 12.sp)
                if (progress in 0..100) {
                    Spacer(Modifier.height(10.dp))
                    Text(L("下载中 ", "Downloading ") + "$progress%", color = GrassGreen, fontSize = 13.sp)
                }
                if (err != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(L("更新失败：", "Update failed: ") + err, color = DangerRed, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = progress !in 0..100,
                onClick = {
                    err = null
                    repository.openUpdateWebsite(onError = { err = it })
                },
            ) { Text(L("前往官网下载", "Open download website"), color = GrassGreen, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            // 组网已在收到 version-too-old 时断开（handleSignal 里调了 leaveLobby），
            // 所以关掉弹窗不等于放行——服务器才是权威，旧版本再次尝试仍会被拒。
            // 但必须留一条退出路径：否则用户在更新之前连设置页都进不去
            // （例如想改用自建信令服务器），只能强杀应用。
            TextButton(
                enabled = progress !in 0..100,
                onClick = { repository.clearVersionError() },
            ) { Text(L("稍后处理", "Later"), color = TextPrimary.copy(alpha = 0.6f)) }
        },
    )
}

@Composable
private fun UpdateAvailableDialog(update: AvailableUpdate, repository: MctierRepository) {
    var progress by remember { mutableIntStateOf(-1) }
    var err by remember { mutableStateOf<String?>(null) }
    val releaseNotes = update.releaseNotes.ifEmpty {
        listOf(L("该版本未提供更新日志，请前往官网查看详情。", "No release notes were provided for this version. Visit the website for details."))
    }
    AlertDialog(
        onDismissRequest = { repository.dismissUpdateAvailable() },
        containerColor = Panel,
        title = { Text(L("发现新版本 v", "New version v") + update.version, color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(L("检测到 MCTier 有新版本，建议更新以获得最新功能与互通修复。", "A new version of MCTier is available. Update for the latest features and fixes."), color = TextPrimary.copy(alpha = 0.85f), fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Text(L("更新内容", "What's New"), color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                releaseNotes.forEach { note ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                        Text("•", color = GrassGreen, fontSize = 13.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(note, color = TextPrimary.copy(alpha = 0.78f), fontSize = 12.sp, modifier = Modifier.weight(1f))
                    }
                }
                if (progress in 0..100) {
                    Spacer(Modifier.height(10.dp))
                    Text(L("下载中 ", "Downloading ") + "$progress%", color = GrassGreen, fontSize = 13.sp)
                }
                if (err != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(L("更新失败：", "Update failed: ") + err, color = DangerRed, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = progress !in 0..100,
                onClick = {
                    err = null
                    repository.openUpdateWebsite(onError = { err = it })
                },
            ) { Text(L("前往官网下载", "Open download website"), color = GrassGreen, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(enabled = progress !in 0..100, onClick = { repository.dismissUpdateAvailable() }) { Text(L("稍后", "Later"), color = TextPrimary.copy(alpha = 0.6f)) }
        },
    )
}

@Composable
private fun SplashScreen() {
    val scale = remember { androidx.compose.animation.core.Animatable(0.7f) }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, animationSpec = androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(PageBgTop, PageBg))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painterResource(R.drawable.mctier_logo), "MCTier",
                modifier = Modifier.size(96.dp).graphicsLayer(scaleX = scale.value, scaleY = scale.value),
            )
            Spacer(Modifier.height(18.dp))
            Text("MCTier", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text(L("虚拟局域网通用联机工具", "Universal VLAN Gaming Tool"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.55f))
            Spacer(Modifier.height(28.dp))
            CircularProgressIndicator(color = GrassGreen, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun OnboardingDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.WifiTethering, null, tint = GrassGreen)
                Spacer(Modifier.width(8.dp))
                Text(L("欢迎使用 MCTier", "Welcome to MCTier"), color = TextPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OnboardStep("1", L("填写大厅名称与密码，点创建/加入，即可与电脑端好友组网联机", "Enter a lobby name and password, then create/join to play with desktop friends"))
                OnboardStep("2", L("首次需授予 VPN 与麦克风权限，否则无法组网与语音", "Grant VPN and microphone permissions on first use, or networking and voice will not work"))
                OnboardStep("3", L("进入大厅后可语音、聊天、共享文件；房主可在设置里管理成员", "In a lobby you can talk, chat and share files; the host can manage members in settings"))
                OnboardStep("4", L("大厅名称、密码需与电脑端完全一致才能互通", "Lobby name and password must exactly match the desktop side"))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(L("开始使用", "Get Started"), color = GrassGreen) } },
    )
}

@Composable
private fun OnboardStep(num: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(22.dp).clip(CircleShape).background(GrassGreen.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) { Text(num, fontSize = 12.sp, color = GrassGreen, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.85f))
    }
}

// ============================ 首页 ============================
@Composable
private fun HomeScreen(state: MctierUiState, repository: MctierRepository, onQuarkSupport: () -> Unit) {
    var lobbyName by remember { mutableStateOf(state.settings.autoLobbyName) }
    var password by remember { mutableStateOf(state.settings.autoLobbyPassword) }
    var manualPassword by remember { mutableStateOf(false) }
    // 从公开广场选择大厅时同步到的房主节点（手动改大厅名会清空，避免误用）
    var joinNodeOverride by remember { mutableStateOf<String?>(null) }
    var joinSignalingOverride by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showPlaza by remember { mutableStateOf(false) }
    var showFavorites by remember { mutableStateOf(false) }
    var showRecent by remember { mutableStateOf(false) }
    val connecting = state.state == AppConnectionState.Connecting
    var mode by remember { mutableStateOf("create") } // create / join，对齐桌面端模式切换
    val ctx = LocalContext.current

    // 邀请 deep link：收到预填信息后自动填入并切到加入模式（仅填表，不自动连接）
    LaunchedEffect(state.pendingJoin) {
        state.pendingJoin?.let { pj ->
            lobbyName = pj.name
            password = pj.pwd
            manualPassword = false
            joinNodeOverride = pj.serverNode
            joinSignalingOverride = pj.signalingServer
            mode = "join"
            repository.consumePendingJoin()
        }
    }

    // 扫码加入：扫描其他端展示的大厅二维码，解析后自动填入并切到加入模式
    val scanLauncher = rememberLauncherForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { result ->
        val contents = result.contents
        if (contents != null) {
            val invite = LobbyInviteCodec.parse(contents)
            val ok = invite != null
            invite?.let { repository.applyDeepLink(it.name, it.password, it.serverNode, it.signalingServer) }
            if (ok) mode = "join"
            android.widget.Toast.makeText(ctx, if (ok) L("已扫码识别大厅信息", "Lobby info recognized from QR") else L("二维码不是有效的大厅信息", "QR code is not a valid lobby"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    fun launchScan() {
        scanLauncher.launch(
            com.journeyapps.barcodescanner.ScanOptions().apply {
                setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
                setPrompt(L("将二维码放入框内扫描加入大厅", "Place the QR code in the frame to join"))
                setBeepEnabled(false)
                setOrientationLocked(true)
                setCaptureActivity(top.pmh13.mctier.PortraitCaptureActivity::class.java)
            },
        )
    }

    val clipboard = LocalClipboardManager.current
    LaunchedEffect(Unit) {
        if (lobbyName.isBlank()) {
            val text = runCatching { clipboard.getText()?.text }.getOrNull().orEmpty()
            if (text.isNotBlank()) {
                LobbyInviteCodec.parse(text)?.let { invite ->
                    if (invite.name.length >= 4) {
                        lobbyName = invite.name
                        password = invite.password
                        manualPassword = false
                        joinNodeOverride = invite.serverNode
                        joinSignalingOverride = invite.signalingServer
                    }
                }
            }
        }
    }

    // 切换到"加入大厅"分页时自动读取一次剪贴板大厅信息
    LaunchedEffect(mode) {
        if (mode == "join") {
            val text = runCatching { clipboard.getText()?.text }.getOrNull().orEmpty()
            LobbyInviteCodec.parse(text)?.let { invite ->
                lobbyName = invite.name
                password = invite.password
                manualPassword = false
                joinNodeOverride = invite.serverNode
                joinSignalingOverride = invite.signalingServer
            }
        }
    }

    if (showPlaza) PublicPlazaDialog(state, repository, onFill = { n, p, node -> lobbyName = n; password = p; joinNodeOverride = node.ifBlank { null }; joinSignalingOverride = null }, onDismiss = { showPlaza = false })
    if (showFavorites) FavoritesDialog(state, repository, lobbyName, password, joinNodeOverride ?: state.settings.preferredServer, joinSignalingOverride ?: state.settings.signalingServer, onFill = { n, p, node, signal -> lobbyName = n; password = p; manualPassword = false; joinNodeOverride = node; joinSignalingOverride = signal }, onDismiss = { showFavorites = false })
    if (showRecent) RecentDialog(state, repository, onFill = { n, p, node, signal -> lobbyName = n; password = p; manualPassword = false; joinNodeOverride = node; joinSignalingOverride = signal }, onDismiss = { showRecent = false })

    if (showSettings) {
        BackHandler { showSettings = false }
        SettingsScreen(state, repository) { showSettings = false }
        return
    }

    Scaffold(containerColor = Color.Transparent) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { Spacer(Modifier.height(8.dp)) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.mctier_logo),
                        contentDescription = "MCTier",
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("MCTier", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text(L("虚拟局域网通用联机工具", "Universal VLAN Gaming Tool"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.55f))
                    }
                    CircleIconButton(Icons.Rounded.QrCodeScanner, L("扫码加入大厅", "Scan to join lobby")) { launchScan() }
                    Spacer(Modifier.width(8.dp))
                    CircleIconButton(Icons.Rounded.Settings, L("设置", "Settings")) { showSettings = true }
                }
            }
            item {
                SectionCard {
                    // 标题（随模式变化，对齐桌面端）
                    Text(if (mode == "create") L("创建大厅", "Create Lobby") else L("加入大厅", "Join Lobby"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(12.dp))
                    // 创建 / 加入 模式切换
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HomeLobbyModeButton(L("创建大厅", "Create"), mode == "create", Icons.Rounded.Add, Modifier.weight(1f)) { mode = "create"; joinNodeOverride = null; joinSignalingOverride = null }
                        QuarkSupportEntry(onQuarkSupport)
                        HomeLobbyModeButton(L("加入大厅", "Join"), mode == "join", Icons.AutoMirrored.Rounded.Login, Modifier.weight(1f)) { mode = "join" }
                    }
                    Spacer(Modifier.height(14.dp))
                    // 操作按钮行：常用 / 最近 / 广场 / 随机或识别（对齐桌面端 lobby-action-bar）
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HomeActionButton(L("常用", "Favorites"), Icons.Rounded.Star, Modifier.weight(1f), tint = Color(0xFFFFD24A)) { showFavorites = true }
                        HomeActionButton(L("最近", "Recent"), Icons.Rounded.History, Modifier.weight(1f)) { showRecent = true }
                        HomeActionButton(L("广场", "Plaza"), Icons.Rounded.Public, Modifier.weight(1f)) { showPlaza = true }
                        if (mode == "create") {
                            HomeActionButton(L("随机", "Random"), Icons.Rounded.Casino, Modifier.weight(1f)) {
                                lobbyName = randomLobbyName()
                                password = randomPassword()
                                manualPassword = false
                                joinNodeOverride = null
                                joinSignalingOverride = null
                                android.widget.Toast.makeText(ctx, L("已随机生成大厅名称和密码", "Random lobby name and password generated"), android.widget.Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            HomeActionButton(L("\u8bc6\u522b", "Detect"), Icons.Rounded.QrCodeScanner, Modifier.weight(1f)) {
                                val text = runCatching { clipboard.getText()?.text }.getOrNull().orEmpty()
                                val invite = LobbyInviteCodec.parse(text)
                                if (invite != null) {
                                    lobbyName = invite.name
                                    password = invite.password
                                    manualPassword = false
                                    joinNodeOverride = invite.serverNode
                                    joinSignalingOverride = invite.signalingServer
                                    android.widget.Toast.makeText(ctx, L("\u5df2\u8bc6\u522b\u526a\u8d34\u677f\u5927\u5385\u4fe1\u606f", "Lobby info detected from clipboard"), android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    android.widget.Toast.makeText(ctx, L("\u526a\u8d34\u677f\u6ca1\u6709\u8bc6\u522b\u5230\u5927\u5385\u4fe1\u606f", "No lobby info found in clipboard"), android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    MctierField(lobbyName, { lobbyName = it; joinNodeOverride = null; joinSignalingOverride = null }, L("大厅名称（4-32位）", "Lobby Name (4-32 chars)"), enabled = !connecting)
                    Spacer(Modifier.height(12.dp))
                    MctierField(password, { password = it; manualPassword = true }, L("留空为无密码大厅，或输入8-32位密码", "Leave blank for no password, or enter 8-32 characters"), enabled = !connecting, isPassword = true, protectedPassword = !manualPassword)
                    Spacer(Modifier.height(12.dp))
                    MctierField(state.settings.playerName, {
                        val name = it.replace(Regex("\\s+"), "")
                        if (name.length <= 8) repository.updateSettings(state.settings.copy(playerName = name))
                    }, L("玩家名称（最多8字）", "Player Name (max 8)"), enabled = !connecting)
                    Spacer(Modifier.height(12.dp))
                    NodeSelector(
                        state,
                        repository,
                        enabled = !connecting,
                        overrideNode = joinNodeOverride,
                        onManualSelect = { joinNodeOverride = null; joinSignalingOverride = null },
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        L(
                            if (joinNodeOverride != null) "此节点仅用于本次加入，不会修改默认节点" else "双方需选同一节点",
                            if (joinNodeOverride != null) "Used for this join only; your default node is unchanged" else "Both must pick the same node",
                        ),
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = TextPrimary.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    )
                    Spacer(Modifier.height(18.dp))
                    PrimaryButton(
                        text = if (connecting) L("正在组网…", "Connecting…") else if (mode == "create") L("创建大厅", "Create Lobby") else L("加入大厅", "Join Lobby"),
                        enabled = isValidLobbyName(lobbyName) && isValidLobbyPassword(password) && !connecting && state.versionError == null,
                    ) { repository.createOrJoinLobby(lobbyName, password, joinNodeOverride, joinSignalingOverride, entryMode = mode) }
                    if (state.state == AppConnectionState.Error && !state.error.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        LobbyEntryError(state.error.orEmpty())
                    }
                }
            }
            item {
                Text(
                    "MCTier Android v$AppClientVersion",
                    fontSize = 11.sp,
                    color = TextPrimary.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
internal fun LobbyEntryError(message: String) {
    Text(message, color = DangerRed, fontSize = 14.sp,
        modifier = Modifier.fillMaxWidth().testTag("lobby-entry-error"))
}

@Composable
private fun StatusCard(state: MctierUiState) {
    val (label, color) = when (state.state) {
        AppConnectionState.Idle -> L("未连接", "Disconnected") to TextPrimary.copy(alpha = 0.6f)
        AppConnectionState.Connecting -> L("正在组网…", "Connecting...") to DirtBrown
        AppConnectionState.InLobby -> L("已在大厅", "In Lobby") to GrassGreen
        AppConnectionState.Error -> L("连接失败", "Connection failed") to DangerRed
    }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(label, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text(state.error ?: state.settings.signalingServer, fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PublicPlazaDialog(state: MctierUiState, repository: MctierRepository, onFill: (String, String, String) -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { repository.fetchPublicLobbies() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(L("公开广场", "Public Plaza"), color = TextPrimary, modifier = Modifier.weight(1f))
                IconButton(onClick = { repository.fetchPublicLobbies() }) { Icon(Icons.Rounded.Refresh, L("刷新", "Refresh"), tint = GrassGreen) }
            }
        },
        text = {
            Box(Modifier.heightIn(min = 120.dp, max = 380.dp)) {
                when {
                    state.publicLoading -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = GrassGreen) }
                    state.publicLobbies.isEmpty() -> Text(L("暂无公开大厅", "No public lobbies"), color = TextPrimary.copy(alpha = 0.5f))
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.publicLobbies, key = { it.lobbyName + it.hostName }) { lobby ->
                            PublicLobbyCard(lobby) {
                                onFill(lobby.lobbyName, "", lobby.serverNode)
                                onDismiss()
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(L("关闭", "Close"), color = GrassGreen) } },
    )
}

@Composable
internal fun PublicLobbyCard(lobby: top.pmh13.mctier.data.PublicLobbyWire, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelHigh)
            .clickable(onClick = onSelect).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(lobby.lobbyName, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(L("房主 ", "Host ") + "${lobby.hostName} · ${lobby.playerCount}${lobby.maxPlayers?.let { "/$it" } ?: ""} " + L("人", "players"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.5f))
            if (lobby.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(lobby.description.trim(), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.75f))
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(L("填入", "Fill"), color = GrassGreen, fontSize = 13.sp)
    }
}

@Composable
private fun FavoritesDialog(state: MctierUiState, repository: MctierRepository, currentName: String, currentPassword: String, currentServerNode: String, currentSignalingServer: String, onFill: (String, String, String?, String?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text(L("收藏大厅", "Saved Lobbies"), color = TextPrimary) },
        text = {
            Column {
                // 无密码大厅也要能收藏：这里此前额外要求密码非空，导致「留空创建无密码大厅」
                // 之后收藏入口直接不显示（issue #42）。收藏项以「名称 + 密码」为键，
                // 空密码不影响去重。
                if (currentName.isNotBlank()) {
                    TextButton(onClick = { repository.addFavorite(currentName, currentPassword, serverNode = currentServerNode, signalingServer = currentSignalingServer) }) {
                        Icon(Icons.Rounded.StarBorder, null, tint = GrassGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(L("收藏当前填写的大厅", "Save current lobby"), color = GrassGreen)
                    }
                }
                Box(Modifier.heightIn(min = 80.dp, max = 360.dp)) {
                    if (state.favorites.isEmpty()) Text(L("还没有收藏", "No favorites yet"), color = TextPrimary.copy(alpha = 0.5f))
                    else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val sortedFavs = state.favorites.sortedWith(compareByDescending<top.pmh13.mctier.data.FavoriteLobby> { it.lastUsedAt })
                        items(sortedFavs, key = { it.name + it.password }) { fav ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelHigh)
                                    .clickable { repository.touchFavorite(fav.name, fav.password); onFill(fav.name, fav.password, fav.serverNode, fav.signalingServer); onDismiss() }.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Star, null, tint = DirtBrown, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(fav.name, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (fav.useCount > 0) Text(L("使用 ${fav.useCount} 次", "Used ${fav.useCount}x"), fontSize = 10.sp, color = TextPrimary.copy(alpha = 0.4f))
                                }
                                IconButton(onClick = { repository.removeFavorite(fav.name, fav.password) }) {
                                    Icon(Icons.Rounded.Close, L("移除", "Remove"), tint = DangerRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(L("关闭", "Close"), color = GrassGreen) } },
    )
}

@Composable
private fun RecentDialog(state: MctierUiState, repository: MctierRepository, onFill: (String, String, String?, String?) -> Unit, onDismiss: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (tab == 0) L("最近大厅", "Recent Lobbies") else L("最近玩家", "Recent Players"), color = TextPrimary, modifier = Modifier.weight(1f))
                TextButton(onClick = { if (tab == 0) repository.clearRecentLobbies() else repository.clearRecentPlayers() }) { Text(L("清空", "Clear"), color = DangerRed) }
            }
        },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToggleChip(L("大厅", "Lobby"), tab == 0, Icons.Rounded.History, Modifier.weight(1f)) { tab = 0 }
                    ToggleChip(L("玩家", "Player"), tab == 1, Icons.Rounded.Group, Modifier.weight(1f)) { tab = 1 }
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.heightIn(min = 80.dp, max = 340.dp)) {
                    if (tab == 0) {
                        if (state.recentLobbies.isEmpty()) Text(L("暂无最近大厅", "No recent lobbies"), color = TextPrimary.copy(alpha = 0.5f))
                        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.recentLobbies, key = { it.name + it.password }) { r ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelHigh)
                                        .clickable { onFill(r.name, r.password, r.serverNode, r.signalingServer); onDismiss() }.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(r.name, color = TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(L("填入", "Fill"), color = GrassGreen, fontSize = 13.sp)
                                }
                            }
                        }
                    } else {
                        if (state.recentPlayers.isEmpty()) Text(L("暂无最近玩家", "No recent players"), color = TextPrimary.copy(alpha = 0.5f))
                        else {
                            val sorted = state.recentPlayers.sortedByDescending { state.favoritePlayers.contains(it.name) }
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(sorted, key = { it.name }) { p ->
                                val fav = state.favoritePlayers.contains(p.name)
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelHigh).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                        if (fav) L("取消收藏", "Unfavorite") else L("收藏队友", "Favorite"),
                                        tint = if (fav) Color(0xFFFFD24A) else TextPrimary.copy(alpha = 0.4f),
                                        modifier = Modifier.size(20.dp).clickable { repository.toggleFavoritePlayer(p.name) },
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(p.name, color = TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(L("共 ${p.count} 次", "${p.count} times"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.5f))
                                }
                            }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(L("关闭", "Close"), color = GrassGreen) } },
    )
}

// ============================ 大厅 ============================
private data class TabItem(val label: String, val icon: ImageVector)

@Composable
private fun LobbyScreen(state: MctierUiState, repository: MctierRepository) {
    // 与桌面端 MiniWindow 一致：大厅主视图常驻，聊天/文件/屏幕/设置由底部动作按钮打开为覆盖视图
    val ctx = LocalContext.current
    var currentView by remember { mutableStateOf("lobby") }
    var showTools by remember { mutableStateOf(false) }
    // 游戏联机工具：状态上提到大厅级，统一收纳进「房间工具 - 联机」中，避免堆在拥挤的大厅卡片头部
    var showWorlds by remember { mutableStateOf(false) }
    var showQuickConnect by remember { mutableStateOf(false) }
    var showDiagnostic by remember { mutableStateOf(false) }
    var hudOn by remember { mutableStateOf(GameHudOverlay.enabled) }
    var showMicPermissionHelp by remember { mutableStateOf(false) }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showMicPermissionHelp = false
            top.pmh13.mctier.service.VoiceForegroundService.start(ctx)
            repository.toggleMic()
            android.widget.Toast.makeText(ctx, L("麦克风权限已授予，语音已开启", "Microphone permission granted; voice is on"), android.widget.Toast.LENGTH_SHORT).show()
        } else {
            showMicPermissionHelp = true
            android.widget.Toast.makeText(ctx, L("麦克风权限仍未授予，请按提示重新检测或打开应用权限设置", "Microphone permission is still denied. Check again or open app permissions"), android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val toggleMicWithPermission = {
        if (state.micEnabled) {
            repository.toggleMic()
        } else {
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                ctx,
                android.Manifest.permission.RECORD_AUDIO,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (granted) {
                top.pmh13.mctier.service.VoiceForegroundService.start(ctx)
                repository.toggleMic()
            } else {
                micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    if (showMicPermissionHelp) {
        AlertDialog(
            onDismissRequest = { showMicPermissionHelp = false },
            containerColor = Panel,
            title = { Text(L("需要麦克风权限", "Microphone permission required"), color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    L(
                        "如果是不小心点了拒绝，可以重新申请。若系统不再弹出授权窗口，请前往 MCTier 的应用权限页，将麦克风权限改为允许，再返回重试。",
                        "You can request the permission again. If Android no longer shows the prompt, open MCTier's app permissions, allow microphone access, then return and retry.",
                    ),
                    color = TextPrimary.copy(alpha = 0.82f),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                        ctx,
                        android.Manifest.permission.RECORD_AUDIO,
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        showMicPermissionHelp = false
                        top.pmh13.mctier.service.VoiceForegroundService.start(ctx)
                        if (!state.micEnabled) repository.toggleMic()
                        android.widget.Toast.makeText(ctx, L("已检测到麦克风权限，语音已开启", "Microphone permission detected; voice is on"), android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        var currentContext: android.content.Context = ctx
                        var activity: android.app.Activity? = null
                        while (currentContext is android.content.ContextWrapper) {
                            if (currentContext is android.app.Activity) {
                                activity = currentContext
                                break
                            }
                            currentContext = currentContext.baseContext
                        }
                        val canRequestAgain = activity != null && androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(
                            activity,
                            android.Manifest.permission.RECORD_AUDIO,
                        )
                        if (canRequestAgain) {
                            micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                        } else {
                            val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:" + ctx.packageName)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { ctx.startActivity(intent) }
                            android.widget.Toast.makeText(ctx, L("系统已记住拒绝，请在权限页允许麦克风；返回后再点“重新检测权限”", "Android remembered the denial. Allow microphone access, return, then check again"), android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }) {
                    Text(L("重新检测权限", "Check permission again"), color = GrassGreen, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${ctx.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { ctx.startActivity(intent) }
                }) {
                    Text(L("打开应用权限设置", "Open app permissions"), color = TextPrimary.copy(alpha = 0.78f))
                }
            },
        )
    }

    // 游戏内 HUD：开启时显示悬浮层。说话状态高频刷新（实时绿点），延迟探测开销大单独低频，
    // 仅展示队友（不含自己）。透明度跟随用户设置。
    LaunchedEffect(hudOn) {
        if (!hudOn) { GameHudOverlay.hide(); return@LaunchedEffect }
        GameHudOverlay.applyOpacity(repository.state.value.settings.hudOpacity)
        GameHudOverlay.scale = repository.state.value.settings.hudScale.coerceIn(0.6f, 1.8f)
        GameHudOverlay.show(ctx)
        // Share the lobby's measurements instead of launching another probe loop.
        while (isActive) {
            val st = repository.state.value
            val rows = st.players.filter { it.id != st.playerId }.map { p ->
                val latency = st.playerLatencies[p.id]?.takeIf { it >= 0 }?.toLong()
                GameHudOverlay.HudRow(p.name, latency, p.speaking, false)
            }
            GameHudOverlay.update(rows)
            kotlinx.coroutines.delay(350)
        }
    }
    // 退出大厅（本组件离开组合）时自动关闭 HUD 浮层，并置为关闭状态
    DisposableEffect(Unit) {
        onDispose {
            GameHudOverlay.hide()
            GameHudOverlay.enabled = false
        }
    }

    if (showTools) RoomToolsDialog(
        state, repository,
        onOpenWorlds = { showTools = false; showWorlds = true },
        onOpenQuickConnect = { showTools = false; showQuickConnect = true },
        onOpenDiagnostic = { showTools = false; showDiagnostic = true },
        hudOn = hudOn,
        onToggleHud = {
            if (!hudOn && !GameHudOverlay.hasPermission(ctx)) {
                android.widget.Toast.makeText(ctx, L("请先授予悬浮窗权限", "Please grant overlay permission first"), android.widget.Toast.LENGTH_SHORT).show()
                runCatching { ctx.startActivity(GameHudOverlay.requestPermissionIntent(ctx)) }
            } else {
                hudOn = !hudOn
                GameHudOverlay.enabled = hudOn
            }
        },
        onDismiss = { showTools = false },
    )
    if (showWorlds) MinecraftWorldsDialog(repository) { showWorlds = false }
    if (showQuickConnect) GameQuickConnectDialog(state) { showQuickConnect = false }
    if (showDiagnostic) ConnectionDiagnosticDialog(state) { showDiagnostic = false }
    // 返回键：在子视图时返回大厅（对齐桌面端 ESC 返回上一页）
    BackHandler(enabled = currentView != "lobby") { currentView = "lobby" }
    // 未读消息标记：不在聊天界面时收到新消息则标红
    val hasUnread = notificationUnreadCount(state.unreadChatMessages, state.peerPreferences, state.players.map { it.id }) > 0

    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
        AnimatedContent(
            targetState = currentView,
            transitionSpec = {
                val dur = 300
                val forward = targetState != "lobby" // 进入子页 = 前进，返回大厅 = 后退
                (fadeIn(animationSpec = androidx.compose.animation.core.tween(dur)) +
                    androidx.compose.animation.slideInHorizontally(animationSpec = androidx.compose.animation.core.tween(dur)) { if (forward) it / 3 else -it / 3 }) togetherWith
                    (fadeOut(animationSpec = androidx.compose.animation.core.tween(dur)) +
                        androidx.compose.animation.slideOutHorizontally(animationSpec = androidx.compose.animation.core.tween(dur)) { if (forward) -it / 3 else it / 3 })
            },
            label = "lobby-view",
        ) { view ->
            when (view) {
                "chat" -> LobbySubView(L("聊天室", "Chat"), onClose = { currentView = "lobby" }) { ChatTab(state, repository) }
                "files" -> LobbySubView(L("文件共享", "File Sharing"), onClose = { currentView = "lobby" }) { FilesTab(state, repository) }
                "screen" -> LobbySubView(L("屏幕共享", "Screen Sharing"), onClose = { currentView = "lobby" }) { ScreenTab(state, repository) }
                "settings" -> LobbySubView(L("大厅动态设置", "Lobby Settings"), onClose = { currentView = "lobby" }) {
                    LobbyDynamicConfigView(state, repository, onClose = { currentView = "lobby" })
                }
                else -> LobbyMainView(
                    state, repository,
                    hasUnread = hasUnread,
                    onTools = { showTools = true },
                    onSettings = { currentView = "settings" },
                    onToggleMic = toggleMicWithPermission,
                    onOpen = { currentView = it },
                )
            }
        }
        // 断线重连提示条(顶部)
        androidx.compose.animation.AnimatedVisibility(
            visible = state.reconnecting,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn() + androidx.compose.animation.slideInVertically { -it },
            exit = fadeOut() + androidx.compose.animation.slideOutVertically { -it },
        ) {
            Row(
                Modifier.statusBarsPadding().padding(top = 6.dp).clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFFFFD24A).copy(alpha = 0.95f)).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color(0xFF06210A))
                Spacer(Modifier.width(8.dp))
                Text(L("网络波动，重连中…", "Network unstable, reconnecting..."), color = Color(0xFF06210A), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun LobbySubView(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
            CircleIconButton(Icons.Rounded.Close, L("返回大厅", "Back to Lobby"), onClick = onClose)
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun LobbyMainView(
    state: MctierUiState,
    repository: MctierRepository,
    hasUnread: Boolean,
    onTools: () -> Unit,
    onSettings: () -> Unit,
    onToggleMic: () -> Unit,
    onOpen: (String) -> Unit,
) {
    var showLeaveConfirm by remember { mutableStateOf(false) }
    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            containerColor = Panel,
            title = { Text(L("退出大厅", "Leave Lobby"), color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(L("确定要退出当前大厅吗？退出后将断开与好友的组网。", "Leave this lobby? You will disconnect from your friends."), color = TextPrimary.copy(alpha = 0.85f), fontSize = 14.sp) },
            confirmButton = { TextButton(onClick = { showLeaveConfirm = false; repository.leaveLobby() }) { Text(L("退出", "Leave"), color = DangerRed, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { showLeaveConfirm = false }) { Text(L("取消", "Cancel"), color = TextPrimary.copy(alpha = 0.7f)) } },
        )
    }
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(8.dp))
        // 顶部：LOGO + 标题 + 房间工具/设置/退出（对齐桌面端标题栏）
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.mctier_logo), "MCTier", modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(10.dp))
            Text("MCTier", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
            CircleIconButton(Icons.Rounded.HomeRepairService, L("房间工具", "Room Tools")) { onTools() }
            Spacer(Modifier.width(8.dp))
            CircleIconButton(Icons.Rounded.Settings, L("设置", "Settings")) { onSettings() }
            Spacer(Modifier.width(8.dp))
            CircleIconButton(Icons.AutoMirrored.Rounded.Logout, L("退出大厅", "Leave Lobby")) { showLeaveConfirm = true }
        }
        Spacer(Modifier.height(12.dp))
        LobbyCard(state, repository)
        Spacer(Modifier.height(12.dp))
        AnnouncementBar(state, repository)
        Box(Modifier.weight(1f)) { PlayersTab(state, repository) }
        Spacer(Modifier.height(10.dp))
        LobbyActionBar(state, repository, hasUnread, onToggleMic, onOpen)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun LobbyCard(state: MctierUiState, repository: MctierRepository) {
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current
    var showHelp by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    val lobby = state.lobby
    LaunchedEffect(lobby?.name, lobby?.password) {
        showQr = false
    }
    val ipText = lobby?.virtualIp.orEmpty().ifBlank { L("获取中...", "Loading...") }

    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(lobby?.name.orEmpty(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            CircleIconButton(Icons.Rounded.QrCode2, L("大厅二维码", "Lobby QR Code")) { if (lobby != null) showQr = true }
            Spacer(Modifier.width(6.dp))
            CircleIconButton(Icons.Rounded.ContentCopy, L("复制大厅信息", "Copy Lobby Info")) {
                if (lobby != null) {
                    val info = LobbyInviteCodec.formatText(
                        LobbyInviteData(lobby.name, lobby.password, lobby.serverNode, lobby.signalingServer),
                        appLang == "en",
                    )
                    clipboard.setText(AnnotatedString(info))
                    android.widget.Toast.makeText(ctx, L("大厅信息已复制，发给好友粘贴即可自动识别", "Lobby info copied; paste to a friend to auto-detect"), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L("您的虚拟IP:", "Your IP:"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.55f))
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(8.dp)).background(GrassGreen.copy(alpha = 0.16f))
                    .clickable { clipboard.setText(AnnotatedString(ipText)); android.widget.Toast.makeText(ctx, L("已复制", "Copied"), android.widget.Toast.LENGTH_SHORT).show() }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) { Text(ipText, fontSize = 13.sp, color = GrassGreen, fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.weight(1f))
            Text(L("无法联机?", "Cannot connect?"), fontSize = 12.sp, color = DirtBrown, modifier = Modifier.clickable { showHelp = true })
        }
    }
    if (showQr && lobby != null) {
        val qrText = LobbyInviteCodec.buildLink(LobbyInviteData(lobby.name, lobby.password, lobby.serverNode, lobby.signalingServer))
        val logoBmp = remember {
            runCatching {
                val opts = android.graphics.BitmapFactory.Options().apply { inScaled = false }
                android.graphics.BitmapFactory.decodeResource(ctx.resources, R.drawable.mctier_logo, opts)
            }.getOrNull()
        }
        val qrBitmap = remember(qrText) { top.pmh13.mctier.network.QrUtil.encodeWithLogo(qrText, logoBmp) }
        val accentArgb = GrassGreen.toArgb()
        Dialog(onDismissRequest = { showQr = false }) {
            Column(
                Modifier.clip(RoundedCornerShape(18.dp)).background(Panel).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(L("大厅二维码", "Lobby QR Code"), color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    CircleIconButton(Icons.Rounded.Close, L("关闭", "Close")) { showQr = false }
                }
                Spacer(Modifier.height(4.dp))
                Text(L("让好友用 MCTier 扫码即可加入", "Let friends scan with MCTier to join"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
                Spacer(Modifier.height(14.dp))
                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = L("大厅二维码", "Lobby QR Code"),
                        modifier = Modifier.size(188.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFFFFF)).padding(10.dp),
                    )
                } else {
                    Text(L("二维码生成失败", "Failed to generate QR code"), color = DangerRed)
                }
                Spacer(Modifier.height(12.dp))
                Text(lobby.name, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(GrassGreen.copy(alpha = 0.18f))
                            .border(1.dp, GrassGreen.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable(enabled = qrBitmap != null) {
                                qrBitmap?.let { qb ->
                                    val poster = top.pmh13.mctier.network.QrUtil.buildPoster(qb, lobby.name, lobby.password, accentArgb)
                                    repository.saveBitmapToGallery(poster) { ok ->
                                        android.widget.Toast.makeText(ctx, if (ok) L("二维码海报已保存到相册 Pictures/MCTier", "QR poster saved to Pictures/MCTier") else L("保存失败", "Save failed"), android.widget.Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                    ) { Text(L("下载二维码", "Download QR"), color = GrassGreen, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(PanelHigh)
                            .clickable {
                                val dl = LobbyInviteCodec.buildLink(LobbyInviteData(lobby.name, lobby.password, lobby.serverNode, lobby.signalingServer))
                                clipboard.setText(AnnotatedString(dl))
                                android.widget.Toast.makeText(ctx, L("邀请链接已复制，发给电脑端好友在浏览器打开即可加入", "Invite link copied; send to a desktop friend to open in a browser and join"), android.widget.Toast.LENGTH_LONG).show()
                            }
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                    ) { Text(L("复制邀请链接", "Copy Link"), color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                }
                Spacer(Modifier.height(8.dp))
                Text(L("「复制邀请链接」发给电脑端好友，粘贴到浏览器打开即可加入", "Copy the invite link and send it to a desktop friend to open in a browser"), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            containerColor = Panel,
            title = { Text(L("无法联机？", "Cannot connect?"), color = TextPrimary) },
            text = {
                Column {
                    Text(L("联机方式说明：", "How to connect:"), color = GrassGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(L("1. 双方都是正版：房主对局域网开放后，其他玩家在多人游戏中使用「房主虚拟IP:端口号」加入", "1. Both have a licensed copy: after the host opens to LAN, others join Multiplayer with Host Virtual IP:Port"), color = TextPrimary.copy(alpha = 0.85f), fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(L("2. 房主离线模式，加入者正版：加入者在多人游戏中使用「房主虚拟IP:端口号」加入", "2. Host offline mode, joiner licensed: the joiner uses Host Virtual IP:Port in Multiplayer"), color = TextPrimary.copy(alpha = 0.85f), fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(L("3. 房主正版，加入者离线模式：房主安装 mcwifipnp 模组关闭正版验证", "3. Host licensed, joiner offline mode: the host installs the mcwifipnp mod to disable license verification"), color = TextPrimary.copy(alpha = 0.85f), fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(L("4. 双方都是离线模式：房主安装 mcwifipnp 模组关闭正版验证", "4. Both in offline mode: the host installs the mcwifipnp mod to disable license verification"), color = TextPrimary.copy(alpha = 0.85f), fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(L("提示：虚拟IP显示在大厅信息中，端口号由房主在游戏内对局域网开放时显示。若语音/聊天不通，退出大厅重进一次。", "Tip: the virtual IP is shown in lobby info and the port appears when the host opens to LAN. If voice/chat fails, leave and rejoin once."), color = TextPrimary.copy(alpha = 0.72f), fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text(L("知道了", "Got it"), color = GrassGreen) } },
        )
    }
}

@Composable
private fun AnnouncementBar(state: MctierUiState, repository: MctierRepository) {
    val text = state.announcement
    if (text.isBlank()) return
    // 只读公告：宽度不足时才滚动；房主在「大厅动态设置」中编辑。
    Column {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFD24A).copy(alpha = 0.14f))
                .border(1.dp, Color(0xFFFFD24A).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Campaign, L("公告", "Announcement"), tint = Color(0xFFFFD24A), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            MarqueeText(text, color = TextPrimary.copy(alpha = 0.92f), modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** basicMarquee 仅在文字超出可用宽度时滚动，并在窗口宽度变化时重新测量。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MarqueeText(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        color = color,
        fontSize = 13.sp,
        maxLines = 1,
        modifier = modifier.basicMarquee(iterations = Int.MAX_VALUE),
    )
}

@Composable
private fun MinecraftWorldsDialog(repository: MctierRepository, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var port by remember { mutableStateOf("25565") }
    var scanning by remember { mutableStateOf(false) }
    var worlds by remember { mutableStateOf<List<top.pmh13.mctier.network.DiscoveredWorld>>(emptyList()) }
    var scanned by remember { mutableStateOf(false) }
    fun doScan() {
        val p = port.toIntOrNull()?.takeIf { it in 1..65535 } ?: 25565
        scanning = true
        repository.scanMinecraftWorlds(p) { list -> worlds = list; scanning = false; scanned = true }
    }
    LaunchedEffect(Unit) { doScan() }
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Public, null, tint = GrassGreen, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(L("局域网世界", "LAN Worlds"), color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                CircleIconButton(Icons.Rounded.Close, L("关闭", "Close"), onClick = onClose)
            }
            Spacer(Modifier.height(6.dp))
            Text(L("自动扫描大厅成员在端口上开启的 Minecraft 世界（需对方「对局域网开放」或自建服务器）", "Scan for Minecraft worlds opened by lobby members (Open to LAN or self-hosted)"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.55f))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = port, onValueChange = { v -> port = v.filter { it.isDigit() }.take(5) },
                    label = { Text(L("端口", "Port"), fontSize = 12.sp) }, singleLine = true,
                    modifier = Modifier.width(120.dp), shape = RoundedCornerShape(12.dp), colors = fieldColors(),
                )
                Spacer(Modifier.width(10.dp))
                PrimaryButton(if (scanning) L("扫描中…", "Scanning...") else L("扫描", "Scan"), enabled = !scanning) { doScan() }
            }
            Spacer(Modifier.height(14.dp))
            when {
                scanning && worlds.isEmpty() -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = GrassGreen, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                }
                scanned && worlds.isEmpty() -> Text(L("未发现可加入的世界。请确认对方已在游戏中点击「对局域网开放」或已开服。", "No joinable worlds found. Make sure the other side clicked Open to LAN or started a server."),
                    fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 12.dp))
                else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    worlds.forEach { w ->
                        val addr = if (w.port == 25565) w.ip else "${w.ip}:${w.port}"
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelHigh).padding(12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${w.ownerName} 的世界", color = TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Box(
                                    Modifier.clip(RoundedCornerShape(8.dp)).background(GrassGreen)
                                        .clickable {
                                            clipboard.setText(AnnotatedString(addr))
                                            android.widget.Toast.makeText(ctx, L("已复制地址 $addr，在 Minecraft「多人游戏→直接连接」粘贴即可", "Address $addr copied — paste it in Minecraft \"Multiplayer → Direct Connect\""), android.widget.Toast.LENGTH_LONG).show()
                                        }.padding(horizontal = 12.dp, vertical = 6.dp),
                                ) { Text(L("复制地址", "Copy Address"), color = TextPrimary, fontSize = 12.sp) }
                            }
                            if (w.motd.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(w.motd, fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                WorldTag(w.version, GrassGreen)
                                if (w.maxPlayers > 0) WorldTag("${w.onlinePlayers}/${w.maxPlayers} 人", Color(0xFF3B82F6))
                                WorldTag("${w.latencyMs}ms", if (w.latencyMs < 80) GrassGreen else if (w.latencyMs < 200) Color(0xFFF59E0B) else DangerRed)
                                WorldTag(addr, TextPrimary.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldTag(text: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.18f)).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text(text, fontSize = 10.sp, color = color)
    }
}

@Composable
private fun LobbyActionBar(
    state: MctierUiState,
    repository: MctierRepository,
    hasUnread: Boolean,
    onToggleMic: () -> Unit,
    onOpen: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LobbyActionButton(
            icon = if (state.micEnabled) Icons.Rounded.Mic else Icons.Rounded.MicOff,
            desc = L("麦克风", "Microphone"),
            active = state.micEnabled,
            danger = !state.micEnabled,
        ) { onToggleMic() }
        LobbyActionButton(
            icon = if (state.globalMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
            desc = L("扬声器", "Speaker"),
            active = !state.globalMuted,
            danger = state.globalMuted,
        ) { repository.toggleGlobalMute() }
        // 聊天按钮：有未读时显示脉动红点
        Box {
            LobbyActionButton(Icons.Rounded.Chat, L("聊天室", "Chat"), active = false, danger = false) { onOpen("chat") }
            if (hasUnread) {
                val pulse = rememberInfiniteTransition(label = "unread")
                val a by pulse.animateFloat(
                    initialValue = 0.4f, targetValue = 1f,
                    animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                        androidx.compose.animation.core.tween(700),
                        androidx.compose.animation.core.RepeatMode.Reverse,
                    ),
                    label = "unread-alpha",
                )
                Box(
                    Modifier.align(Alignment.TopEnd).padding(2.dp).size(11.dp)
                        .graphicsLayer(alpha = a).clip(CircleShape).background(DangerRed),
                )
            }
        }
        LobbyActionButton(Icons.Rounded.Folder, L("文件共享", "File Sharing"), active = false, danger = false) { onOpen("files") }
        LobbyActionButton(Icons.Rounded.ScreenShare, L("屏幕共享", "Screen Sharing"), active = false, danger = false) { onOpen("screen") }
    }
}

@Composable
private fun LobbyActionButton(icon: ImageVector, desc: String, active: Boolean, danger: Boolean, onClick: () -> Unit) {
    val actInteraction = remember { MutableInteractionSource() }
    val actPressed by actInteraction.collectIsPressedAsState()
    val actScale by animateFloatAsState(if (actPressed) 0.86f else 1f, label = "actScale")
    val bg = when {
        danger -> DangerRed.copy(alpha = 0.9f)
        active -> GrassGreen
        else -> PanelHigh
    }
    val tint = when {
        danger -> TextPrimary
        active -> TextPrimary
        else -> TextPrimary.copy(alpha = 0.9f)
    }
    Box(
        Modifier.size(54.dp).graphicsLayer { scaleX = actScale; scaleY = actScale }
            .clip(CircleShape).background(bg)
            .clickable(interactionSource = actInteraction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = tint, modifier = Modifier.size(24.dp)) }
}



@Composable
private fun LobbyHeader(state: MctierUiState, repository: MctierRepository, onTools: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(state.lobby?.name.orEmpty(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(
                    (if (state.lobby?.useDomain == true) state.lobby?.virtualDomain else state.lobby?.virtualIp).orEmpty(),
                    fontSize = 13.sp, color = GrassGreen,
                )
            }
            CircleIconButton(Icons.Rounded.HomeRepairService, L("房间工具", "Room Tools")) { onTools() }
            Spacer(Modifier.width(8.dp))
            CircleIconButton(Icons.Rounded.ContentCopy, L("复制大厅信息", "Copy Lobby Info")) {
                val lobby = state.lobby ?: return@CircleIconButton
                clipboard.setText(AnnotatedString(LobbyInviteCodec.formatText(LobbyInviteData(lobby.name, lobby.password, lobby.serverNode, lobby.signalingServer), appLang == "en")))
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            ToggleChip(
                text = if (state.micEnabled) L("麦克风开", "Mic On") else L("麦克风关", "Mic Off"),
                active = state.micEnabled,
                icon = if (state.micEnabled) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                modifier = Modifier.weight(1f),
            ) { repository.toggleMic() }
            ToggleChip(
                text = if (state.globalMuted) L("已静音", "Muted") else L("扬声器", "Speaker"),
                active = !state.globalMuted,
                icon = if (state.globalMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                modifier = Modifier.weight(1f),
            ) { repository.toggleGlobalMute() }
            Button(
                onClick = { repository.leaveLobby() },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) { Icon(Icons.AutoMirrored.Rounded.Logout, null, modifier = Modifier.size(18.dp)) }
        }
    }
}

@Composable
private fun RoomToolButton(icon: ImageVector, title: String, active: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (active) GrassGreen.copy(alpha = 0.18f) else PanelHigh)
            .clickable { onClick() }.padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, title, tint = if (active) GrassGreen else TextPrimary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
internal fun RoomToolsDialog(
    state: MctierUiState,
    repository: MctierRepository,
    onOpenWorlds: () -> Unit,
    onOpenQuickConnect: () -> Unit,
    onOpenDiagnostic: () -> Unit,
    hudOn: Boolean,
    onToggleHud: () -> Unit,
    onDismiss: () -> Unit,
) {
    var newTodo by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf("5") }
    var seconds by remember { mutableStateOf("0") }
    var tab by remember { mutableIntStateOf(4) }
    var dice by remember { mutableIntStateOf(1) }
    var diceSides by remember { mutableIntStateOf(6) }
    var rolling by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text(L("房间工具", "Room Tools"), color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 480.dp)) {
                // 分页切换（横向滚动，容纳更多工具）
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ToggleChip(L("屏幕录制", "Record"), tab == 4, Icons.Rounded.Videocam) { tab = 4 }
                    ToggleChip(L("联机", "Net"), tab == 3, Icons.Rounded.SportsEsports) { tab = 3 }
                    ToggleChip(L("骰子", "Dice"), tab == 0, Icons.Rounded.Casino) { tab = 0 }
                    ToggleChip(L("倒计时", "Timer"), tab == 1, Icons.Rounded.History) { tab = 1 }
                    ToggleChip(L("待办", "To-Do"), tab == 2, Icons.Rounded.Checklist) { tab = 2 }
                }
                Spacer(Modifier.height(16.dp))
                when (tab) {
                    4 -> ScreenRecordingPanel(captureBusy = state.screenShares.any { it.playerId == state.playerId } || state.remoteControlActiveBy != null)
                    0 -> {
                        // 骰子：支持面数选择 + 本地掷骰 / 掷骰并广播（广播到聊天室，与桌面端一致）
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(96.dp).clip(RoundedCornerShape(20.dp)).background(PanelHigh),
                                contentAlignment = Alignment.Center,
                            ) { Text("$dice", fontSize = 52.sp, fontWeight = FontWeight.Bold, color = GrassGreen) }
                            Spacer(Modifier.height(12.dp))
                            Text(L("面数", "Sides"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.7f))
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(4, 6, 8, 12, 20, 100).forEach { s ->
                                    val sel = diceSides == s
                                    Box(
                                        Modifier.clip(RoundedCornerShape(10.dp))
                                            .background(if (sel) GrassGreen else PanelHigh)
                                            .clickable(enabled = !rolling) { diceSides = s }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) { Text("d$s", fontSize = 12.sp, color = TextPrimary, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) }
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            fun rollThen(after: (Int) -> Unit) {
                                rolling = true
                                scope.launch {
                                    repeat(12) { dice = (1..diceSides).random(); kotlinx.coroutines.delay(60) }
                                    val result = (1..diceSides).random()
                                    dice = result
                                    rolling = false
                                    after(result)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(PanelHigh)
                                        .clickable(enabled = !rolling) { rollThen {} }.padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) { Text(if (rolling) L("投掷中…", "Rolling...") else L("本地掷骰", "Roll Locally"), color = TextPrimary) }
                                Box(
                                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (rolling) PanelHigh else GrassGreen)
                                        .clickable(enabled = !rolling) {
                                            rollThen { r -> repository.sendChat("🎲 ${state.settings.playerName} 掷出了 $r 点（d$diceSides）") }
                                        }.padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) { Text(L("掷骰并广播", "Roll & Broadcast"), color = TextPrimary, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                    1 -> {
                        // 倒计时（分+秒）
                        if (state.countdownRunning) {
                            val m = state.countdownRemaining / 60
                            val s = state.countdownRemaining % 60
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("%02d:%02d".format(m, s), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = GrassGreen, modifier = Modifier.weight(1f))
                                Button(onClick = { repository.stopCountdown() }, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = DangerRed)) { Text(L("停止", "Stop")) }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(minutes, { minutes = it.filter { c -> c.isDigit() }.take(3) }, modifier = Modifier.weight(1f), label = { Text(L("分", "Min")) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors())
                                OutlinedTextField(seconds, { seconds = it.filter { c -> c.isDigit() }.take(2) }, modifier = Modifier.weight(1f), label = { Text(L("秒", "Sec")) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors())
                            }
                            Spacer(Modifier.height(12.dp))
                            PrimaryButton(L("开始倒计时", "Start Timer")) {
                                val total = (minutes.toIntOrNull() ?: 0) * 60 + (seconds.toIntOrNull() ?: 0)
                                if (total > 0) repository.startCountdown(total)
                            }
                        }
                    }
                    3 -> {
                        // 联机工具：把双端新增的游戏工具统一收纳到房间工具中
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            RoomToolButton(Icons.Rounded.Public, L("局域网世界", "LAN Worlds")) { onOpenWorlds() }
                            RoomToolButton(Icons.Rounded.Link, L("游戏快连", "Game Quick-Connect")) { onOpenQuickConnect() }
                            RoomToolButton(Icons.Rounded.Wifi, L("连接诊断", "Diagnostics")) { onOpenDiagnostic() }
                            RoomToolButton(
                                if (hudOn) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                if (hudOn) L("关闭游戏内 HUD 浮层", "Turn off in-game HUD") else L("开启游戏内 HUD 浮层", "Turn on in-game HUD"),
                                active = hudOn,
                            ) { onToggleHud() }
                        }
                    }
                    else -> when (tab) {
                    2 -> {
                        // 协同待办（全队实时同步）
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(L("协同待办", "Shared To-Do"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                            TextButton(onClick = { repository.clearDoneTodos() }) { Text(L("清除已完成", "Clear Done"), color = GrassGreen, fontSize = 12.sp) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(newTodo, { newTodo = it }, modifier = Modifier.weight(1f), placeholder = { Text(L("新增待办（全队同步）", "Add a task (synced)")) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors())
                            Box(
                                Modifier.size(46.dp).clip(CircleShape).background(if (newTodo.isBlank()) PanelHigh else GrassGreen)
                                    .clickable(enabled = newTodo.isNotBlank()) { repository.addTodo(newTodo); newTodo = "" },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.Add, L("添加", "Add"), tint = if (newTodo.isBlank()) TextPrimary.copy(alpha = 0.4f) else TextPrimary) }
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.heightIn(max = 240.dp)) {
                            if (state.todos.isEmpty()) Text(L("暂无待办", "No tasks yet"), color = TextPrimary.copy(alpha = 0.45f))
                            else LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(state.todos, key = { it.id }) { todo ->
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PanelHigh).padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(if (todo.done) GrassGreen else Color.Transparent)
                                                .border(1.5.dp, if (todo.done) GrassGreen else TextPrimary.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
                                                .clickable { repository.toggleTodo(todo.id) },
                                            contentAlignment = Alignment.Center,
                                        ) { if (todo.done) Text("✓", fontSize = 12.sp, color = Color(0xFF06210A), fontWeight = FontWeight.Bold) }
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(todo.text, color = if (todo.done) TextPrimary.copy(alpha = 0.4f) else TextPrimary, textDecoration = if (todo.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                                        }
                                        IconButton(onClick = { repository.removeTodo(todo.id) }) { Icon(Icons.Rounded.Close, L("删除", "Delete"), tint = DangerRed, modifier = Modifier.size(16.dp)) }
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(L("关闭", "Close"), color = GrassGreen) } },
    )
}

@Composable
private fun LobbyDynamicConfigView(state: MctierUiState, repository: MctierRepository, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val iAmHost = state.hostId != null && state.hostId == state.playerId
    // 工作副本：编辑期间不直接改全局，取消则丢弃
    var useGlobal by remember { mutableStateOf(state.settings.lobbyUseGlobalConfig) }
    var cfg by remember { mutableStateOf(state.settings) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxSize()) {
        item {
            SectionCard { FileShareDownloadFolderSetting(state.settings, repository) }
        }
        // 语音频道（小队语音）：所有玩家可选
        item {
            SectionCard {
                Text(L("语音频道", "Voice Channel"), fontWeight = FontWeight.Bold, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    L("选择一个语音频道后，你将只能听到同频道玩家的声音，也只有同频道的人能听到你的声音。", "After choosing a voice channel you only hear players in the same channel, and only they hear you."),
                    fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f), lineHeight = 18.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(0 to L("公共频道", "Public"), 1 to L("1 队", "Team 1"), 2 to L("2 队", "Team 2"), 3 to L("3 队", "Team 3"), 4 to L("4 队", "Team 4"), 5 to L("5 队", "Team 5")).forEach { (g, label) ->
                        val sel = state.myVoiceGroup == g
                        Box(
                            Modifier.clip(RoundedCornerShape(16.dp))
                                .background(if (sel) GrassGreen else PanelHigh)
                                .clickable {
                                    repository.setMyVoiceGroup(g)
                                    android.widget.Toast.makeText(ctx, if (g == 0) L("已切换到公共频道", "Switched to public channel") else L("已加入${label}", "Joined $label"), android.widget.Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) { Text(label, fontSize = 13.sp, color = if (sel) TextPrimary else TextPrimary.copy(alpha = 0.75f), fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal) }
                    }
                }
            }
        }
        if (iAmHost) item { LobbySettingsCard(state, repository) }
        // 变声器：大厅内实时切换音色，开麦即生效
        item {
            SectionCard {
                VoiceChangerSection(
                    settings = state.settings,
                    onChange = { repository.updateSettings(it) },
                )
            }
        }
        // 消息弹幕：大厅内即时调整，无需退出大厅
        item {
            SectionCard {
                DanmakuSettingsSection(
                    settings = state.settings,
                    onChange = { repository.updateSettings(it) },
                )
            }
        }
        // 游戏内 HUD 浮层透明度：大厅内即时调整
        item {
            SectionCard {
                HudSettingsSection(
                    settings = state.settings,
                    onChange = { repository.updateSettings(it) },
                )
            }
        }
        item {
            SectionCard {
                Text(L("EasyTier 动态配置", "EasyTier Live Config"), fontWeight = FontWeight.Bold, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(L("修改后保存将自动重新加入大厅以生效", "Saving will rejoin the lobby to apply changes"), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f))
                Spacer(Modifier.height(12.dp))
                SwitchRow(L("使用全局配置", "Use global config"), useGlobal) { useGlobal = it }
                if (useGlobal) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(GrassGreen.copy(alpha = 0.12f)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = GrassGreen, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(L("当前使用全局配置，可在 MCTier 设置中修改全局配置", "Using global config; change it in MCTier Settings"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.85f))
                    }
                } else {
                    Spacer(Modifier.height(10.dp))
                    MctierField(cfg.mtu.toString(), { v -> cfg = cfg.copy(mtu = v.filter { it.isDigit() }.toIntOrNull() ?: cfg.mtu) }, L("MTU（默认 1420）", "MTU (default 1420)"))
                    Spacer(Modifier.height(8.dp))
                    SwitchRow(L("延迟优先", "Latency first"), cfg.latencyFirst) { cfg = cfg.copy(latencyFirst = it) }
                    SwitchRow(L("多线程", "Multi-thread"), cfg.multiThread) { cfg = cfg.copy(multiThread = it) }
                    SwitchRow(L("启用 smoltcp 用户态协议栈", "Enable smoltcp stack"), cfg.useSmoltcp) { cfg = cfg.copy(useSmoltcp = it) }
                    SwitchRow(L("UDP 前向纠错（需双方支持，增加流量）", "UDP FEC (both peers required, uses more data)"), cfg.enableUdpFec) { cfg = cfg.copy(enableUdpFec = it) }
                    SwitchRow(L("允许 UPnP 端口映射（仅可信网络）", "Allow UPnP port mapping (trusted networks only)"), cfg.allowUpnp) { cfg = cfg.copy(allowUpnp = it) }
                    SwitchRow(L("启用 KCP 代理", "Enable KCP proxy"), cfg.enableKcpProxy) { cfg = cfg.copy(enableKcpProxy = it) }
                    SwitchRow(L("启用 QUIC 代理", "Enable QUIC proxy"), cfg.enableQuicProxy) { cfg = cfg.copy(enableQuicProxy = it) }
                    SwitchRow(L("禁用 P2P(仅走中继)", "Disable P2P (relay only)"), cfg.disableP2p) { cfg = cfg.copy(disableP2p = it) }
                    SwitchRow(L("禁用 UDP 打洞", "Disable UDP hole punching"), cfg.disableUdpHolePunching) { cfg = cfg.copy(disableUdpHolePunching = it) }
                    SwitchRow(L("转发所有对等节点 RPC", "Relay all peer RPC"), cfg.relayAllPeerRpc) { cfg = cfg.copy(relayAllPeerRpc = it) }
                    SwitchRow(L("私有模式", "Private mode"), cfg.privateMode) { cfg = cfg.copy(privateMode = it) }
                    SwitchRow(L("作为出口节点", "As exit node"), cfg.enableAsExitNode) { cfg = cfg.copy(enableAsExitNode = it) }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(PanelHigh)
                            .clickable { onClose() }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(L("取消", "Cancel"), color = TextPrimary) }
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(DangerRed)
                            .clickable {
                                val d = UserSettings()
                                cfg = cfg.copy(
                                    mtu = d.mtu, latencyFirst = d.latencyFirst, multiThread = d.multiThread,
                                    enableUdpFec = d.enableUdpFec, allowUpnp = d.allowUpnp,
                                    useSmoltcp = d.useSmoltcp, enableKcpProxy = d.enableKcpProxy, enableQuicProxy = d.enableQuicProxy,
                                    disableP2p = d.disableP2p, disableUdpHolePunching = d.disableUdpHolePunching,
                                    relayAllPeerRpc = d.relayAllPeerRpc, privateMode = d.privateMode, enableAsExitNode = d.enableAsExitNode,
                                )
                                useGlobal = true
                                android.widget.Toast.makeText(ctx, L("已重置为默认配置", "Reset to defaults"), android.widget.Toast.LENGTH_SHORT).show()
                            }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(L("重置", "Reset"), color = TextPrimary) }
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(GrassGreen)
                            .clickable {
                                repository.updateSettings(repository.state.value.settings.copy(
                                    lobbyUseGlobalConfig = useGlobal,
                                    mtu = cfg.mtu, latencyFirst = cfg.latencyFirst, multiThread = cfg.multiThread,
                                    enableUdpFec = cfg.enableUdpFec, allowUpnp = cfg.allowUpnp,
                                    useSmoltcp = cfg.useSmoltcp, enableKcpProxy = cfg.enableKcpProxy, enableQuicProxy = cfg.enableQuicProxy,
                                    disableP2p = cfg.disableP2p, disableUdpHolePunching = cfg.disableUdpHolePunching,
                                    relayAllPeerRpc = cfg.relayAllPeerRpc, privateMode = cfg.privateMode, enableAsExitNode = cfg.enableAsExitNode,
                                ))
                                onClose()
                                repository.reloadLobby()
                                android.widget.Toast.makeText(ctx, L("配置已保存，正在重新加入大厅…", "Config saved, rejoining lobby..."), android.widget.Toast.LENGTH_SHORT).show()
                            }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(L("保存", "Save"), color = TextPrimary, fontWeight = FontWeight.Bold) }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun LobbySettingsCard(state: MctierUiState, repository: MctierRepository) {
    val ctx = LocalContext.current
    var isPublic by remember(state.isPublicLobby) { mutableStateOf(state.isPublicLobby) }
    var maxText by remember(state.maxPlayers) { mutableStateOf(state.maxPlayers?.toString() ?: "") }
    var description by remember { mutableStateOf("") }
    var announce by remember(state.announcement) { mutableStateOf(state.announcement) }
    SectionCard {
        Text(L("大厅动态设置（房主）", "Lobby Settings (Host)"), fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(Modifier.height(4.dp))
        Text(L("修改后点保存即时生效，无需重新进入大厅", "Changes take effect on save without rejoining"), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f))
        Spacer(Modifier.height(12.dp))
        MctierField(maxText, { maxText = it.filter { c -> c.isDigit() } }, L("人数上限（留空=不限）", "Max players (blank = unlimited)"))
        Spacer(Modifier.height(10.dp))
        SwitchRow(L("发布到公开广场", "Publish to plaza"), isPublic) { isPublic = it }
        if (isPublic) {
            Spacer(Modifier.height(6.dp))
            MctierField(description, { description = it }, L("大厅描述", "Lobby description"))
            Spacer(Modifier.height(6.dp))
            Text(L("会展示在公开广场，帮助其他用户快速了解这个大厅。", "Shown in the public plaza so others can understand this lobby."), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f))
        }
        Spacer(Modifier.height(10.dp))
        SwitchRow(L("新消息提示音", "New message sound"), !state.settings.soundMutedMsg) {
            repository.updateSettings(state.settings.copy(soundMutedMsg = !it))
        }
        Spacer(Modifier.height(8.dp))
        SwitchRow(L("玩家加入提示音", "Player joined sound"), !state.settings.soundMutedJoin) {
            repository.updateSettings(state.settings.copy(soundMutedJoin = !it))
        }
        Spacer(Modifier.height(8.dp))
        SwitchRow(L("玩家离开提示音", "Player left sound"), !state.settings.soundMutedLeave) {
            repository.updateSettings(state.settings.copy(soundMutedLeave = !it))
        }
        Spacer(Modifier.height(14.dp))
        PrimaryButton(L("保存大厅设置", "Save Lobby Settings")) {
            if (isPublic && !state.lobby?.password.isNullOrEmpty()) {
                isPublic = false
                android.widget.Toast.makeText(ctx, L("公开大厅必须不设密码", "Public lobbies must not have a password"), android.widget.Toast.LENGTH_SHORT).show()
                return@PrimaryButton
            }
            repository.setLobbyOptions(maxText.toIntOrNull()?.takeIf { it > 0 }, isPublic, description)
            android.widget.Toast.makeText(ctx, L("大厅设置已保存", "Lobby settings saved"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    Spacer(Modifier.height(12.dp))
    SectionCard {
        Text(L("大厅公告", "Lobby Announcement"), fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 14.sp)
        Spacer(Modifier.height(4.dp))
        Text(L("公告展示在所有成员的大厅顶部，内容超出宽度时自动滚动，新加入者也会自动看到（玩法规则/服务器地址等）", "Announcements appear at the top for all members, including newcomers, and scroll only when too long to fit"), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f), lineHeight = 16.sp)
        Spacer(Modifier.height(8.dp))
        MctierField(announce, { announce = it.take(200) }, L("公告内容（留空并发布可清除）", "Announcement (publish empty to clear)"))
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(GrassGreen)
                    .clickable {
                        repository.setAnnouncement(announce)
                        android.widget.Toast.makeText(ctx, if (announce.isBlank()) L("已清空公告", "Announcement cleared") else L("公告已发布", "Announcement published"), android.widget.Toast.LENGTH_SHORT).show()
                    }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) { Text(L("发布公告", "Publish"), color = TextPrimary, fontWeight = FontWeight.SemiBold) }
            if (state.announcement.isNotBlank()) {
                Box(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(PanelHigh)
                        .clickable {
                            announce = ""
                            repository.setAnnouncement("")
                            android.widget.Toast.makeText(ctx, L("已清空公告", "Announcement cleared"), android.widget.Toast.LENGTH_SHORT).show()
                        }.padding(horizontal = 18.dp, vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(L("清空", "Clear"), color = DangerRed) }
            }
        }
    }
}

@Composable
private fun PlayersTab(state: MctierUiState, repository: MctierRepository) {
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) repository.updateAvatar(uri)
    }
    var transferTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var kickTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    transferTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { transferTarget = null },
            containerColor = Panel,
            title = { Text(L("转让房主", "Transfer Host"), color = TextPrimary) },
            text = { Text(L("确定把房主权限转让给 ${target.second} 吗？", "Transfer host permission to ${target.second}?"), color = TextPrimary.copy(alpha = 0.82f)) },
            confirmButton = {
                TextButton(onClick = {
                    repository.transferHost(target.first)
                    android.widget.Toast.makeText(ctx, L("已将房主转让给 ${target.second}", "Transferred host to ${target.second}"), android.widget.Toast.LENGTH_SHORT).show()
                    transferTarget = null
                }) { Text(L("转让", "Transfer"), color = GrassGreen, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { transferTarget = null }) { Text(L("取消", "Cancel"), color = TextPrimary.copy(alpha = 0.7f)) }
            },
        )
    }

    kickTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { kickTarget = null },
            containerColor = Panel,
            title = { Text(L("踢出玩家", "Kick Player"), color = TextPrimary) },
            text = { Text(L("确定将 ${target.second} 踢出大厅吗？", "Kick ${target.second} out of the lobby?"), color = TextPrimary.copy(alpha = 0.82f)) },
            confirmButton = {
                TextButton(onClick = {
                    repository.kickPlayer(target.first)
                    android.widget.Toast.makeText(ctx, L("已将 ${target.second} 踢出大厅", "Kicked ${target.second} from the lobby"), android.widget.Toast.LENGTH_SHORT).show()
                    kickTarget = null
                }) { Text(L("踢出", "Kick"), color = DangerRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { kickTarget = null }) { Text(L("取消", "Cancel"), color = TextPrimary.copy(alpha = 0.7f)) }
            },
        )
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                Text(L("在线玩家", "Online Players"), fontWeight = FontWeight.Bold, color = TextPrimary)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(GrassGreen.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("${state.players.size}${state.maxPlayers?.let { "/$it" } ?: ""}", fontSize = 12.sp, color = GrassGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
        items(state.players, key = { it.id }) { player ->
            val isHost = state.hostId != null && player.id == state.hostId
            val isMe = player.id == state.playerId
            val iAmHost = state.hostId != null && state.hostId == state.playerId
            SectionCard(padding = 12.dp, modifier = Modifier.animateItem()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ProfileAvatar(
                            name = player.name,
                            avatarData = if (player.id == state.playerId) state.settings.avatarData else player.avatarData,
                            size = 44.dp,
                            editable = isMe,
                            speaking = player.speaking,
                            onClick = { avatarPicker.launch("image/*") },
                        )
                        // 连接模式（在头像下方显示，节省横向空间）
                        if (!isMe) {
                            val conn = state.playerConnTypes[player.id]
                            if (!conn.isNullOrBlank()) {
                                Spacer(Modifier.height(3.dp))
                                val (ct, cc) = if (conn == "p2p") "P2P" to GrassGreen else L("中继", "Relay") to Color(0xFFFA8C16)
                                Box(Modifier.clip(RoundedCornerShape(4.dp)).background(cc.copy(alpha = 0.18f)).padding(horizontal = 5.dp, vertical = 0.dp)) {
                                    Text(ct, fontSize = 9.sp, color = cc, lineHeight = 12.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(player.name, fontWeight = FontWeight.SemiBold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (isHost) {
                                Spacer(Modifier.width(6.dp))
                                Icon(painterResource(R.drawable.ic_crown), L("房主", "Host"), tint = Color(0xFFFFD24A), modifier = Modifier.size(17.dp))
                            }
                            if (isMe) {
                                Spacer(Modifier.width(6.dp))
                                Box(Modifier.clip(RoundedCornerShape(6.dp)).background(GrassGreen.copy(alpha = 0.2f)).padding(horizontal = 6.dp, vertical = 1.dp)) {
                                    Text(L("我", "Me"), fontSize = 10.sp, color = GrassGreen)
                                }
                            }
                        }
                        val ipShow = "IP: ${player.virtualIp ?: L("等待中…", "Waiting...")}"
                        val ipCopy = player.virtualIp.orEmpty()
                        Column {
                            Text(
                                ipShow, fontSize = 12.sp, color = GrassGreen.copy(alpha = 0.85f),
                                modifier = Modifier.clickable(enabled = ipCopy.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(ipCopy))
                                    android.widget.Toast.makeText(ctx, L("已复制", "Copied"), android.widget.Toast.LENGTH_SHORT).show()
                                },
                            )
                            if (!isMe) {
                                val lat = state.playerLatencies[player.id]
                                val loss = state.playerLossRates[player.id]
                                // 优先显示延迟（探测到有效延迟即说明可达）；仅当延迟超时且有丢包时才显示丢包
                                if (lat != null && lat >= 0) {
                                    Spacer(Modifier.width(8.dp))
                                    val (latText, latColor) = when {
                                        lat < 100 -> "${lat}ms" to GrassGreen
                                        lat < 250 -> "${lat}ms" to Color(0xFFFFD24A)
                                        else -> "${lat}ms" to Color(0xFFFA8C16)
                                    }
                                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(latColor.copy(alpha = 0.18f)).padding(horizontal = 6.dp, vertical = 1.dp)) {
                                        Text(latText, fontSize = 10.sp, color = latColor)
                                    }
                                } else if (loss != null && loss in 1..99) {
                                    Spacer(Modifier.width(8.dp))
                                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(DangerRed.copy(alpha = 0.18f)).padding(horizontal = 6.dp, vertical = 1.dp)) {
                                        Text(L("丢包${loss}%", "Loss ${loss}%"), fontSize = 10.sp, color = DangerRed)
                                    }
                                } else if (lat != null) {
                                    Spacer(Modifier.width(8.dp))
                                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(DangerRed.copy(alpha = 0.18f)).padding(horizontal = 6.dp, vertical = 1.dp)) {
                                        Text(L("超时", "Timeout"), fontSize = 10.sp, color = DangerRed)
                                    }
                                }
                            }
                        }
                    }
                    // 一键禁音该玩家（仅对他人）
                    if (!isMe) {
                        val fav = state.favoritePlayers.contains(player.name)
                        Column(
                            modifier = Modifier.width(90.dp),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                CircleIconButton(
                                    if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    if (fav) L("取消收藏队友", "Unfavorite") else L("收藏队友", "Favorite"),
                                    tint = if (fav) Color(0xFFFFD24A) else TextPrimary.copy(alpha = 0.85f),
                                ) {
                                    repository.toggleFavoritePlayer(player.name)
                                    android.widget.Toast.makeText(ctx, if (fav) L("已取消收藏 ${player.name}", "Unfavorited ${player.name}") else L("已收藏队友 ${player.name}", "Favorited ${player.name}"), android.widget.Toast.LENGTH_SHORT).show()
                                }
                                val muted = (state.playerVolumes[player.id] ?: 0.5f) <= 0f
                                CircleIconButton(if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, if (muted) L("取消禁音", "Unmute") else L("禁音该玩家", "Mute player")) {
                                    repository.setPlayerVolume(player.id, if (muted) 1f else 0f)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                // 语音重连：只重建与该玩家的语音链路，无需整个大厅退出重进
                                CircleIconButton(Icons.Rounded.Refresh, L("语音重连", "Reconnect voice")) {
                                    repository.reconnectPlayerVoice(player.id)
                                    android.widget.Toast.makeText(ctx, L("正在重连与 ${player.name} 的语音…", "Reconnecting voice with ${player.name}..."), android.widget.Toast.LENGTH_SHORT).show()
                                }
                                // 远程控制对方设备
                                CircleIconButton(Icons.Rounded.SettingsRemote, L("远程控制对方设备", "Remote control this device")) {
                                    if (state.remoteControllingPeer != null || state.remoteControlActiveBy != null) {
                                        android.widget.Toast.makeText(ctx, L("已有进行中的远程控制会话", "A remote control session is already active"), android.widget.Toast.LENGTH_SHORT).show()
                                    } else {
                                        FeatureGate.run(ctx, "remote", L("远程控制须知", "Remote Control Notice")) {
                                            repository.requestRemoteControl(player.id, player.name)
                                            android.widget.Toast.makeText(ctx, L("已发送远程控制请求，等待对方接受…", "Request sent, waiting for the other side to accept..."), android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (!isMe) {
                    Spacer(Modifier.height(6.dp))
                    val vol = state.playerVolumes[player.id] ?: 0.5f
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VolumeUp, null, tint = TextPrimary.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                        Slider(
                            value = vol, onValueChange = { repository.setPlayerVolume(player.id, it) }, valueRange = 0f..1f,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                            colors = SliderDefaults.colors(thumbColor = GrassGreen, activeTrackColor = GrassGreen, inactiveTrackColor = PanelHigh),
                        )
                        Text("${(vol * 100).toInt()}%", fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f))
                    }
                }
                if (iAmHost && !isMe) {
                    val muted = state.mutedPlayers.contains(player.id)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HostActionChip(if (muted) L("解除禁言", "Unmute") else L("禁言", "Mute"), Icons.Rounded.MicOff, false, Modifier.weight(1f)) {
                            repository.setPlayerMuted(player.id, !muted)
                            android.widget.Toast.makeText(ctx, if (muted) L("已解除禁言 ${player.name}", "Unmuted ${player.name}") else L("已禁言 ${player.name}", "Muted ${player.name}"), android.widget.Toast.LENGTH_SHORT).show()
                        }
                        HostActionChip(L("设为房主", "Make Host"), Icons.Rounded.MilitaryTech, false, Modifier.weight(1f)) {
                            transferTarget = player.id to player.name
                        }
                        HostActionChip(L("踢出", "Kick"), Icons.Rounded.Close, true, Modifier.weight(1f)) {
                            kickTarget = player.id to player.name
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

// ============================ 聊天 ============================
private data class ParsedChatReply(val targetId: String?, val quoteLine: String, val body: String)

private fun parseChatReply(content: String): ParsedChatReply? {
    if (!content.startsWith("> ")) return null
    val rawQuote = content.substringBefore('\n').removePrefix("> ").trim()
    val marker = Regex("^\\[reply:([^]]+)]\\s*").find(rawQuote)
    return ParsedChatReply(
        targetId = marker?.groupValues?.getOrNull(1)?.let(Uri::decode),
        quoteLine = rawQuote.replaceFirst(Regex("^\\[reply:[^]]+]\\s*"), "").trim(),
        body = content.substringAfter('\n', ""),
    )
}

private fun visibleChatContent(content: String): String {
    if (BuiltinEmojiMessage.decode(content) != null) return L("[内置表情]", "[Built-in emoji]")
    val parsed = parseChatReply(content) ?: return content
    return "> ${parsed.quoteLine}\n${parsed.body}"
}

@Composable
private fun ChatUnreadBadge(count: Int) {
    if (count <= 0) return
    Box(
        Modifier.height(18.dp).widthIn(min = 18.dp).clip(CircleShape)
            .background(Color(0xFFE05252)).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            top.pmh13.mctier.data.unreadLabel(count), color = Color.White,
            fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            style = androidx.compose.ui.text.TextStyle(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatTab(state: MctierUiState, repository: MctierRepository) {
    val context = LocalContext.current
    val animatedImageLoader = rememberAnimatedImageLoader()
    var input by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) }
    var showEmoji by remember { mutableStateOf(false) }
    var emojiCat by remember { mutableStateOf("recent") }
    var showNewEmojiCategory by remember { mutableStateOf(false) }
    var newEmojiCategoryName by remember { mutableStateOf("") }
    var showManageEmojiCategory by remember { mutableStateOf(false) }
    var manageEmojiCategoryName by remember { mutableStateOf("") }
    var managedEmoji by remember { mutableStateOf<CustomEmojiItem?>(null) }
    var managedEmojiName by remember { mutableStateOf("") }
    var managedEmojiCategory by remember { mutableStateOf("custom") }
    var confirmEmojiDelete by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var privateMode by remember { mutableStateOf(false) }
    var privatePeerId by remember { mutableStateOf<String?>(null) }
    val conversation = if (!privateMode) "lobby" else privatePeerId?.let { "private:$it" }
    val voiceRecorder = remember { top.pmh13.mctier.audio.VoiceMessageRecorder(context.applicationContext) }
    var recordingVoice by remember { mutableStateOf(false) }
    var cancelVoice by remember { mutableStateOf(false) }
    var voiceSeconds by remember { mutableStateOf(0) }
    var voiceDrag by remember { mutableStateOf(0f) }
    var voiceHoldJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var voiceLongPressTriggered by remember { mutableStateOf(false) }
    var releaseLobbyVoice by remember { mutableStateOf<(() -> Unit)?>(null) }
    val voiceInputFocus = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val chatFocusManager = LocalFocusManager.current
    val cancelVoiceThresholdPx = with(LocalDensity.current) { 60.dp.toPx() }
    val voiceGestureScope = rememberCoroutineScope()
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) android.widget.Toast.makeText(context, L("需要麦克风权限", "Microphone permission required"), android.widget.Toast.LENGTH_SHORT).show()
    }
    fun finishVoice(cancel: Boolean) {
        val seconds = voiceRecorder.seconds
        val bytes = try { voiceRecorder.finish(cancel) } finally {
            releaseLobbyVoice?.invoke()
            releaseLobbyVoice = null
        }
        recordingVoice = false
        cancelVoice = false
        voiceSeconds = 0
        if (bytes != null) repository.sendVoiceChat(bytes.bytes, seconds, if (privateMode) privatePeerId else null, bytes.mime)
        else if (!cancel) android.widget.Toast.makeText(context, L("录音过短或未采集到声音，请按住后再说话", "Recording too short or unavailable. Hold before speaking"), android.widget.Toast.LENGTH_SHORT).show()
    }
    DisposableEffect(conversation) { onDispose { voiceHoldJob?.cancel(); finishVoice(true) } }
    val voiceLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(voiceLifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) { voiceHoldJob?.cancel(); finishVoice(true) }
        }
        voiceLifecycle.lifecycle.addObserver(observer)
        onDispose { voiceLifecycle.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(recordingVoice) {
        while (recordingVoice) {
            voiceSeconds = voiceRecorder.seconds.toInt()
            if (voiceRecorder.seconds >= 60) { finishVoice(cancelVoice); break }
            kotlinx.coroutines.delay(100)
        }
    }
    DisposableEffect(conversation) {
        repository.setChatConversation(conversation)
        onDispose { repository.setChatConversation(null) }
    }
    BackHandler(enabled = privateMode && privatePeerId != null) { privatePeerId = null }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) repository.sendFileChat(uri, if (privateMode) privatePeerId else null) { ok ->
            if (!ok) android.widget.Toast.makeText(context, L("文件发送失败，请检查文件大小或聊天连接", "Failed to send file. Check its size or the chat connection"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val emojiPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) repository.importEmojiUris(uris, if (emojiCat in setOf("recent", "builtin")) "custom" else emojiCat) { imported, skipped ->
            val text = when {
                imported == uris.size -> L("已导入 $imported 个表情", "Imported $imported emoji")
                imported > 0 -> L("已导入 $imported 个，$skipped 个因格式、大小或容量限制被跳过", "Imported $imported; $skipped skipped due to format, size, or capacity limits")
                else -> L("没有可导入的图片，请检查格式、大小或表情库容量", "No images were imported. Check their format, size, or library capacity")
            }
            android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) repository.updateAvatar(uri)
    }
    // @提及自动补全：检测光标前是否正在输入 @名字（@ 后无空格）
    val mentionQuery: String? = remember(input) {
        val pos = input.selection.start.coerceIn(0, input.text.length)
        val before = input.text.substring(0, pos)
        val at = before.lastIndexOf('@')
        if (at < 0) null
        else {
            val frag = before.substring(at + 1)
            if (frag.contains(' ') || frag.contains('\n')) null else frag
        }
    }
    val mentionCandidates = remember(mentionQuery, state.players) {
        if (mentionQuery == null) emptyList()
        else state.players.map { it.name }.filter { it.isNotBlank() && (mentionQuery.isEmpty() || it.contains(mentionQuery, ignoreCase = true)) }.distinct().take(6)
    }
    fun applyMention(name: String) {
        val pos = input.selection.start.coerceIn(0, input.text.length)
        val before = input.text.substring(0, pos)
        val after = input.text.substring(pos)
        val at = before.lastIndexOf('@')
        if (at < 0) return
        val newBefore = before.substring(0, at) + "@" + name + " "
        val newText = newBefore + after
        input = androidx.compose.ui.text.input.TextFieldValue(newText, androidx.compose.ui.text.TextRange(newBefore.length))
    }
    fun doSend() {
        val text = input.text.trim()
        if (text.isEmpty()) return
        val r = replyTo
        val content = if (r != null) {
            val quoted = if (r.type == "image") L("[图片]", "[Image]") else if (r.type == "file") r.attachment?.name ?: L("[文件]", "[File]") else visibleChatContent(parseChatReply(r.content)?.body ?: r.content).lineSequence().firstOrNull()?.take(40).orEmpty()
            "> [reply:${Uri.encode(r.id)}] @${r.playerName} $quoted\n$text"
        } else text
        if (privateMode && privatePeerId == null) return
        if (!repository.sendChat(content, if (privateMode) privatePeerId else null)) {
            android.widget.Toast.makeText(context,
                if (!state.chatReady) L("聊天连接尚未就绪，消息未发送，输入内容已保留", "Chat is not connected. Message not sent; draft preserved")
                else L("消息发送失败，输入内容已保留", "Message failed; draft preserved"), android.widget.Toast.LENGTH_LONG).show()
            return
        }
        input = androidx.compose.ui.text.input.TextFieldValue("")
        replyTo = null
    }
    val isAtBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount == 0 || last >= info.totalItemsCount - 1
        }
    }
    val visibleMessages = state.chatMessages.filter { message ->
        if (!privateMode) message.recipientId == null
        else privatePeerId != null && (
            (message.mine && message.recipientId == privatePeerId) ||
                (!message.mine && message.playerId == privatePeerId && message.recipientId == state.playerId)
            )
    }
    val searchMatches = remember(visibleMessages, searchQuery) {
        if (searchQuery.isBlank()) emptyList() else visibleMessages.filter { message ->
            !message.recalled && fuzzyChatMatch("${message.playerName} ${if (message.type == "image") L("[图片] [表情]", "[Image] [Emoji]") else if (message.type == "file") message.attachment?.name ?: L("[文件]", "[File]") else visibleChatContent(message.content)}", searchQuery)
        }.asReversed()
    }
    var hasNew by remember { mutableStateOf(false) }
    var prevCount by remember { mutableStateOf(0) }
    val chatScope = rememberCoroutineScope()
    var chatViewportHeight by remember { mutableStateOf(0) }
    val emojiPanelHeight = if (chatViewportHeight > 0) with(LocalDensity.current) { (chatViewportHeight * .42f).toDp() } else 300.dp
    var messageViewportHeight by remember { mutableStateOf(0) }
    var followViewportResize by remember { mutableStateOf(true) }
    LaunchedEffect(isAtBottom, listState.isScrollInProgress) {
        if (listState.isScrollInProgress) followViewportResize = isAtBottom
    }
    // Keep the latest message above the panel/IME as the available height changes.
    LaunchedEffect(messageViewportHeight) {
        if (followViewportResize && visibleMessages.isNotEmpty()) listState.scrollToItem(visibleMessages.lastIndex)
    }
    fun jumpToMessage(target: ChatMessage) {
        val targetIndex = visibleMessages.indexOfFirst { it.id == target.id }
        if (targetIndex < 0) return
        chatScope.launch {
            highlightedMessageId = null
            runCatching { listState.animateScrollToItem(targetIndex) }
            highlightedMessageId = target.id
            kotlinx.coroutines.delay(1300)
            if (highlightedMessageId == target.id) highlightedMessageId = null
        }
    }
    fun jumpToReply(source: ChatMessage) {
        val parsed = parseChatReply(source.content) ?: return
        var targetIndex = parsed.targetId?.let { id -> visibleMessages.indexOfFirst { it.id == id } } ?: -1
        if (targetIndex < 0) {
            val legacy = Regex("^@([^\\s]+)\\s*(.*)$").find(parsed.quoteLine)
            val sourceIndex = visibleMessages.indexOfFirst { it.id == source.id }
            if (legacy != null && sourceIndex > 0) {
                val playerName = legacy.groupValues[1]
                val summary = legacy.groupValues[2]
                for (index in sourceIndex - 1 downTo 0) {
                    val candidate = visibleMessages[index]
                    val candidateSummary = if (candidate.type == "image") L("[图片]", "[Image]")
                    else visibleChatContent(parseChatReply(candidate.content)?.body ?: candidate.content).lineSequence().firstOrNull()?.take(40).orEmpty()
                    if (candidate.playerName == playerName && candidateSummary == summary) {
                        targetIndex = index
                        break
                    }
                }
            }
        }
        if (targetIndex < 0) {
            android.widget.Toast.makeText(context, L("原消息已不在聊天记录中", "The original message is no longer available"), android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        jumpToMessage(visibleMessages[targetIndex])
    }
    LaunchedEffect(privateMode, privatePeerId) {
        showEmoji = false
        followViewportResize = true
        replyTo = null
        hasNew = false
        prevCount = visibleMessages.size
        if (visibleMessages.isNotEmpty()) listState.scrollToItem(visibleMessages.lastIndex)
    }
    LaunchedEffect(visibleMessages) {
        val count = visibleMessages.size
        if (count > 0) {
            // 自己发的消息：无条件滚到底，且绝不提示"新消息"
            val isSelfLatest = visibleMessages.lastOrNull()?.mine == true
            // 否则：判断"新消息到来之前"用户是否在底部
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val wasAtBottom = prevCount == 0 || lastVisible >= prevCount - 1
            if (isSelfLatest || wasAtBottom) {
                runCatching { listState.animateScrollToItem(count - 1) }
                followViewportResize = true
                hasNew = false
            } else {
                hasNew = true
            }
        }
        prevCount = count
    }
    LaunchedEffect(isAtBottom) { if (isAtBottom) hasNew = false }
    Column(Modifier.fillMaxSize().imePadding().onSizeChanged { chatViewportHeight = it.height }) {
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            val lobbyUnread = state.unreadChatMessages.values.count { it == "lobby" }
            FilterChip(selected = !privateMode, onClick = { privateMode = false }, label = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(L("大厅", "Lobby"))
                    ChatUnreadBadge(lobbyUnread)
                }
            })
            val privateUnread = notificationUnreadCount(state.unreadChatMessages.filterValues { it.startsWith("private:") }, state.peerPreferences, state.players.map { it.id })
            FilterChip(selected = privateMode, onClick = { privateMode = true }, label = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(L("私聊", "Private"))
                    if (privateUnread > 0) {
                        Spacer(Modifier.width(5.dp))
                        ChatUnreadBadge(privateUnread)
                    }
                }
            })
            if (privateMode && privatePeerId != null) {
                TextButton(onClick = { privatePeerId = null }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = L("返回玩家列表", "Back to players"), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(state.players.firstOrNull { it.id == privatePeerId }?.name ?: L("私聊", "Private"), modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
                    }
                }
            }
            if (!(privateMode && privatePeerId != null)) Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(if (showSearch) GrassGreen else PanelHigh)
                    .clickable { showSearch = !showSearch; if (!showSearch) searchQuery = "" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Search, L("搜索聊天记录", "Search messages"), tint = if (showSearch) OnAccent else TextPrimary) }
        }
        if (!state.chatReady) {
            Text(
                when {
                    state.chatConnectionError?.startsWith("HTTP 525") == true -> L("聊天不可用：信令服务器源站 SSL 握手失败（HTTP 525），正在重试", "Chat unavailable: signaling origin TLS handshake failed (HTTP 525). Retrying")
                    state.chatConnectionError != null -> L("聊天连接失败（${state.chatConnectionError}），正在重试", "Chat connection failed (${state.chatConnectionError}). Retrying")
                    else -> L("正在连接聊天服务，尚不能发送消息", "Connecting to chat. Sending is not available yet")
                },
                color = if (state.chatConnectionError == null) TextPrimary else DangerRed,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        AnimatedVisibility(showSearch && (!privateMode || privatePeerId != null)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
                OutlinedTextField(
                    value = searchQuery, onValueChange = { searchQuery = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = { if (searchQuery.isNotEmpty()) Icon(Icons.Rounded.Close, L("清空", "Clear"), modifier = Modifier.clickable { searchQuery = "" }) },
                    placeholder = { Text(L("搜索当前会话", "Search this conversation")) }, shape = RoundedCornerShape(12.dp), colors = fieldColors(),
                )
                if (searchQuery.isNotBlank()) {
                    Text(if (searchMatches.isEmpty()) L("没有匹配消息", "No matching messages") else L("找到 ${searchMatches.size} 条消息", "${searchMatches.size} messages"), color = TextPrimary.copy(alpha = .55f), fontSize = 11.sp, modifier = Modifier.padding(8.dp, 5.dp))
                    Column(Modifier.fillMaxWidth().heightIn(max = 210.dp).verticalScroll(rememberScrollState())) {
                        searchMatches.forEach { message ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { jumpToMessage(message) }.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(message.playerName, color = AccentText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(if (message.type == "image") L("[图片/表情]", "[Image/emoji]") else if (message.type == "file") message.attachment?.name ?: L("[文件]", "[File]") else visibleChatContent(message.content), color = TextPrimary.copy(alpha = .72f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(formatChatClock(message.timestamp), color = TextPrimary.copy(alpha = .35f), fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
        if (privateMode && privatePeerId == null) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(L("选择要私聊的玩家", "Choose a player to message"), color = TextPrimary.copy(alpha = 0.65f), fontSize = 13.sp)
                sortPrivatePeers(state.players.filter { it.id != state.playerId }, state.peerPreferences) { it.id }.forEach { player ->
                    val unread = state.unreadChatMessages.values.count { it == "private:${player.id}" }
                    val preference = state.peerPreferences[player.id] ?: PeerPreference()
                    var menuOpen by remember(player.id) { mutableStateOf(false) }
                    val menuContext = LocalContext.current
                    fun savePreference(value: PeerPreference) {
                        if (repository.setPeerPreference(player.id, value)) android.widget.Toast.makeText(menuContext, L("私信设置已保存", "Conversation preference saved"), android.widget.Toast.LENGTH_SHORT).show()
                        menuOpen = false
                    }
                    Box {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (preference.pinned) GrassGreen.copy(alpha = .12f) else PanelHigh).combinedClickable(onLongClick = { menuOpen = true }, onClick = {
                        privatePeerId = player.id
                    }).padding(horizontal = 9.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        ProfileAvatar(player.name, player.avatarData, 38.dp, onLongClick = { menuOpen = true })
                        Spacer(Modifier.width(10.dp))
                        Text(player.name, color = TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (preference.pinned) Icon(Icons.Rounded.PushPin, L("已置顶", "Pinned"), tint = TextPrimary.copy(alpha = .6f), modifier = Modifier.padding(end = 6.dp).size(15.dp))
                        if (preference.muted) Icon(Icons.Rounded.NotificationsOff, L("免打扰", "Do Not Disturb"), tint = TextPrimary.copy(alpha = .6f), modifier = Modifier.padding(end = 6.dp).size(15.dp))
                        if (unread > 0 && !preference.muted) ChatUnreadBadge(unread)
                        else if (unread > 0 || preference.markedUnread) Box(Modifier.size(8.dp).background(if (preference.muted) TextPrimary.copy(alpha = .45f) else GrassGreen, CircleShape))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = PanelHigh) {
                        DropdownMenuItem(text = { Text(if (preference.pinned) L("取消置顶", "Unpin") else L("置顶", "Pin"), color = TextPrimary) }, onClick = { savePreference(preference.copy(pinned = !preference.pinned)) })
                        DropdownMenuItem(text = { Text(L("标记未读", "Mark unread"), color = TextPrimary) }, onClick = { savePreference(preference.copy(markedUnread = true)) })
                        DropdownMenuItem(text = { Text(if (preference.muted) L("关闭免打扰", "Disable Do Not Disturb") else L("设置免打扰", "Do Not Disturb"), color = TextPrimary) }, onClick = { savePreference(preference.copy(muted = !preference.muted)) })
                    }
                    }
                }
            }
        }
        if (!privateMode || privatePeerId != null) Box(Modifier.weight(1f).onSizeChanged { messageViewportHeight = it.height }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (event.changes.any { it.pressed && !it.previousPressed }) showEmoji = false
                    }
                }
            }) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(visibleMessages, key = { it.id }) {
                ChatBubble(
                    it,
                    repository,
                    Modifier.animateItem(),
                    avatarData = if (it.mine) state.settings.avatarData else state.players.firstOrNull { player -> player.id == it.playerId }?.avatarData,
                    onAvatarClick = { avatarPicker.launch("image/*") },
                    highlighted = highlightedMessageId == it.id,
                    onQuote = { message -> replyTo = message },
                    onJumpToQuote = { message -> jumpToReply(message) },
                    privatePeerId = if (privateMode) privatePeerId else null,
                )
            }
        }
        // 悬浮"回到底部/新消息"按钮：仅当不在底部时显示，不打断查看历史
        if (!isAtBottom) {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(12.dp).clip(RoundedCornerShape(20.dp))
                    .background(if (hasNew) GrassGreen else PanelHigh)
                    .clickable { chatScope.launch { runCatching { listState.animateScrollToItem(maxOf(0, state.chatMessages.size - 1)) } } }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ArrowDownward, null, tint = if (hasNew) OnAccent else TextPrimary, modifier = Modifier.size(16.dp))
                    if (hasNew) { Spacer(Modifier.width(4.dp)); Text(L("新消息", "New messages"), fontSize = 12.sp, color = OnAccent) }
                }
            }
        }
        }
        if (!privateMode || privatePeerId != null) {
        Spacer(Modifier.height(8.dp))
        // @提及候选
        AnimatedVisibility(visible = !privateMode && mentionCandidates.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                mentionCandidates.forEach { name ->
                    Box(
                        Modifier.clip(RoundedCornerShape(16.dp)).background(GrassGreen.copy(alpha = 0.2f))
                            .clickable { applyMention(name) }.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text("@$name", color = AccentText, fontSize = 13.sp) }
                }
            }
        }
        // 引用回复预览
        AnimatedVisibility(visible = replyTo != null) {
            replyTo?.let { r ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PanelHigh).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(3.dp).height(32.dp).clip(RoundedCornerShape(2.dp)).background(GrassGreen))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(L("回复 ${r.playerName}", "Reply to ${r.playerName}"), fontSize = 11.sp, color = AccentText)
                        Text(if (r.type == "image") L("[图片]", "[Image]") else visibleChatContent(r.content), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.Close, L("取消引用", "Cancel quote"), tint = TextPrimary.copy(alpha = 0.6f), modifier = Modifier.size(18.dp).clickable { replyTo = null })
                }
            }
        }
        // 表情面板
        AnimatedVisibility(visible = showEmoji) {
            val visibleEmoji = if (emojiCat == "recent") state.recentEmojiIds.mapNotNull { id -> state.customEmojiItems.firstOrNull { it.id == id } }
                else state.customEmojiItems.filter { it.categoryId == emojiCat }
            val manageableCategory = state.emojiCategories.firstOrNull { it.id == emojiCat && !it.builtin }
            Column(Modifier.fillMaxWidth().heightIn(max = emojiPanelHeight).padding(bottom = 8.dp)) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.emojiCategories.forEach { category ->
                        val active = category.id == emojiCat
                        Box(
                            Modifier.clip(RoundedCornerShape(14.dp))
                                .background(if (active) GrassGreen else PanelHigh)
                                .clickable {
                                    emojiCat = category.id
                                    if (category.id == "builtin") repository.ensureBuiltinEmoji()
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) { Text(category.name, color = if (active) OnAccent else TextPrimary, fontSize = 13.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal) }
                    }
                    Box(Modifier.size(32.dp).clip(CircleShape).background(PanelHigh).clickable { showNewEmojiCategory = true }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, L("新建分类", "New category"), tint = TextPrimary, modifier = Modifier.size(18.dp)) }
                    if (manageableCategory != null) {
                        Box(Modifier.size(32.dp).clip(CircleShape).background(PanelHigh).clickable {
                            manageEmojiCategoryName = manageableCategory.name
                            showManageEmojiCategory = true
                        }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Edit, L("管理当前分类", "Manage category"), tint = TextPrimary, modifier = Modifier.size(17.dp)) }
                    }
                }
                if (visibleEmoji.isEmpty()) {
                    Column(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 150.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        if (emojiCat == "builtin" && state.emojiBuiltinSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                color = AccentText,
                                strokeWidth = 2.5.dp,
                            )
                        } else {
                            Icon(Icons.Rounded.EmojiEmotions, null, tint = TextPrimary.copy(alpha = .3f), modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        if (emojiCat == "builtin" && state.emojiBuiltinSyncing && state.emojiBuiltinTotal > 0) {
                            val fraction = state.emojiBuiltinDownloaded.toFloat() / state.emojiBuiltinTotal.toFloat()
                            LinearProgressIndicator(
                                progress = { fraction.coerceIn(0f, 1f) },
                                modifier = Modifier.width(240.dp).height(7.dp).clip(RoundedCornerShape(4.dp)),
                                color = AccentText,
                                trackColor = PanelHigh,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                L("已解压 ${state.emojiBuiltinDownloaded} / ${state.emojiBuiltinTotal}", "${state.emojiBuiltinDownloaded} / ${state.emojiBuiltinTotal} extracted"),
                                color = TextPrimary.copy(alpha = .72f), fontSize = 11.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                        }
                        Text(
                            when {
                                emojiCat == "builtin" && state.emojiBuiltinSyncing -> L("正在解压内置表情...", "Extracting built-in emoji...")
                                emojiCat == "builtin" && state.emojiBuiltinError != null -> L("内置表情准备失败", "Built-in emoji preparation failed")
                                emojiCat == "builtin" -> L("内置表情资源尚未安装", "Built-in emoji are not installed")
                                else -> L("这里还没有表情", "No emoji here yet")
                            },
                            color = TextPrimary.copy(alpha = .55f),
                            fontSize = 12.sp,
                        )
                        if (emojiCat == "builtin" && state.emojiBuiltinError != null && !state.emojiBuiltinSyncing) {
                            Text(state.emojiBuiltinError, color = TextPrimary.copy(alpha = .65f), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = repository::retryBuiltinEmojiSync) {
                                Icon(Icons.Rounded.Refresh, null, tint = AccentText, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(L("重试", "Retry"), color = AccentText)
                            }
                        }
                    }
                } else {
                    if (emojiCat == "builtin" && (state.emojiBuiltinSyncing || state.emojiBuiltinError != null)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (state.emojiBuiltinSyncing) L("正在解压表情 ${state.emojiBuiltinDownloaded}/${state.emojiBuiltinTotal}", "Extracting ${state.emojiBuiltinDownloaded}/${state.emojiBuiltinTotal}")
                                else state.emojiBuiltinError.orEmpty(),
                                modifier = Modifier.weight(1f), color = TextPrimary.copy(alpha = .65f), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                            if (!state.emojiBuiltinSyncing) TextButton(onClick = repository::retryBuiltinEmojiSync) { Text(L("重试准备", "Retry"), color = AccentText) }
                        }
                    }
                    FlowRow(
                        Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 210.dp).verticalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        visibleEmoji.forEach { emoji ->
                            val manageable = emoji.categoryId != "builtin"
                            val library = if (emoji.categoryId == "builtin") "emoji-library-v3" else "emoji-library-v1"
                            Box(
                                Modifier.size(58.dp).clip(RoundedCornerShape(8.dp)).background(PanelHigh)
                                    .combinedClickable(
                                        onClick = {
                                            repository.sendEmoji(emoji, if (privateMode) privatePeerId else null) { ok ->
                                                if (!ok) android.widget.Toast.makeText(context, L("表情发送失败", "Failed to send emoji"), android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onLongClick = if (manageable) ({
                                            managedEmoji = emoji
                                            managedEmojiName = emoji.name
                                            managedEmojiCategory = emoji.categoryId
                                            confirmEmojiDelete = false
                                        }) else null,
                                    ),
                                ) {
                                    AsyncImage(
                                        model = java.io.File(context.filesDir, "$library/${emoji.fileName}"), imageLoader = animatedImageLoader,
                                    contentDescription = if (manageable) L("${emoji.name}，长按管理", "${emoji.name}, hold to manage") else emoji.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                )
                                if (manageable) {
                                    Box(
                                        Modifier.align(Alignment.TopEnd).padding(3.dp).size(18.dp).clip(CircleShape).background(PageBg.copy(alpha = .82f)),
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Icons.Rounded.Edit, null, tint = TextPrimary, modifier = Modifier.size(11.dp)) }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { emojiPicker.launch(arrayOf("image/gif", "image/png", "image/jpeg", "image/webp")) }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(5.dp)); Text(L("批量导入", "Import images")) }
                    Spacer(Modifier.weight(1f))
                    Text(L("GIF · PNG · JPG · WebP", "GIF · PNG · JPG · WebP"), color = TextPrimary.copy(alpha = .4f), fontSize = 10.sp)
                }
            }
        }
        if (showNewEmojiCategory) AlertDialog(
            onDismissRequest = { showNewEmojiCategory = false },
            title = { Text(L("新建表情分类", "New emoji category")) },
            text = { OutlinedTextField(value = newEmojiCategoryName, onValueChange = { newEmojiCategoryName = it.take(20) }, singleLine = true, placeholder = { Text(L("分类名称", "Category name")) }) },
            confirmButton = { TextButton(onClick = {
                if (repository.createEmojiCategory(newEmojiCategoryName)) {
                    emojiCat = repository.state.value.emojiCategories.lastOrNull()?.id ?: "custom"
                    newEmojiCategoryName = ""
                    showNewEmojiCategory = false
                    android.widget.Toast.makeText(context, L("分类已创建", "Category created"), android.widget.Toast.LENGTH_SHORT).show()
                } else android.widget.Toast.makeText(context, L("分类名称不能为空或与现有分类重复", "Category name cannot be empty or duplicate"), android.widget.Toast.LENGTH_SHORT).show()
            }) { Text(L("创建", "Create")) } },
            dismissButton = { TextButton(onClick = { showNewEmojiCategory = false }) { Text(L("取消", "Cancel")) } },
        )
        if (showManageEmojiCategory) AlertDialog(
            onDismissRequest = { showManageEmojiCategory = false },
            title = { Text(L("管理表情分类", "Manage emoji category"), color = TextPrimary) },
            text = { OutlinedTextField(value = manageEmojiCategoryName, onValueChange = { manageEmojiCategoryName = it.take(20) }, singleLine = true, placeholder = { Text(L("分类名称", "Category name")) }) },
            confirmButton = { TextButton(onClick = {
                if (repository.renameEmojiCategory(emojiCat, manageEmojiCategoryName)) {
                    showManageEmojiCategory = false
                    android.widget.Toast.makeText(context, L("分类已重命名", "Category renamed"), android.widget.Toast.LENGTH_SHORT).show()
                } else android.widget.Toast.makeText(context, L("分类名称不能为空或与现有分类重复", "Category name cannot be empty or duplicate"), android.widget.Toast.LENGTH_SHORT).show()
            }) { Text(L("保存", "Save"), color = AccentText) } },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        if (repository.deleteEmojiCategory(emojiCat)) {
                            emojiCat = "custom"
                            showManageEmojiCategory = false
                            android.widget.Toast.makeText(context, L("分类已删除，其中的表情已移至自定义", "Category deleted; its emoji were moved to Custom"), android.widget.Toast.LENGTH_SHORT).show()
                        } else android.widget.Toast.makeText(context, L("删除分类失败", "Failed to delete category"), android.widget.Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Rounded.Delete, null, tint = DangerRed); Spacer(Modifier.width(4.dp)); Text(L("删除", "Delete"), color = DangerRed) }
                    TextButton(onClick = { showManageEmojiCategory = false }) { Text(L("取消", "Cancel"), color = TextPrimary) }
                }
            },
        )
        managedEmoji?.let { emoji ->
            val destinations = state.emojiCategories.filter { it.id !in setOf("recent", "builtin") }
            AlertDialog(
                onDismissRequest = { managedEmoji = null; confirmEmojiDelete = false },
                title = { Text(L("管理表情", "Manage emoji"), color = TextPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        AsyncImage(
                            model = java.io.File(context.filesDir, "emoji-library-v1/${emoji.fileName}"),
                            imageLoader = animatedImageLoader,
                            contentDescription = emoji.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.align(Alignment.CenterHorizontally).size(92.dp).clip(RoundedCornerShape(8.dp)).background(PanelHigh).padding(6.dp),
                        )
                        OutlinedTextField(
                            value = managedEmojiName,
                            onValueChange = { managedEmojiName = it.take(80) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(L("名称", "Name")) },
                            colors = fieldColors(),
                        )
                        Text(L("移动到", "Move to"), color = TextPrimary.copy(alpha = .62f), fontSize = 12.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            destinations.forEach { category ->
                                val selected = managedEmojiCategory == category.id
                                Box(
                                    Modifier.clip(RoundedCornerShape(8.dp)).background(if (selected) GrassGreen else PanelHigh)
                                        .clickable { managedEmojiCategory = category.id }
                                        .padding(horizontal = 11.dp, vertical = 7.dp),
                                ) { Text(category.name, color = if (selected) OnAccent else TextPrimary, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = managedEmojiName.isNotBlank(),
                        onClick = {
                            if (repository.updateCustomEmoji(emoji.id, managedEmojiName, managedEmojiCategory)) {
                                managedEmoji = null
                                confirmEmojiDelete = false
                                android.widget.Toast.makeText(context, L("表情信息已保存", "Emoji changes saved"), android.widget.Toast.LENGTH_SHORT).show()
                            } else android.widget.Toast.makeText(context, L("保存失败，请检查名称和目标分类", "Save failed. Check the name and destination category"), android.widget.Toast.LENGTH_SHORT).show()
                        },
                    ) { Text(L("保存", "Save"), color = AccentText) }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            if (!confirmEmojiDelete) confirmEmojiDelete = true
                            else if (repository.deleteCustomEmoji(emoji.id)) {
                                managedEmoji = null
                                confirmEmojiDelete = false
                                android.widget.Toast.makeText(context, L("表情已删除", "Emoji deleted"), android.widget.Toast.LENGTH_SHORT).show()
                            } else android.widget.Toast.makeText(context, L("删除表情失败", "Failed to delete emoji"), android.widget.Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Rounded.Delete, null, tint = DangerRed, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (confirmEmojiDelete) L("确认删除", "Confirm delete") else L("删除", "Delete"), color = DangerRed)
                        }
                        TextButton(onClick = { managedEmoji = null; confirmEmojiDelete = false }) { Text(L("取消", "Cancel"), color = TextPrimary) }
                    }
                },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(if (showEmoji) GrassGreen else PanelHigh).clickable {
                    chatFocusManager.clearFocus()
                    keyboardController?.hide()
                    showEmoji = !showEmoji
                },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.EmojiEmotions, L("表情", "Emoji"), tint = if (showEmoji) OnAccent else TextPrimary, modifier = Modifier.size(24.dp)) }
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(PanelHigh).clickable { showEmoji = false; filePicker.launch(arrayOf("*/*")) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.AttachFile, L("发送文件", "Send file"), tint = TextPrimary, modifier = Modifier.size(24.dp)) }
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = input, onValueChange = { input = it },
                        modifier = Modifier.fillMaxWidth().focusRequester(voiceInputFocus).onFocusChanged { if (it.isFocused) showEmoji = false },
                        placeholder = { Text(L("长按发送语音", "Hold to record voice"), color = TextPrimary.copy(alpha = 0.55f)) }, maxLines = 4, shape = RoundedCornerShape(14.dp), colors = fieldColors(),
                    )
                    // Keep the input and gesture surface at the same position
                    // throughout the press; changing their slot/layout cancels it.
                    Box(Modifier.matchParentSize()) {
                        if (recordingVoice) Column(
                            Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(PanelHigh).padding(horizontal = 8.dp),
                            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("${voiceSeconds}s", color = if (cancelVoice) DangerRed else GrassGreen, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(if (cancelVoice) L("松开取消", "Release to cancel") else L("上滑取消", "Slide up to cancel"), color = TextPrimary, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    if (input.text.isEmpty()) {
                        // Consume the empty-field gesture before BasicTextField sees
                        // it. A tap explicitly opens the IME; a hold records and
                        // never opens Android's selection/context menu.
                        Box(
                            Modifier.matchParentSize().zIndex(2f).pointerInteropFilter { event ->
                                when (event.actionMasked) {
                                    android.view.MotionEvent.ACTION_DOWN -> {
                                        voiceHoldJob?.cancel()
                                        voiceDrag = event.rawY
                                        voiceLongPressTriggered = false
                                        voiceHoldJob = voiceGestureScope.launch {
                                            kotlinx.coroutines.delay(android.view.ViewConfiguration.getLongPressTimeout().toLong())
                                            voiceLongPressTriggered = true
                                            if (!state.chatReady) {
                                                android.widget.Toast.makeText(context, L("聊天连接尚未就绪，暂不能发送语音", "Chat is not connected. Voice messages are unavailable"), android.widget.Toast.LENGTH_LONG).show()
                                            } else if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                                microphonePermission.launch(android.Manifest.permission.RECORD_AUDIO)
                                            } else runCatching {
                                                releaseLobbyVoice = repository.suspendLobbyVoiceForRecording()
                                                voiceRecorder.start()
                                                cancelVoice = false
                                                voiceSeconds = 0
                                                recordingVoice = true
                                            }.onFailure {
                                                finishVoice(true)
                                                android.widget.Toast.makeText(context, L("无法开始录音", "Cannot start recording"), android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        true
                                    }
                                    android.view.MotionEvent.ACTION_MOVE -> {
                                        if (recordingVoice) cancelVoice = voiceDrag - event.rawY > cancelVoiceThresholdPx
                                        true
                                    }
                                    android.view.MotionEvent.ACTION_UP -> {
                                        voiceHoldJob?.cancel()
                                        voiceHoldJob = null
                                        if (recordingVoice) finishVoice(cancelVoice)
                                        else if (!voiceLongPressTriggered) {
                                            voiceInputFocus.requestFocus()
                                            voiceGestureScope.launch {
                                                // The text input session is installed after focus recomposes.
                                                androidx.compose.runtime.withFrameNanos { }
                                                if (!recordingVoice) keyboardController?.show()
                                            }
                                        }
                                        voiceLongPressTriggered = false
                                        true
                                    }
                                    android.view.MotionEvent.ACTION_CANCEL -> {
                                        voiceHoldJob?.cancel()
                                        voiceHoldJob = null
                                        if (recordingVoice) finishVoice(true)
                                        voiceLongPressTriggered = false
                                        true
                                    }
                                    else -> true
                                }
                            },
                        )
                    }
                }
            }
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(if (input.text.isBlank()) PanelHigh else ChatSendFill)
                    .clickable(enabled = input.text.isNotBlank()) { doSend() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.Send, L("发送", "Send"), tint = if (input.text.isBlank()) TextPrimary.copy(alpha = 0.4f) else Color.White) }
        }
        Spacer(Modifier.height(6.dp))
        }
    }
}

private fun buildMentionText(content: String, baseColor: Color): AnnotatedString = buildAnnotatedString {
    val urlRegex = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)
    val mentionRegex = Regex("@([^\\s@]{1,20})")
    var last = 0
    urlRegex.findAll(content).forEach { match ->
        if (match.range.first > last) {
            appendChatMentions(content.substring(last, match.range.first), baseColor, mentionRegex)
        }
        val raw = match.value
        val trimmed = raw.trimEnd('。', '，', '、', '.', ',', '!', '?', '！', '？', ';', '；', ')', '）', ']', '】')
        if (isSafeChatUrl(trimmed)) {
            pushStringAnnotation("url", trimmed)
            withStyle(SpanStyle(color = baseColor, fontWeight = FontWeight.SemiBold, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)) { append(trimmed) }
            pop()
            append(raw.substring(trimmed.length))
        } else {
            appendChatMentions(raw, baseColor, mentionRegex)
        }
        last = match.range.last + 1
    }
    if (last < content.length) appendChatMentions(content.substring(last), baseColor, mentionRegex)
}

private fun AnnotatedString.Builder.appendChatMentions(
    content: String,
    baseColor: Color,
    regex: Regex,
) {
    var last = 0
    regex.findAll(content).forEach { m ->
        if (m.range.first > last) withStyle(SpanStyle(color = baseColor)) { append(content.substring(last, m.range.first)) }
        withStyle(SpanStyle(color = baseColor, fontWeight = FontWeight.Bold)) { append(m.value) }
        last = m.range.last + 1
    }
    if (last < content.length) withStyle(SpanStyle(color = baseColor)) { append(content.substring(last)) }
}

@Composable
private fun ChatMessageText(content: String, color: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val annotated = remember(content, color) { buildMentionText(content, color) }
    var layoutResult by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    Text(
        annotated,
        color = color,
        fontSize = 15.sp,
        onTextLayout = { layoutResult = it },
        modifier = modifier.pointerInput(annotated) {
            detectTapGestures { position ->
                val offset = layoutResult?.getOffsetForPosition(position) ?: return@detectTapGestures
                annotated.getStringAnnotations("url", offset, offset).firstOrNull()?.item?.let { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        .onFailure { android.widget.Toast.makeText(context, L("没有可用的浏览器", "No browser is available"), android.widget.Toast.LENGTH_SHORT).show() }
                }
            }
        },
    )
}

private fun formatChatClock(timestamp: Long): String =
    if (timestamp > 0) java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(timestamp)) else "--:--"

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProfileAvatar(
    name: String,
    avatarData: String?,
    size: androidx.compose.ui.unit.Dp,
    editable: Boolean = false,
    speaking: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    val bitmap = remember(avatarData) {
        avatarData?.substringAfter(',', "")?.let { encoded ->
            runCatching {
                val bytes = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
    }
    var showAvatar by remember(avatarData) { mutableStateOf(false) }
    Box(
        Modifier.size(size)
            .clip(CircleShape)
            .background(if (speaking) GrassGreen else PanelHigh)
            .then(if (speaking) Modifier.border(2.dp, GrassGreen, CircleShape) else Modifier)
            .combinedClickable(enabled = editable || bitmap != null || onLongClick != null, onLongClick = onLongClick,
                onClick = { if (editable) onClick() else if (bitmap != null) showAvatar = true }),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap = bitmap.asImageBitmap(), contentDescription = L("$name 的头像", "$name's avatar"), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(name.trim().firstOrNull()?.uppercase() ?: "?", fontWeight = FontWeight.Bold, color = TextPrimary)
        }
    }
    if (showAvatar && bitmap != null && !editable) FullscreenImageViewer(bitmap, L("$name 的头像", "$name's avatar"), { showAvatar = false })
}

/** 聊天消息首字符圆形头像（与玩家列表统一风格） */
@Composable
private fun ChatAvatar(message: ChatMessage, avatarData: String?, editable: Boolean = false, onClick: () -> Unit = {}) {
    ProfileAvatar(message.playerName, avatarData, 34.dp, editable = editable, onClick = onClick)
}

/** 聊天气泡尾巴：朝头像一侧凸出的小三角（仿桌面端，颜色与气泡一致） */
@Composable
private fun BubbleTail(mine: Boolean) {
    val color = if (mine) GrassGreen else PanelHigh
    val triangle = GenericShape { size, _ ->
        if (mine) {
            // 指向右侧（头像在右）：底边贴气泡(左)，尖端朝右
            moveTo(0f, 0f)
            lineTo(size.width, size.height / 2f)
            lineTo(0f, size.height)
            close()
        } else {
            // 指向左侧（头像在左）：底边贴气泡(右)，尖端朝左
            moveTo(size.width, 0f)
            lineTo(0f, size.height / 2f)
            lineTo(size.width, size.height)
            close()
        }
    }
    Box(
        Modifier
            .padding(top = 11.dp)
            .offset(x = if (mine) (-2).dp else 2.dp) // 轻微嵌入气泡，避免出现接缝
            .size(width = 7.dp, height = 13.dp)
            .background(color, triangle),
    )
}

private fun humanFileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
}

private fun mediaClock(milliseconds: Int): String {
    val seconds = (milliseconds.coerceAtLeast(0) / 1000)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

@Composable
private fun LocalAudioFilePlayer(file: java.io.File, meta: ChatAttachmentMeta, mine: Boolean) {
    val player = remember(file.absolutePath) {
        val candidate = MediaPlayer()
        runCatching { candidate.apply { setDataSource(file.absolutePath); prepare() } }
            .onFailure {
                runCatching { candidate.release() }
                android.util.Log.w("MctierFilePreview", "Audio decoder rejected ${meta.name}: ${it.message}")
            }.getOrNull()
    }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableIntStateOf(0) }
    val duration = remember(player) { runCatching { player?.duration ?: 0 }.getOrDefault(0).coerceAtLeast(0) }
    DisposableEffect(player) { onDispose { runCatching { player?.release() } } }
    LaunchedEffect(playing) {
        while (playing && player != null) { position = runCatching { player.currentPosition }.getOrDefault(position); kotlinx.coroutines.delay(100) }
    }
    Row(
        Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(14.dp)).background(if (mine) GrassGreen else PanelHigh)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(Modifier.size(31.dp).clip(CircleShape).background(TextPrimary.copy(alpha = .14f)).clickable(enabled = player != null) {
            runCatching {
                if (player?.isPlaying == true) { player.pause(); playing = false } else { player?.start(); playing = player != null }
            }.onFailure { playing = false }
        }, contentAlignment = Alignment.Center) { Icon(if (player == null) Icons.Rounded.Close else if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = if (mine) OnAccent else TextPrimary, modifier = Modifier.size(18.dp)) }
        Column(Modifier.weight(1f)) {
            Text(meta.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = if (mine) OnAccent else TextPrimary)
            Slider(value = position.toFloat(), onValueChange = { value -> position = value.toInt(); runCatching { player?.seekTo(position) } }, valueRange = 0f..duration.coerceAtLeast(1).toFloat(), enabled = player != null, modifier = Modifier.fillMaxWidth().height(22.dp), colors = SliderDefaults.colors(thumbColor = if (mine) OnAccent else GrassGreen, activeTrackColor = if (mine) OnAccent else GrassGreen, inactiveTrackColor = TextPrimary.copy(alpha = .2f)))
            Text(if (player == null) L("无法解码此音频 · ${humanFileSize(meta.size)}", "Unsupported audio · ${humanFileSize(meta.size)}") else "${mediaClock(position)} / ${mediaClock(duration)} · ${humanFileSize(meta.size)}", fontSize = 10.sp, color = (if (mine) OnAccent else TextPrimary).copy(alpha = .68f))
        }
    }
}

private fun extractOfficeText(file: java.io.File, kind: String): List<String> {
    require(file.length() <= ChatMaxAttachmentBytes.toLong())
    val extension = file.extension.lowercase()
    if (extension in setOf("doc", "xls", "ppt", "rtf")) return extractLegacyOfficeText(file, extension)
    if (extension in setOf("csv", "tsv")) {
        val delimiter = if (extension == "tsv") '\t' else ','
        val rows = file.bufferedReader().useLines { lines -> lines.take(500).map { line ->
            if (delimiter == '\t') line else parseCsvRow(line).take(50).joinToString("\t")
        }.toList() }
        return listOf("--- 1 ---\n${rows.joinToString("\n")}")
    }
    java.util.zip.ZipFile(file).use { zip ->
        fun decode(value: String): String = value.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
        fun readEntry(name: String): String {
            val entry = zip.getEntry(name) ?: return ""
            require(entry.size in 0..8 * 1024 * 1024)
            return zip.getInputStream(entry).bufferedReader().use { reader ->
                val output = StringBuilder(minOf(entry.size.toInt(), 64 * 1024))
                val buffer = CharArray(8192)
                while (output.length <= 8 * 1024 * 1024) { val count = reader.read(buffer); if (count < 0) break; output.append(buffer, 0, count) }
                require(output.length <= 8 * 1024 * 1024)
                output.toString()
            }
        }
        if (extension in setOf("odt", "ods", "odp")) {
            val xml = readEntry("content.xml")
            require(xml.isNotBlank())
            return when (extension) {
                "odt" -> Regex("<text:p(?:\\s[^>]*)?>(.*?)</text:p>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(xml).take(600)
                    .map { decode(it.groupValues[1].replace(Regex("<[^>]+>"), "")) }.filter(String::isNotBlank).toList()
                "odp" -> Regex("<draw:page(?:\\s[^>]*)?>(.*?)</draw:page>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(xml).take(200)
                    .mapIndexed { index, page -> "--- ${index + 1} ---\n" + decode(page.groupValues[1].replace(Regex("<[^>]+>"), " ")).trim() }.toList()
                else -> Regex("<table:table(?:\\s[^>]*)?>(.*?)</table:table>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(xml).take(50).mapIndexed { index, sheet ->
                    val rows = Regex("<table:table-row(?:\\s[^>]*)?>(.*?)</table:table-row>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(sheet.groupValues[1]).take(500).map { row ->
                        Regex("<table:table-cell(?:\\s[^>]*)?>(.*?)</table:table-cell>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(row.groupValues[1]).take(50).joinToString("\t") { cell -> decode(cell.groupValues[1].replace(Regex("<[^>]+>"), " ")).trim() }
                    }.joinToString("\n")
                    "--- ${index + 1} ---\n$rows"
                }.toList()
            }
        }
        val names = when (kind) {
            "word" -> listOf("word/document.xml")
            "slides" -> zip.entries().asSequence().map { it.name }.filter { it.matches(Regex("ppt/slides/slide\\d+\\.xml")) }.sortedWith(compareBy { Regex("\\d+").find(it)?.value?.toIntOrNull() ?: 0 }).take(200).toList()
            "sheet" -> zip.entries().asSequence().map { it.name }.filter { it.matches(Regex("xl/worksheets/sheet\\d+\\.xml")) }.sortedWith(compareBy { Regex("\\d+").find(it)?.value?.toIntOrNull() ?: 0 }).take(50).toList()
            else -> emptyList()
        }
        var expanded = 0L
        val textTag = Regex("<(?:w:|a:)?t(?:\\s[^>]*)?>(.*?)</(?:w:|a:)?t>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val shared = if (kind == "sheet") {
            val sharedXml = readEntry("xl/sharedStrings.xml")
            Regex("<si(?:\\s[^>]*)?>(.*?)</si>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(sharedXml)
                .map { match -> decode(textTag.findAll(match.groupValues[1]).joinToString("") { it.groupValues[1] }) }.toList()
        } else emptyList()
        return names.mapIndexed { index, name ->
            val entry = zip.getEntry(name) ?: return@mapIndexed ""
            require(entry.size in 0..8 * 1024 * 1024)
            expanded += entry.size
            require(expanded <= 32 * 1024 * 1024)
            val xml = readEntry(name)
            when (kind) {
                "word" -> Regex("<w:p(?:\\s[^>]*)?>(.*?)</w:p>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(xml)
                    .map { paragraph -> decode(textTag.findAll(paragraph.groupValues[1]).joinToString("") { it.groupValues[1] }).trim() }.filter(String::isNotBlank).joinToString("\n")
                "slides" -> "--- ${index + 1} ---\n" + textTag.findAll(xml).map { decode(it.groupValues[1]).trim() }.filter(String::isNotBlank).joinToString("\n")
                "sheet" -> {
                    val rows = Regex("<row(?:\\s[^>]*)?>(.*?)</row>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(xml).take(500).map { row ->
                        Regex("<c(\\s[^>]*)?>(.*?)</c>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(row.groupValues[1]).take(50).map { cell ->
                            val attributes = cell.groupValues[1]
                            val body = cell.groupValues[2]
                            val type = Regex("\\bt=\"([^\"]+)\"").find(attributes)?.groupValues?.get(1)
                            val raw = Regex("<v>(.*?)</v>", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1).orEmpty()
                            when (type) {
                                "s" -> shared.getOrNull(raw.toIntOrNull() ?: -1).orEmpty()
                                "inlineStr" -> decode(textTag.findAll(body).joinToString("") { it.groupValues[1] })
                                "b" -> if (raw == "1") "TRUE" else "FALSE"
                                else -> decode(raw.ifBlank { Regex("<f>(.*?)</f>", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1).orEmpty() })
                            }
                        }.joinToString("\t")
                    }.joinToString("\n")
                    "--- ${index + 1} ---\n$rows"
                }
                else -> ""
            }
        }.filter { it.isNotBlank() }
    }
}

private fun parseCsvRow(line: String): List<String> {
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var quoted = false
    var index = 0
    while (index < line.length) {
        val character = line[index]
        when {
            character == '"' && quoted && line.getOrNull(index + 1) == '"' -> { current.append('"'); index += 1 }
            character == '"' -> quoted = !quoted
            character == ',' && !quoted -> { cells += current.toString(); current.clear() }
            else -> current.append(character)
        }
        index += 1
    }
    cells += current.toString()
    return cells
}

private fun extractLegacyOfficeText(file: java.io.File, extension: String): List<String> = when (extension) {
    "xls" -> file.inputStream().use { input ->
        org.apache.poi.hssf.usermodel.HSSFWorkbook(input).use { workbook ->
            val formatter = org.apache.poi.ss.usermodel.DataFormatter()
            (0 until workbook.numberOfSheets.coerceAtMost(50)).map { sheetIndex ->
                val sheet = workbook.getSheetAt(sheetIndex)
                val rows = sheet.rowIterator().asSequence().take(500).map { row ->
                    val last = row.lastCellNum.toInt().coerceIn(0, 50)
                    (0 until last).joinToString("\t") { column -> row.getCell(column)?.let(formatter::formatCellValue).orEmpty() }
                }.joinToString("\n")
                "--- ${sheetIndex + 1} ---\n$rows"
            }
        }
    }
    "doc" -> file.inputStream().use { input ->
        org.apache.poi.hwpf.HWPFDocument(input).use { document ->
            org.apache.poi.hwpf.extractor.WordExtractor(document).use { extractor -> extractor.paragraphText.map(String::trim).filter(String::isNotBlank) }
        }
    }
    "ppt" -> file.inputStream().use { input ->
        org.apache.poi.hslf.usermodel.HSLFSlideShow(input).use { presentation ->
            presentation.slides.mapIndexed { index, slide ->
                val text = slide.textParagraphs.flatten().joinToString("\n") { paragraph ->
                    paragraph.textRuns.joinToString("") { run -> run.rawText }.trim()
                }
                "--- ${index + 1} ---\n$text"
            }
        }
    }
    "rtf" -> listOf(file.readText().replace(Regex("\\\\'[0-9a-fA-F]{2}"), "").replace(Regex("\\\\[a-zA-Z]+-?\\d* ?|[{}]"), " ").replace(Regex("\\s+"), " ").trim())
    else -> emptyList()
}

@Composable
private fun OfficeDocumentPreview(kind: String, sections: List<String>) {
    when (kind) {
        "word" -> Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 28.dp, vertical = 38.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                sections.flatMap { it.lines() }.filter(String::isNotBlank).forEach { paragraph ->
                    Text(paragraph, color = Color(0xFF202124), fontFamily = FontFamily.Serif, fontSize = 15.sp, lineHeight = 25.sp)
                }
            }
        }
        "slides" -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            sections.forEachIndexed { index, section ->
                val lines = section.lines().filter { it.isNotBlank() && !it.trim().matches(Regex("--- \\d+ ---")) }
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Color(0xFFF4F7FA)).border(1.dp, Color(0xFFD5DCE3), RoundedCornerShape(8.dp))) {
                    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp)) {
                        lines.firstOrNull()?.let { Text(it, color = Color(0xFF17202B), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) }
                        Box(Modifier.fillMaxWidth().height(3.dp).background(GrassGreen))
                        Spacer(Modifier.height(10.dp))
                        lines.drop(1).forEach { Text(it, color = Color(0xFF34404D), fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                    }
                    Text("${index + 1}", color = Color(0xFF66717E), fontSize = 10.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(9.dp))
                }
            }
        }
        "sheet" -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            nonEmptySheets(sections).forEachIndexed { index, section ->
                val sheetNumber = Regex("^--- (\\d+) ---").find(section)?.groupValues?.get(1) ?: "${index + 1}"
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).border(1.dp, TextPrimary.copy(alpha = .14f), RoundedCornerShape(8.dp))) {
                    Text(L("工作表 $sheetNumber", "Sheet $sheetNumber"), Modifier.fillMaxWidth().background(GrassGreen.copy(alpha = .15f)).padding(10.dp), color = AccentText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Column(Modifier.horizontalScroll(rememberScrollState()).background(Color.White)) {
                        section.lines().filter { it.isNotBlank() && !it.trim().matches(Regex("--- \\d+ ---")) }.take(500).forEachIndexed { rowIndex, row ->
                            Row(Modifier.background(if (rowIndex == 0) Color(0xFFEDF5E9) else Color.White)) {
                                row.split('\t').take(50).forEach { cell ->
                                    Text(cell, Modifier.width(120.dp).heightIn(min = 34.dp).border(.5.dp, Color(0xFFD9DEE5)).padding(7.dp), color = Color(0xFF202124), maxLines = 3, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        else -> Text(sections.joinToString("\n"), Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).clip(RoundedCornerShape(7.dp)).background(PanelHigh).padding(14.dp), color = TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun FilePreviewDialog(file: java.io.File, meta: ChatAttachmentMeta, onDownload: () -> Unit, onDismiss: () -> Unit) {
    val kind = chatAttachmentKind(meta)
    var videoView by remember { mutableStateOf<android.widget.VideoView?>(null) }
    var videoPlaying by remember { mutableStateOf(false) }
    var videoPosition by remember { mutableIntStateOf(0) }
    var videoDuration by remember { mutableIntStateOf(0) }
    val textSections by produceState<List<String>?>(initialValue = null, file.absolutePath, kind) {
        value = withContext(Dispatchers.IO) { runCatching {
            when (kind) {
                "text" -> listOf(file.bufferedReader().use { it.readText().take(2 * 1024 * 1024) })
                "word", "sheet" -> extractOfficeText(file, kind)
                else -> emptyList()
            }
        }.getOrDefault(emptyList()) }
    }
    LaunchedEffect(videoPlaying, videoView) { while (videoPlaying) { videoPosition = videoView?.currentPosition ?: 0; videoDuration = videoView?.duration?.coerceAtLeast(0) ?: 0; kotlinx.coroutines.delay(100) } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(PageBg).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(58.dp).background(Panel).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(meta.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, color = TextPrimary); Text("${meta.mime} · ${humanFileSize(meta.size)}", fontSize = 10.sp, color = TextPrimary.copy(alpha = .55f)) }
                CircleIconButton(Icons.Rounded.Download, L("下载文件", "Download file")) { onDownload() }
                Spacer(Modifier.width(7.dp))
                CircleIconButton(Icons.Rounded.Close, L("关闭", "Close")) { onDismiss() }
            }
            Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                when (kind) {
                    "audio" -> LocalAudioFilePlayer(file, meta, false)
                    "video" -> Column(Modifier.fillMaxSize()) {
                        AndroidView(factory = { ctx -> android.widget.VideoView(ctx).also { view -> view.setVideoPath(file.absolutePath); view.setOnPreparedListener { videoDuration = it.duration }; videoView = view } }, modifier = Modifier.weight(1f).fillMaxWidth().background(Color.Black))
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircleIconButton(if (videoPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, L("播放/暂停", "Play/pause")) { videoView?.let { if (it.isPlaying) { it.pause(); videoPlaying = false } else { it.start(); videoPlaying = true } } }
                            Slider(videoPosition.toFloat(), { videoPosition = it.toInt(); videoView?.seekTo(videoPosition) }, valueRange = 0f..videoDuration.coerceAtLeast(1).toFloat(), modifier = Modifier.weight(1f), colors = SliderDefaults.colors(thumbColor = GrassGreen, activeTrackColor = GrassGreen))
                            Text("${mediaClock(videoPosition)} / ${mediaClock(videoDuration)}", color = TextPrimary.copy(alpha = .7f), fontSize = 11.sp)
                        }
                    }
                    "image" -> AsyncImage(model = file, contentDescription = meta.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    "pdf" -> PdfFileViewer(file)
                    "archive" -> LocalFilePreview(file, kind)
                    "slides" -> if (file.extension.equals("pptx", ignoreCase = true)) LocalFilePreview(file, kind)
                        else Text(L("此旧版演示文稿需要先另存为 PPTX 或 PDF 才能显示实际页面", "Save this legacy presentation as PPTX or PDF to view its pages"), color = TextPrimary, textAlign = TextAlign.Center)
                    "text", "word", "sheet" -> when {
                        textSections == null -> CircularProgressIndicator(color = AccentText)
                        textSections.isNullOrEmpty() -> Text(L("无法解析此文件的可预览内容", "No previewable content could be parsed from this file"), color = TextPrimary.copy(alpha = .68f), textAlign = TextAlign.Center)
                        else -> OfficeDocumentPreview(kind, textSections.orEmpty())
                    }
                    else -> Text(L("此格式暂无内嵌内容视图。长按消息气泡可下载后用系统应用打开。", "No embedded viewer is available. Long-press the message to download and open it in a system app."), color = TextPrimary.copy(alpha = .68f), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatImageBubble(
    model: Any,
    description: String,
    onLongClick: () -> Unit,
    onDownload: (() -> Unit)? = null,
    alpha: Float = 1f,
) {
    val imageLoader = rememberAnimatedImageLoader()
    var showZoom by remember(model) { mutableStateOf(false) }
    var imageAspect by remember(model) { mutableStateOf(1f) }
    AsyncImage(
        model = model,
        imageLoader = imageLoader,
        contentDescription = description,
        contentScale = ContentScale.Fit,
        onSuccess = { result ->
            val image = result.result.image
            if (image.width > 0 && image.height > 0) imageAspect = image.width.toFloat() / image.height
        },
        modifier = Modifier.width(minOf(180f, 180f * imageAspect).dp).aspectRatio(imageAspect).clip(RoundedCornerShape(8.dp))
            .graphicsLayer { this.alpha = alpha }
            .combinedClickable(onClick = { showZoom = true }, onLongClick = onLongClick),
    )
    if (showZoom) FullscreenImageViewer(model, description, { showZoom = false }, onDownload)
}

@Composable
private fun FullscreenImageViewer(model: Any, description: String, onClose: () -> Unit, onDownload: (() -> Unit)? = null) {
        Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            var scale by remember { mutableStateOf(1f) }
            var offsetX by remember { mutableStateOf(0f) }
            var offsetY by remember { mutableStateOf(0f) }
            val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                scale = (scale * zoomChange).coerceIn(1f, 5f)
                offsetX += panChange.x
                offsetY += panChange.y
            }
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = .95f)).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = model,
                    imageLoader = rememberAnimatedImageLoader(),
                    contentDescription = description,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY,
                    ).transformable(transformState),
                )
                CircleIconButton(Icons.Rounded.Close, L("关闭", "Close"), Modifier.align(Alignment.TopEnd).padding(16.dp), onClick = onClose)
                if (onDownload != null) CircleIconButton(Icons.Rounded.Download, L("下载", "Download"), Modifier.align(Alignment.TopStart).padding(16.dp)) { onDownload() }
            }
        }
}

@Composable
private fun PdfFileViewer(file: java.io.File) {
    var finished by remember(file.absolutePath) { mutableStateOf(false) }
    val pages by produceState<List<android.graphics.Bitmap>>(initialValue = emptyList(), file.absolutePath) {
        value = withContext(Dispatchers.IO) { runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor -> PdfRenderer(descriptor).use { renderer ->
                (0 until renderer.pageCount.coerceAtMost(20)).map { index -> renderer.openPage(index).use { page ->
                    val scale = minOf(1f, 1400f / page.width.coerceAtLeast(1), 2000f / page.height.coerceAtLeast(1))
                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888).also { bitmap ->
                        val matrix = android.graphics.Matrix().apply { postScale(scale, scale) }
                        page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                } }
            } }
        }.getOrDefault(emptyList()) }
        finished = true
    }
    if (!finished) CircularProgressIndicator(color = AccentText)
    else if (pages.isEmpty()) Text(L("无法解析此 PDF 文件", "Unable to parse this PDF"), color = TextPrimary.copy(alpha = .68f))
    else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) { items(pages) { bitmap -> Image(bitmap.asImageBitmap(), null, Modifier.fillMaxWidth().background(Color.White), contentScale = ContentScale.FillWidth) } }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileAttachmentBubble(message: ChatMessage, repository: MctierRepository, onLongClick: () -> Unit) {
    val meta = message.attachment ?: return
    val kind = chatAttachmentKind(meta)
    var localFile by remember(message.id, message.attachmentPath) { mutableStateOf<java.io.File?>(message.attachmentPath?.let { java.io.File(it) }?.takeIf { it.isFile }) }
    var loading by remember(message.id) { mutableStateOf(false) }
    var showPreview by remember(message.id) { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(message.id, meta.id) {
        if (kind in setOf("audio", "image", "video") && localFile == null) {
            loading = true
            repository.fetchChatAttachment(message) { file -> localFile = file; loading = false }
        }
    }
    fun open() {
        localFile?.let { showPreview = true; return }
        loading = true
        repository.fetchChatAttachment(message) { file ->
            localFile = file
            loading = false
            showPreview = file != null
            if (file == null) android.widget.Toast.makeText(context, L("文件预览加载失败，发送者可能已离线", "Failed to load preview; the sender may be offline"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val videoThumbnail by produceState<android.graphics.Bitmap?>(initialValue = null, localFile?.absolutePath, kind) {
        value = if (kind == "video" && localFile != null) withContext(Dispatchers.IO) {
            runCatching {
                android.media.MediaMetadataRetriever().let { retriever ->
                    try { retriever.setDataSource(localFile!!.absolutePath); retriever.getFrameAtTime(0, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }
                    finally { retriever.release() }
                }
            }.getOrNull()
        } else null
    }
    if (kind == "audio" && localFile != null) {
        Box(Modifier.combinedClickable(onClick = ::open, onLongClick = onLongClick)) { LocalAudioFilePlayer(localFile!!, meta, message.mine) }
    } else if (kind == "image" && localFile != null) {
        ChatImageBubble(
            model = localFile!!,
            description = meta.name,
            onLongClick = onLongClick,
            onDownload = { repository.saveChatAttachment(message) { ok -> android.widget.Toast.makeText(context, if (ok) L("已下载到 Download/MCTier", "Downloaded to Download/MCTier") else L("下载文件失败", "File download failed"), android.widget.Toast.LENGTH_SHORT).show() } },
        )
    } else if (kind in setOf("image", "video")) {
        Box(
            Modifier.widthIn(min = 220.dp, max = 280.dp).height(190.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black)
                .combinedClickable(onClick = ::open, onLongClick = onLongClick),
            contentAlignment = Alignment.Center,
        ) {
            when {
                kind == "image" && localFile != null -> AsyncImage(model = localFile, contentDescription = meta.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                kind == "video" && videoThumbnail != null -> Image(videoThumbnail!!.asImageBitmap(), meta.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (loading) CircularProgressIndicator(Modifier.size(23.dp), strokeWidth = 2.dp, color = AccentText)
                    else Icon(if (kind == "video") Icons.Rounded.PlayArrow else Icons.Rounded.Description, null, tint = Color.White.copy(alpha = .72f))
                    Text(if (loading) L("正在加载预览", "Loading preview") else meta.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White.copy(alpha = .72f), fontSize = 11.sp)
                }
            }
            if (kind == "video" && localFile != null) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = .66f)).border(1.dp, Color.White.copy(alpha = .28f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, L("播放视频", "Play video"), tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = .62f)).padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(meta.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White, fontSize = 11.sp)
                    Text(humanFileSize(meta.size), color = Color.White.copy(alpha = .7f), fontSize = 10.sp)
                }
            }
        }
    } else Row(
        Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(14.dp)).background(if (message.mine) GrassGreen else PanelHigh)
            .combinedClickable(onClick = ::open, onLongClick = onLongClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(TextPrimary.copy(alpha = .12f)), contentAlignment = Alignment.Center) { if (loading) CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 2.dp, color = TextPrimary) else Icon(Icons.Rounded.Description, null, tint = if (message.mine) OnAccent else GrassGreen) }
        Column(Modifier.weight(1f)) { Text(meta.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, color = if (message.mine) OnAccent else TextPrimary, fontSize = 13.sp); Text("${meta.mime} · ${humanFileSize(meta.size)}", maxLines = 1, overflow = TextOverflow.Ellipsis, color = (if (message.mine) OnAccent else TextPrimary).copy(alpha = .65f), fontSize = 10.sp) }
    }
    if (showPreview && localFile != null) FilePreviewDialog(
        localFile!!,
        meta,
        onDownload = { repository.saveChatAttachment(message) { ok -> android.widget.Toast.makeText(context, if (ok) L("已下载到 Download/MCTier", "Downloaded to Download/MCTier") else L("下载文件失败", "File download failed"), android.widget.Toast.LENGTH_SHORT).show() } },
        onDismiss = { showPreview = false },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatBubble(
    message: ChatMessage,
    repository: MctierRepository,
    modifier: Modifier = Modifier,
    avatarData: String? = null,
    onAvatarClick: () -> Unit = {},
    highlighted: Boolean = false,
    onQuote: (ChatMessage) -> Unit = {},
    onJumpToQuote: (ChatMessage) -> Unit = {},
    privatePeerId: String? = null,
) {
    val builtinId = if (message.type == "text" && !message.recalled) BuiltinEmojiMessage.decode(message.content) else null
    // 名字与时间戳与气泡左/右边缘对齐：需避开头像占用的宽度（头像 34dp + 间距 8dp = 42dp，再留 4dp 视觉内缩）
    val labelStart = if (message.mine) 4.dp else 46.dp
    val labelEnd = if (message.mine) 46.dp else 4.dp
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var showActions by remember(message.id) { mutableStateOf(false) }
    var transcribingVoice by remember(message.id) { mutableStateOf(false) }
    var transcriptionStatus by remember(message.id) { mutableStateOf("") }
    var voiceTranscript by remember(message.id) { mutableStateOf<String?>(null) }
    var voiceTranscriptError by remember(message.id) { mutableStateOf<String?>(null) }
    var recallClock by remember(message.id) { mutableStateOf(System.currentTimeMillis()) }
    val canRecall = message.mine && message.delivery == null && !message.recalled && recallClock - message.timestamp <= ChatRecallWindowMs
    fun openActions() {
        recallClock = System.currentTimeMillis()
        showActions = true
    }
    fun recallMessage() {
        when (repository.recallChat(message.id, privatePeerId)) {
            RecallChatResult.Success -> Unit
            RecallChatResult.Expired -> android.widget.Toast.makeText(context, L("撤回时间已超过，无法撤回", "The recall window has expired"), android.widget.Toast.LENGTH_SHORT).show()
            RecallChatResult.Unavailable -> android.widget.Toast.makeText(context, L("消息无法撤回", "The message cannot be recalled"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(showActions, message.timestamp, message.mine, message.recalled) {
        if (!showActions || !message.mine || message.recalled) return@LaunchedEffect
        val remaining = ChatRecallWindowMs - (System.currentTimeMillis() - message.timestamp)
        if (remaining >= 0L) {
            kotlinx.coroutines.delay(remaining + 1L)
            recallClock = System.currentTimeMillis()
        }
    }
    val highlightAlpha = remember(message.id) { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(highlighted) {
        if (!highlighted) {
            highlightAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        repeat(3) {
            highlightAlpha.animateTo(0.22f, animationSpec = androidx.compose.animation.core.tween(200))
            highlightAlpha.animateTo(1f, animationSpec = androidx.compose.animation.core.tween(200))
        }
    }
    Column(
        horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start,
        modifier = modifier.fillMaxWidth(),
    ) {
        // 名字标签（位于头像与气泡上方）
        Text(
            if (message.mine) L("我", "Me") else message.playerName.ifBlank { L("玩家", "Player") },
            fontSize = 12.sp,
            color = if (message.mine) TextPrimary.copy(alpha = 0.5f) else GrassGreen,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = labelStart, end = labelEnd, bottom = 3.dp),
        )
        // 头像与气泡同处一行并顶部对齐（头像顶部与气泡顶部齐平）
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = if (message.mine) Arrangement.End else Arrangement.Start,
            modifier = Modifier.fillMaxWidth(),
        ) {
            val visualMessage = !message.recalled && (builtinId != null || message.type == "image" || (message.type == "file" && message.attachment?.let { chatAttachmentKind(it) in setOf("image", "video") } == true))
            if (!message.mine) { ChatAvatar(message, avatarData); Spacer(Modifier.width(6.dp)); if (!visualMessage) BubbleTail(mine = false) }
            Box(
                modifier = Modifier
                    .weight(1f, fill = false),
            ) {
                val shape = RoundedCornerShape(14.dp)
                if (message.recalled) {
                    Box(
                        Modifier.clip(shape).background(PanelHigh)
                            .combinedClickable(onClick = {}, onLongClick = { openActions() })
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            L("此消息已撤回", "This message was recalled"),
                            color = TextPrimary.copy(alpha = 0.8f), fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.graphicsLayer { alpha = highlightAlpha.value },
                        )
                    }
                } else if (builtinId != null) {
                    val emojiState by repository.state.collectAsStateWithLifecycle()
                    val emojiFile = repository.builtinEmojiFile(builtinId)
                    if (emojiFile != null) {
                        ChatImageBubble(
                            model = emojiFile, description = L("内置表情", "Built-in emoji"), onLongClick = ::openActions, alpha = highlightAlpha.value,
                            onDownload = { repository.saveBuiltinEmojiToGallery(builtinId) { ok -> android.widget.Toast.makeText(context, if (ok) L("已保存到相册 Pictures/MCTier", "Saved to Pictures/MCTier") else L("保存失败", "Save failed"), android.widget.Toast.LENGTH_SHORT).show() } },
                        )
                    } else {
                        TextButton(onClick = { repository.retryBuiltinEmojiSync() }, enabled = emojiState.emojiBuiltinError != null) {
                            Text(when {
                                emojiState.emojiBuiltinSyncing -> L("正在准备内置表情…", "Preparing built-in emoji…")
                                emojiState.emojiBuiltinError != null -> L("表情准备失败，点击重试", "Emoji preparation failed. Tap to retry")
                                else -> L("此内置表情不可用，请更新应用", "This emoji is unavailable. Please update the app")
                            }, color = TextPrimary)
                        }
                    }
                } else if (message.type == "voice" && message.imageBase64 != null) {
                    Column(
                        horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val voiceDuration = remember(message.id) { runCatching { org.json.JSONObject(message.content).optDouble("duration", 0.0).toFloat() }.getOrDefault(0f) }
                        VoiceMessagePlayer(message.imageBase64, message.mine, voiceDuration, ::openActions)
                        when {
                            transcribingVoice -> Row(
                                Modifier.clip(RoundedCornerShape(10.dp)).background(PanelHigh).padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = AccentText)
                                Text(transcriptionStatus.ifBlank { L("正在识别语音…", "Transcribing voice…") }, color = TextPrimary.copy(alpha = .72f), fontSize = 12.sp)
                            }
                            voiceTranscriptError != null -> Text(
                                voiceTranscriptError.orEmpty(),
                                Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(10.dp)).background(PanelHigh).border(1.dp, DangerRed.copy(alpha = .28f), RoundedCornerShape(10.dp)).padding(horizontal = 11.dp, vertical = 9.dp),
                                color = DangerRed,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                            voiceTranscript != null -> SelectionContainer {
                                Text(
                                    voiceTranscript.orEmpty().ifBlank { L("未识别到清晰的语音内容", "No clear speech was recognized") },
                                    Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(10.dp)).background(PanelHigh).padding(horizontal = 11.dp, vertical = 9.dp),
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                )
                            }
                        }
                    }
                } else if (message.type == "file" && message.attachment != null) {
                    FileAttachmentBubble(message, repository, ::openActions)
                } else if (message.type == "image" && message.imageBase64 != null) {
                    val imageBytes = remember(message.id) {
                        runCatching {
                            val raw = message.imageBase64.substringAfter("base64,", message.imageBase64)
                            android.util.Base64.decode(raw, android.util.Base64.DEFAULT)
                        }.getOrNull()
                    }
                    if (imageBytes != null) {
                        ChatImageBubble(
                            model = imageBytes,
                            description = L("图片", "Image"),
                            onLongClick = ::openActions,
                            onDownload = { repository.saveChatImageToGallery(message.imageBase64) { ok -> android.widget.Toast.makeText(context, if (ok) L("已保存到相册 Pictures/MCTier", "Saved to Pictures/MCTier") else L("保存失败", "Save failed"), android.widget.Toast.LENGTH_SHORT).show() } },
                            alpha = highlightAlpha.value,
                        )
                    } else {
                        Box(Modifier.clip(shape).background(PanelHigh).padding(14.dp)) { Text(L("[图片加载失败]", "[Image failed]"), color = TextPrimary.copy(alpha = 0.7f)) }
                    }
                } else {
                    // 解析引用回复：内容以 "> @名字 摘要\n实际内容" 开头
                    val parsedReply = parseChatReply(message.content)
                    val bodyText = parsedReply?.body ?: message.content
                    Box(
                        Modifier.clip(shape).background(if (message.mine) GrassGreen else PanelHigh)
                            .combinedClickable(onClick = {}, onLongClick = { openActions() })
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Column {
                            if (parsedReply != null && parsedReply.quoteLine.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onJumpToQuote(message) }.padding(bottom = 6.dp),
                                ) {
                                    Box(Modifier.width(3.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(if (message.mine) OnAccent else GrassGreen))
                                    Spacer(Modifier.width(6.dp))
                                    Text(parsedReply.quoteLine, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        color = if (message.mine) OnAccent.copy(alpha = 0.7f) else TextPrimary.copy(alpha = 0.6f))
                                }
                            }
                            ChatMessageText(
                                bodyText,
                                if (message.mine) OnAccent else TextPrimary.copy(alpha = 0.92f),
                                Modifier.graphicsLayer { alpha = highlightAlpha.value },
                            )
                        }
                    }
                }
            }
            if (message.mine) { if (!visualMessage) BubbleTail(mine = true); Spacer(Modifier.width(6.dp)); ChatAvatar(message, avatarData, editable = true, onClick = onAvatarClick) }
        }
        // 发送时间（气泡底部）
        Row(
            modifier = Modifier.padding(start = labelStart, end = labelEnd, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(formatChatClock(message.timestamp) + when (message.delivery) { "sending" -> L(" · 发送中…", " · Sending…"); "failed" -> L(" · 发送失败", " · Send failed"); else -> "" }, fontSize = 10.sp, color = TextPrimary.copy(alpha = 0.32f))
        }
        DropdownMenu(expanded = showActions, onDismissRequest = { showActions = false }) {
            if (!message.recalled) {
                DropdownMenuItem(
                    text = { Text(L("引用消息", "Quote message")) },
                    onClick = { showActions = false; onQuote(message) },
                )
                DropdownMenuItem(
                    text = { Text(L("复制消息", "Copy message")) },
                    onClick = {
                        clipboard.setText(AnnotatedString(if (message.type == "image") L("[图片]", "[Image]") else if (message.type == "file") message.attachment?.name ?: L("[文件]", "[File]") else visibleChatContent(message.content)))
                        android.widget.Toast.makeText(context, L("消息已复制", "Message copied"), android.widget.Toast.LENGTH_SHORT).show()
                        showActions = false
                    },
                )
                if (message.type == "voice" && message.imageBase64 != null) {
                    DropdownMenuItem(
                        text = { Text(L("语音转文字", "Transcribe voice")) },
                        onClick = {
                            showActions = false
                            transcribingVoice = true
                            voiceTranscript = null
                            voiceTranscriptError = null
                            transcriptionStatus = ""
                            VoiceMessageTranscriber.transcribe(context, message.imageBase64, onProgress = { transcriptionStatus = it }) { result ->
                                transcribingVoice = false
                                result.onSuccess { voiceTranscript = it }.onFailure {
                                    voiceTranscriptError = it.message ?: L("离线语音识别失败，请重试", "Offline transcription failed. Please try again.")
                                }
                            }
                        },
                    )
                }
                if (message.type == "file" && message.attachment != null) {
                    if (chatAttachmentKind(message.attachment) == "image") {
                        DropdownMenuItem(
                            text = { Text(L("添加到表情库", "Add to Emoji Library")) },
                            onClick = {
                                repository.addChatAttachmentAsEmoji(message, "custom") { ok ->
                                    android.widget.Toast.makeText(context, if (ok) L("已添加到表情库", "Added to Emoji Library") else L("添加表情失败，请检查格式、大小或表情库容量", "Failed to add emoji. Check its format, size, or library capacity"), android.widget.Toast.LENGTH_SHORT).show()
                                }
                                showActions = false
                            },
                        )
                    }
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Download, null, tint = AccentText) },
                        text = { Text(L("下载文件", "Download file")) },
                        onClick = {
                            showActions = false
                            repository.saveChatAttachment(message) { ok -> android.widget.Toast.makeText(context, if (ok) L("已下载到 Download/MCTier", "Downloaded to Download/MCTier") else L("下载文件失败", "File download failed"), android.widget.Toast.LENGTH_SHORT).show() }
                        },
                    )
                }
                if (message.type == "image" && message.imageBase64 != null) {
                    DropdownMenuItem(
                        text = { Text(L("添加到表情库", "Add to Emoji Library")) },
                        onClick = {
                            repository.addChatImageAsEmoji(message.imageBase64, "custom") { ok ->
                                android.widget.Toast.makeText(context, if (ok) L("已添加到表情库", "Added to Emoji Library") else L("添加表情失败，请检查格式、大小或表情库容量", "Failed to add emoji. Check its format, size, or library capacity"), android.widget.Toast.LENGTH_SHORT).show()
                            }
                            showActions = false
                        },
                    )
                }
            }
            if (canRecall) {
                DropdownMenuItem(
                    text = { Text(L("撤回消息", "Recall message")) },
                    onClick = { showActions = false; recallMessage() },
                )
            }
            DropdownMenuItem(
                text = { Text(L("删除消息", "Delete message"), color = Color(0xFFE5484D)) },
                onClick = { showActions = false; repository.deleteChat(message.id) },
            )
        }
    }
}

// ============================ 文件 ============================
@Composable
private fun FilesTab(state: MctierUiState, repository: MctierRepository) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("${state.settings.playerName}-Android共享") }
    var password by remember { mutableStateOf("") }
    var browsing by remember { mutableStateOf<RemoteShareEntry?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            repository.addSharedFolder(uri, name, password)
            android.widget.Toast.makeText(context, L("已开始共享该文件夹", "Started sharing the folder"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val current = browsing
    // 大厅内的共享实时自动刷新(对齐桌面端，无需手动点刷新)
    LaunchedEffect(Unit) {
        while (true) {
            repository.refreshRemoteShares()
            kotlinx.coroutines.delay(15000)
        }
    }
    if (current != null) {
        RemoteBrowser(current, repository) { browsing = null }
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard {
                Text(L("共享我的文件夹", "Share My Folder"), fontWeight = FontWeight.Bold, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(L("同大厅的电脑端可浏览并下载你共享的文件夹", "Desktop members in the lobby can browse and download your shared folder"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.5f))
                Spacer(Modifier.height(14.dp))
                MctierField(name, { name = it }, L("共享名称", "Share name"))
                Spacer(Modifier.height(10.dp))
                MctierField(password, { password = it }, L("访问密码（可留空）", "Access password (optional)"))
                Spacer(Modifier.height(14.dp))
                PrimaryButton(L("选择文件夹并共享", "Select a folder to share"), icon = Icons.Rounded.Add) {
                    FeatureGate.run(context, "folder", L("文件夹共享须知", "Folder Sharing Notice")) { launcher.launch(null) }
                }
            }
        }
        items(state.sharedFolders, key = { it.id }) { SharedFolderRow(it, repository) }
        if (state.downloadedFiles.isNotEmpty()) {
            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Download, null, tint = GrassGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(L("已下载文件（保存路径）", "Downloaded files (save path)"), fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
                        TextButton(onClick = { repository.clearDownloadedFiles() }) { Text(L("清空", "Clear"), color = DangerRed, fontSize = 12.sp) }
                    }
                    Spacer(Modifier.height(8.dp))
                    val clipboard = LocalClipboardManager.current
                    val ctx = LocalContext.current
                    state.downloadedFiles.forEach { path ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(path.substringAfterLast('/'), color = TextPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(path, color = TextPrimary.copy(alpha = 0.5f), fontSize = 11.sp)
                            }
                            CircleIconButton(Icons.Rounded.ContentCopy, L("复制路径", "Copy path")) {
                                clipboard.setText(AnnotatedString(path))
                                android.widget.Toast.makeText(ctx, L("已复制完整路径", "Full path copied"), android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Text(L("大厅内的共享", "Shares in lobby"), fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
                CircleIconButton(Icons.Rounded.Refresh, L("刷新", "Refresh")) { repository.refreshRemoteShares() }
            }
        }
        if (state.remoteShares.isEmpty()) {
            item { Text(L("暂无其他玩家的共享，点刷新试试", "No shares from others yet, tap refresh"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.45f)) }
        }
        items(state.remoteShares, key = { it.shareId }) { entry ->
            SectionCard(padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { browsing = entry }) {
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(GrassGreen.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Folder, null, tint = GrassGreen)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.shareName, fontWeight = FontWeight.SemiBold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(L("来自 ${entry.ownerName}${if (entry.hasPassword) " · 需密码" else ""}", "From ${entry.ownerName}${if (entry.hasPassword) " · password" else ""}"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.5f))
                    }
                    Icon(Icons.AutoMirrored.Rounded.Send, L("浏览", "Browse"), tint = TextPrimary.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun SharedFolderRow(folder: SharedFolder, repository: MctierRepository) {
    SectionCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(DirtBrown.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Folder, null, tint = DirtBrown)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(folder.name, fontWeight = FontWeight.SemiBold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (folder.password != null) L("已加密 · 端口 14539", "Encrypted - port 14539") else L("公开 · 端口 14539", "Public - port 14539"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.5f))
            }
            IconButton(onClick = { repository.removeSharedFolder(folder.id) }) { Icon(Icons.Rounded.Close, L("移除", "Remove"), tint = DangerRed) }
        }
    }
}

@Composable
internal fun RemoteFileSelectionBar(
    files: List<RemoteFileInfo>,
    selectedPaths: List<String>,
    onSelectionChanged: (List<String>) -> Unit,
    onDownload: (List<RemoteFileInfo>) -> Unit,
) {
    val selectable = files.filter { !it.isDir }.distinctBy { it.path }
    if (selectable.isEmpty()) return
    val selected = selectable.filter { it.path in selectedPaths }
    val allSelected = selected.size == selectable.size
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(L("已选 ${selected.size} 个文件", "${selected.size} selected"),
                fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.75f), modifier = Modifier.weight(1f))
            TextButton(onClick = { onSelectionChanged(if (allSelected) emptyList() else selectable.map { it.path }) }) {
                Text(if (allSelected) L("取消全选", "Deselect all") else L("全选", "Select all"), color = GrassGreen)
            }
        }
        if (selected.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onSelectionChanged(emptyList()) }) {
                    Text(L("清空", "Clear"), color = TextPrimary.copy(alpha = 0.65f))
                }
                Box(Modifier.weight(1f)) {
                    PrimaryButton(L("下载选中", "Download selected")) { onDownload(selected) }
                }
            }
        }
    }
}

@Composable
private fun RemoteBrowser(entry: RemoteShareEntry, repository: MctierRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    var path by remember { mutableStateOf("") }
    var files by remember { mutableStateOf<List<RemoteFileInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var loadKey by remember { mutableIntStateOf(0) }
    val selectedPaths = remember { mutableStateListOf<String>() }

    LaunchedEffect(path, loadKey) {
        selectedPaths.clear()
        loading = true; error = null
        repository.browseRemoteFiles(entry, path, password.ifBlank { null },
            onResult = { files = it; loading = false },
            onError = { error = it; loading = false; files = emptyList() })
    }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, L("返回", "Back")) {
                if (path.isBlank()) onBack() else path = path.substringBeforeLast('/', "")
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.shareName, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (path.isBlank()) "/" else "/$path", fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (entry.hasPassword) {
            Spacer(Modifier.height(8.dp))
            MctierField(password, { password = it }, L("访问密码", "Access password"))
            Spacer(Modifier.height(4.dp))
            PrimaryButton(L("确认密码并刷新", "Confirm and refresh")) { loadKey++ }
        }
        Spacer(Modifier.height(10.dp))
        if (!loading && error == null) {
            RemoteFileSelectionBar(files, selectedPaths,
                onSelectionChanged = { paths -> selectedPaths.clear(); selectedPaths.addAll(paths) },
                onDownload = { selected ->
                    repository.downloadRemoteFiles(entry, selected, password.ifBlank { null },
                        onResult = { p -> android.widget.Toast.makeText(context, L("已下载到 $p", "Downloaded to $p"), android.widget.Toast.LENGTH_LONG).show() },
                        onError = { e -> android.widget.Toast.makeText(context, e, android.widget.Toast.LENGTH_SHORT).show() })
                },
            )
            Spacer(Modifier.height(8.dp))
        }
        when {
            loading -> Box(Modifier.fillMaxWidth().padding(top = 30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = GrassGreen) }
            error != null -> Text(if (error!!.contains(L("密码错误", "Wrong password"))) error!! else "加载失败：$error", color = DangerRed)
            files.isEmpty() -> Text(L("此目录为空", "This folder is empty"), color = TextPrimary.copy(alpha = 0.45f))
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(files, key = { it.path }) { file ->
                    val dlState by repository.state.collectAsState()
                    val downloadKey = repository.downloadKey(entry, file)
                    val pct = dlState.downloadProgress[downloadKey]
                    val selected = file.path in selectedPaths
                    SectionCard(padding = 12.dp) {
                      Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!file.isDir) {
                                Checkbox(
                                    checked = selected,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (file.path !in selectedPaths) selectedPaths.add(file.path)
                                        } else {
                                            selectedPaths.remove(file.path)
                                        }
                                    },
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Icon(if (file.isDir) Icons.Rounded.Folder else Icons.Rounded.Description, null, tint = if (file.isDir) DirtBrown else GrassGreen)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f).then(if (file.isDir) Modifier.clickable { path = file.path } else Modifier)) {
                                Text(file.name, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (file.isDir) L("文件夹", "Folder") else formatSize(file.size), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.5f))
                            }
                            if (!file.isDir) {
                                if (pct != null) {
                                    IconButton(onClick = {
                                        repository.cancelRemoteDownload(entry, file)
                                        android.widget.Toast.makeText(context, L("已取消下载", "Download canceled"), android.widget.Toast.LENGTH_SHORT).show()
                                    }) { Icon(Icons.Rounded.Close, L("取消下载", "Cancel download"), tint = DangerRed) }
                                    Text(if (pct >= 0) "$pct%" else L("下载中", "Downloading"), fontSize = 12.sp, color = GrassGreen)
                                } else {
                                    IconButton(onClick = {
                                        repository.downloadRemoteFile(entry, file, password.ifBlank { null },
                                            onResult = { p -> android.widget.Toast.makeText(context, L("已下载到 $p", "Downloaded to $p"), android.widget.Toast.LENGTH_LONG).show() },
                                            onError = { e -> android.widget.Toast.makeText(context, L("下载失败：$e", "Download failed: $e"), android.widget.Toast.LENGTH_SHORT).show() })
                                    }) { Icon(Icons.Rounded.Download, L("下载", "Download"), tint = GrassGreen) }
                                }
                            }
                        }
                        if (pct != null) {
                            Spacer(Modifier.height(8.dp))
                            if (pct >= 0) {
                                LinearProgressIndicator(
                                    progress = { pct / 100f },
                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                    color = GrassGreen, trackColor = PanelHigh,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                    color = GrassGreen, trackColor = PanelHigh,
                                )
                            }
                        }
                      }
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

private fun formatSize(size: Long): String = when {
    size >= 1024L * 1024 * 1024 -> "%.1f GB".format(size / 1024.0 / 1024 / 1024)
    size >= 1024L * 1024 -> "%.1f MB".format(size / 1024.0 / 1024)
    size >= 1024 -> "%.1f KB".format(size / 1024.0)
    else -> "$size B"
}

// ============================ 屏幕共享 ============================
@Composable
private fun ScreenQualityChoice(label: String, selected: Int, options: List<Int>, optionLabel: (Int) -> String, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextPrimary, modifier = Modifier.weight(1f))
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(optionLabel(selected), color = GrassGreen)
                Icon(Icons.Rounded.ArrowDropDown, null, tint = GrassGreen)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = PanelHigh) {
                options.forEach { option ->
                    DropdownMenuItem(text = { Text(optionLabel(option), color = TextPrimary) }, onClick = { onSelect(option); expanded = false })
                }
            }
        }
    }
}

@Composable
private fun ScreenTab(state: MctierUiState, repository: MctierRepository) {
    val context = LocalContext.current
    var requirePassword by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf(repository.screenShareQuality()) }
    val viewingId = state.viewingShareId
    if (viewingId != null) {
        ScreenViewer(state, repository, viewingId)
        return
    }
    val iAmSharing = state.screenShares.any { it.playerId == state.playerId }
    val mpLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data != null) {
            repository.startScreenCapture(result.data!!, requirePassword, password, quality)
        }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard {
                Text(L("屏幕共享", "Screen Sharing"), fontWeight = FontWeight.Bold, color = TextPrimary)
                Spacer(Modifier.height(10.dp))
                if (iAmSharing) {
                    Text(L("你正在共享自己的屏幕", "You are sharing your screen"), color = GrassGreen)
                    Spacer(Modifier.height(12.dp))
                    val myShare = state.screenShares.first { it.playerId == state.playerId }
                    PrimaryButton(L("查看本地预览", "View local preview")) {
                        repository.startViewingScreen(myShare, null)
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { repository.stopScreenCapture() },
                        modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    ) { Text(L("停止共享", "Stop Sharing")) }
                } else {
                    Text(L("共享画质", "Share quality"), fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    ScreenQualityChoice(L("分辨率上限", "Resolution limit"), quality.resolution, ScreenShareQuality.resolutions,
                        { if (it == 1440) "2K (1440p)" else if (it == 2160) "4K (2160p)" else "${it}p" }) { quality = quality.copy(resolution = it) }
                    ScreenQualityChoice(L("帧率上限", "Frame rate limit"), quality.frameRate, ScreenShareQuality.frameRates,
                        { "$it FPS" }) { quality = quality.copy(frameRate = it) }
                    ScreenQualityChoice(L("码率上限", "Bitrate limit"), quality.bitrateMbps, ScreenShareQuality.bitrates,
                        { if (it == 0) L("自动推荐", "Recommended") else "$it Mbps" }) { quality = quality.copy(bitrateMbps = it) }
                    Text(L("当前码率上限 ${quality.maxBitrate() / 1_000_000} Mbps。低配或低带宽建议 720p/30 FPS。实际画质和帧率受屏幕、编码器与网络限制，不会放大原画面。", "Bitrate limit: ${quality.maxBitrate() / 1_000_000} Mbps. Use 720p/30 FPS on slower devices or networks. Actual quality depends on the display, encoder and network; the source is never upscaled."),
                        fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.65f))
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(L("需要观看密码", "Viewing password required"), color = TextPrimary.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
                        Switch(requirePassword, { requirePassword = it }, colors = switchColors())
                    }
                    if (requirePassword) {
                        Spacer(Modifier.height(8.dp))
                        MctierField(password, { password = it }, L("观看密码", "Viewing password"))
                    }
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton(L("共享我的屏幕", "Share my screen")) {
                        if (top.pmh13.mctier.service.ScreenRecordingService.state.value.phase != "idle") {
                            android.widget.Toast.makeText(context, L("请先停止屏幕录制，再共享屏幕", "Stop recording before sharing your screen"), android.widget.Toast.LENGTH_LONG).show()
                            return@PrimaryButton
                        }
                        FeatureGate.run(context, "screen", L("屏幕共享须知", "Screen Sharing Notice")) {
                            mpLauncher.launch(top.pmh13.mctier.network.screenCaptureIntent(context))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
        if (state.screenShares.any { it.playerId != state.playerId }) {
            item { Text(L("可观看的共享", "Available screens"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.6f)) }
        }
        items(state.screenShares.filter { it.playerId != state.playerId }, key = { it.id }) { share ->
            var pwd by remember(share.id) { mutableStateOf("") }
            SectionCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ScreenShare, null, tint = GrassGreen)
                    Spacer(Modifier.width(10.dp))
                    Text("${share.playerName} 的屏幕${if (share.requirePassword) "（需密码）" else ""}", color = TextPrimary.copy(alpha = 0.9f), modifier = Modifier.weight(1f))
                }
                if (share.viewerCount > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        L("当前 ${share.viewerCount} 人正在观看", "${share.viewerCount} viewer${if (share.viewerCount == 1) "" else "s"} watching"),
                        fontSize = 12.sp,
                        color = GrassGreen,
                    )
                }
                if (share.requirePassword) {
                    Spacer(Modifier.height(8.dp))
                    MctierField(pwd, { pwd = it }, L("观看密码", "Viewing password"))
                }
                Spacer(Modifier.height(10.dp))
                PrimaryButton(L("观看", "Watch")) { repository.startViewingScreen(share, pwd.ifBlank { null }) }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun ScreenViewer(state: MctierUiState, repository: MctierRepository, shareId: String) {
    val controller = repository.screenController
    val share = state.screenShares.firstOrNull { it.id == shareId }
    var remoteTrack by remember(shareId) { mutableStateOf<VideoTrack?>(null) }
    var frameRendered by remember(shareId) { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var shareFrameW by remember(shareId) { mutableStateOf(0) }
    var shareFrameH by remember(shareId) { mutableStateOf(0) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    // 统一通过回调接收远端轨道，供内嵌与全屏渲染器共同使用
    DisposableEffect(shareId, controller) {
        controller?.onRemoteVideoTrack = { track ->
            mainHandler.post {
                remoteTrack = track
                if (track == null) frameRendered = false
            }
        }
        onDispose { repository.screenController?.onRemoteVideoTrack = null }
    }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, L("停止观看", "Stop watching")) { repository.stopViewingScreen() }
            Spacer(Modifier.width(10.dp))
            Text(L("正在观看 ${share?.playerName ?: ""} 的屏幕", "Watching ${share?.playerName ?: ""}'s screen"), color = TextPrimary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            CircleIconButton(Icons.Rounded.Fullscreen, L("横屏全屏", "Landscape fullscreen")) { fullscreen = true }
        }
        Spacer(Modifier.height(12.dp))
        if (controller == null) {
            Text(L("屏幕共享未就绪", "Screen share not ready"), color = DangerRed)
        } else {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 220.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                ScreenRenderSurface(
                    controller = controller,
                    track = remoteTrack,
                    onFirstFrame = { frameRendered = true },
                    onFrameSize = { w, h -> shareFrameW = w; shareFrameH = h },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 460.dp),
                )
                if (!frameRendered) {
                    // 采集“单个应用”时，被采集的应用退到后台后系统就不再投帧（Android 14+ 的
                    // 部分屏幕采集语义）。看本地预览必然要切回 MCTier，也就必然让那个应用退到
                    // 后台，于是预览永远停在“等待画面”。这不是故障，但只显示“等待画面…”
                    // 无法让用户判断，所以这里说明原因和处理办法（issue #44）。
                    val isOwnShare = share?.playerId == state.playerId
                    val paused = isOwnShare && !state.capturedContentVisible
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    ) {
                        Text(
                            if (paused) L("被共享的应用已退到后台", "The shared app is in the background")
                            else L("等待画面…", "Waiting for video..."),
                            color = TextPrimary.copy(alpha = if (paused) 0.85f else 0.4f),
                            fontWeight = if (paused) FontWeight.Bold else FontWeight.Normal,
                        )
                        if (paused) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                L(
                                    "你共享的是「单个应用」，系统只在该应用位于前台时才投送画面。" +
                                        "所以切回 MCTier 看本地预览时必然没有画面，这是系统限制而不是故障。" +
                                        "其他成员那边同样会暂停，切回被共享的应用即可恢复；" +
                                        "若想随时预览，请改为共享「整个屏幕」。",
                                    "You are sharing a single app, and the system only streams it while that app is " +
                                        "in the foreground. Returning to MCTier therefore pauses the video: this is a " +
                                        "platform limitation, not a bug. Other viewers are paused too; switch back to " +
                                        "the shared app to resume, or share the entire screen if you want a live preview.",
                                ),
                                fontSize = 11.sp,
                                color = TextPrimary.copy(alpha = 0.6f),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(L("提示：点右上角全屏按钮可横屏放大查看，看电脑画面更清晰", "Tip: tap fullscreen at the top right for a clearer landscape view"), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.45f))
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { repository.stopViewingScreen() },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = Color.White),
            ) { Text(L("停止观看", "Stop watching")) }
        }
    }

    if (fullscreen && controller != null) {
        val context = LocalContext.current
        val activity = context as? android.app.Activity
        // 进入全屏时强制横屏 + 隐藏系统状态栏/导航栏，退出时恢复
        DisposableEffect(Unit) {
            val original = activity?.requestedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            // 根据对方屏幕宽高比自动选择横屏/竖屏，画面铺满更完整
            activity?.requestedOrientation = if (shareFrameW > 0 && shareFrameH in 1 until shareFrameW)
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            val win = activity?.window
            val insetsController = win?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) }
            insetsController?.let {
                it.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                it.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                activity?.requestedOrientation = original
                insetsController?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            }
        }
        Dialog(
            onDismissRequest = { fullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                ScreenRenderSurface(
                    controller = controller,
                    track = remoteTrack,
                    onFirstFrame = {},
                    modifier = Modifier.fillMaxSize(),
                )
                CircleIconButton(
                    Icons.Rounded.FullscreenExit,
                    L("退出全屏", "Exit fullscreen"),
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
                ) { fullscreen = false }
            }
        }
    }
}

/** 屏幕渲染表面：创建 SurfaceViewRenderer，监听首帧，并把远端轨道作为 sink 接入 */
@Composable
private fun ScreenRenderSurface(
    controller: top.pmh13.mctier.network.ScreenShareController,
    track: VideoTrack?,
    onFirstFrame: () -> Unit,
    onFrameSize: (Int, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val rendererRef = remember { arrayOfNulls<SurfaceViewRenderer>(1) }
    AndroidView(
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(controller.eglBase.eglBaseContext, object : RendererCommon.RendererEvents {
                    override fun onFirstFrameRendered() {
                        android.os.Handler(android.os.Looper.getMainLooper()).post { onFirstFrame() }
                    }
                    override fun onFrameResolutionChanged(p0: Int, p1: Int, p2: Int) {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            if (p2 % 180 == 0) onFrameSize(p0, p1) else onFrameSize(p1, p0)
                        }
                    }
                })
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                setEnableHardwareScaler(true)
                rendererRef[0] = this
                track?.let { runCatching { it.addSink(this) } }
            }
        },
        update = { view ->
            // 轨道到达/变化时接入 sink
            track?.let { runCatching { it.addSink(view) } }
        },
        modifier = modifier,
    )
    DisposableEffect(track) {
        onDispose {
            rendererRef[0]?.let { r -> track?.let { runCatching { it.removeSink(r) } } }
        }
    }
    // SurfaceViewRenderer owns an EGL/GL thread. Removing the video sink is
    // not enough when the dialog/page leaves composition; release the renderer
    // itself so its periodic EglRenderer stats loop cannot outlive the view.
    DisposableEffect(Unit) {
        onDispose {
            rendererRef[0]?.let { renderer ->
                track?.let { videoTrack -> runCatching { videoTrack.removeSink(renderer) } }
                runCatching { renderer.release() }
                rendererRef[0] = null
            }
        }
    }
}

// ============================ 用户共享节点（社区投稿） ============================
//
// 节点存活探测与「失效超过 1 天自动移除」都由信令服务器负责，
// 这里只展示服务器下发的状态，不做本地判活，避免两端结论不一致。
@Composable
private fun CommunityNodesSection(state: MctierUiState, repository: MctierRepository) {
    var formOpen by remember { mutableStateOf(false) }
    var nodeName by remember { mutableStateOf("") }
    var nodeAddr by remember { mutableStateOf("") }
    var submitter by remember { mutableStateOf("") }
    var confirmSubmit by remember { mutableStateOf(false) }

    // 进入设置页时拉一次，避免用户还要手动点刷新
    LaunchedEffect(Unit) { repository.fetchCommunityNodes() }

    val knownAddresses = remember(state.customNodes) {
        (BuiltinNodes.map { it.address } + state.customNodes.map { it.address }).toSet()
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(L("用户共享节点", "Community Shared Nodes"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
        IconButton(onClick = { repository.fetchCommunityNodes() }, enabled = !state.communityNodesLoading) {
            Icon(Icons.Rounded.Refresh, L("刷新", "Refresh"), tint = GrassGreen, modifier = Modifier.size(18.dp))
        }
        TextButton(onClick = { formOpen = !formOpen }) {
            Text(if (formOpen) L("收起", "Hide") else L("投稿", "Submit"), color = GrassGreen, fontSize = 12.sp)
        }
    }
    Text(
        L("其他玩家分享的节点，可添加到我的节点。失效超过 1 天的节点会被自动移除", "Nodes shared by other players; add them to your list. Nodes offline for more than 1 day are removed automatically"),
        fontSize = 11.sp,
        color = TextPrimary.copy(alpha = 0.45f),
    )
    Spacer(Modifier.height(8.dp))

    if (formOpen) {
        MctierField(nodeName, { nodeName = it }, L("节点名称", "Node name"))
        Spacer(Modifier.height(6.dp))
        MctierField(nodeAddr, { nodeAddr = it }, L("节点地址(tcp/udp/ws/wss://)", "Node address (tcp/udp/ws/wss://)"))
        Spacer(Modifier.height(6.dp))
        MctierField(submitter, { submitter = it }, L("你的昵称(可选)", "Your nickname (optional)"))
        Spacer(Modifier.height(8.dp))
        PrimaryButton(
            if (state.communityNodeSubmitting) L("提交中…", "Submitting...") else L("投稿共享节点", "Submit shared node"),
            icon = Icons.Rounded.Public,
            enabled = !state.communityNodeSubmitting && nodeName.isNotBlank() && nodeAddr.isNotBlank(),
        ) { confirmSubmit = true }
        Spacer(Modifier.height(10.dp))
    }

    if (confirmSubmit) {
        AlertDialog(
            onDismissRequest = { confirmSubmit = false },
            title = { Text(L("投稿共享节点", "Submit shared node"), color = TextPrimary) },
            text = {
                Text(
                    L(
                        "投稿后该节点地址将对所有用户公开可见。请确认你有权分享该节点，且它能长期稳定运行。服务器会先探测可达性，失效超过 1 天的节点会被自动移除。",
                        "Once submitted, this node address becomes visible to all users. Make sure you are allowed to share it and that it runs reliably. The server probes reachability first, and nodes offline for more than 1 day are removed automatically.",
                    ),
                    color = TextPrimary.copy(alpha = 0.8f),
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmSubmit = false
                    repository.submitCommunityNode(nodeName, nodeAddr, submitter.takeIf { it.isNotBlank() })
                    nodeName = ""; nodeAddr = ""; submitter = ""
                    formOpen = false
                }) { Text(L("确认投稿", "Submit"), color = GrassGreen) }
            },
            dismissButton = {
                TextButton(onClick = { confirmSubmit = false }) { Text(L("取消", "Cancel"), color = TextPrimary.copy(alpha = 0.7f)) }
            },
            containerColor = Panel,
        )
    }

    if (state.communityNodes.isEmpty()) {
        Text(
            if (state.communityNodesLoading) L("正在获取共享节点…", "Loading shared nodes...")
            else L("暂无共享节点，欢迎投稿你的节点", "No shared nodes yet — feel free to submit yours"),
            fontSize = 12.sp,
            color = TextPrimary.copy(alpha = 0.45f),
            modifier = Modifier.padding(vertical = 8.dp),
        )
    } else {
        state.communityNodes.forEach { node ->
            val added = node.address in knownAddresses
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp))
                    .background(PanelHigh.copy(alpha = 0.3f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(node.name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(6.dp))
                        // 在线显示延迟；离线显示还剩多久被服务器移除，让用户知道列表会自净
                        val statusColor = if (node.online) GrassGreen else DirtBrown
                        val statusText = if (node.online) {
                            node.latencyMs?.let { "${it}ms" } ?: L("可用", "online")
                        } else {
                            val offline = (System.currentTimeMillis() / 1000 - node.lastOkAt).coerceAtLeast(0)
                            val remain = (CommunityNodeMaxOfflineSecs - offline).coerceAtLeast(0)
                            val hours = ((remain + 3599) / 3600).toInt()
                            if (hours > 0) L("离线·${hours}小时后移除", "offline - ${hours}h left") else L("离线·即将移除", "offline - removing")
                        }
                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(statusColor.copy(alpha = 0.2f)).padding(horizontal = 5.dp, vertical = 1.dp)) {
                            Text(statusText, fontSize = 9.sp, color = statusColor)
                        }
                    }
                    Text(node.address, color = TextPrimary.copy(alpha = 0.45f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    node.submitter?.let {
                        Text(L("由 $it 分享", "Shared by $it"), color = TextPrimary.copy(alpha = 0.35f), fontSize = 10.sp)
                    }
                }
                TextButton(onClick = { repository.adoptCommunityNode(node) }, enabled = !added) {
                    Text(
                        if (added) L("已添加", "Added") else L("添加", "Add"),
                        color = if (added) TextPrimary.copy(alpha = 0.35f) else GrassGreen,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

// ============================ 设置面板 ============================
@Composable
internal fun FileShareDownloadFolderSetting(settings: UserSettings, repository: MctierRepository) {
    val context = LocalContext.current
    val downloadFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                repository.updateSettings(repository.state.value.settings.copy(fileShareDownloadTreeUri = uri.toString()))
            }.onFailure { error ->
                android.widget.Toast.makeText(
                    context,
                    L("无法保存文件夹权限：${error.message}", "Could not save folder permission: ${error.message}"),
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
    Column {
        Text(L("文件共享下载目录", "File sharing download folder"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f))
        Spacer(Modifier.height(4.dp))
        val downloadFolderLabel = settings.fileShareDownloadTreeUri.takeIf { it.isNotBlank() }?.let { uriText ->
            runCatching { Uri.decode(Uri.parse(uriText).lastPathSegment ?: uriText) }.getOrDefault(uriText)
        } ?: L("默认：应用下载目录 / MCTier", "Default: app download folder / MCTier")
        Text(downloadFolderLabel, color = TextPrimary.copy(alpha = 0.55f), fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { downloadFolderLauncher.launch(null) },
                modifier = Modifier.weight(1f).height(44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GrassGreen, contentColor = Color.White),
            ) {
                Icon(Icons.Rounded.Folder, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(L("选择文件夹", "Choose folder"), fontWeight = FontWeight.SemiBold)
            }
            if (settings.fileShareDownloadTreeUri.isNotBlank()) {
                TextButton(onClick = { repository.updateSettings(repository.state.value.settings.copy(fileShareDownloadTreeUri = "")) }) {
                    Text(L("恢复默认", "Reset"), color = GrassGreen)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(L("修改后自动保存，对后续下载生效。", "Saved automatically and applied to subsequent downloads."), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.55f))
    }
}

@Composable
private fun SettingsPanel(state: MctierUiState, repository: MctierRepository) {
    val settings = state.settings
    val onChange: (UserSettings) -> Unit = repository::updateSettings
    val context = LocalContext.current
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) repository.updateAvatar(uri)
    }
    SectionCard {
        Text(L("设置", "Settings"), fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(Modifier.height(14.dp))
        MctierField(settings.playerName, {
            val name = it.replace(Regex("\\s+"), "")
            if (name.length <= 8) onChange(settings.copy(playerName = name))
        }, L("玩家名称（最多8字）", "Player Name (max 8)"))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ProfileAvatar(
                    if (settings.avatarData.isNullOrBlank()) L("无", "None") else settings.playerName,
                    settings.avatarData,
                    56.dp,
                    editable = true,
                    onClick = { avatarPicker.launch("image/*") },
                )
                if (!settings.avatarData.isNullOrBlank()) {
                    TextButton(onClick = { repository.clearAvatar() }, contentPadding = PaddingValues(0.dp)) {
                        Text(L("删除头像", "Remove avatar"), color = DangerRed, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(L("个人头像", "Profile Avatar"), color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text(
                    if (settings.avatarData.isNullOrBlank()) L("当前使用名称首字符", "Using the first character of your name") else L("当前使用自定义头像", "Custom avatar is active"),
                    fontSize = 12.sp,
                    color = TextPrimary.copy(alpha = 0.55f),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        FileShareDownloadFolderSetting(settings, repository)
        Spacer(Modifier.height(12.dp))
        Text(L("EasyTier 节点", "EasyTier Node"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f))
        Spacer(Modifier.height(8.dp))
        val allNodes = BuiltinNodes.map { Triple(it.name, it.address, false) } +
            state.customNodes.map { Triple(it.name, it.address, true) }
        allNodes.forEach { (nodeName, nodeAddr, isCustom) ->
            val selected = settings.preferredServer == nodeAddr
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (selected) GrassGreen.copy(alpha = 0.16f) else PanelHigh.copy(alpha = 0.3f))
                    .border(1.dp, if (selected) GrassGreen.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable { onChange(settings.copy(preferredServer = nodeAddr)) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(16.dp).clip(CircleShape).background(if (selected) GrassGreen else Color.Transparent)
                        .border(1.5.dp, if (selected) GrassGreen else TextPrimary.copy(alpha = 0.4f), CircleShape),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isCustom) nodeName else nodeDisplayName(nodeName), color = TextPrimary, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                        if (isCustom) {
                            Spacer(Modifier.width(6.dp))
                            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(GrassGreen.copy(alpha = 0.2f)).padding(horizontal = 5.dp, vertical = 1.dp)) {
                                Text(L("自定义", "Custom"), fontSize = 9.sp, color = GrassGreen)
                            }
                        }
                    }
                    Text(nodeAddr, color = TextPrimary.copy(alpha = 0.45f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (isCustom) {
                    IconButton(onClick = { repository.removeCustomNode(nodeAddr) }) {
                        Icon(Icons.Rounded.Close, L("删除", "Delete"), tint = DangerRed, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        var newNodeName by remember { mutableStateOf("") }
        var newNodeAddr by remember { mutableStateOf("") }
        MctierField(newNodeName, { newNodeName = it }, L("新增节点名称", "New node name"))
        Spacer(Modifier.height(6.dp))
        MctierField(newNodeAddr, { newNodeAddr = it }, L("节点地址(tcp/udp/ws/wss://)", "Node address (tcp/udp/ws/wss://)"))
        Spacer(Modifier.height(8.dp))
        PrimaryButton(L("添加自定义节点", "Add custom node"), icon = Icons.Rounded.Add, enabled = newNodeName.isNotBlank() && newNodeAddr.isNotBlank()) {
            repository.addCustomNode(newNodeName, newNodeAddr); newNodeName = ""; newNodeAddr = ""
        }
        Spacer(Modifier.height(16.dp))
        CommunityNodesSection(state, repository)
        Spacer(Modifier.height(12.dp))
        MctierField(settings.signalingServer, { onChange(settings.copy(signalingServer = it)) }, L("信令服务器", "Signaling server"))
        Spacer(Modifier.height(10.dp))
        SponsorAdCard()
        Spacer(Modifier.height(12.dp))
        // Android deliberately has no virtual-domain mode; always use the VPN IP.
        Spacer(Modifier.height(4.dp))
        SwitchRow(L("使用出口节点", "Use exit node"), settings.enableExitNode) { onChange(settings.copy(enableExitNode = it)) }
        SwitchRow(L("作为出口节点", "As exit node"), settings.enableAsExitNode) { onChange(settings.copy(enableAsExitNode = it)) }
        Spacer(Modifier.height(8.dp))
        var advancedOpen by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { advancedOpen = !advancedOpen }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(L("高级网络配置", "Advanced network config"), color = TextPrimary.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
            Text(if (advancedOpen) L("收起", "Collapse") else L("展开", "Expand"), color = GrassGreen, fontSize = 13.sp)
        }
        if (advancedOpen) {
            MctierField(settings.mtu.toString(), { v -> onChange(settings.copy(mtu = v.filter { it.isDigit() }.toIntOrNull() ?: settings.mtu)) }, L("MTU（默认 1420）", "MTU (default 1420)"))
            Spacer(Modifier.height(8.dp))
            MctierField(settings.preferredVirtualIpHost?.toString().orEmpty(), { value ->
                val host = value.filter { it.isDigit() }.toIntOrNull()?.takeIf { it in 1..254 }
                onChange(settings.copy(preferredVirtualIpHost = host))
            }, L("首选虚拟 IP 主机位（10.126.126.）", "Preferred virtual IP host (10.126.126.)"))
            Text(L("仅自定义固定网段的最后一段；若与大厅成员冲突，会自动换用同网段其他地址。", "Only the last octet of the fixed subnet is customizable; conflicts automatically use another address in the same subnet."), color = TextPrimary.copy(alpha = .55f), fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            SwitchRow(L("延迟优先", "Latency first"), settings.latencyFirst) { onChange(settings.copy(latencyFirst = it)) }
            Spacer(Modifier.height(8.dp))
            MctierField(settings.proxyCidrs, { onChange(settings.copy(proxyCidrs = it)) }, L("代理网段(每行一个 CIDR)", "Proxy CIDRs (one per line)"))
            Spacer(Modifier.height(8.dp))
            MctierField(settings.exitNodes, { onChange(settings.copy(exitNodes = it)) }, L("出口节点 IP(每行一个)", "Exit node IPs (one per line)"))
            Spacer(Modifier.height(10.dp))
            Text(L("性能与协议", "Performance & Protocol"), fontSize = 12.sp, color = GrassGreen)
            Spacer(Modifier.height(4.dp))
            SwitchRow(L("多线程", "Multi-thread"), settings.multiThread) { onChange(settings.copy(multiThread = it)) }
            SwitchRow(L("启用 smoltcp 用户态协议栈", "Enable smoltcp stack"), settings.useSmoltcp) { onChange(settings.copy(useSmoltcp = it)) }
            SwitchRow(L("UDP 前向纠错（需双方支持，增加流量）", "UDP FEC (both peers required, uses more data)"), settings.enableUdpFec) { onChange(settings.copy(enableUdpFec = it)) }
            SwitchRow(L("允许 UPnP 端口映射（仅可信网络）", "Allow UPnP port mapping (trusted networks only)"), settings.allowUpnp) { onChange(settings.copy(allowUpnp = it)) }
            SwitchRow(L("启用 KCP 代理", "Enable KCP proxy"), settings.enableKcpProxy) { onChange(settings.copy(enableKcpProxy = it)) }
            SwitchRow(L("启用 QUIC 代理", "Enable QUIC proxy"), settings.enableQuicProxy) { onChange(settings.copy(enableQuicProxy = it)) }
            SwitchRow(L("启用 Zstd 压缩", "Enable Zstd compression"), settings.compressionZstd) { onChange(settings.copy(compressionZstd = it)) }
            Spacer(Modifier.height(10.dp))
            Text(L("P2P 与中继", "P2P & Relay"), fontSize = 12.sp, color = GrassGreen)
            Spacer(Modifier.height(4.dp))
            SwitchRow(L("禁用 P2P(仅走中继)", "Disable P2P (relay only)"), settings.disableP2p) { onChange(settings.copy(disableP2p = it)) }
            SwitchRow(L("禁用 UDP 打洞", "Disable UDP hole punching"), settings.disableUdpHolePunching) { onChange(settings.copy(disableUdpHolePunching = it)) }
            SwitchRow(L("转发所有对等节点 RPC", "Relay all peer RPC"), settings.relayAllPeerRpc) { onChange(settings.copy(relayAllPeerRpc = it)) }
            SwitchRow(L("私有模式(拒绝陌生网络中继)", "Private mode (reject unknown relays)"), settings.privateMode) { onChange(settings.copy(privateMode = it)) }
        }
        Spacer(Modifier.height(8.dp))
        SwitchRow(L("启动时自动进入大厅", "Auto-join lobby on start"), settings.autoLobbyEnabled) { onChange(settings.copy(autoLobbyEnabled = it)) }
        if (settings.autoLobbyEnabled) {
            Spacer(Modifier.height(8.dp))
            MctierField(settings.autoLobbyName, { onChange(settings.copy(autoLobbyName = it)) }, L("自动大厅名称", "Auto lobby name"))
            Spacer(Modifier.height(8.dp))
            var manualAutoPassword by remember { mutableStateOf(false) }
            MctierField(settings.autoLobbyPassword, { manualAutoPassword = true; onChange(settings.copy(autoLobbyPassword = it)) }, L("自动大厅密码", "Auto lobby password"), isPassword = true, protectedPassword = !manualAutoPassword)
        }
        Spacer(Modifier.height(16.dp))
        BackgroundKeepAliveSection()
        Spacer(Modifier.height(16.dp))
        NotificationSettingsSection(settings, onChange, repository::previewSound)
        Spacer(Modifier.height(16.dp))
        DanmakuSettingsSection(settings, onChange)
        Spacer(Modifier.height(16.dp))
        HudSettingsSection(settings, onChange)
        Spacer(Modifier.height(16.dp))
        VoiceChangerSection(settings, onChange)
        Spacer(Modifier.height(16.dp))
        ThemeSettingsSection(settings, onChange)
        Spacer(Modifier.height(16.dp))
        ComplianceLinksSection()
        Spacer(Modifier.height(16.dp))
        UpdateSection()
    }
}

@Composable
private fun BackgroundKeepAliveSection() {
    val ctx = LocalContext.current
    fun isIgnoringBattery(): Boolean = runCatching {
        val pm = ctx.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
        pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }.getOrDefault(false)
    var ignoring by remember { mutableStateOf(isIgnoringBattery()) }

    // 定时轮询：从系统电池设置返回后自动刷新（比仅依赖生命周期回调更可靠，部分机型 ON_RESUME 不稳定）
    LaunchedEffect(Unit) {
        while (true) {
            val now = isIgnoringBattery()
            if (now != ignoring) ignoring = now
            kotlinx.coroutines.delay(1000)
        }
    }

    Text(L("后台保活", "Background Keep-alive"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f))
    Spacer(Modifier.height(4.dp))
    Text(
        L(
            "为保证挂后台（如玩游戏时）语音、聊天、弹幕、远程控制不被系统杀掉，强烈建议：\n1. 允许 MCTier 忽略电池优化；\n2. 在系统「应用设置 → 省电策略/耗电管理」中把 MCTier 设为「无限制」；\n3. 在最近任务中给 MCTier 加锁，防止被一键清理。",
            "To keep voice, chat, danmaku and remote control alive in the background (e.g. while gaming), it's strongly recommended to:\n1. Allow MCTier to ignore battery optimization;\n2. Set MCTier's power policy to \"No restrictions\" in system App settings;\n3. Lock MCTier in Recents so it isn't cleared.",
        ),
        fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f), lineHeight = 16.sp,
    )
    Spacer(Modifier.height(8.dp))
    // 状态提示
    Row(verticalAlignment = Alignment.CenterVertically) {
        val (dotColor, statusText) = if (ignoring) GrassGreen to L("已加入电池优化白名单", "Added to battery whitelist")
            else Color(0xFFF59E0B) to L("未加入电池优化白名单（建议开启）", "Not in battery whitelist (recommended)")
        Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
        Spacer(Modifier.width(6.dp))
        Text(statusText, fontSize = 12.sp, color = dotColor)
    }
    Spacer(Modifier.height(4.dp))
    Text(
        L("注：此状态仅反映系统「电池优化白名单」。厂商的「省电策略 → 无限制」是另一项独立设置，系统接口无法自动检测，请按下方按钮手动设置。", "Note: this status only reflects the system battery-optimization whitelist. The vendor \"power policy → No restrictions\" is a separate setting that the system API cannot auto-detect; please set it manually via the button below."),
        fontSize = 10.sp, color = TextPrimary.copy(alpha = 0.4f), lineHeight = 14.sp,
    )
    Spacer(Modifier.height(8.dp))
    if (!ignoring) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(GrassGreen.copy(alpha = 0.16f))
                .clickable {
                    runCatching {
                        @android.annotation.SuppressLint("BatteryLife")
                        val intent = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = android.net.Uri.parse("package:${ctx.packageName}")
                        }
                        ctx.startActivity(intent)
                    }.onFailure {
                        runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    }
                }
                .padding(vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) { Text(L("允许忽略电池优化", "Allow ignoring battery optimization"), color = GrassGreen, fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(8.dp))
    }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PanelHigh.copy(alpha = 0.5f))
            .clickable {
                ignoring = isIgnoringBattery()
                // 打开本应用的系统设置页，便于用户设置「省电策略 → 无限制」
                runCatching {
                    ctx.startActivity(
                        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = android.net.Uri.parse("package:${ctx.packageName}")
                        },
                    )
                }
            }
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) { Text(L("打开应用设置（设为「无限制」省电策略）", "Open App Settings (set power policy to \"No restrictions\")"), color = TextPrimary, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun NotificationSettingsSection(settings: UserSettings, onChange: (UserSettings) -> Unit, onPreview: (String) -> Unit) {
    val ctx = LocalContext.current
    Text(L("提示音", "Sounds"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f))
    Spacer(Modifier.height(8.dp))
    Text(L("音量", "Volume"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
    Slider(
        value = settings.soundVolume,
        onValueChange = { onChange(settings.copy(soundVolume = it)) },
        valueRange = 0f..1f,
        colors = SliderDefaults.colors(thumbColor = GrassGreen, activeTrackColor = GrassGreen),
    )
    Spacer(Modifier.height(4.dp))
    SoundPickerRow(L("新消息提示音", "New message sound"), settings.customSoundMsg,
        muted = settings.soundMutedMsg,
        onMuteChange = { onChange(settings.copy(soundMutedMsg = it)) },
        onPick = { onChange(settings.copy(customSoundMsg = it)) },
        onReset = { onChange(settings.copy(customSoundMsg = "")) },
        onPreview = { onPreview("message") })
    SoundPickerRow(L("玩家加入提示音", "Join sound"), settings.customSoundJoin,
        muted = settings.soundMutedJoin,
        onMuteChange = { onChange(settings.copy(soundMutedJoin = it)) },
        onPick = { onChange(settings.copy(customSoundJoin = it)) },
        onReset = { onChange(settings.copy(customSoundJoin = "")) },
        onPreview = { onPreview("join") })
    SoundPickerRow(L("玩家离开提示音", "Leave sound"), settings.customSoundLeave,
        muted = settings.soundMutedLeave,
        onMuteChange = { onChange(settings.copy(soundMutedLeave = it)) },
        onPick = { onChange(settings.copy(customSoundLeave = it)) },
        onReset = { onChange(settings.copy(customSoundLeave = "")) },
        onPreview = { onPreview("leave") })
    Spacer(Modifier.height(12.dp))
    Text(L("消息免打扰", "Do Not Disturb"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f))
    Spacer(Modifier.height(4.dp))
    SwitchRow(L("启用免打扰时段", "Enable Do Not Disturb period"), settings.dndEnabled) { onChange(settings.copy(dndEnabled = it)) }
    if (settings.dndEnabled) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(L("时段", "Period"), color = TextPrimary.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
            TimeChip(settings.dndStartMinutes) { picked -> onChange(settings.copy(dndStartMinutes = picked)) }
            Text(L("  至  ", "  to  "), color = TextPrimary.copy(alpha = 0.6f), fontSize = 13.sp)
            TimeChip(settings.dndEndMinutes) { picked -> onChange(settings.copy(dndEndMinutes = picked)) }
        }
        Text(L("免打扰时段内不播放任何提示音", "No sounds during the Do Not Disturb period"), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.45f))
    }
}

@Composable
private fun VoiceChangerSection(settings: UserSettings, onChange: (UserSettings) -> Unit, showTitle: Boolean = true) {
    val vcCtx = LocalContext.current
    val presets = listOf(
        "none" to L("原声", "Original"),
        "uncle" to L("大叔", "Uncle"),
        "male" to L("男声", "Male"),
        "female" to L("女声", "Female"),
        "loli" to L("萝莉", "Loli"),
        "chipmunk" to L("花栗鼠", "Chipmunk"),
        "robot" to L("机器人", "Robot"),
        "telephone" to L("电话音", "Telephone"),
    )
    if (showTitle) {
        Text(L("变声器", "Voice Changer"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f))
        Spacer(Modifier.height(4.dp))
        Text(
            L("选择音色，开麦即生效；可在大厅动态设置中实时切换", "Pick a voice; applies live when mic is on, switchable in lobby settings"),
            fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.45f),
        )
        Spacer(Modifier.height(8.dp))
    }
    FlowRowChips(
        presets.map { it.second },
        big = false,
        selectedLabel = presets.firstOrNull { it.first == settings.voicePreset }?.second,
    ) { label ->
        val id = presets.firstOrNull { it.second == label }?.first ?: "none"
        if (id == "none") {
            onChange(settings.copy(voicePreset = id))
        } else {
            FeatureGate.run(vcCtx, "voice", L("变声器须知", "Voice Changer Notice")) {
                onChange(settings.copy(voicePreset = id))
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    VoiceAuditionButton(settings)
    Spacer(Modifier.height(8.dp))
    Text(
        L(
            "风险提示：变声功能仅供娱乐与正常社交使用，严禁用于电信网络诈骗、冒充他人身份或任何欺骗、骚扰行为，违者自负法律责任。",
            "Notice: the voice changer is for entertainment and normal social use only. Using it for telecom fraud, impersonation, deception or harassment is strictly prohibited; violators bear legal liability.",
        ),
        fontSize = 11.sp, color = DangerRed.copy(alpha = 0.75f), lineHeight = 16.sp,
    )
}

@Composable
private fun VoiceAuditionButton(settings: UserSettings) {
    val ctx = LocalContext.current
    var auditioning by remember { mutableStateOf(top.pmh13.mctier.network.VoiceAuditioner.isRunning) }
    val permLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            top.pmh13.mctier.network.VoiceAuditioner.start(settings.voicePreset)
            auditioning = true
        } else {
            android.widget.Toast.makeText(ctx, L("需要麦克风权限才能试听", "Microphone permission is required to audition"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    // 离开界面时停止试听，释放麦克风
    DisposableEffect(Unit) {
        onDispose { top.pmh13.mctier.network.VoiceAuditioner.stop() }
    }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(if (auditioning) DangerRed.copy(alpha = 0.18f) else GrassGreen.copy(alpha = 0.16f))
            .clickable {
                if (auditioning) {
                    top.pmh13.mctier.network.VoiceAuditioner.stop()
                    auditioning = false
                } else {
                    val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                        ctx, android.Manifest.permission.RECORD_AUDIO,
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        top.pmh13.mctier.network.VoiceAuditioner.start(settings.voicePreset)
                        auditioning = true
                        android.widget.Toast.makeText(ctx, L("试听已开启：请说话即可实时听到变声效果", "Audition on: speak now to hear the effect in real time"), android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        permLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    }
                }
            }
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (auditioning) L("停止试听", "Stop audition") else L("试听变声", "Audition voice"),
            color = if (auditioning) DangerRed else GrassGreen,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun HudSettingsSection(settings: UserSettings, onChange: (UserSettings) -> Unit) {
    Text(L("游戏内 HUD 浮层", "In-game HUD"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f))
    Spacer(Modifier.height(4.dp))
    Text(
        L("玩游戏时在屏幕角落显示队友延迟、谁在说话等状态。开关入口在「房间工具 - 联机」，此处调整浮层透明度。", "Show teammate latency and who's speaking in a screen corner while gaming. Toggle it in Room Tools - Networking; adjust overlay opacity here."),
        fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f), lineHeight = 16.sp,
    )
    Spacer(Modifier.height(8.dp))
    Text(L("浮层透明度", "HUD Opacity") + ": ${(settings.hudOpacity * 100).toInt()}%", fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
    Slider(
        value = settings.hudOpacity,
        onValueChange = {
            onChange(settings.copy(hudOpacity = it))
            GameHudOverlay.applyOpacity(it) // 实时作用于已显示的浮层
        },
        valueRange = 0.2f..1f,
        colors = SliderDefaults.colors(thumbColor = GrassGreen, activeTrackColor = GrassGreen),
    )
    Text(L("浮层尺寸", "HUD Size") + ": ${(settings.hudScale * 100).toInt()}%", fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
    Slider(
        value = settings.hudScale,
        onValueChange = {
            onChange(settings.copy(hudScale = it))
            GameHudOverlay.applyScale(it) // 等比缩放，实时作用于已显示的浮层
        },
        valueRange = 0.7f..1.6f,
        colors = SliderDefaults.colors(thumbColor = GrassGreen, activeTrackColor = GrassGreen),
    )
    Text(L("提示：HUD 卡片以外的区域完全穿透，不挡你对背后应用/系统界面的点击；长按 HUD 卡片即可拖动到任意位置。", "Tip: everything outside the HUD card is fully click-through; long-press the HUD card to drag it anywhere."), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.45f))
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun DanmakuSettingsSection(settings: UserSettings, onChange: (UserSettings) -> Unit) {
    val ctx = LocalContext.current
    var hasPerm by remember { mutableStateOf(DanmakuOverlay.hasPermission(ctx)) }
    var showColorDialog by remember { mutableStateOf(false) }
    if (showColorDialog) {
        DanmakuColorPickerDialog(
            initial = runCatching { android.graphics.Color.parseColor(settings.danmakuColor) }.getOrDefault(android.graphics.Color.WHITE),
            onDismiss = { showColorDialog = false },
            onConfirm = { hex -> onChange(settings.copy(danmakuColor = hex)); showColorDialog = false },
        )
    }
    Text(L("消息弹幕", "Message Danmaku"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f))
    Spacer(Modifier.height(4.dp))
    Text(
        L("开启后聊天消息会以弹幕形式从屏幕顶部飘过，玩游戏时也能看到（需悬浮窗权限）", "When enabled, chat messages float across the top of the screen even while gaming (needs overlay permission)"),
        fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.45f), lineHeight = 15.sp,
    )
    Spacer(Modifier.height(8.dp))
    if (!hasPerm) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(GrassGreen.copy(alpha = 0.16f))
                .clickable {
                    runCatching { ctx.startActivity(DanmakuOverlay.requestPermissionIntent(ctx)) }
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) { Text(L("授予悬浮窗权限", "Grant overlay permission"), color = GrassGreen, fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(8.dp))
    }
    SwitchRow(L("启用消息弹幕", "Enable Danmaku"), settings.danmakuEnabled) {
        hasPerm = DanmakuOverlay.hasPermission(ctx)
        if (it && !hasPerm) {
            runCatching { ctx.startActivity(DanmakuOverlay.requestPermissionIntent(ctx)) }
        }
        onChange(settings.copy(danmakuEnabled = it))
    }
    Spacer(Modifier.height(8.dp))
    Text(L("字号", "Font Size") + ": ${settings.danmakuFontSize}sp", fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
    Slider(
        value = settings.danmakuFontSize.toFloat(),
        onValueChange = { onChange(settings.copy(danmakuFontSize = it.toInt())) },
        valueRange = 14f..40f,
        colors = SliderDefaults.colors(thumbColor = GrassGreen, activeTrackColor = GrassGreen),
    )
    Text(L("滚动速度", "Speed") + ": ${settings.danmakuSpeed}", fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
    Slider(
        value = settings.danmakuSpeed.toFloat(),
        onValueChange = { onChange(settings.copy(danmakuSpeed = it.toInt())) },
        valueRange = 60f..300f,
        colors = SliderDefaults.colors(thumbColor = GrassGreen, activeTrackColor = GrassGreen),
    )
    Text(L("不透明度", "Opacity") + ": ${(settings.danmakuOpacity * 100).toInt()}%", fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
    Slider(
        value = settings.danmakuOpacity,
        onValueChange = { onChange(settings.copy(danmakuOpacity = it)) },
        valueRange = 0.2f..1f,
        colors = SliderDefaults.colors(thumbColor = GrassGreen, activeTrackColor = GrassGreen),
    )
    Text(L("弹幕轨道数", "Tracks") + ": ${settings.danmakuTracks}", fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
    Slider(
        value = settings.danmakuTracks.toFloat(),
        onValueChange = { onChange(settings.copy(danmakuTracks = it.toInt())) },
        valueRange = 1f..8f,
        colors = SliderDefaults.colors(thumbColor = GrassGreen, activeTrackColor = GrassGreen),
    )
    Spacer(Modifier.height(8.dp))
    Text(L("弹幕颜色", "Danmaku Color"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
    Spacer(Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("#FFFFFF", "#52C41A", "#1890FF", "#FAAD14", "#FF4D4F", "#EB2F96").forEach { hex ->
            val selected = settings.danmakuColor.equals(hex, ignoreCase = true)
            Box(
                Modifier.size(28.dp).clip(RoundedCornerShape(50))
                    .background(Color(android.graphics.Color.parseColor(hex)))
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) TextPrimary else TextPrimary.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(50),
                    )
                    .clickable { onChange(settings.copy(danmakuColor = hex)) },
                contentAlignment = Alignment.Center,
            ) { if (selected) ColorSelectionMark() }
        }
        // 彩色（每条随机）
        val rainbowSelected = settings.danmakuColor.equals("rainbow", ignoreCase = true)
        Box(
            Modifier.size(28.dp).clip(RoundedCornerShape(50))
                .background(
                    Brush.sweepGradient(
                        listOf(
                            Color(0xFFFF4D4F), Color(0xFFFAAD14), Color(0xFF52C41A),
                            Color(0xFF1890FF), Color(0xFFEB2F96), Color(0xFFFF4D4F),
                        ),
                    ),
                )
                .border(
                    width = if (rainbowSelected) 3.dp else 1.dp,
                    color = if (rainbowSelected) TextPrimary else TextPrimary.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(50),
                )
                .clickable { onChange(settings.copy(danmakuColor = "rainbow")) },
            contentAlignment = Alignment.Center,
        ) { if (rainbowSelected) ColorSelectionMark() }
        // 自定义颜色（打开取色器）
        val presetColors = listOf("#FFFFFF", "#52C41A", "#1890FF", "#FAAD14", "#FF4D4F", "#EB2F96", "rainbow")
        val isCustom = presetColors.none { it.equals(settings.danmakuColor, ignoreCase = true) }
        val customDisplay = runCatching { Color(android.graphics.Color.parseColor(settings.danmakuColor)) }.getOrDefault(PanelHigh)
        Box(
            Modifier.size(28.dp).clip(RoundedCornerShape(50))
                .background(if (isCustom) customDisplay else PanelHigh)
                .border(
                    width = if (isCustom) 3.dp else 1.dp,
                    color = if (isCustom) TextPrimary else TextPrimary.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(50),
                )
                .clickable { showColorDialog = true },
            contentAlignment = Alignment.Center,
        ) {
            if (isCustom) ColorSelectionMark() else Text("+", color = TextPrimary.copy(alpha = 0.7f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
    Spacer(Modifier.height(8.dp))
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PanelHigh.copy(alpha = 0.5f))
            .clickable {
                hasPerm = DanmakuOverlay.hasPermission(ctx)
                if (!hasPerm) { runCatching { ctx.startActivity(DanmakuOverlay.requestPermissionIntent(ctx)) }; return@clickable }
                val isRainbow = settings.danmakuColor.equals("rainbow", true)
                val colorInt = runCatching { android.graphics.Color.parseColor(settings.danmakuColor) }.getOrDefault(android.graphics.Color.WHITE)
                DanmakuOverlay.applyConfig(ctx, true, settings.danmakuFontSize.toFloat(), settings.danmakuSpeed.toFloat(), settings.danmakuOpacity, settings.danmakuTracks, colorInt, isRainbow)
                DanmakuOverlay.push(L("这是一条弹幕预览 🎮", "This is a danmaku preview 🎮"), colorInt)
                if (!settings.danmakuEnabled) {
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ DanmakuOverlay.hide() }, 6000)
                }
            }
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) { Text(L("预览弹幕", "Preview danmaku"), color = TextPrimary, fontWeight = FontWeight.SemiBold) }
}

@Composable
internal fun ColorSelectionMark() {
    Box(Modifier.size(18.dp).clip(CircleShape).background(Color(0xFF16311F)), contentAlignment = Alignment.Center) {
        Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp)
    }
}

@Composable
private fun DanmakuColorPickerDialog(initial: Int, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var r by remember { mutableStateOf(android.graphics.Color.red(initial).toFloat()) }
    var g by remember { mutableStateOf(android.graphics.Color.green(initial).toFloat()) }
    var b by remember { mutableStateOf(android.graphics.Color.blue(initial).toFloat()) }
    val current = Color(r.toInt(), g.toInt(), b.toInt())
    fun hex(): String = String.format("#%02X%02X%02X", r.toInt(), g.toInt(), b.toInt())
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onConfirm(hex()) }) {
                Text(L("确定", "OK"), color = GrassGreen, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(L("取消", "Cancel"), color = TextPrimary.copy(alpha = 0.7f))
            }
        },
        title = { Text(L("自定义弹幕颜色", "Custom Danmaku Color"), color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Box(
                    Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(current)
                        .border(1.dp, TextPrimary.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) { Text(hex(), color = if ((r + g + b) / 3 > 140) Color.Black else Color.White, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(12.dp))
                Text("R: ${r.toInt()}", fontSize = 12.sp, color = Color(0xFFFF6B6B))
                Slider(value = r, onValueChange = { r = it }, valueRange = 0f..255f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFFF4D4F), activeTrackColor = Color(0xFFFF4D4F)))
                Text("G: ${g.toInt()}", fontSize = 12.sp, color = Color(0xFF52C41A))
                Slider(value = g, onValueChange = { g = it }, valueRange = 0f..255f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFF52C41A), activeTrackColor = Color(0xFF52C41A)))
                Text("B: ${b.toInt()}", fontSize = 12.sp, color = Color(0xFF1890FF))
                Slider(value = b, onValueChange = { b = it }, valueRange = 0f..255f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFF1890FF), activeTrackColor = Color(0xFF1890FF)))
            }
        },
        containerColor = PanelHigh,
    )
}

@Composable
private fun SoundPickerRow(label: String, current: String, muted: Boolean, onMuteChange: (Boolean) -> Unit, onPick: (String) -> Unit, onReset: () -> Unit, onPreview: () -> Unit) {
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            onPick(uri.toString())
            android.widget.Toast.makeText(ctx, L("已设置自定义提示音", "Custom sound set"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, color = TextPrimary.copy(alpha = 0.85f), fontSize = 14.sp)
            Text(if (current.isBlank()) L("默认音", "Default") else L("自定义", "Custom"), fontSize = 11.sp,
                color = if (current.isBlank()) TextPrimary.copy(alpha = 0.45f) else GrassGreen)
        }
        IconButton(onClick = onPreview, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.PlayArrow, L("试听", "Preview"), tint = GrassGreen, modifier = Modifier.size(18.dp))
        }
        TextButton(onClick = { picker.launch(arrayOf("audio/*")) }) {
            Text(L("选择", "Select"), color = GrassGreen, fontSize = 13.sp)
        }
        if (current.isNotBlank()) {
            TextButton(onClick = onReset) {
                Text(L("恢复默认", "Reset"), color = TextPrimary.copy(alpha = 0.6f), fontSize = 13.sp)
            }
        }
        Switch(
            checked = !muted,
            onCheckedChange = { onMuteChange(!it) },
            colors = switchColors(),
        )
    }
}

@Composable
private fun TimeChip(minutes: Int, onPicked: (Int) -> Unit) {
    val ctx = LocalContext.current
    val h = minutes / 60
    val m = minutes % 60
    Box(
        Modifier.clip(RoundedCornerShape(8.dp)).background(PanelHigh.copy(alpha = 0.4f))
            .clickable {
                android.app.TimePickerDialog(ctx, { _, hh, mm -> onPicked(hh * 60 + mm) }, h, m, true).show()
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(String.format("%02d:%02d", h, m), color = TextPrimary, fontSize = 14.sp)
    }
}

@Composable
internal fun ThemeSettingsSection(settings: UserSettings, onChange: (UserSettings) -> Unit) {
    Text(L("主题与配色", "Theme & Colors"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f))
    Spacer(Modifier.height(8.dp))
    // 语言切换
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(L("语言", "Language"), color = TextPrimary.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
        listOf("zh" to "简体中文", "en" to "English").forEach { (code, label) ->
            val sel = (settings.language.ifBlank { appLang }) == code
            Box(
                Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (sel) GrassGreen.copy(alpha = 0.2f) else PanelHigh.copy(alpha = 0.4f))
                    .border(1.dp, if (sel) GrassGreen else Color.Transparent, RoundedCornerShape(8.dp))
                    .clickable { onChange(settings.copy(language = code)) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) { Text(label, color = if (sel) GrassGreen else TextPrimary.copy(alpha = 0.7f), fontSize = 13.sp) }
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(L("外观", "Appearance"), color = TextPrimary.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
        listOf("dark" to L("深色", "Dark"), "light" to L("浅色", "Light")).forEach { (mode, label) ->
            val sel = settings.themeMode == mode
            Box(
                Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (sel) GrassGreen.copy(alpha = 0.2f) else PanelHigh.copy(alpha = 0.4f))
                    .border(1.dp, if (sel) GrassGreen else Color.Transparent, RoundedCornerShape(8.dp))
                    .clickable { onChange(settings.copy(themeMode = mode)) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) { Text(label, color = if (sel) GrassGreen else TextPrimary.copy(alpha = 0.7f), fontSize = 13.sp) }
        }
    }
    Spacer(Modifier.height(10.dp))
    Text(L("主色调", "Accent Color"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
    Spacer(Modifier.height(6.dp))
    val presets = listOf("" to Color(0xFF52C41A), "#3B82F6" to Color(0xFF3B82F6), "#A855F7" to Color(0xFFA855F7),
        "#F59E0B" to Color(0xFFF59E0B), "#EF4444" to Color(0xFFEF4444), "#06B6D4" to Color(0xFF06B6D4))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        presets.forEach { (hex, color) ->
            val sel = settings.themePrimary == hex
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(color)
                    .border(if (sel) 3.dp else 1.dp, if (sel) TextPrimary else TextPrimary.copy(alpha = 0.3f), CircleShape)
                    .clickable { onChange(settings.copy(themePrimary = hex)) },
                contentAlignment = Alignment.Center,
            ) {
                if (hex.isBlank()) Text(L("默认", "Default"), fontSize = 8.sp, color = TextPrimary)
            }
        }
    }
}

@Composable
private fun UpdateSection() {
    val context = LocalContext.current
    val updater = remember { UpdateChecker(context) }
    var status by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }
    var availableUpdate by remember { mutableStateOf<AvailableUpdate?>(null) }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    Text(L("版本与更新", "Version & Updates"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f))
    Spacer(Modifier.height(8.dp))
    PrimaryButton(
        text = when {
            progress in 0..100 -> "下载中 $progress%"
            checking -> L("检查中…", "Checking...")
            else -> L("检查更新", "Check for updates")
        },
        enabled = !checking && progress !in 0..100,
    ) {
        checking = true
        status = ""
        availableUpdate = null
        updater.check { update ->
            main.post {
                checking = false
                if (update != null) {
                    availableUpdate = update
                    status = L("发现新版本 ${update.version}", "New version ${update.version} found")
                } else {
                    status = L("已是最新版本", "Up to date")
                }
            }
        }
    }
    if (status.isNotBlank()) {
        Spacer(Modifier.height(6.dp))
        Text(status, fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
    }
    availableUpdate?.let { update ->
        val notes = update.releaseNotes.ifEmpty {
            listOf(L("该版本未提供更新日志，请前往官网查看详情。", "No release notes were provided for this version. Visit the website for details."))
        }
        Spacer(Modifier.height(8.dp))
        Text(L("更新内容", "What's New"), fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
        notes.forEach { note ->
            Text("• $note", fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.68f), modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(8.dp))
        PrimaryButton(text = L("前往官网下载", "Open download website")) {
            updater.openDownloadWebsite { error ->
                main.post { status = L("无法打开官网：$error", "Could not open website: $error") }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
        Text(label, color = TextPrimary.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
        Switch(checked, onChange, colors = switchColors())
    }
}

// ============================ 通用组件 ============================
@Composable
private fun QuickAccess(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).background(Panel).border(1.dp, Hairline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = GrassGreen, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.85f))
    }
}

/**
 * 赞助商推广位（浪浪云）。
 *
 * 放在信令服务器配置附近：自建信令服务器本来就需要一台公网主机，
 * 在这里出现比塞在无关分区更贴合用户当下的意图。
 *
 * Logo 按当前主题选图——浅色主题用黑标、深色主题用白标。两张图已裁切成
 * 同一内容尺寸，因此固定高度后视觉大小一致，切换主题不会跳动。
 * 判定用 TextPrimary 的亮度而不是再读一次设置：applyAppTheme 已经把主题
 * 落到这些颜色上，跟着它走就不会与实际渲染的主题不一致。
 */
@Composable
private fun SponsorAdCard() {
    val ctx = LocalContext.current
    val isLightTheme = TextPrimary.luminance() < 0.5f
    val logoRes = if (isLightTheme) R.drawable.langlangyun_logo_black else R.drawable.langlangyun_logo_white
    Box(Modifier.fillMaxWidth()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://langlangy.cn/?imctier")))
                    }
                },
            colors = CardDefaults.cardColors(containerColor = PanelHigh.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(14.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, GrassGreen.copy(alpha = 0.28f)),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painterResource(logoRes),
                    L("浪浪云", "Langlangyun"),
                    modifier = Modifier.height(26.dp).widthIn(max = 92.dp),
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        L("浪浪云 BGP 服务器", "Langlangyun BGP Servers"),
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        L("让游戏组网延迟更低更快", "Lower latency and faster game networking"),
                        color = TextPrimary.copy(alpha = 0.55f),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Rounded.OpenInNew,
                    null,
                    tint = TextPrimary.copy(alpha = 0.35f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        // 「赞助商」标识：明确这是推广位，不伪装成功能入口。
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-10).dp, y = (-6).dp)
                .clip(RoundedCornerShape(999.dp))
                .background(GrassGreen.copy(alpha = 0.18f))
                .padding(horizontal = 7.dp, vertical = 1.dp),
        ) {
            Text(L("赞助商", "Sponsor"), fontSize = 9.sp, color = GrassGreen)
        }
    }
}

@Composable
private fun SectionCard(padding: Dp = 18.dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Hairline),
    ) {
        Column(Modifier.padding(padding)) { content() }
    }
}

@Composable
private fun MctierField(value: String, onValueChange: (String) -> Unit, label: String, enabled: Boolean = true, isPassword: Boolean = false, protectedPassword: Boolean = false) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = if (protectedPassword && value.isNotEmpty()) "********" else value,
        onValueChange = { onValueChange(if (protectedPassword) it.replace("*", "") else it) }, label = { Text(label) },
        modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text),
        visualTransformation = if (isPassword && (!visible || protectedPassword)) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (isPassword && !protectedPassword) {
            {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        if (visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        if (visible) L("隐藏密码", "Hide password") else L("显示密码", "Show password"),
                        tint = TextPrimary.copy(alpha = 0.6f),
                    )
                }
            }
        } else null,
        colors = fieldColors(),
    )
}

@Composable
private fun PrimaryButton(text: String, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = GrassGreen, contentColor = Color.White,
            disabledContainerColor = PanelHigh, disabledContentColor = TextPrimary.copy(alpha = 0.4f),
        ),
    ) {
        if (icon != null) { Icon(icon, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

// ============================ 独立设置界面 + 关于 ============================
@Composable
private fun SettingsScreen(state: MctierUiState, repository: MctierRepository, onBack: () -> Unit) {
    var showAbout by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }
    if (showAbout) {
        BackHandler { showAbout = false }
        AboutScreen { showAbout = false }
        return
    }
    if (showStats) {
        BackHandler { showStats = false }
        StatsScreen(repository) { showStats = false }
        return
    }
    if (showLogs) {
        BackHandler { showLogs = false }
        LogsScreen(repository) { showLogs = false }
        return
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, L("返回", "Back"), onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text(L("设置", "Settings"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.weight(1f)) {
            item { SettingsPanel(state, repository) }
            item {
                SectionCard {
                    Row(
                        Modifier.fillMaxWidth().clickable { showStats = true },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(GrassGreen.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.BarChart, null, tint = GrassGreen, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(L("数据统计", "Statistics"), color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(L("联机时长、活跃时段、常玩伙伴排行（仅本地保存）", "Online time, active periods, top partners (local only)"), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f))
                        }
                        Text(L("查看", "View"), color = GrassGreen, fontSize = 13.sp)
                    }
                }
            }
            item {
                SectionCard {
                    Row(
                        Modifier.fillMaxWidth().clickable { showAbout = true },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(painterResource(R.drawable.mctier_logo), L("关于", "About"), modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(L("关于软件", "About"), color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(L("版本、开发者、开源仓库与赞助支持", "Version, developer, repos and sponsorship"), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f))
                        }
                        Text(L("查看", "View"), color = GrassGreen, fontSize = 13.sp)
                    }
                }
            }
            item {
                SectionCard {
                    Row(
                        Modifier.fillMaxWidth().clickable { showLogs = true },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(GrassGreen.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Description, null, tint = GrassGreen, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(L("软件日志", "Application Logs"), color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(L("查看最近运行日志，复制或分享给开发者定位问题", "View, copy, or share recent logs for troubleshooting"), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f))
                        }
                        Text(L("查看", "View"), color = GrassGreen, fontSize = 13.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun LogsScreen(repository: MctierRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var logs by remember { mutableStateOf(L("正在读取日志…", "Loading logs...")) }
    var loading by remember { mutableStateOf(true) }

    fun refresh() {
        loading = true
        scope.launch {
            logs = repository.readApplicationLogs()
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, L("返回", "Back"), onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text(L("软件日志", "Application Logs"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
            TextButton(onClick = ::refresh, enabled = !loading) { Text(L("刷新", "Refresh"), color = GrassGreen) }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    clipboard.setText(AnnotatedString(logs))
                    android.widget.Toast.makeText(context, L("日志已复制", "Logs copied"), android.widget.Toast.LENGTH_SHORT).show()
                },
                enabled = !loading,
                modifier = Modifier.weight(1f),
            ) { Text(L("复制日志", "Copy Logs")) }
            Button(
                onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "MCTier logs")
                        putExtra(Intent.EXTRA_TEXT, logs)
                    }
                    context.startActivity(Intent.createChooser(share, L("分享日志", "Share Logs")))
                },
                enabled = !loading,
                modifier = Modifier.weight(1f),
            ) { Text(L("分享日志", "Share Logs")) }
        }
        Spacer(Modifier.height(10.dp))
        SectionCard(padding = 10.dp, modifier = Modifier.weight(1f)) {
            androidx.compose.foundation.text.BasicTextField(
                value = logs,
                onValueChange = {},
                readOnly = true,
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                textStyle = androidx.compose.ui.text.TextStyle(color = TextPrimary.copy(alpha = 0.88f), fontSize = 11.sp),
            )
        }
    }
}

@Composable
private fun StatsScreen(repository: MctierRepository, onBack: () -> Unit) {
    val stats = remember { repository.getStats() }
    fun fmtDur(ms: Long): String {
        val totalMin = ms / 60000
        val h = totalMin / 60; val m = totalMin % 60
        return if (h > 0) "$h 小时 $m 分钟" else "$m 分钟"
    }
    fun fmtDate(ts: Long): String = if (ts > 0) java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(ts)) else "—"
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, L("返回", "Back"), onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text(L("数据统计", "Statistics"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
            if (stats.hasData) TextButton(onClick = { repository.clearStats(); onBack() }) { Text(L("清除", "Clear"), color = DangerRed, fontSize = 13.sp) }
        }
        Spacer(Modifier.height(12.dp))
        if (!stats.hasData) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(L("还没有足够的数据可以统计哦~", "Not enough data to show statistics yet~"), color = TextPrimary.copy(alpha = 0.5f))
            }
            return@Column
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.weight(1f)) {
            item {
                SectionCard {
                    Text(L("累计联机时长", "Total Online Time"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
                    Text(fmtDur(stats.totalOnlineMs), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = GrassGreen)
                    Spacer(Modifier.height(12.dp))
                    Row {
                        StatCell(L("加入次数", "Joins"), "${stats.joinCount}", Modifier.weight(1f))
                        StatCell(L("作为房主", "As Host"), "${stats.hostCount}", Modifier.weight(1f))
                        StatCell(L("作为成员", "As Member"), "${stats.memberCount}", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row {
                        StatCell(L("最长单次", "Longest"), fmtDur(stats.maxSessionMs), Modifier.weight(1f))
                        StatCell(L("平均单次", "Average"), fmtDur(stats.avgSessionMs), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row {
                        StatCell(L("伙伴总数", "Partners"), "${stats.uniquePartners}", Modifier.weight(1f))
                        StatCell(L("已用天数", "Days Used"), "${stats.usedDays}", Modifier.weight(1f))
                    }
                }
            }
            item {
                SectionCard {
                    Text(L("活跃时段", "Active Periods"), fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(10.dp))
                    val maxB = (stats.buckets.maxOrNull() ?: 1).coerceAtLeast(1)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(130.dp)) {
                        val labels = listOf(L("凌晨", "Night"), L("上午", "Morning"), L("下午", "Noon"), L("晚上", "Evening"))
                        stats.buckets.forEachIndexed { i, v ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                Text("$v", fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f))
                                Spacer(Modifier.height(2.dp))
                                Box(Modifier.fillMaxWidth(0.55f).height((64 * v / maxB).dp.coerceAtLeast(4.dp)).clip(RoundedCornerShape(6.dp, 6.dp, 0.dp, 0.dp)).background(if (i == stats.mostActiveBucket) GrassGreen else Color(0xFF1668DC)))
                                Spacer(Modifier.height(5.dp))
                                Text(labels[i], fontSize = 11.sp, maxLines = 1, color = if (i == stats.mostActiveBucket) GrassGreen else TextPrimary.copy(alpha = 0.6f))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(L("首次使用：", "First use: ") + fmtDate(stats.firstUseTs) + "    " + L("最近联机：", "Last online: ") + fmtDate(stats.lastOnlineTs), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.55f))
                }
            }
            item {
                SectionCard {
                    Text(L("常玩伙伴排行", "Top Partners"), fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    if (stats.partners.isEmpty()) Text(L("还没有一起玩过的伙伴", "No partners yet"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.45f))
                    else stats.partners.take(10).forEachIndexed { idx, p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(20.dp).clip(CircleShape).background(GrassGreen), contentAlignment = Alignment.Center) {
                                Text("${idx + 1}", fontSize = 11.sp, color = Color(0xFFFFFFFF), fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(p.name, color = TextPrimary, modifier = Modifier.weight(1f))
                            Text("${p.count} 次", fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.5f))
                        }
                    }
                }
            }
            item {
                val sessions = remember { repository.getSessions() }
                SectionCard {
                    Text(L("开黑记录", "Session History"), fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    if (sessions.isEmpty()) {
                        Text(L("暂无开黑记录", "No sessions yet"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.45f))
                    } else {
                        sessions.take(12).forEach { s ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(fmtDate(s.start), color = TextPrimary, fontSize = 13.sp)
                                    Text(if (s.isHost) L("房主", "Host") else L("成员", "Member"), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f))
                                }
                                Text(fmtDur(s.durationMs), fontSize = 13.sp, color = GrassGreen, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Text(label, fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.55f))
    }
}

/**
 * 随 APK 打包的许可证/声明文档。
 *
 * LGPL-3.0 要求许可证文本随发行版一同提供，因此这些文件由 build.gradle.kts 的
 * syncLicenseAssets 任务从仓库根目录复制进 assets，离线安装的用户也能读到全文。
 * 枚举里的 assetName 必须与该任务复制出的文件名一致。
 */
private enum class LicenseDoc(
    val assetName: String,
    val titleZh: String,
    val titleEn: String,
) {
    ThirdPartyNotices("THIRD_PARTY_NOTICES.md", "第三方组件完整声明", "Full Third-Party Notices"),
    Lgpl("LICENSE-LGPL-3.0.txt", "LGPL-3.0 许可证全文", "LGPL-3.0 License Text"),
    Gpl("LICENSE-GPL-3.0.txt", "GPL-3.0 许可证全文", "GPL-3.0 License Text"),
    McTier("LICENSE.txt", "MCTier 自有代码许可证", "MCTier Own-Code License"),
}

/** 读取 assets 中的文本；失败时返回提示而不是抛出，避免"关于"页因读文件崩溃。 */
private fun readLicenseAsset(ctx: android.content.Context, name: String): String =
    runCatching { ctx.assets.open(name).bufferedReader().use { it.readText() } }
        .getOrElse { "读取失败 / Failed to read: $name\n${it.message ?: it::class.java.simpleName}" }

@Composable
private fun AboutScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var showSponsor by remember { mutableStateOf(false) }
    var enlargedSponsor by remember { mutableStateOf<Int?>(null) }
    // 离线可读的许可证/声明全文（随 APK 打包，见 build.gradle.kts 的 syncLicenseAssets）
    var licenseAsset by remember { mutableStateOf<LicenseDoc?>(null) }
    fun open(url: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, L("返回", "Back"), onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text(L("关于软件", "About"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.weight(1f)) {
            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.mctier_logo), "MCTier", modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("MCTier", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 20.sp)
                            Text(L("版本 v$AppClientVersion · Android", "Version v$AppClientVersion · Android"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.55f))
                            Text(L("虚拟局域网通用联机工具", "Universal virtual LAN networking tool"), fontSize = 12.sp, color = GrassGreen)
                        }
                    }
                }
            }
            item {
                SectionCard {
                    Text(L("软件简介", "About"), fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text(L("MCTier 基于 EasyTier 虚拟组网，支持局域网游戏联机、语音通话、文字与语音消息、本地语音转文字、文件和屏幕共享、授权远程控制与本地录屏，可与电脑端连接使用。", "MCTier uses EasyTier for virtual LAN gaming, voice calls, text and voice messages, local transcription, file and screen sharing, authorized remote control and local recording, with connections to desktop clients."), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.8f), lineHeight = 20.sp)
                }
            }
            item {
                SectionCard {
                    Text(L("开发者：青云制作_彭明航", "Developer: Qingyun_PengMinghang"), fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(12.dp))
                    AboutLinkLogoRow(L("MCTier 官网", "MCTier Website"), "mctier.pmhs.top", R.drawable.mctier_logo) { open("https://mctier.pmhs.top") }
                    Spacer(Modifier.height(8.dp))
                    AboutLinkVectorRow(L("GitHub 开源仓库", "GitHub Repository"), "github.com/pmh1314520/MCTier", R.drawable.ic_github) { open("https://github.com/pmh1314520/MCTier") }
                    Spacer(Modifier.height(8.dp))
                    AboutLinkVectorRow(L("Gitee 开源仓库", "Gitee Repository"), "gitee.com/peng-minghang/mctier", R.drawable.ic_gitee) { open("https://gitee.com/peng-minghang/mctier") }
                }
            }
            item {
                SectionCard {
                    Text(L("开源许可与第三方组件", "Open-Source Licenses and Third-Party Components"), fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        L(
                            "MCTier 使用了以下第三方组件，它们各自按其原有许可证授权，不适用 MCTier 自有代码的许可证：",
                            "MCTier uses the following third-party components. Each remains licensed under its own terms and is not covered by MCTier's own license:"
                        ),
                        fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.8f), lineHeight = 20.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        L(
                            "· EasyTier —— LGPL-3.0（v2.7.2，未修改上游源码）\n" +
                                "· WebRTC —— BSD-3-Clause\n" +
                                "· LocalVQE —— Apache-2.0；内嵌 GGML —— MIT\n" +
                                "· GTCRN 模型权重 —— 训练数据含 CC BY 4.0 素材\n" +
                                "· sherpa-onnx / Zipformer —— 本地语音识别，模型许可见完整声明\n· ZXing —— 二维码；AndroidX WorkManager —— 后台任务\n· OkHttp、NanoHTTPD、AndroidX、Kotlin 等依赖见完整声明",
                            "· EasyTier — LGPL-3.0 (v2.7.2, unmodified upstream source)\n" +
                                "· WebRTC — BSD-3-Clause\n" +
                                "· LocalVQE — Apache-2.0; bundled GGML — MIT\n" +
                                "· GTCRN model weights — training data includes CC BY 4.0 material\n" +
                                "· sherpa-onnx / Zipformer — local transcription; model licenses in full notice\n· ZXing — QR codes; AndroidX WorkManager — background tasks\n· OkHttp, NanoHTTPD, AndroidX, Kotlin and others: see the full notice"
                        ),
                        fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.7f), lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    // 以下为随 APK 打包的本地全文，离线亦可查看（LGPL-3.0 要求许可证文本随发行版提供）。
                    Text(
                        L("以下文本已随应用打包，无需联网即可查看：", "The following texts ship with the app and can be read offline:"),
                        fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f), lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    LicenseDoc.entries.forEach { doc ->
                        AboutLinkVectorRow(L(doc.titleZh, doc.titleEn), doc.assetName, R.drawable.ic_github) {
                            licenseAsset = doc
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    AboutLinkVectorRow(
                        L("第三方组件完整声明（在线）", "Full Third-Party Notices (online)"),
                        "THIRD_PARTY_NOTICES.md",
                        R.drawable.ic_github
                    ) { open("https://github.com/pmh1314520/MCTier/blob/master/THIRD_PARTY_NOTICES.md") }
                    Spacer(Modifier.height(8.dp))
                    AboutLinkVectorRow(
                        L("EasyTier 上游仓库", "EasyTier Upstream Repository"),
                        "github.com/EasyTier/EasyTier",
                        R.drawable.ic_github
                    ) { open("https://github.com/EasyTier/EasyTier") }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        L(
                            "本项目不是官方 Minecraft 产品，未获 Mojang Studios 或 Microsoft 批准、认可、关联或背书。",
                            "This project is not an official Minecraft product and is not approved by or associated with Mojang Studios or Microsoft."
                        ),
                        fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f), lineHeight = 17.sp
                    )
                }
            }
            item {
                SectionCard {
                    Text(L("支持开发者", "Support the developer"), fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text(L("如果 MCTier 对你有帮助，欢迎赞助支持作者持续开发", "If MCTier helps you, please consider sponsoring continued development"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.8f))
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton(L("赞助支持", "Sponsor")) { showSponsor = true }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
    licenseAsset?.let { doc ->
        // 大文件（GPL-3.0 约 35KB）在 IO 线程读取，避免阻塞主线程。
        val content by produceState<String?>(initialValue = null, doc) {
            value = withContext(Dispatchers.IO) { readLicenseAsset(ctx, doc.assetName) }
        }
        AlertDialog(
            onDismissRequest = { licenseAsset = null },
            containerColor = Panel,
            title = { Text(L(doc.titleZh, doc.titleEn), color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                val text = content
                if (text == null) {
                    Text(L("正在读取…", "Loading…"), fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.6f))
                } else {
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        Text(
                            text,
                            fontSize = 11.sp,
                            color = TextPrimary.copy(alpha = 0.85f),
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { licenseAsset = null }) { Text(L("关闭", "Close"), color = GrassGreen) } },
        )
    }
    if (showSponsor) {
        AlertDialog(
            onDismissRequest = { showSponsor = false },
            containerColor = Panel,
            title = { Text(L("赞助支持开发者", "Sponsor the developer"), color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                    Text(L("点击二维码可放大查看", "Tap the QR code to enlarge"), fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.6f))
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SponsorQr(
                            res = R.drawable.sponsor_alipay,
                            label = L("支付宝", "Alipay"),
                            modifier = Modifier.weight(1f),
                            onClick = { enlargedSponsor = R.drawable.sponsor_alipay },
                        )
                        SponsorQr(
                            res = R.drawable.sponsor_wechat,
                            label = L("微信", "WeChat"),
                            modifier = Modifier.weight(1f),
                            onClick = { enlargedSponsor = R.drawable.sponsor_wechat },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSponsor = false }) { Text(L("关闭", "Close"), color = GrassGreen) } },
        )
    }
    enlargedSponsor?.let { res ->
        Dialog(onDismissRequest = { enlargedSponsor = null }) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .clickable { enlargedSponsor = null },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painterResource(res),
                    null,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

@Composable
private fun AboutLinkVectorRow(title: String, sub: String, drawableRes: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelHigh).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(drawableRes), null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 14.sp)
            Text(sub, color = TextPrimary.copy(alpha = 0.45f), fontSize = 11.sp)
        }
        Text(L("打开", "Open"), color = GrassGreen, fontSize = 13.sp)
    }
}

// 官网行：左侧使用 MCTier Logo
@Composable
private fun AboutLinkLogoRow(title: String, sub: String, drawableRes: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelHigh).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(drawableRes), null, modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 14.sp)
            Text(sub, color = TextPrimary.copy(alpha = 0.45f), fontSize = 11.sp)
        }
        Text(L("打开", "Open"), color = GrassGreen, fontSize = 13.sp)
    }
}

// 赞助二维码：统一为正方形，保证两个模块对称美观，点击可放大
@Composable
private fun SponsorQr(res: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(res),
                label,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.7f))
    }
}
@Composable
private fun HomeActionButton(label: String, icon: ImageVector, modifier: Modifier = Modifier, tint: Color = GrassGreen, onClick: () -> Unit) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(PanelHigh).clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 12.sp, color = TextPrimary.copy(alpha = 0.85f))
    }
}

// 随机大厅名称：与桌面端一致（形容词+的+名词+0~999）
private val LOBBY_ADJ = listOf(
    "快乐", "欢乐", "神秘", "梦幻", "传奇", "史诗", "超级", "极限",
    "无敌", "王者", "至尊", "荣耀", "辉煌", "璀璨", "闪耀", "炫酷",
    "疯狂", "狂野", "激情", "热血", "勇敢", "无畏", "坚韧", "强大",
    "幸运", "吉祥", "福星", "瑞雪", "春风", "夏日", "秋月", "冬雪",
)
private val LOBBY_NOUN = listOf(
    "冒险", "探险", "旅程", "征途", "远征", "奇遇", "传说", "神话",
    "世界", "王国", "帝国", "领域", "天堂", "乐园", "家园", "基地",
    "联盟", "公会", "战队", "军团", "部落", "氏族", "家族", "团队",
    "小队", "组织", "势力", "阵营", "派系", "集团", "协会", "社团",
)
private val LOBBY_ADJ_EN = listOf(
    "Happy", "Joyful", "Mystic", "Dreamy", "Legendary", "Epic", "Super", "Extreme",
    "Invincible", "Royal", "Supreme", "Glorious", "Brilliant", "Shining", "Radiant", "Cool",
    "Crazy", "Wild", "Passionate", "Fiery", "Brave", "Fearless", "Tough", "Mighty",
    "Lucky", "Auspicious", "Stellar", "Snowy", "Spring", "Summer", "Autumn", "Winter",
)
private val LOBBY_NOUN_EN = listOf(
    "Adventure", "Expedition", "Journey", "Quest", "Voyage", "Odyssey", "Legend", "Myth",
    "World", "Kingdom", "Empire", "Realm", "Paradise", "Haven", "Homeland", "Base",
    "Alliance", "Guild", "Squad", "Legion", "Tribe", "Clan", "Family", "Team",
    "Crew", "Order", "Faction", "Camp", "Party", "Group", "Society", "Club",
)
private fun randomLobbyName(): String =
    if (appLang == "en") "${LOBBY_ADJ_EN.random()}${LOBBY_NOUN_EN.random()}${(0..999).random()}"
    else "${LOBBY_ADJ.random()}的${LOBBY_NOUN.random()}${(0..999).random()}"

// 内置节点名英文显示映射（数据层保持中文标识，仅渲染时翻译）
private fun nodeDisplayName(name: String): String = if (appLang == "en") when (name) {
    "海波美国节点" -> "Haibo US Node"
    "海波中国大陆节点" -> "Haibo Mainland China Node"
    "唯爱厦门节点" -> "Weiai Xiamen Node"
    else -> name
} else name

// 校验规则与桌面端完全一致
private fun isValidLobbyName(n: String): Boolean {
    val t = n.trim()
    if (t.length < 4 || t.length > 32) return false
    val hasAlnum = t.any { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in '\u4e00'..'\u9fa5' }
    if (!hasAlnum) return false
    return t.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' || it == ' ' || it in '\u4e00'..'\u9fa5' }
}

private fun isValidLobbyPassword(p: String): Boolean {
    // Validate the resolved plaintext, never the invite/local envelope length.
    val resolved = LobbyInviteCodec.resolveLobbyPassword(p) ?: return false
    return LobbyInviteCodec.isValidLobbyPassword(resolved)
}

// 随机密码：与桌面端一致（12位，含大小写字母和数字，至少各一个）
private val lobbyPasswordRandom = SecureRandom()

private fun randomPassword(): String {
    val lowercase = "abcdefghijklmnopqrstuvwxyz"
    val uppercase = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    val digits = "0123456789"
    val all = lowercase + uppercase + digits
    val sb = StringBuilder()
    fun next(chars: String): Char = chars[lobbyPasswordRandom.nextInt(chars.length)]
    sb.append(next(lowercase))
    sb.append(next(uppercase))
    sb.append(next(digits))
    repeat(9) { sb.append(next(all)) }
    val result = sb.toString().toCharArray()
    for (i in result.lastIndex downTo 1) {
        val j = lobbyPasswordRandom.nextInt(i + 1)
        val tmp = result[i]
        result[i] = result[j]
        result[j] = tmp
    }
    return result.concatToString()
}

@Composable
private fun NodeSelector(
    state: MctierUiState,
    repository: MctierRepository,
    enabled: Boolean,
    overrideNode: String?,
    onManualSelect: () -> Unit,
) {
    val configured = BuiltinNodes.map { it.name to it.address } + state.customNodes.map { it.name to it.address }
    val temporary = overrideNode?.takeIf { node -> configured.none { it.second == node } }
        ?.let { L("本大厅指定节点（临时）", "Lobby-specified node (temporary)") to it }
    val all = listOfNotNull(temporary) + configured
    val current = overrideNode ?: state.settings.preferredServer
    val currentName = if (overrideNode != null) {
        all.firstOrNull { it.second == current }?.first?.let { nodeDisplayName(it) }
            ?: L("本大厅指定节点（临时）", "Lobby-specified node (temporary)")
    } else {
        all.firstOrNull { it.second == current }?.first?.let { nodeDisplayName(it) } ?: L("自定义节点", "Custom node")
    }
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelHigh)
                .clickable(enabled = enabled) { expanded = true }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(L("服务器节点", "Server node"), fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.5f))
                Text(currentName, color = TextPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ArrowDropDown, L("选择节点", "Select node"), tint = TextPrimary.copy(alpha = 0.7f))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            all.forEach { (name, addr) ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(nodeDisplayName(name), color = if (addr == current) GrassGreen else TextPrimary)
                            Text(addr, fontSize = 11.sp, color = TextPrimary.copy(alpha = 0.45f))
                        }
                    },
                    onClick = {
                        onManualSelect()
                        repository.updateSettings(state.settings.copy(preferredServer = addr))
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun CircleIconButton(icon: ImageVector, desc: String, modifier: Modifier = Modifier, tint: Color = TextPrimary.copy(alpha = 0.85f), onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.84f else 1f, label = "circleScale")
    Box(
        modifier.size(42.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape).background(PanelHigh)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = tint, modifier = Modifier.size(20.dp)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowChips(items: List<String>, big: Boolean = false, selectedLabel: String? = null, onClick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            val selected = selectedLabel != null && item == selectedLabel
            Box(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .background(if (selected) GrassGreen else PanelHigh)
                    .clickable { onClick(item) }
                    .padding(horizontal = if (big) 10.dp else 12.dp, vertical = if (big) 6.dp else 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    item,
                    fontSize = if (big) 20.sp else 13.sp,
                    color = if (selected) Color.White else TextPrimary,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun HomeLobbyModeButton(text: String, active: Boolean, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.heightIn(min = 58.dp).clip(RoundedCornerShape(12.dp))
            .background(if (active) GrassGreen.copy(alpha = 0.18f) else PanelHigh)
            .border(1.dp, if (active) GrassGreen.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(role = androidx.compose.ui.semantics.Role.Tab, onClick = onClick).padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, tint = if (active) AccentText else TextPrimary.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
        Text(text, fontSize = 12.sp, color = if (active) AccentText else TextPrimary.copy(alpha = 0.7f), textAlign = TextAlign.Center)
    }
}

@Composable
private fun ToggleChip(text: String, active: Boolean, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {    Row(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(if (active) GrassGreen.copy(alpha = 0.18f) else PanelHigh)
            .border(1.dp, if (active) GrassGreen.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = if (active) GrassGreen else TextPrimary.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 13.sp, color = if (active) GrassGreen else TextPrimary.copy(alpha = 0.7f), maxLines = 1)
    }
}

@Composable
private fun HostActionChip(text: String, icon: ImageVector, danger: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tint = if (danger) DangerRed else DirtBrown
    Row(
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.16f)).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, fontSize = 11.sp, color = tint, maxLines = 1)
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = GrassGreen,
    unfocusedBorderColor = Hairline,
    focusedLabelColor = AccentText,
    unfocusedLabelColor = TextPrimary.copy(alpha = 0.5f),
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedPlaceholderColor = TextPrimary.copy(alpha = 0.4f),
    unfocusedPlaceholderColor = TextPrimary.copy(alpha = 0.4f),
    cursorColor = GrassGreen,
    focusedContainerColor = PanelHigh.copy(alpha = 0.4f),
    unfocusedContainerColor = PanelHigh.copy(alpha = 0.25f),
)

@Composable
internal fun switchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = GrassGreen,
    uncheckedThumbColor = Color.White,
    disabledCheckedThumbColor = Color.White,
    disabledUncheckedThumbColor = Color.White,
    uncheckedTrackColor = PanelHigh,
    uncheckedBorderColor = Color.Transparent,
)
