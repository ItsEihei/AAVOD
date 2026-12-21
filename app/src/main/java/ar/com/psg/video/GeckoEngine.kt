package ar.com.psg.video

import android.content.Context
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSessionSettings
import java.net.URI

internal fun isGeckoUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val host = runCatching { URI(url).host.orEmpty().lowercase() }.getOrDefault("")
    return host == "youtube.com" || host.endsWith(".youtube.com") ||
        host == "youtu.be" ||
        host == "netflix.com" || host.endsWith(".netflix.com") ||
        host == "accounts.google.com" || host.endsWith(".accounts.google.com") ||
        host == "accounts.youtube.com" ||
        host == "myaccount.google.com"
}

internal object GeckoEngine {
    @Volatile
    private var runtime: GeckoRuntime? = null

    fun runtime(ctx: Context): GeckoRuntime = runtime ?: synchronized(this) {
        runtime ?: GeckoRuntime.create(
            ctx.applicationContext,
            GeckoRuntimeSettings.Builder()
                .javaScriptEnabled(true)
                .consoleOutput(false)
                .contentBlocking(
                    ContentBlocking.Settings.Builder()
                        .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL)
                        .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE)
                        .cookiePurging(false)
                        .build()
                )
                .build()
        ).also { runtime = it }
    }

    fun newSession(ctx: Context, desktop: Boolean): GeckoSession =
        GeckoSession(
            GeckoSessionSettings.Builder()
                .contextId("aavod-shared")
                .usePrivateMode(false)
                .useTrackingProtection(false)
                .userAgentMode(
                    if (desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                    else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                )
                .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
                .allowJavascript(true)
                .build()
        ).apply {
            permissionDelegate = object : PermissionDelegate {
                override fun onContentPermissionRequest(
                    session: GeckoSession,
                    perm: PermissionDelegate.ContentPermission,
                ): GeckoResult<Int> {
                    val allow = when (perm.permission) {
                        PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                        PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
                        PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS,
                        PermissionDelegate.PERMISSION_PERSISTENT_STORAGE,
                        -> true
                        else -> false
                    }
                    return GeckoResult.fromValue(
                        if (allow) PermissionDelegate.ContentPermission.VALUE_ALLOW
                        else PermissionDelegate.ContentPermission.VALUE_DENY
                    )
                }
            }
            open(runtime(ctx))
        }
}
