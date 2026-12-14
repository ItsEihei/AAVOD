package ar.com.psg.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SmoothScrollTest {
    @Test
    fun `SS-01 a fast swipe up off a video keeps the page going down at the host's speed`() {
        assertEquals(3000, pageFlingY(false, false, sumX = 0f, sumY = 270f, lastDy = 108f, velocityY = 3000f))
        assertEquals(3000, pageFlingY(false, false, sumX = 0f, sumY = 270f, lastDy = 108f, velocityY = -3000f))
    }

    @Test
    fun `SS-01 a fast swipe down keeps the page going up`() {
        assertEquals(-4500, pageFlingY(false, false, sumX = 0f, sumY = 300f, lastDy = -90f, velocityY = 4500f))
        assertEquals(-4500, pageFlingY(false, false, sumX = 0f, sumY = 300f, lastDy = -90f, velocityY = -4500f))
    }

    @Test
    fun `SS-01 a drag that turns back flings the way the finger went last`() {
        assertEquals(4000, pageFlingY(false, false, sumX = 0f, sumY = 280f, lastDy = 40f, velocityY = 4000f))
        assertEquals(-4000, pageFlingY(false, false, sumX = 0f, sumY = 280f, lastDy = -40f, velocityY = 4000f))
        val turned = listOf(50f, 50f, 50f, -40f, -40f).fold(0f, ::recentDy)
        assertEquals(-4000, pageFlingY(false, false, sumX = 0f, sumY = 230f, lastDy = turned, velocityY = 4000f))
    }

    @Test
    fun `SS-01 a small jitter as the finger lifts does not flip the fling`() {
        val jittered = listOf(60f, 60f, 60f, -2f).fold(0f, ::recentDy)
        assertEquals(5000, pageFlingY(false, false, sumX = 0f, sumY = 182f, lastDy = jittered, velocityY = 5000f))
    }

    @Test
    fun `SS-02 a vertical swipe on the video page flings too`() {
        assertFalse(dragSeeks(onWatch = true, durationMs = 600_000, dx = 3f, dy = 40f))
        assertEquals(2000, pageFlingY(false, false, sumX = 3f, sumY = 120f, lastDy = 40f, velocityY = 2000f))
    }

    @Test
    fun `SS-05 no fling after a drag that sought the video`() {
        assertEquals(0, pageFlingY(dragSeeking = true, dragChips = false, sumX = 300f, sumY = 5f, lastDy = 5f, velocityY = 6000f))
    }

    @Test
    fun `SS-06 no fling after a drag that scrolled the chips`() {
        assertEquals(0, pageFlingY(dragSeeking = false, dragChips = true, sumX = 300f, sumY = 5f, lastDy = 5f, velocityY = 6000f))
    }

    @Test
    fun `edge no fling when the drag never moved the page vertically`() {
        assertEquals(0, pageFlingY(dragSeeking = null, dragChips = false, sumX = 0f, sumY = 0f, lastDy = 0f, velocityY = 5000f))
    }

    @Test
    fun `edge no fling after a mostly sideways drag with a little vertical jitter`() {
        assertEquals(0, pageFlingY(false, false, sumX = 300f, sumY = 2f, lastDy = 2f, velocityY = 800f))
    }

    @Test
    fun `no onFling the drag's last 100 ms give its speed`() {
        val t = List(10) { it * 16L }
        assertEquals(1875f, dragVelocity(t, List(10) { 30f }), 1f)
        assertEquals(-1875f, dragVelocity(t, List(10) { -30f }), 1f)
    }

    @Test
    fun `no onFling a finger that slowed down before lifting gives a slow fling`() {
        val t = List(20) { it * 16L }
        val dy = List(20) { if (it < 12) 60f else 2f }
        assertEquals(125f, dragVelocity(t, dy), 1f)
    }

    @Test
    fun `no onFling one event or none gives no speed`() {
        assertEquals(0f, dragVelocity(emptyList(), emptyList()), 0f)
        assertEquals(0f, dragVelocity(listOf(5L), listOf(40f)), 0f)
    }

    @Test
    fun `no onFling events far apart still give a speed from the last two`() {
        assertEquals(500f, dragVelocity(listOf(0L, 400L), listOf(10f, 200f)), 1f)
    }

    @Test
    fun `no onFling a burst of two events a few ms apart does not read as a huge speed`() {
        val t = List(11) { it * 16L } + listOf(310L, 312L)
        val dy = List(11) { 5f } + listOf(10f, 10f)
        assertEquals(131.6f, dragVelocity(t, dy), 1f)
        assertEquals(LIFT_MAX_SPEED, dragVelocity(listOf(0L, 1L), listOf(5f, 30f)), 0f)
        assertEquals(-LIFT_MAX_SPEED, dragVelocity(listOf(0L, 1L), listOf(-5f, -30f)), 0f)
    }

    @Test
    fun `no onFling a steady drag lifts after a short wait, not 100 ms`() {
        assertEquals(40L, liftDelay(List(10) { it * 16L }))
    }

    @Test
    fun `no onFling a host that delivers in bursts waits past its gaps`() {
        assertEquals(75L, liftDelay(listOf(0L, 1L, 51L, 52L, 102L, 103L)))
        assertEquals(100L, liftDelay(listOf(0L, 1L, 2L)))
        assertEquals(75L, liftDelay(listOf(0L, 1L, 2L, 52L, 53L, 54L)))
        assertEquals(100L, liftDelay(listOf(0L, 80L, 160L)))
    }

    @Test
    fun `no onFling a drag of fewer than three events waits the full 100 ms`() {
        assertEquals(100L, liftDelay(listOf(0L, 16L)))
        assertEquals(100L, liftDelay(emptyList()))
    }
}
