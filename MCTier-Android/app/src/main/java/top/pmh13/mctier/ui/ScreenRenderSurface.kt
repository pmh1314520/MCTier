package top.pmh13.mctier.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
import android.view.SurfaceView
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.webrtc.EglBase
import org.webrtc.GlRectDrawer
import org.webrtc.RendererCommon
import org.webrtc.SurfaceEglRenderer
import org.webrtc.VideoTrack
import kotlin.math.roundToInt

/** The full-screen share is a dialog with its own window, unlike remote control. */
@Composable
internal fun ImmersiveScreen(frame: ScreenSize?, window: Window? = LocalActivity.current?.window) {
    val activity: Activity? = LocalActivity.current
    DisposableEffect(activity, window) {
        val original = activity?.requestedOrientation
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val behavior = controller?.systemBarsBehavior
        val bars = WindowInsetsCompat.Type.systemBars()
        val insets = window?.decorView?.let { androidx.core.view.ViewCompat.getRootWindowInsets(it) }
        val restore = listOf(WindowInsetsCompat.Type.statusBars(), WindowInsetsCompat.Type.navigationBars())
            .filter { insets?.isVisible(it) != false }.fold(0, Int::or)
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(bars)
        onDispose {
            if (original != null) activity.requestedOrientation = original
            if (behavior != null) controller.systemBarsBehavior = behavior
            if (restore != 0) controller?.show(restore)
        }
    }
    LaunchedEffect(activity, frame) {
        if (frame != null && frame.valid) {
            val orientation = if (frame.width > frame.height) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            if (activity?.requestedOrientation != orientation) activity?.requestedOrientation = orientation
        }
    }
}

/**
 * One pixel rectangle for both the native surface and the optional touch target.
 * SurfaceViewRenderer's FIT is a measurement hint, overridden by EXACTLY; its
 * onLayout then asks EGL to crop to the view. Use the same WebRTC EGL sink
 * directly, without a second layout-aspect crop, even during the first resize.
 */
@Composable
internal fun ScreenRenderSurface(
    eglBase: EglBase,
    track: VideoTrack?,
    onFrameSize: (ScreenSize) -> Unit,
    modifier: Modifier = Modifier,
    touch: Modifier? = null,
) {
    if (track == null) return
    // WebRTC wraps the same native context in a new object on every getter call.
    // Keying on that wrapper discards the last frame on unrelated UI updates.
    key(eglBase, track) {
        var frame by remember { mutableStateOf<ScreenSize?>(null) }
        val reportSize by rememberUpdatedState(onFrameSize)
        val main = remember { Handler(Looper.getMainLooper()) }
        val renderer = remember { SurfaceEglRenderer("MCTier viewer") }
        Layout(modifier = modifier, content = {
            AndroidView(
                factory = { context ->
                    SurfaceView(context).apply {
                        renderer.init(eglBase.eglBaseContext, object : RendererCommon.RendererEvents {
                            override fun onFirstFrameRendered() = Unit
                            override fun onFrameResolutionChanged(w: Int, h: Int, rotation: Int) {
                                val next = ScreenSize(w, h).rotated(rotation)
                                if (next.valid) main.post {
                                    frame = next
                                    reportSize(next)
                                }
                            }
                        }, EglBase.CONFIG_PLAIN, GlRectDrawer())
                        holder.addCallback(renderer)
                        runCatching { track.addSink(renderer) }
                    }
                },
                onRelease = { view ->
                    runCatching { track.removeSink(renderer) }
                    main.removeCallbacksAndMessages(null)
                    view.holder.removeCallback(renderer)
                    renderer.release()
                },
            )
            if (frame != null && touch != null) Box(touch)
        }) { children, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            // A live Surface is needed before WebRTC can report the first size.
            val rect = frame?.fitInside(width, height) ?: ScreenRect(0, 0, width, height)
            val exact = Constraints.fixed(rect.width, rect.height)
            val views = children.map { it.measure(exact) }
            layout(width, height) { views.forEach { it.place(rect.left, rect.top) } }
        }
    }
}

/** Keep the anchor in relative coordinates across rotation, keyboard and split-screen changes. */
@Composable
internal fun ScreenBubble(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
    menu: @Composable () -> Unit = {},
) {
    var position by remember { mutableStateOf(Offset(1f, 0.35f)) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val diameter = 48.dp
        val px = with(androidx.compose.ui.platform.LocalDensity.current) { diameter.roundToPx() }
        val spanX = (constraints.maxWidth - px).coerceAtLeast(0)
        val spanY = (constraints.maxHeight - px).coerceAtLeast(0)
        Box(Modifier.absoluteOffset {
            IntOffset((spanX * position.x).roundToInt(), (spanY * position.y).roundToInt())
        }) {
            Box(
                Modifier.size(diameter).shadow(4.dp, CircleShape).clip(CircleShape)
                    .background(if (active) GrassGreen else Color(0xDA19212F))
                    .pointerInput(spanX, spanY) {
                        detectDragGestures { change, delta ->
                            change.consume()
                            position = Offset(
                                (position.x + delta.x / spanX.coerceAtLeast(1)).coerceIn(0f, 1f),
                                (position.y + delta.y / spanY.coerceAtLeast(1)).coerceIn(0f, 1f),
                            )
                        }
                    }
                    .clickable(role = Role.Button, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, label, tint = if (active) Color.Black else Color.White) }
            menu()
        }
    }
}
