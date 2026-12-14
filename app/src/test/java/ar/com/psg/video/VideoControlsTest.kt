package ar.com.psg.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoControlsTest {
    private val player = listOf(0f, 0f, 800f, 400f)
    private val bar = listOf(30f, 356f, 770f, 400f)

    @Test
    fun `CTRL-01 double tap on the right half skips forward 10 s`() {
        assertEquals(10, doubleTapSkip(true, 2f, 600f, 200f, player))
        assertEquals(10, doubleTapSkip(true, 2f, 400f, 10f, player))
        assertEquals(10, doubleTapSkip(true, 2f, 300f, 200f, listOf(0f, 0f, 464f, 400f)))
    }

    @Test
    fun `CTRL-02 double tap on the left half skips back 10 s`() {
        assertEquals(-10, doubleTapSkip(true, 2f, 100f, 200f, player))
        assertEquals(-10, doubleTapSkip(true, 2f, 399f, 390f, player))
        assertEquals(-10, doubleTapSkip(true, 2f, 200f, 200f, listOf(0f, 0f, 464f, 400f)))
    }

    @Test
    fun `CTRL-05 repeated double taps on the same side within 1 s add up`() {
        assertEquals(20, addSkip(10, 1_000L, 10, 2_000L))
        assertEquals(30, addSkip(20, 1_000L, 10, 1_500L))
        assertEquals(-20, addSkip(-10, 1_000L, -10, 1_900L))
        assertEquals(10, addSkip(10, 1_000L, 10, 2_001L))
        assertEquals(-10, addSkip(20, 1_000L, -10, 1_200L))
        assertEquals(10, addSkip(0, 0L, 10, 50L))
    }

    @Test
    fun `CTRL-07 a pinch scale factor does not skip`() {
        for (f in listOf(1.1f, 0.5f, 1.9f, 2.1f, -1f)) assertEquals(0, doubleTapSkip(true, f, 600f, 200f, player))
    }

    @Test
    fun `CTRL-08 double tap outside the player or off watch does nothing`() {
        assertEquals(0, doubleTapSkip(true, 2f, 600f, 300f, listOf(0f, 0f, 800f, 225f)))
        assertEquals(0, doubleTapSkip(true, 2f, 600f, 200f, null))
        assertEquals(0, doubleTapSkip(false, 2f, 600f, 200f, player))
    }

    @Test
    fun `CTRL-09 a tap on the visible bar seeks to its fraction of the duration`() {
        assertEquals(500_000L, barTapMs(400f, 378f, bar, 1_000_000L))
        assertEquals(0L, barTapMs(30f, 378f, bar, 1_000_000L))
        assertEquals(1_000_000L, barTapMs(770f, 378f, bar, 1_000_000L))
        assertEquals(250_000L, barTapMs(215f, 360f, bar, 1_000_000L))
    }

    @Test
    fun `CTRL-10 a tap off the bar or with the bar hidden goes to the page`() {
        assertNull(barTapMs(400f, 200f, bar, 1_000_000L))
        assertNull(barTapMs(10f, 378f, bar, 1_000_000L))
        assertNull(barTapMs(400f, 378f, null, 1_000_000L))
    }

    @Test
    fun `CTRL-11 a tap on the bar without a duration goes to the page`() {
        assertNull(barTapMs(400f, 378f, bar, 0L))
    }

    @Test
    fun `CTRL-12 a mostly horizontal drag on watch seeks`() {
        assertTrue(dragSeeks(true, 1_000_000L, 12f, 3f))
        assertTrue(dragSeeks(true, 1_000_000L, -8f, 7f))
    }

    @Test
    fun `CTRL-14 the drag target follows the finger across the player width`() {
        assertEquals(600_000L, dragTargetMs(100_000L, 400f, 800f, 1_000_000L))
        assertEquals(50_000L, dragTargetMs(100_000L, -40f, 800f, 1_000_000L))
        assertEquals(1_000_000L, dragTargetMs(900_000L, 800f, 800f, 1_000_000L))
        assertEquals(0L, dragTargetMs(100_000L, -800f, 800f, 1_000_000L))
    }

    @Test
    fun `CTRL-16 a mostly vertical drag scrolls the page`() {
        assertFalse(dragSeeks(true, 1_000_000L, 3f, 12f))
        assertFalse(dragSeeks(true, 1_000_000L, 5f, -5f))
    }

    @Test
    fun `CTRL-17 a drag off watch or without a duration scrolls the page`() {
        assertFalse(dragSeeks(false, 1_000_000L, 12f, 0f))
        assertFalse(dragSeeks(true, 0L, 12f, 0f))
    }
}

class GestureHintTest {
    @Test
    fun `HINT-01 the first video on watch asks for the hint`() {
        assertTrue(takeGestureHint(MemoryPrefs(), onWatch = true, visible = true, shownThisSession = false))
    }

    @Test
    fun `HINT-02 the hint shows once per car screen for the first 3`() {
        val prefs = MemoryPrefs()
        for (session in 1..3) {
            assertTrue(takeGestureHint(prefs, onWatch = true, visible = true, shownThisSession = false))
            assertFalse(takeGestureHint(prefs, onWatch = true, visible = true, shownThisSession = true))
        }
        assertFalse(takeGestureHint(prefs, onWatch = true, visible = true, shownThisSession = false))
        assertEquals(3, prefs.map["gestureHints"])
        val old = MemoryPrefs().apply { map["gestureHintShown"] = true }
        assertTrue(takeGestureHint(old, onWatch = true, visible = true, shownThisSession = false))
        assertTrue(takeGestureHint(old, onWatch = true, visible = true, shownThisSession = false))
        assertFalse(takeGestureHint(old, onWatch = true, visible = true, shownThisSession = false))
    }

    @Test
    fun `HINT-03 a video off watch neither shows nor uses up the hint`() {
        val prefs = MemoryPrefs()
        assertFalse(takeGestureHint(prefs, onWatch = false, visible = true, shownThisSession = false))
        assertEquals(null, prefs.map["gestureHints"])
        assertTrue(takeGestureHint(prefs, onWatch = true, visible = true, shownThisSession = false))
    }

    @Test
    fun `HINT-04 a video not on screen neither shows nor uses up the hint`() {
        val prefs = MemoryPrefs()
        assertFalse(takeGestureHint(prefs, onWatch = true, visible = false, shownThisSession = false))
        assertEquals(null, prefs.map["gestureHints"])
        assertTrue(takeGestureHint(prefs, onWatch = true, visible = true, shownThisSession = false))
    }
}
