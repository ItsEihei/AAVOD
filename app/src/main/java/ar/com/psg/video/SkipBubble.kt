package ar.com.psg.video

import android.content.Context
import android.os.Handler
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout

internal class SkipBubble(ctx: Context, private val ui: Handler) {
    private var moon: View? = null
    private var label: android.widget.LinearLayout? = null
    private var icon: android.widget.ImageView? = null
    private var text: android.widget.TextView? = null
    private var total = 0
    private var at = 0L

    val view: FrameLayout = FrameLayout(ctx).apply {
        visibility = View.GONE
        addView(View(ctx).also { moon = it }.apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0x99000000.toInt())
            }
        })
        addView(android.widget.LinearLayout(ctx).also { label = it }.apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            addView(android.widget.ImageView(ctx).also { icon = it }.apply {
                imageTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)
            }, android.widget.LinearLayout.LayoutParams(dp(56), dp(56)))
            addView(android.widget.TextView(ctx).also { text = it }.apply {
                setTextColor(android.graphics.Color.WHITE)
                textSize = 20f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setShadowLayer(4f, 0f, 1f, 0x80000000.toInt())
                setPadding(0, dp(4), 0, 0)
            }, android.widget.LinearLayout.LayoutParams(-2, -2))
        })
    }

    private val hide = Runnable {
        view.animate().alpha(0f).setDuration(200).withEndAction { view.visibility = View.GONE }
    }

    fun show(skip: Int, bounds: List<Int>, area: List<Int>?, seconds: (Int) -> String) {
        val (l, t, r, b) = bounds
        val now = SystemClock.uptimeMillis()
        val added = total != 0 && addSkip(total, at, skip, now) != skip
        total = addSkip(total, at, skip, now)
        at = now
        val side = if (total < 0) android.view.Gravity.LEFT else android.view.Gravity.RIGHT
        val aw = r - l
        val ah = b - t
        val out = (aw * 0.12f).toInt()
        moon?.layoutParams = FrameLayout.LayoutParams((aw * 0.42f).toInt(), (ah * 1.6f).toInt(), side or android.view.Gravity.CENTER_VERTICAL).apply {
            if (side == android.view.Gravity.LEFT) leftMargin = -out else rightMargin = -out
        }
        val strip = area?.let { if (side == android.view.Gravity.LEFT) it[0] - l else r - it[2] }?.coerceIn(0, aw / 4) ?: 0
        label?.layoutParams = FrameLayout.LayoutParams((aw * 0.42f).toInt() - out - strip, -2, side or android.view.Gravity.CENTER_VERTICAL).apply {
            if (side == android.view.Gravity.LEFT) leftMargin = strip else rightMargin = strip
        }
        icon?.setImageResource(if (total < 0) R.drawable.ic_rewind else R.drawable.ic_fast_forward)
        text?.text = seconds(kotlin.math.abs(total))
        ui.removeCallbacks(hide)
        view.animate().cancel()
        if (view.visibility != View.VISIBLE) {
            view.alpha = 0f
            view.visibility = View.VISIBLE
        }
        view.animate().alpha(1f).setDuration(120).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        if (added) label?.run {
            scaleX = 1.15f
            scaleY = 1.15f
            animate().scaleX(1f).scaleY(1f).setDuration(160).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        }
        ui.postDelayed(hide, 600)
    }

    fun release() = ui.removeCallbacks(hide)
}
