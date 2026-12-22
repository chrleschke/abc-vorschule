package app.abcvorschule.ui.exercise

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IdleHintTest {
    @Test
    fun theFirstHintComesAfterEightSecondsAndThenRarely() = runTest {
        val at = mutableListOf<Long>()
        val job = launch { IdleHint.run(Mutex()) { at += currentTime } }
        advanceTimeBy(55_000)
        job.cancel()
        assertEquals(
            listOf(8_000L, 28_000L + IdleHint.GlowMs, 48_000L + 2 * IdleHint.GlowMs),
            at,
        )
    }

    /** Muschel oder Kacheln sind gerade dran: der Lautsprecher wartet, statt mitzublinken. */
    @Test
    fun theHintWaitsForAnotherIdleMovement() = runTest {
        val turn = Mutex()
        val at = mutableListOf<Long>()
        launch { delay(6_000); turn.withLock { delay(3_200) } }
        val job = launch { IdleHint.run(turn) { at += currentTime } }
        advanceTimeBy(12_000)
        job.cancel()
        assertEquals(listOf(9_200L + IdleHint.GapMs), at)
    }

    @Test
    fun anotherIdleMovementWaitsForTheGlowAndATouchReleasesTheTurn() = runTest {
        val turn = Mutex()
        val job = launch { IdleHint.run(turn) {} }
        advanceTimeBy(8_100)
        assertTrue(turn.isLocked)
        job.cancel()
        job.join()
        assertFalse(turn.isLocked)
    }

    @Test
    fun theClockOnlyRunsWhenNothingElseIsHappening() {
        fun counts(
            tts: Boolean = true,
            speaking: Boolean = false,
            locked: Boolean = false,
            open: Boolean = true,
            touching: Boolean = false,
        ) = IdleHint.counts(tts, speaking, locked, open, touching)
        assertTrue(counts())
        assertFalse("ohne Stimme gibt es nichts zu hören", counts(tts = false))
        assertFalse("Ansage", counts(speaking = true))
        assertFalse("Ansage-Sperre", counts(locked = true))
        assertFalse("Erfolgsphase", counts(open = false))
        assertFalse("Ziehen", counts(touching = true))
    }

    @Test
    fun aTapThatFitsBetweenTwoFramesStillCounts() {
        val touch = IdleTouch()
        touch.update(true)
        touch.update(true)
        touch.update(false)
        assertFalse(touch.touching)
        assertEquals(2, touch.changes)
    }
}
