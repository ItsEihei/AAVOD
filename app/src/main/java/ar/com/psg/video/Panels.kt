package ar.com.psg.video

import android.view.View

internal const val PANEL_CORNER_DP = 16
internal fun View.dp(n: Int) = (n * resources.displayMetrics.density).toInt()
internal const val PANEL_BAR_DP = 6
internal const val PANEL_SCRIM = 0xCC000000.toInt()
