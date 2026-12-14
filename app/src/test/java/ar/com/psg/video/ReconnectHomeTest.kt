package ar.com.psg.video

import androidx.car.app.connection.CarConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class ReconnectHomeTest {
    private val watch = "https://www.disneyplus.com/video/abcdefghijk"

    @Before
    fun playing() {
        pageUrl = watch
        resumeAt = "abcdefghijk" to 95
        pendingUrl = null
    }

    @Test
    fun `RCON-01 a disconnect forgets the car page and the saved position`() {
        onCarConnection(CarConnection.CONNECTION_TYPE_NOT_CONNECTED)
        assertEquals("", pageUrl)
        assertNull(resumeAt)
    }

    @Test
    fun `RCON-04 a connected type keeps the car page and the saved position`() {
        for (type in listOf(CarConnection.CONNECTION_TYPE_PROJECTION, CarConnection.CONNECTION_TYPE_NATIVE)) {
            onCarConnection(type)
            assertEquals(watch, pageUrl)
            assertEquals("abcdefghijk" to 95, resumeAt)
        }
    }

    @Test
    fun `RCON-06 a video asked for with no car screen survives a disconnect`() {
        val asked = "https://www.disneyplus.com/video/zzzzzzzzzzz"
        pendingUrl = asked
        onCarConnection(CarConnection.CONNECTION_TYPE_NOT_CONNECTED)
        assertEquals(asked, pendingUrl)
        pendingUrl = null
    }
}
