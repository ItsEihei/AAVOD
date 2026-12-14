package ar.com.psg.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleWithStripsTest {
    private val stable = listOf(12, 88, 712, 388)
    private val idle = listOf(12, 12, 788, 388)

    @Test
    fun `TWS-05 a visible area inside the stable one means the car strips are up`() {
        assertTrue(stripsShown(800, 400, listOf(12, 88, 712, 388), stable, idle))
        assertTrue(stripsShown(800, 400, listOf(20, 90, 700, 380), stable, idle))
    }

    @Test
    fun `TWS-05 an area past the stable one, no area or a split view mean no strips`() {
        assertFalse(stripsShown(800, 400, listOf(12, 12, 788, 388), stable, idle))
        assertFalse(stripsShown(800, 400, listOf(12, 88, 788, 388), stable, idle))
        assertFalse(stripsShown(800, 400, listOf(0, 88, 712, 388), stable, idle))
        assertFalse(stripsShown(800, 400, listOf(12, 88, 712, 400), stable, idle))
        assertFalse(stripsShown(800, 400, listOf(12, 88, 712, 388), null, idle))
        assertFalse(stripsShown(800, 400, null, stable, idle))
        assertFalse(stripsShown(800, 400, listOf(336, 88, 712, 388), listOf(336, 88, 712, 388), idle))
    }

    @Test
    fun `TWS-05 the page hears the strips state`() {
        assertTrue(stripsJs(true).contains("toggle('yta-strips',true)"))
        assertTrue(stripsJs(false).contains("toggle('yta-strips',false)"))
    }

    @Test
    fun `STUCK-01 an area inside the stable one and smaller than the widest means the strips are up`() {
        assertTrue(stripsShown(800, 400, listOf(12, 88, 712, 388), stable, idle))
        assertTrue(stripsShown(800, 400, listOf(0, 80, 800, 400), listOf(0, 0, 800, 400), listOf(0, 0, 800, 400)))
    }

    @Test
    fun `STUCK-02 the widest area means no strips even inside the stable one`() {
        assertFalse(stripsShown(800, 400, listOf(0, 0, 800, 400), listOf(0, 0, 800, 400), listOf(0, 0, 800, 400)))
        assertFalse(stripsShown(800, 400, stable, stable, stable))
        assertFalse(stripsShown(800, 400, idle, listOf(0, 0, 800, 400), idle))
        assertFalse(stripsShown(800, 400, stable, stable, null))
    }

    @Test
    fun `STUCK-03 a new surface takes its first area as the widest and only a wider one replaces it`() {
        assertEquals(stable, widerArea(null, stable))
        assertEquals(idle, widerArea(stable, idle))
        assertEquals(idle, widerArea(idle, stable))
        assertEquals(idle, widerArea(idle, listOf(336, 88, 712, 388)))
        assertEquals(idle, widerArea(idle, null))
        assertEquals(null, widerArea(null, null))
    }

    @Test
    fun `STUCK-05 pinned strips count on a car whose areas never said strips, not on one whose areas work`() {
        assertTrue(stripsUp(byArea = false, pinned = true, areaEverUp = false, fills = true))
        assertFalse(stripsUp(byArea = false, pinned = true, areaEverUp = true, fills = true))
        assertFalse(stripsUp(byArea = false, pinned = true, areaEverUp = false, fills = false))
        assertFalse(stripsUp(byArea = false, pinned = false, areaEverUp = false, fills = true))
        assertTrue(stripsUp(byArea = true, pinned = false, areaEverUp = true, fills = true))
    }
}
