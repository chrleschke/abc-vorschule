package app.abcvorschule.progress

import app.abcvorschule.content.ContentPack
import app.abcvorschule.content.ContentRepository
import app.abcvorschule.content.Lesson
import app.abcvorschule.content.LessonStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonGatingTest {
    private val pack: ContentPack = ContentRepository.fromClasspath().load()
    private val first = pack.authoredLessons.first()

    private fun mastering(lessonId: String): LearnerProgress {
        val lesson = pack.lesson(lessonId)
        return LearnerProgress(
            taskStats = lesson.taskIds.associateWith { SkillStats(attempts = 1, correct = 1) },
        )
    }

    @Test
    fun firstLessonIsAvailableOnAFreshInstall() {
        assertEquals(
            LessonState.Available,
            LessonGating.stateOf(pack, LearnerProgress(), first.id),
        )
    }

    @Test
    fun plannedLessonsReportPlannedRegardlessOfProgress() {
        // The shipped pack has zero planned lessons at the moment (all 26 are
        // authored) — this business rule still needs coverage independent of the
        // current curriculum state, so it builds its own synthetic planned lesson
        // rather than relying on one existing in the real pack.
        val planned = Lesson(
            id = "l-synthetic-planned",
            index = pack.lessons.size + 1,
            phase = 5,
            title = "Synthetic Planned",
            nodeLabel = "?",
            status = LessonStatus.planned,
        )
        val syntheticPack = pack.copy(lessons = pack.lessons + planned)
        assertEquals(
            LessonState.Planned,
            LessonGating.stateOf(syntheticPack, mastering(first.id), planned.id),
        )
        assertFalse(LessonGating.isPlayable(LessonState.Planned))
    }

    @Test
    fun touchedButUnfinishedLessonIsInProgress() {
        val progress = LearnerProgress(
            taskStats = mapOf(
                pack.tasksOf(first).first().id to SkillStats(attempts = 2, correct = 0),
            ),
        )
        assertEquals(LessonState.InProgress, LessonGating.stateOf(pack, progress, first.id))
    }

    @Test
    fun lessonIsMasteredOnlyWhenEveryTrainerWasSolvedOnce() {
        val partial = LearnerProgress(
            taskStats = first.taskIds.dropLast(1)
                .associateWith { SkillStats(attempts = 1, correct = 1) },
        )
        assertEquals(LessonState.InProgress, LessonGating.stateOf(pack, partial, first.id))
        assertEquals(LessonState.Mastered, LessonGating.stateOf(pack, mastering(first.id), first.id))
    }

    @Test
    fun nextAuthoredLessonUnlocksOnlyAfterThePreviousIsMastered() {
        val second = pack.authoredLessons.getOrNull(1) ?: return
        assertEquals(
            LessonState.Locked,
            LessonGating.stateOf(pack, LearnerProgress(), second.id),
        )
        assertEquals(
            LessonState.Available,
            LessonGating.stateOf(pack, mastering(first.id), second.id),
        )
    }

    @Test
    fun masteredLessonStaysPlayableForReview() {
        assertTrue(LessonGating.isPlayable(LessonState.Mastered))
        assertTrue(LessonGating.isPlayable(LessonState.Available))
        assertTrue(LessonGating.isPlayable(LessonState.InProgress))
        assertFalse(LessonGating.isPlayable(LessonState.Locked))
    }

    @Test
    fun unlockAllOpensLockedLessonsButNeverPlannedOnes() {
        assertTrue(LessonGating.isPlayable(LessonState.Locked, unlockAll = true))
        // A planned lesson has no taskIds, so opening it would run into an empty
        // trainer list — the parent switch lifts the progress gate, not missing content.
        assertFalse(LessonGating.isPlayable(LessonState.Planned, unlockAll = true))
        assertFalse(LessonGating.isPlayable(LessonState.Locked))
    }

    @Test
    fun statesKeepReportingLockedWhileUnlockAllIsSet() {
        // The dimmed sign look hangs off LessonState, so the override must not
        // rewrite Locked into Available — only the padlock disappears. This holds
        // for a lesson the child has *not* touched; see
        // [progressOutranksTheOrderLockSoAnOutOfOrderLessonStopsLookingLocked].
        val second = pack.authoredLessons.getOrNull(1) ?: return
        val states = LessonGating.states(pack, LearnerProgress(unlockAllLessons = true))
        assertEquals(LessonState.Locked, states[second.id])
    }

    @Test
    fun progressOutranksTheOrderLockSoAnOutOfOrderLessonStopsLookingLocked() {
        // With "Reihenfolge frei wählbar" the child can finish a lesson whose
        // predecessor is untouched. Its own progress is the stronger fact: a
        // completed lesson must report Mastered, or its sign stays dimmed and
        // padlocked-looking forever.
        val second = pack.authoredLessons.getOrNull(1) ?: return
        val progress = mastering(second.id).copy(unlockAllLessons = true)
        val states = LessonGating.states(pack, progress)
        assertEquals(LessonState.Mastered, states[second.id])
        assertEquals(LessonState.Available, states[first.id])
    }

    @Test
    fun aTouchedButLockedLessonReportsInProgress() {
        val second = pack.authoredLessons.getOrNull(1) ?: return
        val progress = LearnerProgress(
            unlockAllLessons = true,
            taskStats = mapOf(
                pack.tasksOf(second).first().id to SkillStats(attempts = 1, correct = 0),
            ),
        )
        assertEquals(LessonState.InProgress, LessonGating.states(pack, progress)[second.id])
    }

    @Test
    fun masteringOutOfOrderUnlocksTheFollowingLesson() {
        // Consequence of progress outranking the lock, and the intended one: the
        // child finished this sign, so the next sign opens — even if the parent
        // switch is turned off again afterwards.
        val second = pack.authoredLessons.getOrNull(1) ?: return
        val third = pack.authoredLessons.getOrNull(2) ?: return
        val states = LessonGating.states(pack, mastering(second.id))
        assertEquals(LessonState.Available, states[third.id])
    }

    @Test
    fun highlightStaysOnTheLinearFrontierWhenALaterLessonWasFinished() {
        // The "you are here" marker follows the Fibel order, not the out-of-order
        // detour: the first unmastered authored lesson stays the anchor.
        val second = pack.authoredLessons.getOrNull(1) ?: return
        val progress = mastering(second.id).copy(unlockAllLessons = true)
        assertEquals(first.id, LessonGating.nextPlayable(pack, progress)?.id)
    }

    @Test
    fun nextPlayableIgnoresUnlockAll() {
        // The pulsing sign stays the "you are here" anchor: it follows real progress,
        // not the override.
        val progress = mastering(first.id)
        assertEquals(
            LessonGating.nextPlayable(pack, progress)?.id,
            LessonGating.nextPlayable(pack, progress.copy(unlockAllLessons = true))?.id,
        )
    }

    @Test
    fun nextPlayableIsTheFirstUnmasteredAuthoredLesson() {
        assertEquals(first.id, LessonGating.nextPlayable(pack, LearnerProgress())?.id)
        val second = pack.authoredLessons.getOrNull(1)
        if (second != null) {
            assertEquals(second.id, LessonGating.nextPlayable(pack, mastering(first.id))?.id)
        }
    }

    @Test
    fun aLessonFinishedWithHelpHandsTheHighlightOn() {
        // Durchgespielt mit „Zeig mir" bleibt das Schild „angefangen" — der Pfad
        // darf deshalb trotzdem nicht dort stehen bleiben, sonst tippt das Kind die
        // gerade beendete Lektion gleich noch einmal an.
        val second = pack.authoredLessons.getOrNull(1) ?: return
        val playable = pack.tasksOf(pack.lesson(first.id)).map { it.id }
        val progress = LearnerProgress(
            taskStats = playable.associateWith { SkillStats(attempts = 1, resolves = 1) },
        )
        assertEquals(second.id, LessonGating.nextPlayable(pack, progress)?.id)
    }

    @Test
    fun afterAFinishedLessonTheHighlightMovesToTheOneAfterIt() {
        // Hin- und Herspringen: zuletzt beendet wurde die zweite Lektion außer der
        // Reihe, also zeigt der Pfad auf die dritte — nicht zurück auf die erste.
        val second = pack.authoredLessons.getOrNull(1) ?: return
        val third = pack.authoredLessons.getOrNull(2) ?: return
        val progress = mastering(second.id).copy(unlockAllLessons = true, lastFinishedLessonId = second.id)
        assertEquals(third.id, LessonGating.nextPlayable(pack, progress)?.id)
    }

    @Test
    fun replayingAnEarlyLessonPointsAtTheFirstOpenOneAfterIt() {
        val second = pack.authoredLessons.getOrNull(1) ?: return
        val third = pack.authoredLessons.getOrNull(2) ?: return
        val progress = LearnerProgress(
            taskStats = (pack.lesson(first.id).taskIds + pack.lesson(second.id).taskIds)
                .associateWith { SkillStats(attempts = 1, correct = 1) },
            lastFinishedLessonId = first.id,
        )
        assertEquals(third.id, LessonGating.nextPlayable(pack, progress)?.id)
    }

    @Test
    fun withNothingOpenAfterTheFinishedLessonTheFirstOpenOneLeads() {
        val last = pack.authoredLessons.last()
        val progress = mastering(last.id).copy(unlockAllLessons = true, lastFinishedLessonId = last.id)
        assertEquals(first.id, LessonGating.nextPlayable(pack, progress)?.id)
    }

    @Test
    fun allFinishedOnlyOnceNoLessonIsOpen() {
        assertFalse(LessonGating.allFinished(pack, LearnerProgress()))
        assertFalse(LessonGating.allFinished(pack, mastering(first.id)))
        val everything = LearnerProgress(
            taskStats = pack.authoredLessons.flatMap { it.taskIds }
                .associateWith { SkillStats(attempts = 1, correct = 1) },
        )
        assertTrue(LessonGating.allFinished(pack, everything))
        // Der Pfad steht dann auf dem letzten Schild — auch nach einer Wiederholung vorn.
        val last = pack.authoredLessons.last()
        assertEquals(last.id, LessonGating.nextPlayable(pack, everything.copy(lastFinishedLessonId = first.id))?.id)
        assertTrue(LessonGating.allFinished(pack, everything.copy(lastFinishedLessonId = first.id)))
    }

    @Test
    fun statesCoverEveryLesson() {
        val states = LessonGating.states(pack, LearnerProgress())
        assertEquals(pack.lessons.size, states.size)
    }

    @Test
    fun aResolvedTrainerStillOpensTheNextLesson() {
        // Der Fall, der den Pfad früher stillgelegt hat: 183 der 226 spielbaren
        // Trainer haben genau eine Runde, ein „Zeig mir" dort ließ `correct` für
        // immer auf 0 — die Lektion lief samt Feier zu Ende, die nächste blieb zu.
        val lesson = pack.lesson(first.id)
        val playable = pack.tasksOf(lesson).map { it.id }
        val progress = LearnerProgress(
            taskStats = playable.mapIndexed { i, id ->
                id to if (i == 0) {
                    SkillStats(attempts = 1, resolves = 1)
                } else {
                    SkillStats(attempts = 1, correct = 1)
                }
            }.toMap(),
        )
        val second = pack.authoredLessons[1]
        assertEquals(LessonState.Available, LessonGating.stateOf(pack, progress, second.id))
        // Sichtbar bleibt der Unterschied trotzdem: allein gelöst ist etwas anderes.
        assertEquals(LessonState.InProgress, LessonGating.stateOf(pack, progress, first.id))
        assertTrue(LessonGating.isCompleted(pack, lesson, progress))
        assertFalse(LessonGating.isMastered(pack, lesson, progress))
    }

    @Test
    fun anUnfinishedTrainerStillLocksTheNextLesson() {
        // Die Gegenprobe: nur angefasst, aber weder gelöst noch aufgelöst, hält die
        // Kette weiterhin auf — sonst wäre „durchgespielt" bedeutungslos.
        val lesson = pack.lesson(first.id)
        val playable = pack.tasksOf(lesson).map { it.id }
        val progress = LearnerProgress(
            taskStats = playable.mapIndexed { i, id ->
                id to if (i == 0) SkillStats(attempts = 3) else SkillStats(attempts = 1, correct = 1)
            }.toMap(),
        )
        val second = pack.authoredLessons[1]
        assertEquals(LessonState.Locked, LessonGating.stateOf(pack, progress, second.id))
    }
}
