package ar.com.psg.video

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal class MemoryPrefs : SharedPreferences {
    val map = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = map
    override fun getString(key: String, def: String?) = map[key] as? String ?: def
    override fun getStringSet(key: String, def: MutableSet<String>?) = def
    override fun getInt(key: String, def: Int) = map[key] as? Int ?: def
    override fun getLong(key: String, def: Long) = map[key] as? Long ?: def
    override fun getFloat(key: String, def: Float) = map[key] as? Float ?: def
    override fun getBoolean(key: String, def: Boolean) = map[key] as? Boolean ?: def
    override fun contains(key: String) = key in map
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        val pending = mutableMapOf<String, Any?>()
        override fun putString(key: String, value: String?) = apply { pending[key] = value }
        override fun putStringSet(key: String, value: MutableSet<String>?) = apply { pending[key] = value }
        override fun putInt(key: String, value: Int) = apply { pending[key] = value }
        override fun putLong(key: String, value: Long) = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float) = apply { pending[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value }
        override fun remove(key: String) = apply { pending[key] = null }
        override fun clear() = apply { map.clear() }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() { map.putAll(pending) }
    }
}

class SettingsTest {
    @Test
    fun `SET-01 defaults are 360p and 130 percent text`() {
        val prefs = MemoryPrefs()
        assertEquals("medium", choice(prefs, QUALITY))
        assertEquals("130", choice(prefs, TEXT_ZOOM))
    }

    @Test
    fun `SET-02 flags default to on`() {
        val prefs = MemoryPrefs()
        assertTrue(flag(prefs, "background"))
        assertTrue(flag(prefs, "autoplay"))
    }

    @Test
    fun `SET-03 invalid stored choice reads as default`() {
        val prefs = MemoryPrefs().apply { map["quality"] = "tiny"; map["textZoom"] = "999" }
        assertEquals("medium", choice(prefs, QUALITY))
        assertEquals("130", choice(prefs, TEXT_ZOOM))
    }

    @Test
    fun `SET-04 saving an invalid choice keeps the previous value`() {
        val prefs = MemoryPrefs()
        setChoice(prefs, QUALITY, "hd720")
        setChoice(prefs, QUALITY, "highres")
        assertEquals("hd720", choice(prefs, QUALITY))
        assertEquals("hd720", prefs.map["quality"])
    }

    @Test
    fun `SET-05 a saved valid choice is read back`() {
        val prefs = MemoryPrefs()
        setChoice(prefs, QUALITY, "small")
        setChoice(prefs, TEXT_ZOOM, "150")
        assertEquals("small", choice(prefs, QUALITY))
        assertEquals("150", choice(prefs, TEXT_ZOOM))
    }

    @Test
    fun `SET-06 a flag saved off reads off`() {
        val prefs = MemoryPrefs()
        setFlag(prefs, "background", false)
        assertFalse(flag(prefs, "background"))
        assertTrue(flag(prefs, "autoplay"))
    }

    @Test
    fun `SET-07 quality options are exactly the eight labels in order`() {
        assertEquals(listOf(R.string.quality_auto, R.string.quality_240, R.string.quality_360, R.string.quality_480, R.string.quality_720, R.string.quality_1080, R.string.quality_1440, R.string.quality_2160), QUALITY.options.values.toList())
    }

    @Test
    fun `SET-08 text size options in order`() {
        assertEquals(listOf(R.string.zoom_100, R.string.zoom_115, R.string.zoom_130, R.string.zoom_150), TEXT_ZOOM.options.values.toList())
    }

    @Test
    fun `SET-09 removed settings are gone`() {
        val keys = CHOICES.map { it.key } + FLAGS.map { it.key }
        for (removed in listOf("speed", "aspect", "captions", "fullscreen", "home"))
            assertFalse(removed, removed in keys)
    }
}

class AdBlockAlwaysOnTest {
    @Test
    fun `ad blocking and SponsorBlock are not settings`() {
        assertTrue(FLAGS.none { it.key == "skipAds" || it.key == "sponsorBlock" })
        assertTrue(PHONE_GROUPS.flatMap { it.second }.none { it == "skipAds" || it == "sponsorBlock" })
    }
}
