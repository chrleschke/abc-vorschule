package app.abcvorschule.ui.shell

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.abcvorschule.content.ContentRepository
import app.abcvorschule.content.SentenceOrderRound
import app.abcvorschule.content.SyllableMergeRound
import app.abcvorschule.content.TrainerRound
import app.abcvorschule.content.WordBuildRound
import app.abcvorschule.content.rounds
import app.abcvorschule.progress.ProgressRepository
import app.abcvorschule.session.SessionViewModel
import app.abcvorschule.session.SuccessPhase
import app.abcvorschule.ui.theme.AbcTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * „während der sprache kann ich die buchstaben nicht ziehen": durch die echte [TaskShell],
 * mit einer Ansage, die erst endet, wenn der Test es sagt. Der Spielstand liegt nur im
 * Speicher, der des Geräts bleibt unberührt.
 */
@RunWith(AndroidJUnit4::class)
class BuildDuringPromptTest {
    @get:Rule
    val rule = createComposeRule()

    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(data.value).also { new -> data.update { new } }
    }

    private val content =
        ContentRepository.fromContext(InstrumentationRegistry.getInstrumentation().targetContext)
    private val pack = content.load()

    /** Alles, was nach der Ansage auf dem Hauptkanal gesprochen wurde. */
    private val spoken = mutableListOf<String>()
    private var prompt = CompletableDeferred<Unit>()
    private var promptRunning = false
    private lateinit var vm: SessionViewModel

    private fun say(text: String) {
        assertTrue("„$text\" redet in die laufende Ansage", !promptRunning)
        spoken += text
    }

    private inline fun <reified T : TrainerRound> openRound() {
        vm = SessionViewModel(content, ProgressRepository(MemoryStore()))
        rule.setContent {
            val state by vm.ui.collectAsState()
            AbcTheme {
                TaskShell(
                    state = state, pack = vm.contentPack(), viewModel = vm,
                    ttsAvailable = true, speaking = false,
                    onSpeak = ::say, onSpeakFeedback = {}, onSpeakCounting = {},
                    onSpeakAndAwait = ::say,
                    onSpeakPromptSequence = { parts -> parts.forEach(::say) },
                    onSpeakIntroSequence = { parts, done ->
                        // Nur die Runde im Test hat eine Ansage, die hängen bleibt.
                        if (vm.ui.value.currentRound is T) {
                            promptRunning = true
                            try { prompt.await() } finally { promptRunning = false }
                        }
                        parts.indices.forEach(done)
                    },
                    onStopSpeak = {},
                )
            }
        }
        rule.waitUntil(10_000) { vm.ui.value.ready }
        val lesson = pack.authoredLessons.first { l ->
            l.taskIds.any { id -> pack.tasks.getValue(id).rounds.first() is T }
        }
        vm.openLesson(lesson.id)
        rule.waitUntil(10_000) { vm.ui.value.trainers.isNotEmpty() }
        rule.runOnUiThread { while (vm.ui.value.currentRound !is T) vm.goNextRound() }
        rule.waitForIdle()
        assertTrue("Die Ansage läuft nicht", promptRunning)
    }

    private fun node(tag: String): SemanticsNode =
        rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().first()

    private fun drag(tag: String, onto: String) {
        val delta: Offset = node(onto).boundsInRoot.center - node(tag).boundsInRoot.center
        rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true)[0].performTouchInput {
            down(center)
            repeat(10) { moveBy(delta / 10f) }
            up()
        }
        rule.waitForIdle()
    }

    private fun finishPrompt() {
        prompt.complete(Unit)
        rule.waitForIdle()
    }

    @Test
    fun aBlockLandsDuringThePromptAndSpeaksAfterIt() {
        openRound<WordBuildRound>()
        val round = vm.ui.value.currentRound as WordBuildRound
        val tray = rule.onAllNodes(hasTestTag("block_${round.blocks[0].display}")).fetchSemanticsNodes().size
        drag("block_${round.blocks[0].display}", "frame_0")

        assertEquals(
            "Die Kachel hat nicht eingerastet", tray - 1,
            rule.onAllNodes(hasTestTag("block_${round.blocks[0].display}")).fetchSemanticsNodes().size,
        )
        assertEquals(emptyList<String>(), spoken)
        finishPrompt()
        assertEquals("Das Echo kommt genau einmal nach", 1, spoken.size)
    }

    @Test
    fun aWholeWordBuiltDuringThePromptIsPraisedOnceAfterIt() {
        openRound<WordBuildRound>()
        val round = vm.ui.value.currentRound as WordBuildRound
        val points = vm.ui.value.points
        rule.mainClock.autoAdvance = true
        round.blocks.forEachIndexed { index, block -> drag("block_${block.display}", "frame_$index") }
        assertEquals(emptyList<String>(), spoken)
        assertEquals(SuccessPhase.Idle, vm.ui.value.successPhase)

        prompt.complete(Unit)
        rule.waitUntil(5_000) { spoken.size >= 2 && vm.ui.value.points > points }
        rule.waitForIdle()
        // Letzter Baustein, dann das Wort; sonst nichts, und der Punkt nur einmal.
        assertEquals(2, spoken.size)
        assertEquals(points + 1, vm.ui.value.points)
    }

    @Test
    fun aMissDuringThePromptKeepsItsHintUntilThePromptIsOver() {
        openRound<WordBuildRound>()
        val round = vm.ui.value.currentRound as WordBuildRound
        val wrong = (round.blocks + round.distractors).first { it.display != round.blocks[0].display }.display
        drag("block_$wrong", "frame_0")
        assertEquals(emptyList<String>(), spoken)
        rule.waitUntil(5_000) { vm.ui.value.speakCue == null }
        rule.waitForIdle()
        finishPrompt()
        assertEquals(listOf("Probiere eine andere Antwort"), spoken)
    }

    @Test
    fun aSentenceCardHangsDuringThePrompt() {
        openRound<SentenceOrderRound>()
        val round = vm.ui.value.currentRound as SentenceOrderRound
        val words = pack.sentenceWords(pack.sentence(round.sentenceId))
        drag("card_${words[0]}", "peg_0")
        assertEquals(emptyList<String>(), spoken)
        prompt.complete(Unit)
        rule.waitUntil(5_000) { spoken.isNotEmpty() }
    }

    @Test
    fun syllablesMergeDuringThePrompt() {
        openRound<SyllableMergeRound>()
        drag("merge_left", "merge_right")
        rule.onNodeWithTag("merge_result").assertExists()
        assertEquals(emptyList<String>(), spoken)
        prompt.complete(Unit)
        rule.waitUntil(5_000) { spoken.isNotEmpty() }
        rule.waitForIdle()
        assertEquals("Nur die Silbe, kein nachgeholtes Echo", 1, spoken.size)
    }

    /** Leaves the round while an echo waits: it must not be spoken into the next one. */
    @Test
    fun aWaitingEchoDiesWithItsRound() {
        openRound<WordBuildRound>()
        val round = vm.ui.value.currentRound as WordBuildRound
        rule.onAllNodes(hasTestTag("block_${round.blocks[0].display}"))[0].performClick()
        prompt = CompletableDeferred()
        rule.runOnUiThread { vm.goPreviousRound() }
        rule.waitForIdle()
        assertEquals(emptyList<String>(), spoken)
    }
}
