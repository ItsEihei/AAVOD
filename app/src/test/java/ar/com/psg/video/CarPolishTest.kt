package ar.com.psg.video

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentSearchTest {
    @Test
    fun `a new search goes first and the list keeps 5`() {
        assertEquals(listOf("cats"), addRecentSearch(emptyList(), "  cats "))
        val five = listOf("a", "b", "c", "d", "e")
        assertEquals(listOf("f", "a", "b", "c", "d"), addRecentSearch(five, "f"))
    }

    @Test
    fun `a repeated search moves up instead of showing twice`() {
        assertEquals(listOf("Cats", "dogs"), addRecentSearch(listOf("dogs", "cats"), "Cats"))
    }

    @Test
    fun `a blank search is not kept`() {
        assertEquals(listOf("dogs"), addRecentSearch(listOf("dogs"), "   "))
    }
}
