package ar.com.psg.video

import android.content.Context
import android.content.Intent
import android.os.SystemClock

internal const val AAAI_RELEASES = "https://github.com/pablosguajardo/AAAI/releases"

internal fun installWarning(installer: String?, updatedAt: Long, ignoredAt: Long, requester: String? = null) =
    (installer != "com.android.vending" || requester == SHELL_PACKAGE) && ignoredAt != updatedAt

internal const val SHELL_PACKAGE = "com.android.shell"

internal fun installTexts(shell: Boolean = false) =
    if (shell) R.string.install_title_shell to R.string.install_text_shell
    else R.string.install_title to R.string.install_text

internal fun Context.installTextsNow() = installTexts(installRequester() == SHELL_PACKAGE)

internal fun Context.installRequester() =
    if (android.os.Build.VERSION.SDK_INT < 30) null
    else runCatching { packageManager.getInstallSourceInfo(packageName).initiatingPackageName }.getOrNull()

internal fun notifyInstall(client: String, warning: Boolean) = warning && client == "com.google.android.projection.gearhead"

internal fun notifyOnSession(warning: Boolean) = warning

internal fun Context.installWarningNow(): Boolean {
    val installer = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= 30) packageManager.getInstallSourceInfo(packageName).installingPackageName
        else @Suppress("DEPRECATION") packageManager.getInstallerPackageName(packageName)
    }.getOrNull()
    return installWarning(installer, installedAt(), prefs(this).getLong("installIgnoredAt", 0L), installRequester())
}

internal fun Context.installedAt() = packageManager.getPackageInfo(packageName, 0).lastUpdateTime

private var installNotifiedAt = Long.MIN_VALUE / 2

internal fun notifyDue(now: Long, last: Long) = now - last >= 600_000

internal fun Context.notifyWrongInstall() {
    val now = SystemClock.uptimeMillis()
    if (!notifyDue(now, installNotifiedAt)) return
    installNotifiedAt = now
    val (title, text) = installTextsNow()
    val nm = getSystemService(android.app.NotificationManager::class.java)
    nm.createNotificationChannel(android.app.NotificationChannel(
        "install", getString(R.string.install_channel), android.app.NotificationManager.IMPORTANCE_HIGH))
    val open = android.app.PendingIntent.getActivity(this, 0, Intent(this, LoginActivity::class.java),
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
    runCatching {
        nm.notify(1, android.app.Notification.Builder(this, "install")
            .setSmallIcon(R.drawable.ic_flag)
            .setContentTitle(getString(title))
            .setContentText(getString(text))
            .setStyle(android.app.Notification.BigTextStyle().bigText(getString(text)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build())
    }
}
