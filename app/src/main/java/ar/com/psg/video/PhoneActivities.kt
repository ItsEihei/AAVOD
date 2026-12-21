package ar.com.psg.video

import android.app.Activity
import android.content.Intent
import android.media.session.MediaController
import android.os.Bundle

internal fun Activity.locationAnswered() {
    if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED)
        prefs(this).edit().putLong("locationGrantedAt", System.currentTimeMillis()).apply()
}

internal fun Activity.requestLocation() {
    if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED)
        requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION), 1)
}

@Suppress("DEPRECATION")
class SettingsActivity : Activity() {
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) =
        locationAnswered()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTitle(R.string.settings)
        actionBar?.setDisplayHomeAsUpEnabled(true)
        if (savedInstanceState == null) {
            fragmentManager.beginTransaction().replace(android.R.id.content, Prefs()).commit()
        }
    }

    override fun onNavigateUp(): Boolean {
        finish()
        return true
    }

    class Prefs : android.preference.PreferenceFragment() {
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            preferenceManager.sharedPreferencesName = "settings"
            val ctx = activity
            val screen = preferenceManager.createPreferenceScreen(ctx)
            preferenceScreen = screen
            fun category(title: Int) = android.preference.PreferenceCategory(ctx).also {
                it.setTitle(title)
                screen.addPreference(it)
            }
            fun list(c: Choice) = android.preference.ListPreference(ctx).apply {
                key = c.key
                setTitle(c.title)
                setDialogTitle(c.title)
                entries = c.options.values.map { ctx.getString(it) }.toTypedArray()
                entryValues = c.options.keys.toTypedArray()
                setDefaultValue(c.default)
                value = choice(ctx, c)
                summary = "%s"
            }
            fun switch(f: Flag) = android.preference.SwitchPreference(ctx).apply {
                key = f.key
                setTitle(f.title)
                setDefaultValue(f.default)
                if (f.key == "audioWhileMoving") setOnPreferenceChangeListener { _, on ->
                    if (on == true) ctx.requestLocation()
                    true
                }
                if (f.key == "navOverlay") setOnPreferenceChangeListener { _, on ->
                    if (on == true && !ctx.navAccess()) ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    true
                }
            }

            val tint = ctx.obtainStyledAttributes(intArrayOf(android.R.attr.colorControlNormal)).run {
                getColorStateList(0).also { recycle() }
            }
            PHONE_GROUPS.forEach { (title, keys) ->
                category(title).apply {
                    keys.forEach { key ->
                        val c = CHOICES.find { it.key == key }
                        val p = if (c != null) list(c) else switch(FLAGS.first { it.key == key }).apply {
                            setSummary(SWITCH_SUMMARIES.getValue(key))
                        }
                        p.icon = ctx.getDrawable(SETTING_ICONS.getValue(key))!!.mutate().apply { setTintList(tint) }
                        p.isSingleLineTitle = false
                        addPreference(p)
                    }
                }
            }

            val updatesCat = android.preference.PreferenceCategory(ctx).apply {
                title = "Updates"
                screen.addPreference(this)
            }
            updatesCat.addPreference(android.preference.EditTextPreference(ctx).apply {
                key = PREF_UPDATE_REPO
                title = "GitHub update repository"
                dialogTitle = "GitHub repository (owner/repo)"
                val currentRepo = updateRepo(ctx)
                text = currentRepo
                summary = currentRepo.ifBlank { "Disabled (leave blank to turn off)" }
                setOnPreferenceChangeListener { pref, newVal ->
                    val normalized = normalizeUpdateRepo(newVal as? String)
                    setUpdateRepo(ctx, normalized)
                    (pref as android.preference.EditTextPreference).text = normalized
                    pref.summary = normalized.ifBlank { "Disabled (leave blank to turn off)" }
                    false
                }
            })
            updatesCat.addPreference(android.preference.Preference(ctx).apply {
                title = "Check for updates now"
                summary = "Downloads APK to Downloads for KingInstaller"
                setOnPreferenceClickListener {
                    checkForSelfUpdate(ctx, manual = true)
                    true
                }
            })
        }

        override fun onResume() {
            super.onResume()
            val p = findPreference("navOverlay") as? android.preference.SwitchPreference ?: return
            p.isChecked = navSwitchShown(flag(activity, "navOverlay"), activity.navAccess())
        }
    }
}
