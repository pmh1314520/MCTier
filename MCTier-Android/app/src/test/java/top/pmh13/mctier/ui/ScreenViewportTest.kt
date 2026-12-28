package top.pmh13.mctier.ui

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class ScreenViewportTest {
    @Test fun widePhoneShowsWholeDesktopAndPortraitPhoneFitsDesktop() {
        assertEquals(ScreenRect(240, 0, 1920, 1080), ScreenSize(1920, 1080).fitInside(2400, 1080))
        assertEquals(ScreenRect(0, 896, 1080, 608), ScreenSize(1920, 1080).fitInside(1080, 2400))
        assertEquals(ScreenRect(717, 0, 486, 1080), ScreenSize(1080, 2400).fitInside(1920, 1080))
    }

    @Test fun fitAndTouchSharePixelBoundsForEveryOrientation() {
        val sizes = listOf(ScreenSize(1920, 1080), ScreenSize(1080, 2400), ScreenSize(3440, 1440),
            ScreenSize(1024, 768), ScreenSize(1920, 1200), ScreenSize(1001, 583), ScreenSize(2341, 997))
        for (input in sizes) for (view in sizes) for (rotation in listOf(0, 90, 180, 270)) {
            val frame = input.rotated(rotation)
            assertEquals(if (rotation == 90 || rotation == 270) input.height else input.width, frame.width)
            val rect = frame.fitInside(view.width, view.height)!!
            assertTrue(rect.left >= 0 && rect.top >= 0)
            assertTrue(view.width - 2 * rect.left - rect.width in 0..1)
            assertTrue(view.height - 2 * rect.top - rect.height in 0..1)
            assertTrue(rect.width == view.width || rect.height == view.height)
            if (rect.width == view.width) assertTrue(abs(rect.height - rect.width.toDouble() * frame.height / frame.width) <= 0.501)
            else assertTrue(abs(rect.width - rect.height.toDouble() * frame.width / frame.height) <= 0.501)
            val target = ScreenSize(rect.width, rect.height)
            for (x in listOf(0f, rect.width * 0.5f, rect.width - 0.01f)) for (y in listOf(0f, rect.height * 0.5f, rect.height - 0.01f)) {
                val events = mutableListOf<String>()
                val pointer = ScreenPointer { kind, _, nx, ny ->
                    events += kind
                    assertEquals(x, rect.width * nx, 0.001f)
                    assertEquals(y, rect.height * ny, 0.001f)
                }
                assertTrue(pointer.down(target, x, y, false))
                pointer.update(x, y, true)
                assertEquals(listOf("down", "up"), events)
            }
        }
    }

    @Test fun ignoreBlackBarsAndMissingFrames() {
        val pointer = ScreenPointer { _, _, _, _ -> fail("Nothing should be sent") }
        val size = ScreenSize(1280, 720)
        assertNull(size.fitInside(0, 400))
        assertNull(ScreenSize(0, 0).fitInside(1920, 1080))
        assertFalse(pointer.down(ScreenSize(0, 0), 0f, 0f, false))
        assertFalse(pointer.down(size, -0.25f, 0f, false))
        assertFalse(pointer.down(size, 0f, 720f, false))
        assertFalse(pointer.down(size, 1280f, 0f, false))
        assertFalse(pointer.down(size, 0f, -1f, false))
        assertFalse(pointer.down(size, Float.NaN, 0f, false))
        pointer.update(100f, 100f, true)
        pointer.release()
    }

    @Test fun rotationAndCancellationReleaseTheOriginalButtonOnce() {
        val events = mutableListOf<String>()
        val pointer = ScreenPointer { kind, button, x, y -> events += "$kind $button $x $y" }
        val size = ScreenSize(100, 200)
        assertTrue(pointer.down(size, 25f, 100f, true))
        assertFalse(pointer.down(size, 50f, 50f, false))
        pointer.update(125f, -2f, false)
        pointer.release()
        pointer.release()
        pointer.update(50f, 50f, true)
        assertTrue(pointer.down(size.rotated(90), 50f, 50f, false))
        pointer.update(50f, 50f, true)
        assertEquals(listOf("down 2 0.25 0.5", "move 2 1.0 0.0", "up 2 1.0 0.0", "down 0 0.25 0.5", "up 0 0.25 0.5"), events)
    }
}
