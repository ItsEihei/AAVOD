package ar.com.psg.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdaterTest {
    @Test
    fun `normalizes GitHub repository inputs`() {
        assertEquals("ItsEihei/AAVOD", normalizeUpdateRepo("ItsEihei/AAVOD"))
        assertEquals("ItsEihei/AAVOD", normalizeUpdateRepo("https://github.com/ItsEihei/AAVOD.git"))
        assertEquals("ItsEihei/AAVOD", normalizeUpdateRepo("  github.com/ItsEihei/AAVOD/  "))
        assertEquals("", normalizeUpdateRepo("   "))
    }

    @Test
    fun `builds releases API URL only for valid owner slash repo`() {
        assertEquals("https://api.github.com/repos/ItsEihei/AAVOD/releases/latest", releasesApiUrl("ItsEihei/AAVOD"))
        assertEquals("https://api.github.com/repos/ItsEihei/AAVOD/releases/latest", releasesApiUrl("https://github.com/ItsEihei/AAVOD"))
        assertNull(releasesApiUrl(""))
        assertNull(releasesApiUrl("onlyowner"))
        assertNull(releasesApiUrl("a/b/c"))
    }

    @Test
    fun `parses newer release and extracts APK download URL`() {
        val json = """
            {
              "tag_name": "v0.2.0",
              "html_url": "https://github.com/ItsEihei/AAVOD/releases/tag/v0.2.0",
              "assets": [
                {"name": "notes.txt", "browser_download_url": "https://github.com/ItsEihei/AAVOD/releases/download/v0.2.0/notes.txt"},
                {"name": "AA-Video-on-Demand-0.2.0-release.apk", "browser_download_url": "https://github.com/ItsEihei/AAVOD/releases/download/v0.2.0/AA-Video-on-Demand-0.2.0-release.apk"}
              ]
            }
        """.trimIndent()
        val info = parseReleaseUpdate(json, "0.1.0")
        assertEquals(
            UpdateInfo(
                tag = "v0.2.0",
                apkUrl = "https://github.com/ItsEihei/AAVOD/releases/download/v0.2.0/AA-Video-on-Demand-0.2.0-release.apk",
                pageUrl = "https://github.com/ItsEihei/AAVOD/releases/tag/v0.2.0",
            ),
            info,
        )
        assertNull(parseReleaseUpdate(json, "0.2.0"))
        assertNull(parseReleaseUpdate(json, "0.3.0"))
    }
}
