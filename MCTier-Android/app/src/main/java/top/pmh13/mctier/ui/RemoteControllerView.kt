package top.pmh13.mctier.ui

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import org.json.JSONObject
import org.webrtc.VideoTrack
import top.pmh13.mctier.MctierRepository

@Composable
internal fun RemoteControlControllerView(repository: MctierRepository, peerName: String) {
    val controller = repository.remoteControl
    var track by remember(controller) { mutableStateOf<VideoTrack?>(null) }
    var frame by remember(track) { mutableStateOf<ScreenSize?>(null) }
    var rightClick by remember(controller) { mutableStateOf(false) }
    var showKeyboard by remember(controller) { mutableStateOf(false) }
    var expanded by remember(controller) { mutableStateOf(false) }
    DisposableEffect(controller) {
        val handler = Handler(Looper.getMainLooper())
        controller?.onControllerVideoTrack = { next -> handler.post { track = next } }
        onDispose {
            controller?.onControllerVideoTrack = null
            handler.removeCallbacksAndMessages(null)
        }
    }
    ImmersiveScreen(frame)
    BackHandler {
        when {
            expanded -> expanded = false
            showKeyboard -> showKeyboard = false
            rightClick -> rightClick = false
            else -> expanded = true
        }
    }
    fun send(event: String) { controller?.sendInput("[$event]") }
    fun key(name: String) = send("{\"kind\":\"key\",\"key\":\"$name\"}")
    val pointer = remember(controller, track) {
        ScreenPointer { kind, button, x, y ->
            send("{\"kind\":\"$kind\",\"button\":$button,\"x\":$x,\"y\":$y}")
        }
    }
    // Only the fitted child handles remote input. A separate background catches
    // touches on black bars so they never reach the lobby underneath either.
    val touch = Modifier.onSizeChanged { pointer.release() }.pointerInput(pointer, frame) {
        awaitEachGesture {
            val first = awaitFirstDown()
            first.consume()
            if (!pointer.down(ScreenSize(size.width, size.height), first.position.x, first.position.y, rightClick)) return@awaitEachGesture
            rightClick = false
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == first.id } ?: break
                    if (change.isConsumed) break
                    change.consume()
                    pointer.update(change.position.x, change.position.y, !change.pressed)
                    if (!change.pressed) break
                }
            } finally {
                pointer.release()
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).zIndex(50f)) {
        Box(Modifier.matchParentSize().pointerInput(Unit) {
            awaitEachGesture { awaitFirstDown().consume() }
        })
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (controller != null) {
                    ScreenRenderSurface(controller.eglBase.eglBaseContext, track, { frame = it }, Modifier.fillMaxSize(), touch)
                }
                if (frame == null) {
                    Text(L("等待对方接受并共享屏幕…", "Waiting for the other side to accept and share..."), color = Color.White.copy(alpha = 0.8f))
                }
                Box(Modifier.matchParentSize().padding(8.dp)) {
                    ScreenBubble(
                        icon = if (rightClick) Icons.Rounded.Mouse else Icons.Rounded.SettingsRemote,
                        label = if (rightClick) L("下次点击为右键，打开工具", "Next tap: right-click. Open tools") else L("远控工具，拖动可移动", "Remote tools, drag to move"),
                        active = rightClick,
                        onClick = { expanded = true },
                    ) {
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = Panel) {
                            Text(L("控制「$peerName」", "Controlling $peerName"), color = TextPrimary, fontWeight = FontWeight.Bold,
                                modifier = Modifier.widthIn(max = 264.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row {
                                RemoteTool(Icons.Rounded.Edit, L("键盘", "Keyboard"), showKeyboard) { showKeyboard = !showKeyboard; expanded = false }
                                RemoteTool(Icons.Rounded.Mouse, L("右键", "Right-click"), rightClick) { rightClick = !rightClick; expanded = false }
                                RemoteTool(Icons.AutoMirrored.Rounded.ArrowBack, L("返回", "Back")) { key("back"); expanded = false }
                            }
                            Row {
                                RemoteTool(Icons.Rounded.Home, L("主页", "Home")) { key("home"); expanded = false }
                                RemoteTool(Icons.Rounded.Apps, L("最近", "Recents")) { key("recents"); expanded = false }
                                RemoteTool(Icons.Rounded.Stop, L("结束", "End"), danger = true) { repository.stopRemoteControl() }
                            }
                        }
                    }
                }
            }
            if (showKeyboard) {
                var text by remember { mutableStateOf("") }
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                Row(Modifier.fillMaxWidth().background(PanelHigh).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { next ->
                            if (next.length > text.length) {
                                val added = JSONObject.quote(next.substring(text.length))
                                send("{\"kind\":\"text\",\"text\":$added}")
                            } else repeat(text.length - next.length) { key("backspace") }
                            text = next
                        },
                        placeholder = { Text(L("实时发送到对方", "Send as you type"), fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).focusRequester(focus),
                    )
                    IconButton(onClick = { key("backspace") }) { Icon(Icons.AutoMirrored.Rounded.Backspace, L("退格", "Backspace")) }
                    IconButton(onClick = { showKeyboard = false }) { Icon(Icons.Rounded.Close, L("收起键盘", "Hide keyboard")) }
                }
            }
        }
    }
}

@Composable
private fun RemoteTool(icon: ImageVector, name: String, active: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.width(88.dp), contentPadding = PaddingValues(4.dp)) {
        val tint = when { danger -> DangerRed; active -> AccentText; else -> TextPrimary }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = tint)
            Text(name, color = tint, fontSize = 12.sp)
        }
    }
}
