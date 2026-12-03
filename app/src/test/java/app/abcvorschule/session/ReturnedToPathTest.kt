package app.abcvorschule.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReturnedToPathTest {
    @Test
    fun aFinishedLessonHandsThePathItsCelebration() {
        val back = SessionUiState(screen = AppScreen.RewardSummary, lessonId = "l03")
            .returnedToPath(points = 12)
        assertEquals(AppScreen.Path, back.screen)
        assertEquals("l03", back.pathAdvanceFromLessonId)
        assertTrue(back.pathAdvanceFinished)
        assertNull(back.lessonId)
        assertEquals(12, back.points)
    }

    @Test
    fun leavingMidLessonHopsWithoutCelebrating() {
        val back = SessionUiState(screen = AppScreen.Practice, lessonId = "l03").returnedToPath(points = 0)
        assertEquals("l03", back.pathAdvanceFromLessonId)
        assertFalse(back.pathAdvanceFinished)
    }

    @Test
    fun aSecondCallChangesNothing() {
        // Doppeltipp auf „Weiter": der zweite Aufruf überschrieb die Lektion mit null
        // und „zu Ende gespielt" mit false — Feier und Hüpfer entfielen.
        val once = SessionUiState(screen = AppScreen.RewardSummary, lessonId = "l03").returnedToPath(points = 12)
        val twice = once.returnedToPath(points = 12)
        assertSame(once, twice)
        assertEquals("l03", twice.pathAdvanceFromLessonId)
        assertTrue(twice.pathAdvanceFinished)
    }
}
