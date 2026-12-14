package ar.com.psg.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrevNextTest {
    @Test
    fun `PN-04 previous uses the previous script when there is one`() {
        assertEquals(JS_PREVIOUS, previousJs(hasPrevious = true))
    }

    @Test
    fun `PN-05 previous restarts the video when there is none`() {
        assertEquals(JS_RESTART, previousJs(hasPrevious = false))
        assertTrue(JS_RESTART.contains("currentTime=0"))
    }

    @Test
    fun `FIX-04 the side strip has only settings, and only on the app home`() {
        assertEquals(listOf("settings"), mapStrip(onHome = true))
        assertEquals(emptyList<String>(), mapStrip(onHome = false))
    }
}

class GesturesListTest {
    @Test
    fun `FIX-03 the gestures screen lists double tap, drag and bar in order`() {
        assertEquals(
            listOf(
                Triple(R.string.gesture_double_tap, R.string.gesture_double_tap_text, R.drawable.ic_forward_10),
                Triple(R.string.gesture_drag, R.string.gesture_drag_text, R.drawable.ic_fast_forward),
                Triple(R.string.gesture_bar, R.string.gesture_bar_text, R.drawable.ic_skip_next),
            ),
            GESTURE_ROWS,
        )
    }
}

class PanelTokensTest {
    @Test
    fun `FIX-05 the car panels share 16 dp corners and a 6 dp bar`() {
        assertEquals(16, PANEL_CORNER_DP)
        assertEquals(6, PANEL_BAR_DP)
    }
}
