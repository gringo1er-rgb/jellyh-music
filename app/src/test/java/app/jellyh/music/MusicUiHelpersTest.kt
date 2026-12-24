package app.jellyh.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicUiHelpersTest {

    @Test
    fun formatDurationFormatsMinutesAndSeconds() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("0:09", formatDuration(9_500L))
        assertEquals("3:45", formatDuration(225_000L))
        assertEquals("62:05", formatDuration(3_725_000L))
        assertEquals("0:00", formatDuration(-5_000L))
    }

    @Test
    fun listOrderCyclesDirectionsAndRandom() {
        val nameAsc = ListOrder.NAME
        assertEquals("Nom ↑", nameAsc.buttonLabel(ListOrder.Key.NAME))
        assertEquals("Date", nameAsc.buttonLabel(ListOrder.Key.DATE))

        val nameDesc = nameAsc.choose(ListOrder.Key.NAME)
        assertEquals("Nom ↓", nameDesc.buttonLabel(ListOrder.Key.NAME))

        val random = nameDesc.choose(ListOrder.Key.RANDOM)
        assertEquals("Random ↻", random.buttonLabel(ListOrder.Key.RANDOM))
        assertTrue(random.key == ListOrder.Key.RANDOM)
    }
}
