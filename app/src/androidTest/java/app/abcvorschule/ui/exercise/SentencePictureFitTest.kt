package app.abcvorschule.ui.exercise

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.abcvorschule.content.ContentRepository
import app.abcvorschule.content.SentencePictureRound
import app.abcvorschule.content.SentencePictureSpec
import app.abcvorschule.ui.theme.AbcDimens
import app.abcvorschule.ui.theme.AbcTheme
import app.abcvorschule.ui.world.LocalChromeColors
import app.abcvorschule.ui.world.TrainerWorld
import app.abcvorschule.ui.world.WorldBackground
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Passt der Satz-Versteher auf den Bildschirm? Gemessen wird echt, mit der ausgelieferten
 * Emoji-Schrift, für **alle** Runden des Packs: die Emoji-Reihe steht vollständig
 * innerhalb des Holzrahmens der Karte, und der Bildrahmen im Buch behält seine
 * Mindesthöhe. Dazu Standbilder nach `files/worldshots/` (Abholen wie im
 * [NightWorldShotTest]).
 *
 * Bildschirmgröße und Schrift kommen vom Gerät. Bei 411×914 und 360×640 dp laufen lassen,
 * je mit `font_scale` 1.0 und 1.3 (`adb shell wm size`, `wm density`,
 * `settings put system font_scale`) — und danach zurücksetzen.
 */
@RunWith(AndroidJUnit4::class)
class SentencePictureFitTest {
    @get:Rule
    val rule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val pack by lazy { ContentRepository.fromContext(context).load() }

    private val rounds: List<Pair<String, SentencePictureRound>> by lazy {
        pack.tasks.values.filterIsInstance<SentencePictureSpec>()
            .sortedBy { it.id }
            .flatMap { spec -> spec.rounds.mapIndexed { i, round -> "${spec.id}-$i" to round } }
    }

    private var index by mutableStateOf(0)

    private fun show(ttsAvailable: Boolean) {
        rule.setContent {
            AbcTheme {
                Box(Modifier.fillMaxSize().testTag("shot")) {
                    WorldBackground(TrainerWorld.ReadingNook, Modifier.fillMaxSize())
                    CompositionLocalProvider(LocalChromeColors provides TrainerWorld.ReadingNook.chrome) {
                        Box(
                            // Kopfzeile und unterer Rand der TaskShell, in der App nachgemessen
                            // (144 dp bei font_scale 1.0, 145 dp bei 1.3).
                            Modifier
                                .padding(top = 145.dp, bottom = AbcDimens.screenBottomExtra)
                                .padding(horizontal = AbcDimens.screenHorizontal),
                        ) {
                            SentencePictureTrainer(
                                round = rounds[index].second,
                                // Jeder Schritt überspringt eine Zahl: so blättert nichts um.
                                roundIndex = index * 2,
                                pack = pack,
                                ttsAvailable = ttsAvailable,
                                speaking = false,
                                onSpeakPrompt = {},
                                onResult = { _, _, _ -> },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun node(tag: String): SemanticsNode =
        rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()

    private fun textLayout(node: SemanticsNode): TextLayoutResult? {
        val out = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out)
        return out.firstOrNull() ?: node.children.firstNotNullOfOrNull { textLayout(it) }
    }

    private fun checkAllRounds(ttsAvailable: Boolean) {
        // Uhr angehalten: der Hintergrund atmet endlos, und 154 Runden lang auf „Ruhe" zu
        // warten dauert länger als das Messen selbst.
        rule.mainClock.autoAdvance = false
        show(ttsAvailable)
        rule.mainClock.advanceTimeBy(1_000)
        val density = context.resources.displayMetrics.density
        val config = context.resources.configuration
        val device = "${config.screenWidthDp}x${config.screenHeightDp}-${config.fontScale}"
        val problems = mutableListOf<String>()
        var lowestFrame = Float.MAX_VALUE
        rounds.forEachIndexed { i, (name, _) ->
            index = i
            repeat(3) { rule.mainClock.advanceTimeByFrame() }
            listOf("sentence_picture_card_correct", "sentence_picture_card_wrong").forEach { tag ->
                val card = node(tag)
                val rowDp = checkNotNull(textLayout(card)).multiParagraph.maxIntrinsicWidth / density
                val roomDp = card.size.width / density - 2 * CardFrameDp
                if (rowDp > roomDp) problems += "$name $tag: Reihe $rowDp dp, Platz $roomDp dp"
            }
            val frameDp = node("sentence_picture_frame").size.height / density
            lowestFrame = minOf(lowestFrame, frameDp)
            if (frameDp < MinFrameDp) problems += "$name: Bildrahmen nur $frameDp dp hoch"
            if (name in Shots) save("fit-$device-${if (ttsAvailable) "tts" else "text"}-$name.png")
        }
        Log.i("SentencePictureFit", "$device tts=$ttsAvailable: niedrigster Rahmen $lowestFrame dp, ${problems.size} Probleme")
        assertTrue("$device, ${problems.size} Probleme:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    private fun save(name: String) {
        val dir = File(context.filesDir, "worldshots").apply { mkdirs() }
        val bitmap = rule.onNodeWithTag("shot").captureToImage().asAndroidBitmap()
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun everyRoundFitsWithBars() = checkAllRounds(ttsAvailable = true)

    /** Ohne deutsche Stimme steht der Satz als Text auf der Seite (§7) und braucht mehr Höhe. */
    @Test
    fun everyRoundFitsWithTheSentenceAsText() = checkAllRounds(ttsAvailable = false)

    private companion object {
        /** Stärke des Holzrahmens: die Reihe steht darin, nicht darunter. */
        const val CardFrameDp = 5f

        /** Darunter liest der gestrichelte Rahmen nicht mehr als Platz für ein Bild. */
        const val MinFrameDp = SentenceBookSizing.MinFrameDp - 1f

        /** 3, 2 und 1 Bild je Karte, und ein Atom mit zwei Glyphen („Eier"). */
        val Shots = setOf("l01-sp1-0", "l01-sp1-1", "l03-sp1-4", "l09-sp1-3")
    }
}
