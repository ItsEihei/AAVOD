package ar.com.psg.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TiktokCaptchaTest {
    @Test
    fun `TIKTOK-01 tiktok urls are recognised`() {
        assertTrue(isTiktokUrl("https://www.tiktok.com/foryou"))
        assertTrue(isTiktokUrl("https://tiktok.com/"))
        assertFalse(isTiktokUrl("https://nottiktok.com/"))
        assertFalse(isTiktokUrl("https://example.com/tiktok.com"))
    }

    @Test
    fun `TIKTOK-02 captcha point is converted from css pixels to surface pixels`() {
        assertEquals(listOf(210f, 120f), parseCaptchaPoint("[100,50]", 2f, 10, 20))
    }

    @Test
    fun `TIKTOK-03 missing or malformed captcha point is null`() {
        assertNull(parseCaptchaPoint("null", 2f, 0, 0))
        assertNull(parseCaptchaPoint(null, 2f, 0, 0))
        assertNull(parseCaptchaPoint("[1]", 2f, 0, 0))
    }
}
