package ar.com.psg.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeckoRoutingTest {
    @Test
    fun `YouTube, Netflix, and Google auth URLs route to GeckoView`() {
        assertTrue(isGeckoUrl("https://www.youtube.com/"))
        assertTrue(isGeckoUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(isGeckoUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertTrue(isGeckoUrl("https://www.netflix.com/"))
        assertTrue(isGeckoUrl("https://www.netflix.com/browse"))
        assertTrue(isGeckoUrl("https://accounts.google.com/ServiceLogin?service=youtube"))
        assertTrue(isGeckoUrl("https://accounts.youtube.com/accounts/SetSID"))
        assertTrue(isGeckoUrl("https://myaccount.google.com/"))
    }

    @Test
    fun `other streaming sites stay in WebView`() {
        assertFalse(isGeckoUrl(null))
        assertFalse(isGeckoUrl(""))
        assertFalse(isGeckoUrl(HOME_URL))
        assertFalse(isGeckoUrl("https://www.waooplay.dk/"))
        assertFalse(isGeckoUrl("https://www.disneyplus.com/"))
        assertFalse(isGeckoUrl("https://www.twitch.tv/"))
    }

    @Test
    fun `Waoo Play and Crunchyroll domains are included in DRM_HOSTS`() {
        assertTrue("waooplay.dk" in DRM_HOSTS)
        assertTrue("waoo.dk" in DRM_HOSTS)
        assertTrue("crunchyroll.com" in DRM_HOSTS)
    }
}
