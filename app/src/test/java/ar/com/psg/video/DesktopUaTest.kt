package ar.com.psg.video

import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopUaTest {
    @Test
    fun `UA-01 the desktop user agent takes the Chrome version of the WebView`() {
        val webview = "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP1A) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.39 Mobile Safari/537.36"
        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.39 Safari/537.36",
            desktopUa(webview),
        )
    }

    @Test
    fun `UA-02 without a Chrome version it falls back to 124`() {
        val fallback = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        assertEquals(fallback, desktopUa(null))
        assertEquals(fallback, desktopUa("something else"))
    }
}
