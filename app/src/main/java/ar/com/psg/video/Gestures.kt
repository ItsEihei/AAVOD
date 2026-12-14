package ar.com.psg.video

import org.json.JSONObject

internal fun doubleTapSkip(onWatch: Boolean, scale: Float, x: Float, y: Float, player: List<Float>?): Int {
    if (!onWatch || scale != 2f || player == null) return 0
    val (l, t, r, b) = player
    if (x !in l..r || y !in t..b) return 0
    return if (x < (l + r) / 2) -10 else 10
}

internal fun addSkip(total: Int, at: Long, skip: Int, now: Long) =
    if (total != 0 && (total > 0) == (skip > 0) && now - at <= 1000) total + skip else skip

internal fun barTapMs(x: Float, y: Float, bar: List<Float>?, durationMs: Long): Long? {
    if (bar == null || durationMs <= 0) return null
    val (l, t, r, b) = bar
    if (x !in l..r || y !in t..b) return null
    return ((x - l) / (r - l) * durationMs).toLong()
}

internal fun dragSeeks(onWatch: Boolean, durationMs: Long, dx: Float, dy: Float) =
    onWatch && durationMs > 0 && kotlin.math.abs(dx) > kotlin.math.abs(dy)

internal fun dragScrollsChips(onWatch: Boolean, dx: Float, dy: Float) = !onWatch && kotlin.math.abs(dx) > kotlin.math.abs(dy)

internal fun jsScrollChips(dx: Int) = "(e=>e&&e.scrollBy($dx,0))(document.querySelector('.chip-bar-contents'))"

internal fun dragTargetMs(startMs: Long, fingerDx: Float, width: Float, durationMs: Long) =
    (startMs + fingerDx / width * durationMs).toLong().coerceIn(0L, durationMs)

internal class Geometry(val player: List<Float>?, val bar: List<Float>?, val durationMs: Long, val positionMs: Long)

internal fun parseGeometry(json: String?, density: Float, left: Int, top: Int): Geometry {
    val o = runCatching { JSONObject(json) }.getOrNull() ?: JSONObject()
    fun rect(k: String) = o.optJSONArray(k)?.let { a -> List(4) { (a.getDouble(it) * density).toFloat() + if (it % 2 == 0) left else top } }
    return Geometry(rect("p"), rect("b"), (o.optDouble("d", 0.0) * 1000).toLong(), (o.optDouble("t", 0.0) * 1000).toLong())
}

internal const val FLING_GAIN = 1f

internal fun pageFlingY(dragSeeking: Boolean?, dragChips: Boolean, sumX: Float, sumY: Float, lastDy: Float, velocityY: Float): Int =
    if (dragSeeking == true || dragChips || sumY <= sumX) 0
    else (kotlin.math.abs(velocityY) * FLING_GAIN * kotlin.math.sign(lastDy)).toInt()

internal fun recentDy(recent: Float, distanceY: Float) = recent / 2 + distanceY

internal const val LIFT_MIN_SPEED = 500f
internal const val LIFT_MAX_SPEED = 8000f

internal const val LIFT_MIN_DELAY = 40L
internal const val LIFT_MAX_DELAY = 100L

internal fun liftDelay(times: List<Long>): Long {
    if (times.size < 3) return LIFT_MAX_DELAY
    val gap = times.takeLast(10).zipWithNext { a, b -> b - a }.max()
    return if (gap < 5) LIFT_MAX_DELAY else (gap * 3 / 2).coerceIn(LIFT_MIN_DELAY, LIFT_MAX_DELAY)
}

internal fun dragVelocity(times: List<Long>, dys: List<Float>): Float {
    if (times.size < 2) return 0f
    var first = times.indexOfFirst { it >= times.last() - 100 }.coerceAtMost(times.size - 2)
    while (first > 0 && times.last() - times[first] < 30) first--
    val ms = times.last() - times[first]
    return if (ms <= 0) 0f
    else (dys.subList(first + 1, dys.size).sum() * 1000 / ms).coerceIn(-LIFT_MAX_SPEED, LIFT_MAX_SPEED)
}

internal fun rowSnap(json: String?, freePx: Int, density: Float): Int? {
    if (freePx == 0) return null
    val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
    if (o.optString("p") != "/") return null
    val r = o.optJSONArray("r") ?: return null
    val tops = List(r.length()) { r.optJSONArray(it) }
        .filter { it != null && it.optDouble(1, 0.0) > 0 }.map { it!!.optDouble(0) }.filter { !it.isNaN() }.distinct().sorted()
    if (tops.isEmpty()) return null
    val y = o.optDouble("y", Double.NaN).takeIf { !it.isNaN() } ?: return null
    val max = o.optDouble("m", 0.0).coerceAtLeast(0.0)
    val end = y + freePx / density
    val stops = tops.map { it - tops[0] }.filter { if (freePx > 0) it > y + 1 else it < y - 1 }
    val stop = stops.minByOrNull { kotlin.math.abs(it - end) }?.coerceIn(0.0, max) ?: return null
    return kotlin.math.round((stop - y) * density).toInt().takeIf { it != 0 && (it > 0) == (freePx > 0) }
}

internal fun isHomeUrl(url: String) =
    runCatching { java.net.URI(url).path.let { it.isNullOrEmpty() || it == "/" } }.getOrDefault(false)
