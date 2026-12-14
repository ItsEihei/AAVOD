package ar.com.psg.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RowSnapTest {
    private val rows = listOf(62, 62, 412, 412, 761, 761, 1111, 1111, 1460, 1806, 1806)
    private fun home(y: Int, max: Int = 5400, path: String = "/", extra: String = "") =
        """{"p":"$path","y":$y,"m":$max,"r":[${rows.joinToString(",") { "[$it,350]" }}$extra]}"""

    @Test
    fun `SNAP-01 a fling down the page stops with a row where the first row sits at the top`() {
        assertEquals(699, rowSnap(home(0), freePx = 760, density = 1f))
    }

    @Test
    fun `SNAP-01 the stop is in surface px at another density`() {
        assertEquals(1398, rowSnap(home(0), freePx = 1520, density = 2f))
    }

    @Test
    fun `SNAP-02 a fling up the page stops at a row`() {
        assertEquals(699 - 1100, rowSnap(home(1100), freePx = -300, density = 1f))
    }

    @Test
    fun `SNAP-02 a fling up near the top stops at the top of the page`() {
        assertEquals(-200, rowSnap(home(200), freePx = -900, density = 1f))
    }

    @Test
    fun `SNAP-03 a weak fling still goes to the next row`() {
        assertEquals(349, rowSnap(home(350), freePx = 40, density = 1f))
        assertEquals(-349, rowSnap(home(699), freePx = -40, density = 1f))
    }

    @Test
    fun `SNAP-04 a strong fling stops at the row nearest where it would stop`() {
        assertEquals(1398, rowSnap(home(0), freePx = 1500, density = 1f))
        assertEquals(1398, rowSnap(home(0), freePx = 1300, density = 1f))
    }

    @Test
    fun `SNAP-01 a hidden ad cell is not a row`() {
        assertEquals(699, rowSnap(home(0, extra = ",[0,0]"), freePx = 760, density = 1f))
        assertEquals(-350, rowSnap(home(1049, extra = ",[1049,0]"), freePx = -40, density = 1f))
    }

    @Test
    fun `edge a fling down never moves the page up`() {
        assertNull(rowSnap(home(1500, max = 1490), freePx = 300, density = 1f))
    }

    @Test
    fun `SNAP-05 only the home reads rows`() {
        assertEquals(true, isHomeUrl("https://m.youtube.com/"))
        assertEquals(true, isHomeUrl("https://m.youtube.com"))
        assertEquals(true, isHomeUrl("https://m.youtube.com/?app=m"))
        assertEquals(false, isHomeUrl("https://m.youtube.com/results?search_query=musica"))
        assertEquals(false, isHomeUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals(false, isHomeUrl("https://m.youtube.com/feed/subscriptions"))
    }

    @Test
    fun `SNAP-05 no snap off the home`() {
        assertNull(rowSnap(home(0, path = "/feed/subscriptions"), freePx = 760, density = 1f))
        assertNull(rowSnap(home(0, path = "/watch"), freePx = 760, density = 1f))
    }

    @Test
    fun `SNAP-07 no snap when the rows cannot be read`() {
        assertNull(rowSnap(null, freePx = 760, density = 1f))
        assertNull(rowSnap("null", freePx = 760, density = 1f))
        assertNull(rowSnap("""{"p":"/","y":0,"m":5400,"r":[]}""", freePx = 760, density = 1f))
        assertNull(rowSnap("""{"p":"/","m":5400,"r":[[62,350],[412,350]]}""", freePx = 760, density = 1f))
    }

    @Test
    fun `edge a row past the page's end stops at the end`() {
        assertEquals(400, rowSnap(home(1100, max = 1500), freePx = 700, density = 1f))
    }

    @Test
    fun `edge a weak fling from a row never stays put`() {
        assertEquals(350, rowSnap(home(699), freePx = 1, density = 1f))
    }

    @Test
    fun `edge no row further down frees the fling`() {
        assertNull(rowSnap(home(1744), freePx = 500, density = 1f))
    }
}
