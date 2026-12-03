package app.abcvorschule.ui.exercise

import org.junit.Assert.assertEquals
import org.junit.Test

class TraceStrokeTrackerTest {
    private val slop = 10f

    private fun down(id: Long, x: Float, y: Float = 0f) =
        TracePointer(id, TracePoint(x, y), pressed = true, wentDown = true, moved = false)

    private fun move(id: Long, x: Float, y: Float = 0f) =
        TracePointer(id, TracePoint(x, y), pressed = true, wentDown = false, moved = true)

    private fun rest(id: Long, x: Float, y: Float = 0f) =
        TracePointer(id, TracePoint(x, y), pressed = true, wentDown = false, moved = false)

    private fun up(id: Long, x: Float, y: Float = 0f) =
        TracePointer(id, TracePoint(x, y), pressed = false, wentDown = false, moved = false)

    private fun sample(id: Long, x: Float, y: Float = 0f) = TraceStrokeStep.Sample(id, TracePoint(x, y))

    private fun TraceStrokeTracker.feed(vararg pointers: TracePointer) = onEvent(pointers.toList())

    @Test
    fun oneFingerBehavesLikeADragDetector() {
        val tracker = TraceStrokeTracker(slop)
        assertEquals(TraceStrokeStep.None, tracker.feed(down(1, 0f)))
        // Unter der Schwelle: noch kein Strich.
        assertEquals(TraceStrokeStep.None, tracker.feed(move(1, 9f)))
        // Die Probe, die die Schwelle überschreitet, zählt schon mit.
        assertEquals(sample(1, 10f), tracker.feed(move(1, 10f)))
        assertEquals(sample(1, 30f), tracker.feed(move(1, 30f)))
        // Zurück in den Schwellenkreis: der Strich läuft weiter.
        assertEquals(sample(1, 2f), tracker.feed(move(1, 2f)))
        assertEquals(TraceStrokeStep.None, tracker.feed(rest(1, 2f)))
        assertEquals(TraceStrokeStep.StrokeEnd, tracker.feed(up(1, 2f)))
    }

    @Test
    fun aPalmLandingMidStrokeDoesNotTakeTheStroke() {
        val tracker = TraceStrokeTracker(slop)
        tracker.feed(down(1, 0f))
        tracker.feed(move(1, 20f))
        assertEquals(sample(1, 30f), tracker.feed(move(1, 30f), down(2, 200f)))
        assertEquals(sample(1, 40f), tracker.feed(move(1, 40f), move(2, 230f)))
    }

    @Test
    fun liftingTheWritingFingerEndsTheStrokeEvenWhileAPalmRests() {
        val tracker = TraceStrokeTracker(slop)
        tracker.feed(down(1, 0f))
        tracker.feed(move(1, 20f))
        tracker.feed(rest(1, 20f), down(2, 200f))
        assertEquals(TraceStrokeStep.StrokeEnd, tracker.feed(up(1, 20f), rest(2, 200f)))
        // Der liegende Handballen schreibt nicht, solange er nur ruht oder zittert.
        assertEquals(TraceStrokeStep.None, tracker.feed(move(2, 205f)))
    }

    @Test
    fun aFingerPlantedForTheNextStrokeIsSeenWhileAPalmRests() {
        val tracker = TraceStrokeTracker(slop)
        tracker.feed(down(1, 0f))
        tracker.feed(move(1, 20f))
        tracker.feed(rest(1, 20f), down(2, 200f))
        tracker.feed(up(1, 20f), rest(2, 200f))
        // Neuer Finger: übernimmt vom ruhenden Handballen, als neuer Strich.
        assertEquals(TraceStrokeStep.StrokeEnd, tracker.feed(rest(2, 200f), down(3, 50f, 50f)))
        assertEquals(TraceStrokeStep.None, tracker.feed(rest(2, 200f), move(3, 55f, 50f)))
        assertEquals(sample(3, 70f, 50f), tracker.feed(rest(2, 200f), move(3, 70f, 50f)))
        assertEquals(TraceStrokeStep.StrokeEnd, tracker.feed(rest(2, 200f), up(3, 70f, 50f)))
    }

    @Test
    fun aPalmThatWasDownFirstYieldsToTheFinger() {
        val tracker = TraceStrokeTracker(slop)
        tracker.feed(down(1, 200f))
        tracker.feed(rest(1, 200f), down(2, 0f))
        assertEquals(sample(2, 15f), tracker.feed(rest(1, 200f), move(2, 15f)))
    }

    @Test
    fun aRemainingFingerContinuesOnlyAsANewStrokeFromWhereItIs() {
        val tracker = TraceStrokeTracker(slop)
        tracker.feed(down(1, 0f))
        tracker.feed(move(1, 20f))
        tracker.feed(move(1, 30f), down(2, 100f))
        assertEquals(TraceStrokeStep.StrokeEnd, tracker.feed(up(1, 30f), move(2, 300f)))
        // Schwelle zählt ab dem Platz beim Wechsel (300), nicht ab dem Aufsetzen (100).
        assertEquals(TraceStrokeStep.None, tracker.feed(move(2, 305f)))
        assertEquals(sample(2, 311f), tracker.feed(move(2, 311f)))
    }

    @Test
    fun aGestureClaimedElsewhereEndsTheStrokeAndStaysQuiet() {
        val tracker = TraceStrokeTracker(slop)
        tracker.feed(down(1, 0f))
        tracker.feed(move(1, 20f))
        assertEquals(TraceStrokeStep.StrokeEnd, tracker.feed(move(1, 30f).copy(consumed = true)))
        assertEquals(TraceStrokeStep.None, tracker.feed(move(1, 40f)))
        assertEquals(TraceStrokeStep.None, tracker.feed(up(1, 40f)))
    }
}
