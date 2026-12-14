package ar.com.psg.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallCheckTest {
    @Test
    fun `INST-01 warns when the installer is not the Play Store`() {
        assertTrue(installWarning(null, updatedAt = 100, ignoredAt = 0))
        assertTrue(installWarning("com.google.android.packageinstaller", updatedAt = 100, ignoredAt = 0))
        assertFalse(installWarning("com.android.vending", updatedAt = 100, ignoredAt = 0))
    }

    @Test
    fun `INST-02 the button goes to AAAI releases`() {
        assertEquals("https://github.com/pablosguajardo/AAAI/releases", AAAI_RELEASES)
    }

    @Test
    fun `INST-03 notifies only when Android Auto connects with a warning`() {
        assertTrue(notifyInstall("com.google.android.projection.gearhead", warning = true))
        assertFalse(notifyInstall("com.google.android.projection.gearhead", warning = false))
        assertFalse(notifyInstall("com.android.systemui", warning = true))
    }

    @Test
    fun `INST-06 ignoring hides the warning until the app is installed again`() {
        assertFalse(installWarning(null, updatedAt = 100, ignoredAt = 100))
        assertTrue(installWarning(null, updatedAt = 200, ignoredAt = 100))
    }

    @Test
    fun `INST-07 a car session notifies on a wrong install, at most once per 10 minutes`() {
        assertTrue(notifyOnSession(warning = true))
        assertFalse(notifyOnSession(warning = false))
        assertTrue(notifyDue(now = 1_000_000, last = Long.MIN_VALUE / 2))
        assertFalse(notifyDue(now = 1_599_999, last = 1_000_000))
        assertTrue(notifyDue(now = 1_600_000, last = 1_000_000))
    }

    @Test
    fun `INST-08 the warning asks to reinstall with AAAI`() {
        assertEquals(R.string.install_title to R.string.install_text, installTexts())
    }

    @Test
    fun `SHELL-01 an install requested by the shell warns even with the Play Store as installer`() {
        assertTrue(installWarning("com.android.vending", updatedAt = 100, ignoredAt = 0, requester = "com.android.shell"))
        assertTrue(installWarning(null, updatedAt = 100, ignoredAt = 0, requester = "com.android.shell"))
    }

    @Test
    fun `SHELL-02 the shell warning has its own title and text`() {
        assertEquals(R.string.install_title_shell to R.string.install_text_shell, installTexts(shell = true))
    }

    @Test
    fun `SHELL-03 the Play Store as installer requested by another app does not warn`() {
        assertFalse(installWarning("com.android.vending", updatedAt = 100, ignoredAt = 0, requester = "com.example.aaai"))
        assertFalse(installWarning("com.android.vending", updatedAt = 100, ignoredAt = 0, requester = "com.android.vending"))
        assertFalse(installWarning("com.android.vending", updatedAt = 100, ignoredAt = 0, requester = "com.google.android.packageinstaller"))
        assertFalse(installWarning("com.android.vending", updatedAt = 100, ignoredAt = 0, requester = "com.android.packageinstaller"))
    }

    @Test
    fun `SHELL-04 ignoring this install hides the shell warning too`() {
        assertFalse(installWarning("com.android.vending", updatedAt = 100, ignoredAt = 100, requester = "com.android.shell"))
        assertTrue(installWarning("com.android.vending", updatedAt = 200, ignoredAt = 100, requester = "com.android.shell"))
    }

    @Test
    fun `SHELL-05 with no requester known only the installer counts`() {
        assertFalse(installWarning("com.android.vending", updatedAt = 100, ignoredAt = 0, requester = null))
        assertTrue(installWarning("com.google.android.packageinstaller", updatedAt = 100, ignoredAt = 0, requester = null))
    }
}
