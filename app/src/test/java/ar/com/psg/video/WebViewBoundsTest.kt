package ar.com.psg.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewBoundsTest {
    @Test
    fun `null or invalid area falls back to full display`() {
        assertEquals(listOf(0, 0, 1920, 720), webViewBounds(1920, 720, null))
        assertEquals(listOf(0, 0, 1920, 720), webViewBounds(1920, 720, listOf(0, 0, 0, 0)))
        assertEquals(listOf(0, 0, 1920, 720), webViewBounds(1920, 720, listOf(500, 100, 500, 720)))
        assertEquals(listOf(0, 0, 1920, 720), webViewBounds(1920, 720, listOf(600, 100, 400, 720)))
    }

    @Test
    fun `respects left, right, and bottom Android Auto bar insets`() {
        // Left Coolwalk rail (~120px on 1920x720)
        assertEquals(listOf(120, 0, 1920, 720), webViewBounds(1920, 720, listOf(120, 0, 1920, 720)))
        // Right Coolwalk rail (RHD)
        assertEquals(listOf(0, 0, 1800, 720), webViewBounds(1920, 720, listOf(0, 0, 1800, 720)))
        // Bottom Android Auto taskbar
        assertEquals(listOf(0, 0, 800, 392), webViewBounds(800, 480, listOf(0, 0, 800, 392)))
        // Left rail + top/right action strips
        assertEquals(listOf(120, 88, 1832, 720), webViewBounds(1920, 720, listOf(120, 88, 1832, 720)))
    }

    @Test
    fun `respects split-screen dashboard area and clamps out-of-range coordinates`() {
        assertEquals(listOf(700, 0, 1920, 720), webViewBounds(1920, 720, listOf(700, 0, 1920, 720)))
        assertEquals(listOf(0, 0, 1920, 720), webViewBounds(1920, 720, listOf(-20, -10, 2000, 800)))
    }

    @Test
    fun `isSplitView distinguishes dashboard split-screen from AA bar insets`() {
        assertFalse(isSplitView(1920, 720, null))
        assertFalse(isSplitView(1920, 720, listOf(120, 0, 1920, 720)))
        assertFalse(isSplitView(800, 480, listOf(0, 0, 800, 392)))
        assertTrue(isSplitView(1920, 720, listOf(700, 0, 1920, 720)))
        assertTrue(isSplitView(800, 400, listOf(336, 88, 712, 388)))
    }
}
