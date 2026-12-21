package ar.com.psg.video

import android.app.Presentation
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.net.URL
import kotlin.concurrent.thread

internal const val HOME_URL = "https://appassets.androidplatform.net/assets/home.html"

internal val DRM_HOSTS = listOf(
    "youtube.com", "netflix.com", "disneyplus.com", "disney.com", "primevideo.com", "amazon.com",
    "hbomax.com", "max.com", "paramountplus.com", "directvgo.com", "apple.com", "flow.com.ar",
    "waooplay.dk", "waoo.dk", "crunchyroll.com",
)

internal fun grantProtectedMedia(request: android.webkit.PermissionRequest) {
    val host = request.origin.host.orEmpty()
    val ok = DRM_HOSTS.any { host == it || host.endsWith(".$it") }
    val wanted = request.resources.filter { it == android.webkit.PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
    if (ok && wanted.isNotEmpty()) request.grant(wanted.toTypedArray()) else request.deny()
}

internal fun desktopUa(defaultUa: String?): String {
    val version = Regex("Chrome/(\\d+(?:\\.\\d+){3})").find(defaultUa.orEmpty())?.groupValues?.get(1) ?: "124.0.0.0"
    return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
}

internal fun mobileUa(defaultUa: String?): String {
    val version = Regex("Chrome/(\\d+(?:\\.\\d+){3})").find(defaultUa.orEmpty())?.groupValues?.get(1) ?: "124.0.0.0"
    return "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Mobile Safari/537.36"
}

internal fun isPlutoUrl(url: String) =
    runCatching { java.net.URI(url).host.orEmpty().let { it == "pluto.tv" || it.endsWith(".pluto.tv") } }.getOrDefault(false)

@Suppress("UNUSED_PARAMETER")
internal fun userAgentFor(url: String, defaultUa: String?) = desktopUa(defaultUa)

class PlayerScreen(ctx: CarContext) : Screen(ctx), SurfaceCallback {
    private var baseUa: String? = null

    private fun load(url: String) {
        if (isGeckoUrl(url)) {
            openInGecko(url)
            return
        }
        if (geckoActive) {
            if (geckoFullScreen) {
                geckoSession?.exitFullScreen()
                geckoFullScreen = false
            }
            geckoMedia?.pause()
            geckoSession?.setActive(false)
            geckoView?.visibility = View.GONE
            webView?.visibility = View.VISIBLE
            webView?.onResume()
            geckoActive = false
        }
        val wv = webView ?: return
        wv.settings.userAgentString = userAgentFor(url, baseUa)
        wv.loadUrl(url)
    }

    private fun openInGecko(url: String) {
        val gv = geckoView ?: return
        js(JS_PAUSE)
        webView?.onPause()
        val session = geckoSession ?: GeckoEngine.newSession(carContext, desktop = true).also { s ->
            s.contentDelegate = object : org.mozilla.geckoview.GeckoSession.ContentDelegate {
                override fun onFullScreen(session: org.mozilla.geckoview.GeckoSession, fullScreen: Boolean) {
                    geckoFullScreen = fullScreen
                    invalidate()
                }
            }
            s.navigationDelegate = object : org.mozilla.geckoview.GeckoSession.NavigationDelegate {
                override fun onCanGoBack(session: org.mozilla.geckoview.GeckoSession, canGoBack: Boolean) {
                    geckoCanGoBack = canGoBack
                }

                override fun onLocationChange(
                    session: org.mozilla.geckoview.GeckoSession,
                    loc: String?,
                    perms: MutableList<org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission>,
                    hasUserGesture: Boolean,
                ) {
                    val u = loc ?: return
                    if (isCarSignIn(u)) {
                        if (screenManager.top !is SignInScreen) screenManager.push(SignInScreen(carContext))
                        return
                    }
                    pageUrl = u
                    invalidate()
                    dropVideoIfGone()
                }
            }
            s.mediaSessionDelegate = object : org.mozilla.geckoview.MediaSession.Delegate {
                override fun onActivated(session: org.mozilla.geckoview.GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) {
                    geckoMedia = mediaSession
                }

                override fun onDeactivated(session: org.mozilla.geckoview.GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) {
                    if (geckoMedia === mediaSession) geckoMedia = null
                    setPlaying(false)
                }

                override fun onMetadata(
                    session: org.mozilla.geckoview.GeckoSession,
                    mediaSession: org.mozilla.geckoview.MediaSession,
                    meta: org.mozilla.geckoview.MediaSession.Metadata,
                ) {
                    geckoMedia = mediaSession
                    setMeta(meta.title.orEmpty(), meta.artist.orEmpty().ifEmpty { "youtube.com" }, "")
                }

                override fun onPlay(session: org.mozilla.geckoview.GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) {
                    geckoMedia = mediaSession
                    setPlaying(true)
                }

                override fun onPause(session: org.mozilla.geckoview.GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) {
                    geckoMedia = mediaSession
                    setPlaying(false)
                }

                override fun onStop(session: org.mozilla.geckoview.GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) {
                    setPlaying(false)
                }

                override fun onPositionState(
                    session: org.mozilla.geckoview.GeckoSession,
                    mediaSession: org.mozilla.geckoview.MediaSession,
                    state: org.mozilla.geckoview.MediaSession.PositionState,
                ) {
                    geckoMedia = mediaSession
                    val dur = if (state.duration.isFinite() && state.duration > 0) state.duration.toInt() else 0
                    val pos = if (state.position.isFinite() && state.position >= 0) state.position.toInt() else 0
                    val spd = if (state.playbackRate.isFinite() && state.playbackRate > 0) state.playbackRate.toFloat() else 1f
                    setTime("youtube.com", pos, dur, spd)
                }
            }
            gv.setSession(s)
            geckoSession = s
        }
        webView?.visibility = View.GONE
        gv.visibility = View.VISIBLE
        session.setActive(true)
        session.setFocused(true)
        geckoActive = true
        pageUrl = url
        session.loadUri(url)
        invalidate()
    }

    private fun playMedia() {
        if (geckoActive) geckoMedia?.play() else js(JS_PLAY)
    }

    private fun pauseMedia() {
        if (geckoActive) geckoMedia?.pause() else js(JS_PAUSE)
    }

    private fun toggleMedia() {
        if (geckoActive) {
            if (playing) geckoMedia?.pause() else geckoMedia?.play()
        } else {
            js(JS_TOGGLE)
        }
    }

    private fun nextMedia() {
        if (geckoActive) geckoMedia?.nextTrack() else js(JS_NEXT)
    }

    private fun previousMedia() {
        if (geckoActive) geckoMedia?.previousTrack() else js(previousJs(hasPrevious))
    }

    private fun seekToMedia(seconds: Double) {
        if (geckoActive) geckoMedia?.seekTo(seconds.coerceAtLeast(0.0), false) else js(jsSeekTo(seconds))
    }

    private fun seekByMedia(seconds: Int) {
        if (geckoActive) {
            val cur = if (positionMs != PlaybackState.PLAYBACK_POSITION_UNKNOWN) positionMs / 1000.0 else 0.0
            geckoMedia?.seekTo((cur + seconds).coerceAtLeast(0.0), false)
        } else {
            js(jsSeekBy(seconds))
        }
    }

    private var display: VirtualDisplay? = null
    private var displaySize: List<Int>? = null
    private var presentation: Presentation? = null
    private var webView: WebView? = null
    private var geckoView: org.mozilla.geckoview.GeckoView? = null
    private var geckoSession: org.mozilla.geckoview.GeckoSession? = null
    private var geckoMedia: org.mozilla.geckoview.MediaSession? = null
    private var geckoCanGoBack = false
    private var geckoActive = false
    private var geckoFullScreen = false
    private var geckoDragDown = false
    private var geckoDragTime = 0L
    private var geckoDragX = 0f
    private var geckoDragY = 0f
    private var root: FrameLayout? = null
    private var area: List<Int>? = null
    private var stable: List<Int>? = null
    private var widest: List<Int>? = null
    private var areaEverUp = false
    private var confirmAt = 0L
    private var client: OfflineRetry? = null
    private var exitFullscreen: WebChromeClient.CustomViewCallback? = null
    private var playing = false
    private var lastTimeAt = -10_000L
    private var endedAt = 0L
    private var hasPrevious = false
    private var hasNext = false
    private var neighborsOf: String? = null
    private var autonav: Boolean? = null
    private var nextSent = false
    private var end: EndPanel? = null
    private var endCounting = false
    private val goHome = Runnable {
        stopEnd()
        pageUrl = HOME_URL
        load(pageUrl)
    }
    private var hintShown = false
    private var hint: GestureHint? = null
    private var toggleShown = false
    private var positionMs = PlaybackState.PLAYBACK_POSITION_UNKNOWN
    private var durationMs = 0L
    private var rate = 1f
    private var published = 0L
    private var meta: MediaMetadata? = null
    private var metaKey = ""
    private var cover: AudioCover? = null
    private var skip: SkipBubble? = null
    private var dragSeeking: Boolean? = null
    private var dragChips = false
    private var dragId: String? = null
    private var dragStartMs = 0L
    private var dragFingerX = 0f
    private var dragSumX = 0f
    private var dragSumY = 0f
    private var dragLastDy = 0f
    private val dragTimes = ArrayList<Long>()
    private val dragDys = ArrayList<Float>()
    private var dragTargetMs = 0L
    private val endDrag = Runnable {
        if (dragSeeking == true) {
            android.util.Log.d("AAVideoDrag", "end native=$nativeDown targetMs=$dragTargetMs")
            if (nativeDown) endNative()
        }
        if (captchaMode) {
            if (captchaPoint != null) captchaTouch(MotionEvent.ACTION_UP)
            captchaMode = false
            captchaPoint = null
        }
        if (geckoDragDown) {
            geckoDragTouch(MotionEvent.ACTION_UP)
            geckoDragDown = false
        }
        dragSeeking = null
        dragSumX = 0f
        dragSumY = 0f
        dragLastDy = 0f
        dragTimes.clear()
        dragDys.clear()
    }
    private val lift = Runnable {
        val v = dragVelocity(dragTimes, dragDys)
        dragTimes.clear()
        dragDys.clear()
        if (kotlin.math.abs(v) < LIFT_MIN_SPEED) return@Runnable
        startFling(pageFlingY(dragSeeking, dragChips, dragSumX, dragSumY, dragLastDy, v))
    }
    private val ui = android.os.Handler(android.os.Looper.getMainLooper())
    private val fling = android.widget.OverScroller(ctx, android.view.animation.DecelerateInterpolator())
    private var flingSeq = 0
    private val flingProbe = android.widget.Scroller(ctx)
    private val flingStep = object : Runnable {
        override fun run() {
            val wv = webView ?: return
            val y = fling.currY
            if (!fling.computeScrollOffset()) return
            val dy = fling.currY - y
            if (dy != 0 && !wv.canScrollVertically(dy)) return fling.forceFinished(true)
            wv.scrollBy(0, dy)
            wv.postOnAnimation(this)
        }
    }
    private var nav: NavCard? = null
    private val navChanged = { showNav() }
    private val navPref = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            "navOverlay" -> showNav()
            "textZoom" -> webView?.settings?.textZoom = choice(carContext, TEXT_ZOOM).toInt()
            "audioWhileMoving", "locationGrantedAt" -> {
                listenSpeed()
                updateCover()
            }
            "quality" -> applyPlayback()
            "autoplay" -> applyAutoplay()
        }
    }
    private val speed = SpeedWatch(ctx) { updateCover() }

    private val wheelTick = Runnable { wheel.tick() }
    private val wheel: WheelKeys = WheelKeys({ ui.postDelayed(wheelTick, it) }, { ui.removeCallbacks(wheelTick) }) {
        when (it) {
            Wheel.NEXT -> nextMedia()
            Wheel.PREVIOUS -> previousMedia()
            Wheel.FORWARD -> seekByMedia(10)
            Wheel.BACK -> seekByMedia(-10)
        }
    }

    private val session = mediaSession(ctx).apply {
        setCallback(object : MediaSession.Callback() {
            override fun onMediaButtonEvent(i: Intent): Boolean {
                @Suppress("DEPRECATION")
                val k = i.getParcelableExtra<android.view.KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return super.onMediaButtonEvent(i)
                val down = k.action == android.view.KeyEvent.ACTION_DOWN
                val long = k.flags and android.view.KeyEvent.FLAG_LONG_PRESS != 0
                return wheel.key(down, k.keyCode, k.repeatCount, long) || super.onMediaButtonEvent(i)
            }
            override fun onPlay() { playMedia() }
            override fun onPause() { pauseMedia() }
            override fun onSkipToNext() { nextMedia() }
            override fun onSkipToPrevious() { previousMedia() }
            override fun onSeekTo(pos: Long) { seekToMedia(pos / 1000.0) }
            override fun onCustomAction(action: String, extras: Bundle?) {
                when (action) {
                    REWIND -> seekByMedia(-10)
                    FORWARD -> seekByMedia(10)
                }
            }
        })
    }

    init {
        carLink = this
        ctx.getCarService(AppManager::class.java).setSurfaceCallback(this)
        pendingUrl?.let { pageUrl = it }
        pendingUrl = null
        pageUrl = pageUrl.ifEmpty { HOME_URL }
        setPlaying(false)
        listenSpeed()
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                stopSpeed()
                teardown()
                if (carLink === this@PlayerScreen) carLink = null
                session.setCallback(idleCallback)
                session.setPlaybackState(playbackState(false))
            }
        })
    }

    val hasPlayer get() = webView != null

    private fun listenSpeed() {
        if (!flag(carContext, "audioWhileMoving")) return stopSpeed()
        speed.start()
    }

    private fun stopSpeed() {
        speed.stop()
        updateCover()
    }

    private fun updateCover() {
        val on = speed.moving && flag(carContext, "audioWhileMoving")
        cover?.update(on, meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(), meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART))
        placeEnd()
    }

    private fun open(url: String) {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) return waitForCar(url)
        stopEnd()
        pageUrl = url
        val wv = webView
        if (wv != null) load(url) else sharedSession?.setPlaybackState(waitingForCar())
    }

    fun reload() {
        if (geckoActive) geckoSession?.reload() else webView?.reload()
    }

    fun applyPlayback() {
        js(JS_APPLY_QUALITY)
    }

    private fun js(code: String) { webView?.evaluateJavascript(code, null) }

    private fun setPlaying(p: Boolean) {
        val visible = display?.surface != null && cover?.shown != true && screenManager.top === this
        if (p) stopEnd()
        if (p && takeGestureHint(prefs(carContext), onWatch, visible, hintShown)) {
            hintShown = true
            hint?.show()
        }
        playing = p
        published = SystemClock.elapsedRealtime()
        session.setPlaybackState(playbackState(p, positionMs, rate))
        invalidate()
        dropVideoIfGone()
    }

    private fun setNeighbors(prev: Boolean, next: Boolean) {
        if (prev == hasPrevious && next == hasNext) return
        hasPrevious = prev
        hasNext = next
        invalidate()
    }

    private fun applyAutoplay() {
        val cm = CookieManager.getInstance()
        val pref = cm.getCookie("https://m.youtube.com").orEmpty().split("; ").firstOrNull { it.startsWith("PREF=") }?.substring(5)
        cm.setCookie(
            "https://m.youtube.com",
            "PREF=${prefWithAutoplay(pref, flag(carContext, "autoplay"))}; Domain=.youtube.com; Path=/; Max-Age=63072000; Secure",
        )
    }

    private fun setEnded(e: Boolean, an: Int, video: String) {
        autonav = autonavState(an, flag(carContext, "autoplay"))
        endedAt = if (!e) 0L else endedAt.takeIf { it > 0 } ?: SystemClock.uptimeMillis()
        val due = endCountdownDue(e, autonav, SystemClock.uptimeMillis() - endedAt)
        val seen = screenManager.top === this && display?.surface != null
        if (!e || !seen) stopEnd() else if (due && !endCounting) startEnd()
    }

    private fun startEnd() {
        val panel = end ?: return
        endCounting = true
        panel.setText(carContext.getString(R.string.going_home, carContext.getString(R.string.home_home)))
        placeEnd()
        panel.show()
        ui.removeCallbacks(goHome)
        ui.postDelayed(goHome, 5000)
    }

    private fun stopEnd() {
        if (!endCounting) return
        endCounting = false
        ui.removeCallbacks(goHome)
        end?.hide()
        placeEnd()
    }

    private fun placeEnd() {
        val overCover = endCounting && cover?.shown == true
        cover?.hideArt(overCover)
        end?.place(overCover)
    }

    private fun dropVideoIfGone() {
        if (metaKey.isEmpty() || playing || onWatch) return
        meta = null
        metaKey = ""
        durationMs = 0L
        positionMs = PlaybackState.PLAYBACK_POSITION_UNKNOWN
        session.setMetadata(null)
        session.setPlaybackState(playbackState(false))
        updateCover()
    }

    private fun setTime(id: String, seconds: Int, duration: Int, playbackRate: Float) {
        val wasWatching = onWatch
        lastTimeAt = SystemClock.uptimeMillis()
        if (!wasWatching) invalidate()
        val now = SystemClock.elapsedRealtime()
        val expected = positionMs + if (playing) ((now - published) * rate).toLong() else 0L
        positionMs = seconds * 1000L
        if (playbackRate != rate || kotlin.math.abs(positionMs - expected) > 1500) {
            rate = playbackRate
            published = now
            session.setPlaybackState(playbackState(playing, positionMs, rate))
        } else {
            positionMs = expected
        }
        val ms = duration * 1000L
        if (ms > 0 && ms != durationMs) {
            durationMs = ms
            meta?.let { session.setMetadata(MediaMetadata.Builder(it).putLong(MediaMetadata.METADATA_KEY_DURATION, ms).build()) }
        }
    }

    private fun setMeta(title: String, artist: String, art: String) {
        val key = "$title|$artist|$art"
        if (key == metaKey) return
        metaKey = key
        durationMs = 0L
        fun publish(bmp: Bitmap?) {
            if (metaKey != key || !lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) return
            meta = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .apply { bmp?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }
                .apply { if (durationMs > 0) putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs) }
                .build()
            session.setMetadata(meta)
            updateCover()
        }
        publish(null)
        if (!art.startsWith("https://")) return
        thread {
            val bmp = runCatching {
                val full = URL(art).openStream().use(BitmapFactory::decodeStream)
                val (w, h) = artSize(full.width, full.height)
                if (w != full.width || h != full.height) Bitmap.createScaledBitmap(full, w, h, true) else full
            }.getOrNull()
            carContext.mainExecutor.execute { publish(bmp) }
        }
    }

    private fun icon(id: Int) = CarIcon.Builder(IconCompat.createWithResource(carContext, id)).build()

    private fun goTo(url: String) {
        pageUrl = url
        load(url)
        screenManager.popToRoot()
    }

    private var stripWatch = false

    private fun mapAction(key: String): Action = when (key) {
        else -> Action.Builder()
            .setIcon(icon(R.drawable.ic_settings))
            .setOnClickListener {
                stopEnd()
                screenManager.push(SettingsScreen(carContext, onGo = ::goTo) {
                    webView?.settings?.textZoom = choice(carContext, TEXT_ZOOM).toInt()
                    applyPlayback()
                    listenSpeed()
                    updateCover()
                    showNav()
                    invalidate()
                })
            }
            .build()
    }

    private var pin = false

    private fun ActionStrip.Builder.add(a: Action) =
        addAction(if (pin) Action.Builder(a).setFlags(Action.FLAG_IS_PERSISTENT).build() else a)

    override fun onGetTemplate(): androidx.car.app.model.Template {
        val pinned = stripsPinned(onWatch, playing, carContext.carAppApiLevel)
        if (pinned != pin) { pin = pinned; fitToArea() }
        return NavigationTemplate.Builder()
        .setActionStrip(
            ActionStrip.Builder()
                .add(Action.Builder().setIcon(icon(R.drawable.ic_arrow_back)).setOnClickListener {
                    stopEnd()
                    if (geckoActive) {
                        if (geckoFullScreen) geckoSession?.exitFullScreen()
                        else if (geckoCanGoBack) geckoSession?.goBack()
                        else {
                            pageUrl = HOME_URL
                            load(pageUrl)
                        }
                    } else {
                        exitFullscreen?.onCustomViewHidden() ?: webView?.goBack()
                    }
                }.build())
                .add(Action.Builder().setIcon(icon(R.drawable.ic_home)).setOnClickListener {
                    stopEnd()
                    pageUrl = HOME_URL
                    load(pageUrl)
                }.build())
                .apply {
                    toggleShown = playing || onWatch
                    if (toggleShown)
                        add(Action.Builder().setIcon(icon(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow)).setOnClickListener { toggleMedia() }.build())
                }
                .build()
        )
        .apply {
            stripWatch = onWatch
            val keys = mapStrip(pageUrl.startsWith(HOME_URL))
            if (keys.isNotEmpty()) setMapActionStrip(ActionStrip.Builder().apply { for (key in keys) add(mapAction(key)) }.build())
        }
        .build()
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        val surface = container.surface ?: return
        val size = listOf(container.width, container.height, container.dpi)
        if (display != null && size == displaySize) {
            display?.surface = surface
            if (geckoActive) geckoSession?.setActive(true) else webView?.onResume()
            return
        }
        teardown()
        val dm = carContext.getSystemService(DisplayManager::class.java)
        val vd = dm.createVirtualDisplay(
            "youtube",
            container.width,
            container.height,
            container.dpi,
            surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION,
        )
        display = vd
        displaySize = size
        presentation = Presentation(carContext, vd.display, android.R.style.Theme_DeviceDefault_NoActionBar).apply {
            window?.setFlags(
                android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            )
            val frame = FrameLayout(context).apply { setBackgroundColor(android.graphics.Color.BLACK) }
            val offline = offlineView(context, car = true)
            val wv = WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.textZoom = choice(carContext, TEXT_ZOOM).toInt()
                CookieManager.getInstance().let { cm ->
                    cm.setAcceptCookie(true)
                    cm.setAcceptThirdPartyCookies(this, true)
                }
                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun getHomePrefs(): String = prefs(carContext).getString("homeLayout", "") ?: ""

                    @JavascriptInterface
                    fun saveHomePrefs(json: String) {
                        prefs(carContext).edit().putString("homeLayout", json).apply()
                    }
                }, "aavodHome")
                baseUa = settings.userAgentString
                settings.userAgentString = userAgentFor(pageUrl, baseUa)
                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun playing(p: Boolean) = carContext.mainExecutor.execute { setPlaying(p) }

                    @JavascriptInterface
                    fun quality() = choice(carContext, QUALITY)

                    @JavascriptInterface
                    fun saveQuality(q: String) = setChoice(carContext, QUALITY, q)

                    @JavascriptInterface
                    fun time(id: String, t: Int, dur: Int, rate: Float) = carContext.mainExecutor.execute { setTime(id, t, dur, rate) }

                    @JavascriptInterface
                    fun flag(key: String) = flag(carContext, key)

                    @JavascriptInterface
                    fun neighbors(prev: Boolean, next: Boolean) = carContext.mainExecutor.execute { setNeighbors(prev, next) }

                    @JavascriptInterface
                    fun ended(e: Boolean, autonav: Int, video: String) = carContext.mainExecutor.execute { setEnded(e, autonav, video) }

                    @JavascriptInterface
                    fun meta(title: String, artist: String, art: String) =
                        carContext.mainExecutor.execute { setMeta(title, artist, art) }

                    @JavascriptInterface
                    fun captcha(up: Boolean) { captchaUp = up }
                }, "yta")
                webViewClient = object : OfflineRetry(carContext, offline) {
                    override fun onLoaded(view: WebView) {
                        view.evaluateJavascript(PAGE_JS, null)
                        fitToArea()
                    }

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val target = request.url.toString()
                        if (request.isForMainFrame && isGeckoUrl(target)) {
                            load(target)
                            return true
                        }
                        if (request.isForMainFrame && view.settings.userAgentString != userAgentFor(target, baseUa)) {
                            load(target)
                            return true
                        }
                        if (!request.isForMainFrame || !isCarSignIn(request.url.toString())) return super.shouldOverrideUrlLoading(view, request)
                        if (screenManager.top !is SignInScreen) screenManager.push(SignInScreen(carContext))
                        return true
                    }

                    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                        url ?: return
                        val ua = userAgentFor(url, baseUa)
                        if (view.settings.userAgentString != ua) {
                            view.settings.userAgentString = ua
                            view.reload()
                        }
                        pageUrl = url
                        invalidate()
                        dropVideoIfGone()
                    }
                }
                client = webViewClient as OfflineRetry
                webChromeClient = object : WebChromeClient() {
                    private var custom: View? = null

                    override fun onPermissionRequest(request: android.webkit.PermissionRequest) = grantProtectedMedia(request)

                    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                        custom = view
                        exitFullscreen = callback
                        frame.addView(view, 1)
                        fitToArea()
                    }

                    override fun onHideCustomView() {
                        custom?.let(frame::removeView)
                        custom = null
                        exitFullscreen = null
                    }
                }
                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    val start = carContext.assets.open("page_start.js").bufferedReader().use { it.readText() }
                    WebViewCompat.addDocumentStartJavaScript(
                        this, start, setOf("https://www.youtube.com", "https://m.youtube.com"),
                    )
                }
                loadUrl(if (isGeckoUrl(pageUrl)) HOME_URL else pageUrl)
            }
            val gv = org.mozilla.geckoview.GeckoView(context).apply {
                setViewBackend(org.mozilla.geckoview.GeckoView.BACKEND_TEXTURE_VIEW)
                visibility = View.GONE
            }
            webView = wv
            geckoView = gv
            root = frame
            frame.addView(wv)
            frame.addView(gv)
            frame.addView(SkipBubble(context, ui).also { skip = it }.view)
            frame.addView(GestureHint(context, ui).also { hint = it }.view)
            frame.addView(offline)
            frame.addView(AudioCover(context).also { cover = it }.view)
            frame.addView(NavCard(context).also { nav = it }.view)
            frame.addView(EndPanel(context).also { end = it }.view)
            onNavChanged = navChanged
            prefs(carContext).registerOnSharedPreferenceChangeListener(navPref)
            showNav()
            updateCover()
            fitToArea()
            if (isGeckoUrl(pageUrl)) openInGecko(pageUrl)
            setContentView(frame)
            show()
        }
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) {
        display?.surface = null
        stopEnd()
        if (!flag(carContext, "background")) {
            pauseMedia()
            if (geckoActive) geckoSession?.setActive(false) else webView?.onPause()
        }
    }

    private fun teardown() {
        client?.release()
        client = null
        geckoView?.releaseSession()
        geckoSession?.close()
        geckoSession = null
        geckoView = null
        geckoMedia = null
        geckoActive = false
        geckoFullScreen = false
        geckoCanGoBack = false
        geckoDragDown = false
        webView?.destroy()
        presentation?.dismiss()
        display?.release()
        webView = null
        root = null
        cover = null
        skip?.release()
        ui.removeCallbacks(wheelTick)
        ui.removeCallbacks(endDrag)
        ui.removeCallbacks(lift)
        dragSeeking = null
        captchaMode = false
        captchaPoint = null
        nativeDown = false
        hint?.release()
        hint = null
        ui.removeCallbacks(goHome)
        endCounting = false
        end = null
        if (onNavChanged === navChanged) onNavChanged = null
        prefs(carContext).unregisterOnSharedPreferenceChangeListener(navPref)
        nav = null
        stopFling()
        skip = null
        exitFullscreen = null
        presentation = null
        display = null
        displaySize = null
        widest = null
        areaEverUp = false
        lastBounds = null
        lastChildCount = 0
    }

    private var lastBounds: List<Int>? = null
    private var lastChildCount = 0

    private fun currentBounds(w: Int, h: Int) = webViewBounds(w, h, area ?: stable)

    override fun onStableAreaChanged(stableArea: android.graphics.Rect) {
        stable = stableArea.run { listOf(left, top, right, bottom) }
        fitToArea()
    }

    override fun onVisibleAreaChanged(visibleArea: android.graphics.Rect) {
        area = visibleArea.run { listOf(left, top, right, bottom) }
        val (w, h) = displaySize ?: return
        widest = widerArea(widest, area)
        fitToArea()
        val now = SystemClock.uptimeMillis()
        if (isSplitView(w, h, area) && now - confirmAt > 2000) {
            confirmAt = now
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) invalidate()
            }, 500)
        }
    }

    private fun fitToArea() {
        val frame = root ?: return
        val (w, h) = displaySize ?: return
        val byArea = stripsShown(w, h, area, stable, widest)
        areaEverUp = areaEverUp || byArea
        if (!geckoActive) js(stripsJs(stripsUp(byArea, pin, areaEverUp, !isSplitView(w, h, area))))
        val bounds = currentBounds(w, h)
        if (bounds == lastBounds && frame.childCount == lastChildCount) return
        lastBounds = bounds
        lastChildCount = frame.childCount
        val (l, t, r, b) = bounds
        for (i in 0 until frame.childCount) {
            frame.getChildAt(i).layoutParams = FrameLayout.LayoutParams(r - l, b - t).apply {
                leftMargin = l
                topMargin = t
            }
        }
    }

    private fun geometry(then: (Geometry) -> Unit) {
        val wv = webView ?: return
        val (w, h) = displaySize ?: return
        val (l, t) = currentBounds(w, h)
        wv.evaluateJavascript(JS_GEOMETRY) {
            android.util.Log.d("AAVideoDrag", "geometry ${pageUrl.take(60)} -> $it")
            then(parseGeometry(it, wv.resources.displayMetrics.density, l, t))
        }
    }

    private val onWatch get() = SystemClock.uptimeMillis() - lastTimeAt < 1500

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        touched()
        if (scaleFactor != 2f || !onWatch) return
        geometry { g ->
            val skip = doubleTapSkip(onWatch, scaleFactor, focusX, focusY, g.player)
            if (skip == 0) return@geometry
            js(jsSeekBy(skip))
            val (w, h) = displaySize ?: return@geometry
            this.skip?.show(skip, currentBounds(w, h), area ?: stable) { carContext.getString(R.string.seek_seconds, it) }
        }
    }

    private fun showNav() {
        val card = nav ?: return
        val turn = navToShow(prefs(carContext), navFeed)
        card.show(turn, turn?.let { runCatching { carContext.packageManager.getApplicationIcon(it.app) }.getOrNull() })
    }

    private fun touched() {
        hint?.dismiss()
    }

    private fun geckoDragTouch(action: Int) {
        val target = root ?: return
        val e = MotionEvent.obtain(geckoDragTime, SystemClock.uptimeMillis(), action, geckoDragX, geckoDragY, 0)
        target.dispatchTouchEvent(e)
        e.recycle()
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        touched()
        ui.removeCallbacks(endDrag)
        ui.postDelayed(endDrag, 300)
        if (geckoActive) {
            val (w, h) = displaySize ?: return
            val (l, t, r, b) = currentBounds(w, h)
            if (!geckoDragDown) {
                geckoDragTime = SystemClock.uptimeMillis()
                geckoDragX = (l + r) / 2f
                geckoDragY = (t + b) / 2f
                geckoDragDown = true
                geckoDragTouch(MotionEvent.ACTION_DOWN)
            }
            geckoDragX -= distanceX
            geckoDragY -= distanceY
            geckoDragTouch(MotionEvent.ACTION_MOVE)
            return
        }
        if (dragSeeking == null) {
            dragSeeking = dragSeeks(onWatch, durationMs, -distanceX, distanceY)
            android.util.Log.d("AAVideoDrag", "start onWatch=$onWatch durMs=$durationMs dx=$distanceX dy=$distanceY seeks=$dragSeeking ${pageUrl.take(40)}")
            captchaMode = false
            captchaPoint = null
            captchaDx = 0f
            if (isTiktokUrl(pageUrl) && captchaUp && kotlin.math.abs(distanceX) > kotlin.math.abs(distanceY)) {
                captchaMode = true
                dragSeeking = false
                askCaptcha()
            }
            dragChips = dragScrollsChips(onWatch, distanceX, distanceY)
            dragStartMs = positionMs.coerceAtLeast(0)
            dragFingerX = 0f
            stopFling()
            if (dragSeeking == true) geometry { g ->
                if (dragSeeking == true && g.durationMs > 0) {
                    dragStartMs = g.positionMs
                    val bar = g.bar
                    if (bar != null) startNative(bar, g.positionMs, g.durationMs)
                    showDrag()
                }
            }
        }
        if (captchaMode) {
            captchaDx -= distanceX
            if (captchaPoint != null) captchaTouch(MotionEvent.ACTION_MOVE)
            return
        }
        if (dragChips) return js(jsScrollChips((distanceX / (webView?.resources?.displayMetrics?.density ?: 1f)).toInt()))
        if (dragSeeking != true) {
            dragSumX += kotlin.math.abs(distanceX)
            dragSumY += kotlin.math.abs(distanceY)
            dragLastDy = recentDy(dragLastDy, distanceY)
            dragTimes += android.os.SystemClock.uptimeMillis()
            dragDys += distanceY
            if (dragTimes.size > 20) { dragTimes.removeAt(0); dragDys.removeAt(0) }
            ui.removeCallbacks(lift)
            ui.postDelayed(lift, liftDelay(dragTimes))
            if (flinging) stopFling()
            if (isPlutoUrl(pageUrl)) {
                val d = webView?.resources?.displayMetrics?.density ?: 1f
                js(jsPageScroll((distanceX / d).toInt(), (distanceY / d).toInt()))
            } else {
                webView?.scrollBy(distanceX.toInt(), distanceY.toInt())
            }
            return
        }
        dragFingerX -= distanceX
        showDrag()
    }

    override fun onFling(velocityX: Float, velocityY: Float) {
        ui.removeCallbacks(lift)
        val vy = pageFlingY(dragSeeking, dragChips, dragSumX, dragSumY, dragLastDy, velocityY)
        if (dragSeeking != true) {
            ui.removeCallbacks(endDrag)
            endDrag.run()
        }
        startFling(vy)
    }

    private fun startFling(vy: Int) {
        val wv = webView ?: return
        if (vy == 0) return
        if (!isHomeUrl(pageUrl)) {
            fling.fling(0, 0, 0, vy, 0, 0, -1_000_000, 1_000_000)
            wv.postOnAnimation(flingStep)
            return
        }
        flingProbe.fling(0, 0, 0, vy, 0, 0, -1_000_000, 1_000_000)
        val freePx = flingProbe.finalY
        val ms = flingProbe.duration.coerceAtLeast(250)
        flingProbe.forceFinished(true)
        val seq = ++flingSeq
        flingAsking = true
        wv.postOnAnimation {
            wv.postOnAnimation {
                if (seq != flingSeq || webView !== wv) return@postOnAnimation
                wv.evaluateJavascript(JS_ROWS) { json ->
                    if (seq != flingSeq || webView !== wv) return@evaluateJavascript
                    flingAsking = false
                    val snap = rowSnap(json, freePx, wv.resources.displayMetrics.density)
                    if (snap == null) fling.fling(0, 0, 0, vy, 0, 0, -1_000_000, 1_000_000) else fling.startScroll(0, 0, 0, snap, ms)
                    wv.postOnAnimation(flingStep)
                }
            }
        }
    }

    private var flingAsking = false
    private val flinging get() = flingAsking || !fling.isFinished

    private fun stopFling() {
        flingSeq++
        flingAsking = false
        fling.forceFinished(true)
    }

    private fun showDrag() {
        val (w, h) = displaySize ?: return
        val (l, _, r) = currentBounds(w, h)
        dragTargetMs = dragTargetMs(dragStartMs, dragFingerX, (r - l).toFloat(), durationMs)
        if (nativeDown) moveNative()
    }

    private var nativeDown = false
    private var nativeBar: List<Float> = emptyList()
    private var nativeTime = 0L

    private fun nativeTouch(action: Int, x: Float) {
        val target = root ?: return
        val y = (nativeBar[1] + nativeBar[3]) / 2
        val e = MotionEvent.obtain(nativeTime, SystemClock.uptimeMillis(), action, x, y, 0)
        target.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun nativeX(ms: Long) = nativeBar[0] + (ms.toFloat() / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f) * (nativeBar[2] - nativeBar[0])

    private fun startNative(bar: List<Float>, positionMs: Long, duration: Long) {
        nativeBar = bar
        nativeTime = SystemClock.uptimeMillis()
        nativeDown = true
        nativeTouch(MotionEvent.ACTION_DOWN, bar[0] + (positionMs.toFloat() / duration).coerceIn(0f, 1f) * (bar[2] - bar[0]))
    }

    private fun moveNative() = nativeTouch(MotionEvent.ACTION_MOVE, nativeX(dragTargetMs))

    private fun endNative() {
        nativeTouch(MotionEvent.ACTION_UP, nativeX(dragTargetMs))
        nativeDown = false
    }

    @Volatile
    private var captchaUp = false
    private var captchaMode = false
    private var captchaPoint: List<Float>? = null
    private var captchaDx = 0f
    private var captchaTime = 0L

    private fun captchaTouch(action: Int) {
        val target = root ?: return
        val p = captchaPoint ?: return
        val e = MotionEvent.obtain(captchaTime, SystemClock.uptimeMillis(), action, p[0] + captchaDx, p[1], 0)
        target.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun askCaptcha() {
        val wv = webView ?: return
        val size = displaySize ?: return
        val (l, t) = currentBounds(size[0], size[1])
        val d = wv.resources.displayMetrics.density
        wv.evaluateJavascript(JS_CAPTCHA) { json ->
            if (!captchaMode) return@evaluateJavascript
            val p = parseCaptchaPoint(json, d, l, t)
            if (p == null) {
                captchaMode = false
                return@evaluateJavascript
            }
            captchaPoint = p
            captchaTime = SystemClock.uptimeMillis()
            captchaTouch(MotionEvent.ACTION_DOWN)
            if (captchaDx != 0f) captchaTouch(MotionEvent.ACTION_MOVE)
        }
    }

    override fun onClick(x: Float, y: Float) {
        touched()
        if (flinging) return stopFling()
        if (endCounting) return goHome.run()
        val wv = webView
        val size = displaySize
        if (wv != null && size != null && isPlutoUrl(pageUrl)) {
            val (l, t) = currentBounds(size[0], size[1])
            val d = wv.resources.displayMetrics.density
            wv.evaluateJavascript(jsClickAt(((x - l) / d).toInt(), ((y - t) / d).toInt())) { if (it != "true") tap(x, y) }
            return
        }
        tap(x, y)
    }

    private fun tap(x: Float, y: Float) {
        val target = root ?: return
        val t = SystemClock.uptimeMillis()
        for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val e = MotionEvent.obtain(t, t, action, x, y, 0)
            target.dispatchTouchEvent(e)
            e.recycle()
        }
    }
}
