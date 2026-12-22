package app.abcvorschule.ui.exercise

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.abcvorschule.content.ContentRepository
import app.abcvorschule.content.SentenceOrderSpec
import app.abcvorschule.content.WordBuildRound
import app.abcvorschule.content.WordBuildSpec
import app.abcvorschule.progress.ScaffoldLevel
import app.abcvorschule.ui.theme.AbcTheme
import app.abcvorschule.ui.world.LocalChromeColors
import app.abcvorschule.ui.world.TrainerWorld
import app.abcvorschule.ui.world.WorldBackground
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Der gemeldete Sprung: beim Fertigwerden wechselte die Rahmenreihe zu einer kleineren
 * Textzeile. Gemessen wird Bild für Bild am gerenderten Pixel, nicht an den Layout-Bounds:
 * die Fläche des Worts (helle Pixel in der Bildschirmmitte) darf zwischen zwei Bildern nur
 * ein kleines Stück wandern. Nebenbei Filmstreifen nach `files/wordcomplete/`.
 */
@RunWith(AndroidJUnit4::class)
class WordCompleteMorphTest {
    @get:Rule
    val rule = createComposeRule()

    private data class Screen(val width: Int, val height: Int, val fontScale: Float) {
        val name get() = "${width}x$height-fs$fontScale"
    }

    private val screens = listOf(Screen(411, 914, 1f), Screen(360, 640, 1.3f))

    private val pack = ContentRepository
        .fromContext(InstrumentationRegistry.getInstrumentation().targetContext).load()

    /** Kurz, lang mit umbrechendem Tray, viele Einzelbuchstaben. */
    private val words = listOf("Mama", "Taschenlampe", "Wolke")

    private fun roundOf(display: String): WordBuildRound =
        pack.tasks.values.filterIsInstance<WordBuildSpec>().flatMap { it.rounds }
            .first { r -> r.blocks.joinToString("") { it.display } == display }

    private var screen by mutableStateOf(screens.first())
    private var round by mutableStateOf(roundOf(words.first()))
    private var speech = CompletableDeferred<Unit>()
    private var attempt by mutableStateOf(0)

    private fun show(world: TrainerWorld, content: @Composable () -> Unit) {
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, screen.fontScale),
                LocalChromeColors provides world.chrome,
            ) {
                AbcTheme {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.requiredSize(screen.width.dp, screen.height.dp).testTag("shot")) {
                            WorldBackground(world, Modifier.fillMaxSize())
                            Box(Modifier.padding(top = 148.dp, bottom = 8.dp).padding(horizontal = 20.dp)) {
                                key(attempt) { content() }
                            }
                        }
                    }
                }
            }
        }
    }

    private val jumps = mutableListOf<String>()

    /** Dreht [frames] Bilder weiter und notiert jeden Sprung der Fläche in Höhe von [tag]. */
    private fun film(name: String, tag: String, frames: Int, act: () -> Unit) {
        rule.mainClock.autoAdvance = false
        val slot = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        // captureToImage ist auf den sichtbaren Teil beschnitten, daher relativ.
        val shot = rule.onNodeWithTag("shot").fetchSemanticsNode().boundsInRoot
        val probe = slot.center.y - shot.top + slot.height * 0.4f
        act()
        var last = plate(probe)
        save("$name-${screen.name}-000", capture())
        repeat(frames) { frame ->
            rule.mainClock.advanceTimeByFrame()
            val at = (frame + 1) * 16
            val bitmap = capture()
            val now = plate(probe, bitmap)
            save("$name-${screen.name}-%03d".format(at), bitmap)
            val step = maxOf(abs(now.first - last.first), abs(now.second - last.second)) / rule.density.density
            println("PLATE $name ${screen.name} t=$at ${now.first}..${now.second} step=$step")
            if (step > MAX_STEP_DP) jumps += "$name ${screen.name} t=$at: ${step}dp"
            last = now
        }
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun theFinishedWordGrowsOutOfTheFramesWithoutAJump() {
        show(TrainerWorld.Workshop) {
            WordBuildTrainer(
                round = round, roundIndex = 0, pack = pack, target = pack.atom(round.targetAtomId),
                scaffoldFor = { ScaffoldLevel.Advanced }, ttsAvailable = true, speaking = false,
                onSpeakPrompt = {}, onSpeak = {}, onSpeakAndAwait = { speech.await() },
                onResult = { _, _, _ -> },
            )
        }
        words.forEach { word ->
            screens.forEach { s ->
                speech = CompletableDeferred()
                rule.runOnUiThread { screen = s; round = roundOf(word); attempt++ }
                rule.waitForIdle()
                round.blocks.forEachIndexed { index, block -> place("block_${block.display}", "frame_$index") }
                film(word, "frame_0", frames = 32) { speech.complete(Unit) }
            }
        }
        assertTrue("Sprünge: $jumps", jumps.isEmpty())
    }

    /** Ein Wort, ein mittlerer und der längste Satz des Packs. */
    @Test
    fun theFinishedSentenceGrowsOutOfThePegsWithoutAJump() {
        val rounds = listOf("l02-t9", "l34-s1", "l27-s1").associateWith {
            (pack.tasks.getValue(it) as SentenceOrderSpec).rounds.first()
        }
        var id by mutableStateOf("l02-t9")
        show(TrainerWorld.Garden) {
            val current = rounds.getValue(id)
            val sentence = pack.sentence(current.sentenceId)
            SentenceOrderTrainer(
                round = current, roundIndex = 0, words = pack.sentenceWords(sentence), atomIds = sentence.atomIds,
                illustrationEmoji = current.illustrationAtomId?.let { pack.atom(it).emoji },
                scaffoldFor = { ScaffoldLevel.Advanced }, ttsAvailable = true, speaking = false,
                onSpeakPrompt = {}, onSpeak = {}, onResult = { _, _, _ -> },
            )
        }
        rounds.forEach { (task, current) ->
            screens.forEach { s ->
                rule.runOnUiThread { screen = s; id = task; attempt++ }
                rule.waitForIdle()
                val sentence = pack.sentenceWords(pack.sentence(current.sentenceId))
                sentence.dropLast(1).forEachIndexed { index, word -> place("card_$word", "peg_$index") }
                film(task, "peg_0", frames = 60) {
                    place("card_${sentence.last()}", "peg_${sentence.lastIndex}", settle = false)
                    // Die letzte Karte hängt; gemessen wird, was danach passiert.
                    repeat(3) { rule.mainClock.advanceTimeByFrame() }
                }
                rule.onNodeWithTag("completed_sentence").assertExists()
            }
        }
        assertTrue("Sprünge: $jumps", jumps.isEmpty())
    }

    private fun place(tile: String, slot: String, settle: Boolean = true) {
        rule.onAllNodesWithTagFirst(tile).performClick()
        if (!settle) rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithTag(slot).performClick()
        if (settle) rule.waitForIdle()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTagFirst(tag: String) =
        onAllNodes(androidx.compose.ui.test.hasTestTag(tag))[0]

    private fun capture(): Bitmap =
        rule.onNodeWithTag("shot").captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)

    /** Linker und rechter Rand der hellen Fläche in der Zeile [y]. */
    private fun plate(y: Float, bitmap: Bitmap = capture()): Pair<Int, Int> {
        val row = IntArray(bitmap.width)
        bitmap.getPixels(row, 0, bitmap.width, 0, y.toInt(), bitmap.width, 1)
        fun light(c: Int) = (c shr 16 and 255) > 215 && (c shr 8 and 255) > 205 && (c and 255) > 180
        return row.indexOfFirst(::light) to row.indexOfLast(::light)
    }

    private fun save(name: String, bitmap: Bitmap) {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "wordcomplete")
            .apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private companion object {
        /** Größter Schritt einer Kante je 16-ms-Bild. */
        const val MAX_STEP_DP = 10f
    }
}
