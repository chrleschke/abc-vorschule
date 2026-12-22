package app.abcvorschule.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SegmentedProgressTest {
    private fun fill(segment: Int, current: Int, round: Int, rounds: Int, part: Float = 0f) =
        SegmentedProgress.fillOf(segment, current, round, rounds, part)

    @Test
    fun `erledigte Trainer sind voll, kommende leer`() {
        assertEquals(1f, fill(0, current = 2, round = 0, rounds = 4), 0f)
        assertEquals(1f, fill(1, current = 2, round = 0, rounds = 4), 0f)
        assertEquals(0f, fill(3, current = 2, round = 0, rounds = 4, part = 1f), 0f)
    }

    @Test
    fun `ein Trainer mit einer Runde ist erst nach der Loesung voll`() {
        assertEquals(0f, fill(0, current = 0, round = 0, rounds = 1), 0f)
        assertEquals(1f, fill(0, current = 0, round = 0, rounds = 1, part = 1f), 0f)
    }

    @Test
    fun `das laufende Segment zaehlt nur geloeste Runden`() {
        assertEquals(0f, fill(2, current = 2, round = 0, rounds = 4), 0f)
        assertEquals(0.25f, fill(2, current = 2, round = 1, rounds = 4), 1e-4f)
        assertEquals(0.75f, fill(2, current = 2, round = 3, rounds = 4), 1e-4f)
        assertEquals(1f, fill(2, current = 2, round = 3, rounds = 4, part = 1f), 1e-4f)
    }

    /** Sonst zuckte der Balken beim Rundenwechsel. */
    @Test
    fun `eine geloeste Runde steht genau dort, wo die naechste beginnt`() {
        repeat(3) { round ->
            assertEquals(
                fill(0, current = 0, round = round, rounds = 4, part = 1f),
                fill(0, current = 0, round = round + 1, rounds = 4),
                1e-4f,
            )
        }
    }

    @Test
    fun `Karten und Perlen fuellen anteilig innerhalb der Runde`() {
        assertEquals(3f / 7f, fill(0, current = 0, round = 0, rounds = 1, part = 3f / 7f), 1e-4f)
        assertEquals(0.75f, fill(0, current = 0, round = 1, rounds = 2, part = 0.5f), 1e-4f)
    }

    @Test
    fun `ein Trainer ohne Runden haengt nicht auf leer`() {
        assertEquals(1f, fill(0, current = 0, round = 0, rounds = 0), 0f)
    }

    @Test
    fun `Werte jenseits der Grenzen laufen nicht ueber`() {
        assertEquals(1f, fill(1, current = 1, round = 9, rounds = 3), 0f)
        assertEquals(1f, fill(1, current = 1, round = 0, rounds = 1, part = 4f), 0f)
        assertEquals(0f, fill(1, current = 1, round = 0, rounds = 1, part = -1f), 0f)
    }
}
