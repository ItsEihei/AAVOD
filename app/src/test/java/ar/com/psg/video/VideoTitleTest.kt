package ar.com.psg.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoTitleTest {
    @Test
    fun `VTTL-12 a stopped video pins the car strips`() {
        assertTrue(stripsPinned(onWatch = true, playing = false, carApi = 4))
        assertTrue(stripsPinned(onWatch = true, playing = false, carApi = 7))
    }

    @Test
    fun `VTTL-13 the strips stay pinned whatever the page, so Back and Home are always there`() {
        assertTrue(stripsPinned(onWatch = true, playing = true, carApi = 7))
        assertTrue(stripsPinned(onWatch = false, playing = false, carApi = 7))
        assertTrue(stripsPinned(onWatch = false, playing = true, carApi = 7))
    }

    @Test
    fun `VTTL-14 hosts below car api 4 never get the flag`() {
        assertFalse(stripsPinned(onWatch = true, playing = false, carApi = 3))
        assertFalse(stripsPinned(onWatch = true, playing = false, carApi = 1))
    }
}
