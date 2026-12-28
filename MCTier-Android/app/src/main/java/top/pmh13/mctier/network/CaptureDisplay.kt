package top.pmh13.mctier.network

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display

/** Full display pixels, not the app window with status and navigation bars removed. */
@Suppress("DEPRECATION")
internal fun Context.screenPixels(): Pair<Int, Int> {
    val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    val metrics = DisplayMetrics()
    display.getRealMetrics(metrics)
    return metrics.widthPixels.coerceAtLeast(1) to metrics.heightPixels.coerceAtLeast(1)
}

/** Before API 34 MediaProjection has no onCapturedContentResize callback. */
internal fun Context.watchLegacyScreenSize(initial: Pair<Int, Int>, resize: (Int, Int) -> Unit): (() -> Unit)? {
    if (Build.VERSION.SDK_INT >= 34) return null
    val manager = getSystemService(DisplayManager::class.java)
    var last = initial
    val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId != Display.DEFAULT_DISPLAY) return
            val size = screenPixels()
            if (size == last) return
            last = size
            resize(size.first, size.second)
        }
    }
    manager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
    return { manager.unregisterDisplayListener(listener) }
}
