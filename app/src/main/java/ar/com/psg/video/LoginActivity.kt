package ar.com.psg.video

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.media.session.MediaController
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.FrameLayout
import java.net.URL
import org.json.JSONObject
import kotlin.concurrent.thread

internal fun isNewer(tag: String, current: String): Boolean {
    fun parts(v: String) = v.trim().trimStart('v', 'V').split('.').map { p -> p.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val a = parts(tag)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

internal fun bannerShown(signedIn: Boolean, closedWhileSignedOut: Boolean) = !signedIn && !closedWhileSignedOut
internal fun takeGestureHint(prefs: SharedPreferences, onWatch: Boolean, visible: Boolean, shownThisSession: Boolean): Boolean {
    if (!onWatch || !visible || shownThisSession) return false
    val shown = prefs.getInt("gestureHints", if (prefs.getBoolean("gestureHintShown", false)) 1 else 0)
    if (shown >= GESTURE_HINT_SESSIONS) return false
    prefs.edit().putInt("gestureHints", shown + 1).apply()
    return true
}

internal fun safetyPending(prefs: SharedPreferences) = !prefs.getBoolean("safetyAccepted", false)
internal fun acceptSafety(prefs: SharedPreferences) = prefs.edit().putBoolean("safetyAccepted", true).apply()

internal fun bannerClosed(prefs: SharedPreferences) = prefs.getBoolean("bannerClosed", false)
internal fun closeBanner(prefs: SharedPreferences) = prefs.edit().putBoolean("bannerClosed", true).apply()

internal fun signInChanged(prefs: SharedPreferences, signedIn: Boolean): Boolean {
    val was = prefs.getBoolean("signedIn", signedIn)
    val edit = prefs.edit().putBoolean("signedIn", signedIn)
    if (was != signedIn) edit.putBoolean("bannerClosed", false)
    edit.apply()
    return !was && signedIn
}

private const val SIGN_IN_URL = "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&continue=" +
    "https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Dm%26next%3D%252F"

class LoginActivity : Activity() {
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) =
        locationAnswered()

    private var client: OfflineRetry? = null
    private var web: WebView? = null
    private var geckoView: org.mozilla.geckoview.GeckoView? = null
    private var geckoSession: org.mozilla.geckoview.GeckoSession? = null
    private var geckoCanGoBack = false
    private var geckoActive = false
    private var geckoFullScreen = false
    private var barBoxView: FrameLayout? = null
    private var bar: RemoteBar? = null
    private var banner: View? = null
    private var installBanner: View? = null
    private val car by lazy { MediaController(this, mediaSession(this).sessionToken) }

    private fun setGeckoFullScreen(full: Boolean) {
        geckoFullScreen = full
        val controller = androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
        if (full) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            actionBar?.hide()
            installBanner?.visibility = View.GONE
            banner?.visibility = View.GONE
            barBoxView?.visibility = View.GONE
            controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            actionBar?.show()
            controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            barBoxView?.visibility = View.VISIBLE
            checkSignIn()
        }
    }

    private fun openInGecko(url: String) {
        val gv = geckoView ?: return
        val desktop = runCatching { java.net.URI(url).host.orEmpty().lowercase().let { it == "netflix.com" || it.endsWith(".netflix.com") } }.getOrDefault(false)
        val session = geckoSession ?: GeckoEngine.newSession(this, desktop = desktop).also { s ->
            s.contentDelegate = object : org.mozilla.geckoview.GeckoSession.ContentDelegate {
                override fun onFullScreen(session: org.mozilla.geckoview.GeckoSession, fullScreen: Boolean) {
                    setGeckoFullScreen(fullScreen)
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
                    barBoxView?.visibility = if (isCarSignIn(loc)) View.GONE else View.VISIBLE
                    bar?.setOnHome(false)
                    checkSignIn()
                }
            }
            gv.setSession(s)
            geckoSession = s
        }
        session.settings.userAgentMode =
            if (desktop) org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            else org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        session.settings.viewportMode = org.mozilla.geckoview.GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        web?.onPause()
        web?.visibility = View.GONE
        gv.visibility = View.VISIBLE
        session.setActive(true)
        session.setFocused(true)
        geckoActive = true
        bar?.setOnHome(false)
        session.loadUri(url)
    }

    private fun showHome() {
        if (geckoFullScreen) {
            geckoSession?.exitFullScreen()
            setGeckoFullScreen(false)
        }
        geckoSession?.setActive(false)
        geckoView?.visibility = View.GONE
        web?.visibility = View.VISIBLE
        web?.onResume()
        geckoActive = false
        barBoxView?.visibility = View.VISIBLE
        bar?.setOnHome(true)
        web?.loadUrl(HOME_URL)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.apply {
            val dp = resources.displayMetrics.density
            val px = (32 * dp).toInt()
            val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
            getDrawable(R.mipmap.ic_launcher)!!.apply { setBounds(0, 0, px, px) }.draw(android.graphics.Canvas(bmp))
            setIcon(android.graphics.drawable.LayerDrawable(arrayOf(android.graphics.drawable.BitmapDrawable(resources, bmp)))
                .apply { setLayerInsetEnd(0, (12 * dp).toInt()) })
            setDisplayShowHomeEnabled(true)
        }
        val offline = offlineView(this)
        val barBox = FrameLayout(this).also { barBoxView = it }
        val retrying = object : OfflineRetry(this, offline) {
            override fun onLoaded(view: WebView) {
                CookieManager.getInstance().flush()
                checkSignIn()
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
                val target = request.url.toString()
                if (request.isForMainFrame && isGeckoUrl(target)) {
                    openInGecko(target)
                    return true
                }
                return super.shouldOverrideUrlLoading(view, request)
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                CookieManager.getInstance().flush()
                barBox.visibility = if (isCarSignIn(url)) View.GONE else View.VISIBLE
                bar?.setOnHome(url == null || url.startsWith(HOME_URL))
            }
        }.also { client = it }
        bar = RemoteBar(this, car).also { barBox.addView(it) }
        val page = FrameLayout(this).apply {
            addView(WebView(context).also { web = it }.apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = desktopUa(settings.userAgentString)
                settings.mediaPlaybackRequiresUserGesture = true
                CookieManager.getInstance().let { cm ->
                    cm.setAcceptCookie(true)
                    cm.setAcceptThirdPartyCookies(this, true)
                }
                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun getHomePrefs(): String = prefs(this@LoginActivity).getString("homeLayout", "") ?: ""

                    @JavascriptInterface
                    fun saveHomePrefs(json: String) {
                        prefs(this@LoginActivity).edit().putString("homeLayout", json).apply()
                        runOnUiThread { carLink?.reload() }
                    }
                }, "aavodHome")
                webChromeClient = object : android.webkit.WebChromeClient() {
                    override fun onPermissionRequest(request: android.webkit.PermissionRequest) = grantProtectedMedia(request)
                }
                webViewClient = retrying
                loadUrl(HOME_URL)
            })
            addView(org.mozilla.geckoview.GeckoView(context).also { geckoView = it }.apply {
                visibility = View.GONE
            })
            addView(offline)
        }
        setContentView(android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(installBanner().also { installBanner = it })
            addView(signInBanner().also { banner = it })
            addView(page, android.widget.LinearLayout.LayoutParams(-1, 0, 1f))
            addView(barBox)
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
                val bars = insets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type.systemBars() or
                        androidx.core.view.WindowInsetsCompat.Type.displayCutout()
                )
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                androidx.core.view.WindowInsetsCompat.CONSUMED
            }
        })
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { handleBack() }
        }
        checkSignIn()
        if (safetyPending(prefs(this))) showSafety()
        if (savedInstanceState == null) {
            checkUpdate()
            if (flag(this, "audioWhileMoving")) requestLocation()
        }
    }

    override fun onResume() {
        super.onResume()
        if (geckoActive) geckoSession?.setActive(true) else web?.onResume()
        installBanner?.let { old ->
            val parent = old.parent as? android.view.ViewGroup ?: return@let
            val at = parent.indexOfChild(old)
            parent.removeView(old)
            parent.addView(installBanner().also { installBanner = it }, at)
        }
        checkSignIn()
    }

    private fun installBanner() = android.widget.LinearLayout(this).apply {
        val dp = resources.displayMetrics.density
        gravity = android.view.Gravity.CENTER_VERTICAL
        setBackgroundColor(context.barBg())
        setPadding((12 * dp).toInt(), (8 * dp).toInt(), 0, (8 * dp).toInt())
        val white = android.content.res.ColorStateList.valueOf(context.barFg())
        val (title, text) = installTextsNow()
        addView(android.widget.ImageView(context).apply {
            setImageResource(R.drawable.ic_flag)
            imageTintList = white
        })
        addView(android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding((12 * dp).toInt(), 0, (8 * dp).toInt(), 0)
            addView(android.widget.TextView(context).apply {
                setText(title)
                setTextColor(context.barFg())
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })
            addView(android.widget.TextView(context).apply {
                setText(text)
                setTextColor(context.barFgSoft())
            })
            addView(android.widget.Button(context, null, android.R.attr.borderlessButtonStyle).apply {
                setText(R.string.install_open_kinginstaller)
                setOnClickListener {
                    val launch = packageManager.getLaunchIntentForPackage(KINGINSTALLER_PACKAGE)
                    if (launch != null) startActivity(launch)
                    else android.widget.Toast.makeText(this@LoginActivity, "KingInstaller is not installed", android.widget.Toast.LENGTH_SHORT).show()
                }
                setPadding(0, 0, 0, 0)
                minWidth = 0
                minimumWidth = 0
            })
        }, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        addView(android.widget.ImageButton(context).apply {
            setImageResource(R.drawable.ic_close)
            imageTintList = white
            contentDescription = getString(R.string.install_ignore)
            setBackgroundResource(obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless)).run {
                getResourceId(0, 0).also { recycle() }
            })
            minimumWidth = (48 * dp).toInt()
            minimumHeight = (48 * dp).toInt()
            setOnClickListener {
                prefs(this@LoginActivity).edit().putLong("installIgnoredAt", installedAt()).apply()
                checkSignIn()
            }
        })
    }

    private fun signInBanner() = android.widget.LinearLayout(this).apply {
        val dp = resources.displayMetrics.density
        gravity = android.view.Gravity.CENTER_VERTICAL
        setBackgroundColor(context.barBg())
        setPadding((12 * dp).toInt(), (4 * dp).toInt(), 0, (4 * dp).toInt())
        val white = android.content.res.ColorStateList.valueOf(context.barFg())
        addView(android.widget.ImageView(context).apply {
            setImageResource(R.drawable.ic_account_circle)
            imageTintList = white
        })
        addView(android.widget.TextView(context).apply {
            setText(R.string.banner_text)
            setTextColor(context.barFg())
            setPadding((12 * dp).toInt(), 0, (8 * dp).toInt(), 0)
        }, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        addView(android.widget.Button(context, null, android.R.attr.borderlessButtonStyle).apply {
            setText(R.string.banner_signin)
            setOnClickListener { openInGecko(SIGN_IN_URL) }
        })
        addView(android.widget.ImageButton(context).apply {
            setImageResource(R.drawable.ic_close)
            imageTintList = white
            contentDescription = getString(R.string.close)
            setBackgroundResource(obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless)).run {
                getResourceId(0, 0).also { recycle() }
            })
            minimumWidth = (48 * dp).toInt()
            minimumHeight = (48 * dp).toInt()
            setOnClickListener {
                closeBanner(prefs(this@LoginActivity))
                checkSignIn()
            }
        })
    }

    private fun checkSignIn() {
        val signedIn = true
        val p = prefs(this)
        if (signInChanged(p, signedIn)) {
            CookieManager.getInstance().flush()
            android.widget.Toast.makeText(this, R.string.signed_in_toast, android.widget.Toast.LENGTH_LONG).show()
            carLink?.reload()
        }
        val install = installWarningNow()
        installBanner?.visibility = if (install) View.VISIBLE else View.GONE
        banner?.visibility = if (!install && bannerShown(signedIn, bannerClosed(p))) View.VISIBLE else View.GONE
        if (install && android.os.Build.VERSION.SDK_INT >= 33 && !p.getBoolean("notifAsked", false) &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            p.edit().putBoolean("notifAsked", true).apply()
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2)
        }
    }

    private fun showSafety() {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.safety_title)
            .setMessage(getString(R.string.safety_text) + "\n\n" + getString(R.string.phone_notice))
            .setCancelable(false)
            .setPositiveButton(R.string.safety_accept) { _, _ -> acceptSafety(prefs(this)) }
            .show()
    }

    private fun checkUpdate() = checkForSelfUpdate(this, manual = false)

    override fun onDestroy() {
        bar?.release()
        client?.release()
        geckoView?.releaseSession()
        geckoSession?.close()
        geckoSession = null
        geckoView = null
        web?.destroy()
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        geckoSession?.setActive(false)
        web?.onPause()
        CookieManager.getInstance().flush()
        carLink?.reload()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        val tint = obtainStyledAttributes(intArrayOf(android.R.attr.colorControlNormal)).run {
            getColorStateList(0).also { recycle() }
        }
        fun add(id: Int, title: String, icon: Int) = menu.add(Menu.NONE, id, id, title)
            .setIcon(getDrawable(icon)!!.mutate().apply { setTintList(tint) })
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        add(MENU_BACK, "Volver", R.drawable.ic_arrow_back)
        add(MENU_HOME, "Home", R.drawable.ic_home)
        add(MENU_SETTINGS, getString(R.string.settings), R.drawable.ic_settings)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            MENU_BACK -> if (geckoActive) {
                if (geckoFullScreen) geckoSession?.exitFullScreen()
                else if (geckoCanGoBack) geckoSession?.goBack()
                else showHome()
            } else {
                web?.takeIf { it.canGoBack() }?.goBack()
            }
            MENU_HOME -> showHome()
            else -> startActivity(Intent(this, SettingsActivity::class.java))
        }
        return true
    }

    private var lastBackAt = 0L

    private fun handleBack() {
        if (geckoActive) {
            if (geckoFullScreen) geckoSession?.exitFullScreen()
            else if (geckoCanGoBack) geckoSession?.goBack()
            else showHome()
            return
        }
        val w = web
        val url = w?.url.orEmpty()
        if (w != null && !url.startsWith(HOME_URL)) {
            if (w.canGoBack()) w.goBack() else w.loadUrl(HOME_URL)
            return
        }
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastBackAt < 2000) finish()
        else {
            lastBackAt = now
            android.widget.Toast.makeText(this, R.string.press_back_again, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = handleBack()

    private companion object {
        const val MENU_BACK = 1
        const val MENU_HOME = 2
        const val MENU_SETTINGS = 3
    }
}
