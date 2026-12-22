package app.abcvorschule.progress

import app.abcvorschule.content.ContentPack
import app.abcvorschule.content.ContentRepository
import app.abcvorschule.content.Lesson
import app.abcvorschule.content.LessonStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonGatingTest {
    private val pack: ContentPack = ContentRepository.fromClasspath().load()
    private val lessons = pack.authoredLessons
    private val first = lessons[0]
    private val second = lessons[1]
    private val third = lessons[2]
    private val last = lessons.last()

    private fun solved(vararg played: Lesson) = LearnerProgress(
        taskStats = played.flatMap { it.taskIds }.associateWith { SkillStats(attempts = 1, correct = 1) },
    )

    private fun LearnerProgress.finish(vararg played: Lesson): LearnerProgress =
        played.fold(this) { progress, lesson -> LessonGating.finish(pack, progress, lesson.id) }

    private fun LearnerProgress.pauseAt(lesson: Lesson, trainer: Int, round: Int = 0): LearnerProgress =
        LessonGating.pause(
            pack,
            this,
            SessionSnapshot(lesson.id, trainer, round, packId = pack.manifest.packId, trainerCount = 9),
        )

    private fun next(progress: LearnerProgress) = LessonGating.nextLesson(pack, progress)?.id

    private fun state(progress: LearnerProgress, lesson: Lesson) = LessonGating.states(pack, progress)[lesson.id]

    // --- Zustand ---

    @Test
    fun onAFreshInstallEveryLessonIsAvailable() {
        val states = LessonGating.states(pack, LearnerProgress())
        assertEquals(lessons.map { it.id }.toSet(), states.keys)
        assertTrue(states.values.all { it == LessonState.Available })
    }

    @Test
    fun plannedLessonsHaveNoStateAndNeverLead() {
        val planned = first.copy(id = "l-planned", status = LessonStatus.planned, taskIds = emptyList())
        val withPlanned = pack.copy(lessons = listOf(planned) + pack.lessons)
        assertFalse(planned.id in LessonGating.states(withPlanned, LearnerProgress()))
        assertEquals(first.id, LessonGating.nextLesson(withPlanned, LearnerProgress())?.id)
    }

    @Test
    fun aTouchedLessonIsInProgressAndAFullySolvedOneMastered() {
        val touched = LearnerProgress(taskStats = mapOf(second.taskIds.first() to SkillStats(attempts = 2)))
        assertEquals(LessonState.InProgress, state(touched, second))
        val partial = solved(first).let { it.copy(taskStats = it.taskStats - first.taskIds.last()) }
        assertEquals(LessonState.InProgress, state(partial, first))
        assertEquals(LessonState.Mastered, state(solved(first), first))
    }

    @Test
    fun aLessonFinishedBySkippingIsInProgressNotMastered() {
        val progress = LearnerProgress().finish(first)
        assertEquals(LessonState.InProgress, state(progress, first))
    }

    @Test
    fun aLessonLeftHalfwayWithoutAnAnswerIsInProgressButOneLeftAtTheStartIsNot() {
        assertEquals(LessonState.InProgress, state(LearnerProgress().pauseAt(second, trainer = 2), second))
        assertEquals(LessonState.Available, state(LearnerProgress().pauseAt(second, trainer = 0), second))
    }

    // --- Wohin der Pfeil zeigt ---

    @Test
    fun theFirstLessonLeadsOnAFreshInstall() {
        assertEquals(first.id, next(LearnerProgress()))
    }

    @Test
    fun finishingMovesOnEvenWhenEveryTrainerWasSkipped() {
        assertEquals(second.id, next(LearnerProgress().finish(first)))
    }

    @Test
    fun finishingWithHelpMovesOn() {
        val helped = LearnerProgress(taskStats = first.taskIds.associateWith { SkillStats(attempts = 1, resolves = 1) })
        assertEquals(second.id, next(helped.finish(first)))
    }

    @Test
    fun leavingHalfwayMovesNothing() {
        assertEquals(first.id, next(LearnerProgress().pauseAt(first, trainer = 3)))
        // Auch nicht, wenn im letzten Trainer schon eine Runde gelöst ist.
        val allTouched = LearnerProgress().pauseAt(first, trainer = 0).copy(taskStats = solved(first).taskStats)
        assertEquals(first.id, next(allTouched))
    }

    @Test
    fun aLessonFinishedFurtherAlongHandsOnToTheOneBehindIt() {
        assertEquals(third.id, next(LearnerProgress().finish(second)))
    }

    @Test
    fun replayingAnEarlyLessonPointsAtTheFirstUnfinishedOneBehindIt() {
        assertEquals(third.id, next(LearnerProgress().finish(first, second, first)))
    }

    @Test
    fun behindTheLastLessonTheFirstUnfinishedOneLeads() {
        assertEquals(first.id, next(LearnerProgress().finish(last)))
    }

    @Test
    fun allFinishedOnceEveryLessonReachedItsEnd() {
        val almost = LearnerProgress().finish(*lessons.dropLast(1).toTypedArray())
        assertFalse(LessonGating.allFinished(pack, almost))
        assertEquals(lessons.size - 1, LessonGating.finishedCount(pack, almost))
        val all = almost.finish(last, first)
        assertTrue(LessonGating.allFinished(pack, all))
        // Der Pfad steht dann am letzten Schild, auch nach einer Wiederholung vorn.
        assertEquals(last.id, next(all))
    }

    // --- Spielstände von vor Dezember 2026 (finishedLessonIds == null) ---

    @Test
    fun olderSavesDeriveFinishedLessonsFromTheirTrainers() {
        val old = LearnerProgress(
            taskStats = solved(first).taskStats +
                second.taskIds.associateWith { SkillStats(attempts = 1, resolves = 1) },
        )
        assertEquals(setOf(first.id, second.id), LessonGating.finishedIds(pack, old))
        assertEquals(third.id, next(old))
    }

    @Test
    fun olderSavesKeepTheirFinishedLessonsWhenTheNextOneIsPlayed() {
        val old = solved(first, second).copy(lastFinishedLessonId = second.id)
        assertEquals(setOf(first.id, second.id), old.pauseAt(third, trainer = 1).finishedLessonIds)
        assertEquals(setOf(first.id, second.id, third.id), old.finish(third).finishedLessonIds)
    }

    // --- Lesestellen ---

    @Test
    fun twoPausedLessonsKeepTheirOwnPlace() {
        val progress = LearnerProgress().pauseAt(first, trainer = 2, round = 1).pauseAt(third, trainer = 4)
        assertEquals(2 to 1, LessonGating.pausedSession(pack, progress, first.id)?.let { it.trainerIndex to it.roundIndex })
        assertEquals(4, LessonGating.pausedSession(pack, progress, third.id)?.trainerIndex)
        assertNull(LessonGating.pausedSession(pack, progress, second.id))
        // Nach einem Neustart geht es in der zuletzt offenen weiter.
        assertEquals(third.id, progress.unfinishedSession?.lessonId)
    }

    @Test
    fun aFinishedLessonForgetsItsPlaceAndOnlyItsOwn() {
        val progress = LearnerProgress().pauseAt(first, trainer = 2).pauseAt(third, trainer = 4).finish(third)
        assertNull(LessonGating.pausedSession(pack, progress, third.id))
        assertNull(progress.unfinishedSession)
        assertEquals(2, LessonGating.pausedSession(pack, progress, first.id)?.trainerIndex)
    }

    @Test
    fun aPlaceFromAnotherPackIsIgnoredAndTheOldSingleSnapshotStillCounts() {
        val old = SessionSnapshot(second.id, trainerIndex = 3, packId = pack.manifest.packId, trainerCount = 9)
        assertEquals(3, LessonGating.pausedSession(pack, LearnerProgress(unfinishedSession = old), second.id)?.trainerIndex)
        val foreign = LearnerProgress(unfinishedSession = old.copy(packId = "fibel-v1"))
        assertNull(LessonGating.pausedSession(pack, foreign, second.id))
    }
}
