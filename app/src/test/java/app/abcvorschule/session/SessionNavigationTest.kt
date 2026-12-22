package app.abcvorschule.session

import app.abcvorschule.content.ContentRepository
import app.abcvorschule.progress.FakePreferencesDataStore
import app.abcvorschule.progress.LessonState
import app.abcvorschule.progress.ProgressRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Der Weg des Kindes über Pfad, Lektion und Neustart, durch das echte ViewModel. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionNavigationTest {
    private val content = ContentRepository.fromClasspath()
    private val lessons = content.load().authoredLessons
    private val store = FakePreferencesDataStore()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Ein App-Start auf demselben Spielstand. */
    private fun launchApp() = SessionViewModel(content, ProgressRepository(store)).also { vm ->
        runBlocking { vm.ui.first { it.ready } }
    }

    private fun SessionViewModel.place() = ui.value.let { Triple(it.lessonId, it.trainerIndex, it.roundIndex) }

    private fun SessionViewModel.skipToLastRound() {
        while (ui.value.canGoNext) goNextRound()
    }

    /** Beendet die laufende Lektion: alles überspringen, die letzte Runde auflösen. */
    private fun SessionViewModel.skipToTheEnd() {
        skipToLastRound()
        submitRoundResult(correct = false, resolved = true, atomIds = emptyList())
        onRevealFinished()
        assertEquals(AppScreen.RewardSummary, ui.value.screen)
        continueAfterSummary()
    }

    @Test
    fun aSkippedThroughLessonCelebratesAndHandsOnToTheNext() {
        val vm = launchApp()
        vm.openLesson(lessons[0].id)
        vm.skipToTheEnd()
        assertEquals(AppScreen.Path, vm.ui.value.screen)
        assertTrue(vm.ui.value.pathAdvanceFinished)
        assertEquals(lessons[1].id, vm.highlightedLessonId())
        assertEquals(LessonState.InProgress, vm.lessonStates()[lessons[0].id])
        assertEquals(1, vm.finishedLessonCount())
    }

    @Test
    fun anyLessonOpensOnAFreshInstall() {
        val vm = launchApp()
        vm.openLesson(lessons.last().id)
        assertEquals(Triple(lessons.last().id, 0, 0), vm.place())
    }

    @Test
    fun aLessonLeftHalfwayReopensWhereItWasLeft() {
        val vm = launchApp()
        vm.openLesson(lessons[0].id)
        repeat(3) { vm.goNextRound() }
        val left = vm.place()
        vm.exitLesson()
        assertFalse(vm.ui.value.pathAdvanceFinished)
        assertEquals(lessons[0].id, vm.highlightedLessonId())

        // Dazwischen eine zweite Lektion anfangen: die erste behält ihre Stelle.
        vm.openLesson(lessons[4].id)
        repeat(2) { vm.goNextRound() }
        val other = vm.place()
        vm.exitLesson()

        vm.openLesson(lessons[0].id)
        assertEquals(left, vm.place())
        vm.exitLesson()
        vm.openLesson(lessons[4].id)
        assertEquals(other, vm.place())
    }

    @Test
    fun aRestartContinuesTheOpenLessonAndKeepsTheOthers() {
        val vm = launchApp()
        vm.openLesson(lessons[0].id)
        repeat(2) { vm.goNextRound() }
        val paused = vm.place()
        vm.exitLesson()
        vm.openLesson(lessons[2].id)
        repeat(4) { vm.goNextRound() }
        val open = vm.place()

        val restarted = launchApp()
        assertEquals(open, restarted.place())
        restarted.exitLesson()
        restarted.openLesson(lessons[0].id)
        assertEquals(paused, restarted.place())
    }

    @Test
    fun aFinishedLessonStartsFromTheTop() {
        val vm = launchApp()
        vm.openLesson(lessons[0].id)
        vm.skipToTheEnd()
        vm.openLesson(lessons[0].id)
        assertEquals(Triple(lessons[0].id, 0, 0), vm.place())
    }
}
