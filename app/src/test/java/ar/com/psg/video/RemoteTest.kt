package ar.com.psg.video

import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteTest {
    @Test
    fun `REMOTE-06 clock formats m-ss and h-mm-ss`() {
        assertEquals("0:00", clock(0))
        assertEquals("0:09", clock(9))
        assertEquals("1:05", clock(65))
        assertEquals("59:59", clock(3599))
        assertEquals("1:00:00", clock(3600))
        assertEquals("2:03:04", clock(7384))
        assertEquals("0:00", clock(-5))
    }
}
