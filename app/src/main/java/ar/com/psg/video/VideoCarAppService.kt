package ar.com.psg.video

import android.content.Context
import android.content.Intent
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.webkit.WebView
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.connection.CarConnection
import androidx.car.app.validation.HostValidator
import kotlin.concurrent.thread

class VideoCarAppService : CarAppService() {
    override fun createHostValidator() = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreate() {
        super.onCreate()
        if (!watchingConnection) CarConnection(applicationContext).type.observeForever { onCarConnection(it, flag(applicationContext, "resumeOnReconnect")) }
        watchingConnection = true
    }

    override fun onCreateSession() = object : Session() {
        init { if (notifyOnSession(applicationContext.installWarningNow())) applicationContext.notifyWrongInstall() }

        override fun onCreateScreen(intent: Intent): Screen = PlayerScreen(carContext)
    }
}

internal var sharedSession: MediaSession? = null

internal var pageUrl = ""

internal fun onCarConnection(type: Int, resume: Boolean = false) {
    if (type != CarConnection.CONNECTION_TYPE_NOT_CONNECTED || resume) return
    pageUrl = ""
    resumeAt = null
    sharedSession?.setMetadata(null)
    sharedSession?.setPlaybackState(if (pendingUrl != null) waitingForCar() else playbackState(false))
}

private var watchingConnection = false

internal var pendingUrl: String? = null

internal var resumeAt: Pair<String, Int>? = null

internal var carLink: PlayerScreen? = null

internal fun webViewBounds(w: Int, h: Int, area: List<Int>?): List<Int> {
    val full = listOf(0, 0, w, h)
    val (l, t, r, b) = area ?: return full
    val bounds = listOf(
        l.coerceIn(0, w),
        t.coerceIn(0, h),
        r.coerceIn(0, w),
        b.coerceIn(0, h),
    )
    return if (bounds[0] < bounds[2] && bounds[1] < bounds[3]) bounds else full
}

internal fun isSplitView(w: Int, h: Int, area: List<Int>?): Boolean {
    val (l, t, r, b) = area ?: return false
    return l > w / 3 || t > h / 3 || w - r > w / 3 || h - b > h / 3
}

internal val idleCallback = object : MediaSession.Callback() {}

internal fun waitForCar(url: String) {
    pendingUrl = url
    sharedSession?.setPlaybackState(waitingForCar())
}

private lateinit var appContext: Context

internal fun waitingForCar() = PlaybackState.Builder()
    .setState(PlaybackState.STATE_ERROR, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 0f)
    .setErrorMessage(appContext.getString(R.string.open_car_to_play))
    .build()

internal fun carPlaying() = carLink?.hasPlayer == true

internal fun mediaSession(ctx: Context) = sharedSession
    ?: MediaSession(ctx.applicationContext.also { appContext = it }, "AA-Video-on-Demand").also {
        it.setCallback(idleCallback)
        it.setPlaybackState(playbackState(false))
        it.isActive = true
        sharedSession = it
    }

internal const val REWIND = "rewind"
internal const val FORWARD = "forward"

internal fun playbackState(playing: Boolean, positionMs: Long = PlaybackState.PLAYBACK_POSITION_UNKNOWN, rate: Float = 1f): PlaybackState =
    PlaybackState.Builder()
        .setActions(
            PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                PlaybackState.ACTION_PLAY_FROM_MEDIA_ID
        )
        .addCustomAction(PlaybackState.CustomAction.Builder(REWIND, appContext.getString(R.string.rewind_10), R.drawable.ic_rewind).build())
        .addCustomAction(PlaybackState.CustomAction.Builder(FORWARD, appContext.getString(R.string.forward_10), R.drawable.ic_forward).build())
        .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, positionMs, rate)
        .build()
