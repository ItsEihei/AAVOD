package ar.com.psg.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsabilityTest {
    @Test
    fun `moving needs over 2 m per s and stops below 0_5`() {
        assertFalse(movingAfter(false, 2f))
        assertTrue(movingAfter(false, 2.1f))
        assertTrue(movingAfter(true, 1f))
        assertTrue(movingAfter(true, 0.5f))
        assertFalse(movingAfter(true, 0.4f))
        assertFalse(movingAfter(false, 1f))
    }

    @Test
    fun `update check compares versions number by number`() {
        assertTrue(isNewer("v1.1", "1.0"))
        assertTrue(isNewer("v1.0.1", "1.0"))
        assertTrue(isNewer("v1.10", "1.9"))
        assertTrue(isNewer("2.0", "1.9.9"))
        assertFalse(isNewer("v1.0", "1.0"))
        assertFalse(isNewer("v1.0", "1.1"))
        assertFalse(isNewer("", "1.0"))
    }
}
