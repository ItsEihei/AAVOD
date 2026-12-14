package ar.com.psg.video

internal fun artSize(w: Int, h: Int): Pair<Int, Int> {
    val scale = 320.0 / maxOf(w, h)
    return if (scale >= 1) w to h else Math.round(w * scale).toInt() to Math.round(h * scale).toInt()
}
