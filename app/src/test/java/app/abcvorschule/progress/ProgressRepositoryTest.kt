package app.abcvorschule.progress

import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressRepositoryTest {

    /** Same key ProgressRepository uses internally — a separate factory call still
     * matches on lookup since Preferences.Key equality is name-based. */
    private val rawKey = stringPreferencesKey("learner_progress_v1")

    @Test
    fun fullProgressRoundTripsThroughUpdateAndCurrent() = runTest {
        val repository = ProgressRepository(FakePreferencesDataStore())
        val snapshot = SessionSnapshot(
            lessonId = "lesson_2",
            trainerIndex = 3,
            roundIndex = 1,
            pointsEarned = 4,
            packId = "pack_v1",
        )
        repository.update {
            LearnerProgress(
                parentMode = ParentMode.Advanced,
                points = 42,
                atomStats = mapOf(
                    "a" to SkillStats(attempts = 5, correct = 4, resolves = 1, consecutiveCorrect = 2),
                ),
                mathStats = mapOf(
                    "1+1" to SkillStats(attempts = 3, correct = 3, autoScaffold = ScaffoldLevel.Advanced),
                ),
                taskStats = mapOf(
                    "task_1" to SkillStats(attempts = 6, correct = 6),
                ),
                unfinishedSession = snapshot,
                pausedSessions = mapOf("lesson_2" to snapshot),
                finishedLessonIds = setOf("lesson_1"),
            )
        }

        val loaded = repository.current()
        assertEquals(ParentMode.Advanced, loaded.parentMode)
        assertEquals(42, loaded.points)
        assertEquals(
            SkillStats(attempts = 5, correct = 4, resolves = 1, consecutiveCorrect = 2),
            loaded.atomStats["a"],
        )
        assertEquals(
            SkillStats(attempts = 3, correct = 3, autoScaffold = ScaffoldLevel.Advanced),
            loaded.mathStats["1+1"],
        )
        assertEquals(SkillStats(attempts = 6, correct = 6), loaded.taskStats["task_1"])
        assertEquals(snapshot, loaded.unfinishedSession)
        assertEquals(mapOf("lesson_2" to snapshot), loaded.pausedSessions)
        assertEquals(setOf("lesson_1"), loaded.finishedLessonIds)
    }

    @Test
    fun unknownJsonKeyStillDecodes() = runTest {
        // A future app version may add a field this build doesn't know about yet;
        // ignoreUnknownKeys must let a downgrade still read the rest of the payload.
        val payload = """
            {"parentMode":"Beginner","points":7,"atomStats":{},"mathStats":{},
             "taskStats":{},"unfinishedSession":null,"futureField":"???"}
        """.trimIndent()
        val repository = ProgressRepository(FakePreferencesDataStore(preferencesOf(rawKey to payload)))

        val loaded = repository.current()
        assertEquals(ParentMode.Beginner, loaded.parentMode)
        assertEquals(7, loaded.points)
    }

    @Test
    fun corruptPayloadYieldsDefaultsInsteadOfThrowing() = runTest {
        val repository = ProgressRepository(
            FakePreferencesDataStore(preferencesOf(rawKey to "not valid json at all {{{")),
        )

        val loaded = repository.current()
        assertEquals(LearnerProgress(), loaded)
    }

    @Test
    fun setParentModePersists() = runTest {
        val repository = ProgressRepository(FakePreferencesDataStore())

        repository.setParentMode(ParentMode.Beginner)

        assertEquals(ParentMode.Beginner, repository.current().parentMode)
    }

    @Test
    fun aSaveFromBeforeTheLocksWereRemovedLoadsWithoutLoss() = runTest {
        // Echte Form eines Spielstands bis Version 1.2.1, samt der Eltern-Option
        // „Reihenfolge frei wählbar", die es nicht mehr gibt.
        val payload = """
            {"parentMode":"Advanced","unlockAllLessons":true,"points":31,
             "atomStats":{"letter-m":{"attempts":4,"correct":3}},"mathStats":{},
             "taskStats":{"l01-trace-m":{"attempts":1,"correct":1}},
             "unfinishedSession":{"lessonId":"l05","trainerIndex":4,"roundIndex":1,
              "pointsEarned":0,"packId":"fibel-v4","trainerCount":9},
             "lastFinishedLessonId":"l04"}
        """.trimIndent()
        val repository = ProgressRepository(FakePreferencesDataStore(preferencesOf(rawKey to payload)))

        val loaded = repository.current()
        assertEquals(ParentMode.Advanced, loaded.parentMode)
        assertEquals(31, loaded.points)
        assertEquals(SkillStats(attempts = 4, correct = 3), loaded.atomStats["letter-m"])
        assertEquals(1, loaded.taskStats["l01-trace-m"]?.correct)
        assertEquals("l05", loaded.unfinishedSession?.lessonId)
        assertEquals("l04", loaded.lastFinishedLessonId)
        assertNull(loaded.finishedLessonIds)
    }

    @Test
    fun defaultProgressHasNoUnfinishedSession() = runTest {
        val repository = ProgressRepository(FakePreferencesDataStore())
        assertTrue(repository.current().atomStats.isEmpty())
        assertNull(repository.current().unfinishedSession)
    }
}
