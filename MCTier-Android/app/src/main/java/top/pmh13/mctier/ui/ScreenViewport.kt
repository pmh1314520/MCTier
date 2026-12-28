package top.pmh13.mctier.ui

import kotlin.math.roundToInt

/** Pixel sizes throughout: a rotated WebRTC frame and the actual measured surface. */
internal data class ScreenSize(val width: Int, val height: Int) {
    val valid get() = width > 0 && height > 0

    fun rotated(degrees: Int) = if (degrees % 180 == 0) this else ScreenSize(height, width)

    fun fitInside(availableWidth: Int, availableHeight: Int): ScreenRect? {
        if (!valid || availableWidth <= 0 || availableHeight <= 0) return null
        val scale = minOf(availableWidth.toDouble() / width, availableHeight.toDouble() / height)
        val w = (width * scale).roundToInt().coerceIn(1, availableWidth)
        val h = (height * scale).roundToInt().coerceIn(1, availableHeight)
        return ScreenRect((availableWidth - w) / 2, (availableHeight - h) / 2, w, h)
    }
}

internal data class ScreenRect(val left: Int, val top: Int, val width: Int, val height: Int)

/** Coordinates are local to the video, not the activity, window or letterbox. */
internal class ScreenPointer(private val send: (String, Int, Float, Float) -> Unit) {
    private var active: ScreenSize? = null
    private var button = 0
    private var x = 0f
    private var y = 0f

    fun down(size: ScreenSize, xPx: Float, yPx: Float, right: Boolean): Boolean {
        if (active != null || !size.valid || !xPx.isFinite() || !yPx.isFinite() ||
            xPx < 0 || xPx >= size.width || yPx < 0 || yPx >= size.height) return false
        active = size
        button = if (right) 2 else 0
        x = xPx / size.width
        y = yPx / size.height
        send("down", button, x, y)
        return true
    }

    fun update(xPx: Float, yPx: Float, released: Boolean) {
        val size = active ?: return
        if (xPx.isFinite() && yPx.isFinite()) {
            x = (xPx / size.width).coerceIn(0f, 1f)
            y = (yPx / size.height).coerceIn(0f, 1f)
        }
        if (released) release() else send("move", button, x, y)
    }

    // On rotation, cancellation or disposal don't leave the remote button held.
    fun release() {
        if (active == null) return
        active = null
        send("up", button, x, y)
    }
}
