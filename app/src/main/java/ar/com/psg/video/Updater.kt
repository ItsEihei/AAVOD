package ar.com.psg.video

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

internal const val DEFAULT_UPDATE_REPO = "ItsEihei/AAVOD"
internal const val PREF_UPDATE_REPO = "updateRepo"

internal data class UpdateInfo(
    val tag: String,
    val apkUrl: String?,
    val pageUrl: String,
)

internal fun normalizeUpdateRepo(raw: String?): String =
    raw.orEmpty()
        .trim()
        .removePrefix("https://github.com/")
        .removePrefix("http://github.com/")
        .removePrefix("github.com/")
        .removeSuffix(".git")
        .trim('/')

internal fun releasesApiUrl(repo: String?): String? {
    val clean = normalizeUpdateRepo(repo)
    val parts = clean.split('/')
    if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return null
    val valid = Regex("^[A-Za-z0-9._-]+$")
    if (!valid.matches(parts[0]) || !valid.matches(parts[1])) return null
    return "https://api.github.com/repos/${parts[0]}/${parts[1]}/releases/latest"
}

internal fun parseReleaseUpdate(jsonText: String, currentVersion: String): UpdateInfo? {
    val release = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
    val tag = release.optString("tag_name").trim()
    if (tag.isEmpty() || !isNewer(tag, currentVersion)) return null
    val pageUrl = release.optString("html_url").takeIf { it.startsWith("https://github.com/") } ?: return null
    val assets = release.optJSONArray("assets")
    var apkUrl: String? = null
    if (assets != null) {
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            val dl = asset.optString("browser_download_url")
            if (name.endsWith(".apk", ignoreCase = true) && dl.startsWith("https://")) {
                apkUrl = dl
                break
            }
        }
    }
    return UpdateInfo(tag = tag, apkUrl = apkUrl, pageUrl = pageUrl)
}

internal fun updateRepo(ctx: Context): String =
    prefs(ctx).getString(PREF_UPDATE_REPO, DEFAULT_UPDATE_REPO) ?: DEFAULT_UPDATE_REPO

internal fun setUpdateRepo(ctx: Context, repo: String) {
    prefs(ctx).edit().putString(PREF_UPDATE_REPO, normalizeUpdateRepo(repo)).apply()
}

internal fun checkForSelfUpdate(activity: Activity, manual: Boolean = false) {
    val apiUrl = releasesApiUrl(updateRepo(activity))
    if (apiUrl == null) {
        if (manual) Toast.makeText(activity, "Set a GitHub repo (owner/repo) in Settings first", Toast.LENGTH_LONG).show()
        return
    }
    val current = runCatching {
        activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
    }.getOrNull() ?: return

    thread {
        val body = runCatching {
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "AAVOD/$current")
            }
            try {
                if (conn.responseCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()

        val update = body?.let { parseReleaseUpdate(it, current) }
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
            if (update == null) {
                if (manual) {
                    val msg = if (body == null) "No release found for ${updateRepo(activity)}" else "Already up to date (v$current)"
                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                }
                return@runOnUiThread
            }
            if (!manual && prefs(activity).getString("skippedUpdate", null) == update.tag) return@runOnUiThread

            AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.update_title, update.tag))
                .setMessage(activity.getString(R.string.update_message))
                .setPositiveButton(R.string.update_download) { _, _ -> downloadUpdate(activity, update) }
                .setNegativeButton(R.string.update_skip) { _, _ ->
                    prefs(activity).edit().putString("skippedUpdate", update.tag).apply()
                }
                .show()
        }
    }
}

private fun downloadUpdate(activity: Activity, update: UpdateInfo) {
    val apkUrl = update.apkUrl
    if (apkUrl == null) {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.pageUrl)))
        return
    }
    val fileName = "AAVOD-${update.tag.trimStart('v', 'V')}.apk"
    val dm = activity.getSystemService(DownloadManager::class.java)
    if (dm == null) {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)))
        return
    }
    runCatching {
        val req = DownloadManager.Request(Uri.parse(apkUrl))
            .setTitle("AAVOD ${update.tag}")
            .setDescription("Downloading update APK")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        dm.enqueue(req)
        Toast.makeText(activity, "Downloading $fileName to Downloads. Install it with KingInstaller once finished.", Toast.LENGTH_LONG).show()
    }.onFailure {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)))
    }
}
