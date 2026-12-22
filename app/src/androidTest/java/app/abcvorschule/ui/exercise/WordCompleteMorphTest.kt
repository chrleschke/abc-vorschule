package app.abcvorschule.ui.exercise

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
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

    @Test
    fun theFinishedWordGrowsOutOfTheFramesWithoutAJump() {
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, screen.fontScale),
                LocalChromeColors provides TrainerWorld.Workshop.chrome,
            ) {
                AbcTheme {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.requiredSize(screen.width.dp, screen.height.dp).testTag("shot")) {
                            WorldBackground(TrainerWorld.Workshop, Modifier.fillMaxSize())
                            Box(Modifier.padding(top = 148.dp, bottom = 8.dp).padding(horizontal = 20.dp)) {
                                key(attempt) {
                                    WordBuildTrainer(
                                        round = round, roundIndex = 0, pack = pack,
                                        target = pack.atom(round.targetAtomId),
                                        scaffoldFor = { ScaffoldLevel.Advanced }, ttsAvailable = true,
                                        speaking = false, onSpeakPrompt = {}, onSpeak = {},
                                        onSpeakAndAwait = { speech.await() }, onResult = { _, _, _ -> },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        val jumps = mutableListOf<String>()
        words.forEach { word ->
            screens.forEach { s ->
                rule.mainClock.autoAdvance = true
                speech = CompletableDeferred()
                rule.runOnUiThread { screen = s; round = roundOf(word); attempt++ }
                rule.waitForIdle()
                round.blocks.forEachIndexed { index, block ->
                    rule.onNodeWithTag("word_tray", useUnmergedTree = true).assertExists()
                    rule.onAllNodesWithTagFirst("block_${block.display}").performClick()
                    rule.onNodeWithTag("frame_$index").performClick()
                    rule.waitForIdle()
                }
                rule.mainClock.autoAdvance = false
                val y = rule.onNodeWithTag("frame_0", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                // captureToImage ist auf den sichtbaren Teil beschnitten, daher relativ.
                val shot = rule.onNodeWithTag("shot").fetchSemanticsNode().boundsInRoot
                val probe = y.center.y - shot.top + y.height * 0.4f
                var last = plate(probe)
                save("$word-${s.name}-000", capture())
                speech.complete(Unit)
                var at = 0
                repeat(FRAMES) {
                    rule.mainClock.advanceTimeByFrame()
                    at += 16
                    val bitmap = capture()
                    val now = plate(probe, bitmap)
                    save("$word-${s.name}-%03d".format(at), bitmap)
                    val step = maxOf(abs(now.first - last.first), abs(now.second - last.second)) / rule.density.density
                    println("PLATE $word ${s.name} t=$at ${now.first}..${now.second} step=$step")
                    if (step > MAX_STEP_DP) jumps += "$word ${s.name} t=$at: ${step}dp"
                    last = now
                }
            }
        }
        assertTrue("Sprünge: $jumps", jumps.isEmpty())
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
        const val FRAMES = 32

        /** Größter Schritt einer Kante je 16-ms-Bild. */
        const val MAX_STEP_DP = 10f
    }
}
