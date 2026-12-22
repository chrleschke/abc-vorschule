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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.abcvorschule.content.ContentRepository
import app.abcvorschule.content.SentenceOrderSpec
import app.abcvorschule.content.SyllableMergeSpec
import app.abcvorschule.content.WordBuildSpec
import app.abcvorschule.progress.ScaffoldLevel
import app.abcvorschule.ui.theme.AbcDimens
import app.abcvorschule.ui.theme.AbcTheme
import app.abcvorschule.ui.world.LocalChromeColors
import app.abcvorschule.ui.world.TrainerWorld
import app.abcvorschule.ui.world.WorldBackground
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Lektion 34 mit ihren langen Wörtern, gegen das echte Layout gemessen: Reihen im
 * Antwortblock mittig, Ziehen und Rückflug treffen, der Aufgabenblock steht still.
 * Nebenbei Standbilder nach `files/longwords/` (abholen wie bei [NightWorldShotTest]).
 */
@RunWith(AndroidJUnit4::class)
class LongWordLayoutTest {
    @get:Rule
    val rule = createComposeRule()

    private data class Screen(val width: Int, val height: Int, val fontScale: Float) {
        val name get() = "${width}x$height-fs$fontScale"
    }

    private val screens = listOf(
        Screen(411, 914, 1f), Screen(411, 914, 1.3f), Screen(360, 640, 1f), Screen(360, 640, 1.3f),
    )

    private val pack = ContentRepository
        .fromContext(InstrumentationRegistry.getInstrumentation().targetContext).load()

    private var screen by mutableStateOf(screens.first())
    /** `AbcTopBar` (74) + Fortschrittszeile (48) + Luft bis zur Bühne, ohne Status-Bar. */
    private val HeaderDp = 148

    private val speakerBounds = SpeakerBounds()
    private var attempt by mutableStateOf(0)

    /** Bühne wie in der `TaskShell`: Welt dahinter, Kopfzeile frei, 20dp Rand. */
    private fun show(world: TrainerWorld, content: @Composable () -> Unit) = rule.setContent {
        val base = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(base.density, screen.fontScale),
            LocalChromeColors provides world.chrome,
            LocalSpeakerBounds provides speakerBounds,
        ) {
            AbcTheme {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.requiredSize(screen.width.dp, screen.height.dp).testTag("shot")) {
                        WorldBackground(world, Modifier.fillMaxSize())
                        Box(
                            Modifier
                                .padding(top = HeaderDp.dp, bottom = AbcDimens.screenBottomExtra)
                                .padding(horizontal = AbcDimens.screenHorizontal),
                        ) { key(screen, attempt) { content() } }
                    }
                }
            }
        }
    }

    @Composable
    private fun WordBuild() {
        val round = (pack.tasks.getValue("l34-c2") as WordBuildSpec).rounds.first()
        WordBuildTrainer(
            round = round, roundIndex = 0, pack = pack, target = pack.atom(round.targetAtomId),
            scaffoldFor = { ScaffoldLevel.Advanced }, ttsAvailable = true, speaking = false,
            onSpeakPrompt = {}, onSpeak = {}, onSpeakAndAwait = {}, onResult = { _, _, _ -> },
        )
    }

    @Composable
    private fun Sentence() {
        val round = (pack.tasks.getValue("l34-s1") as SentenceOrderSpec).rounds.first()
        val sentence = pack.sentence(round.sentenceId)
        SentenceOrderTrainer(
            round = round, roundIndex = 0,
            words = pack.sentenceWords(sentence), atomIds = sentence.atomIds,
            illustrationEmoji = round.illustrationAtomId?.let { pack.atom(it).emoji },
            scaffoldFor = { ScaffoldLevel.Advanced }, ttsAvailable = true, speaking = false,
            onSpeakPrompt = {}, onSpeak = {}, onResult = { _, _, _ -> },
        )
    }

    private fun bounds(tag: String): Rect =
        rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun save(name: String) {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "longwords")
            .apply { mkdirs() }
        val bitmap = rule.onNodeWithTag("shot").captureToImage().asAndroidBitmap()
        File(dir, "$name-${screen.name}.png").outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Jede Reihe (gleiche Oberkante) sitzt mit ihrer Mitte auf der Bildschirmmitte. */
    private fun assertRowsCentred(tags: List<String>) {
        val middle = bounds("shot").center.x
        tags.map(::bounds).groupBy { it.top.toInt() }.values.forEach { row ->
            val rowMiddle = (row.minOf { it.left } + row.maxOf { it.right }) / 2f
            assertEquals("${screen.name}: Reihe steht nicht mittig", middle, rowMiddle, 2f)
        }
    }

    private fun drag(tag: String, to: Offset) {
        val delta = to - bounds(tag).center
        rule.onNodeWithTag(tag, useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(10) { moveBy(delta / 10f) }
            // Kurz stehen bleiben wie eine Hand: gewertet wird die zuletzt gelayoutete
            // Lage, und die hinkt einem Finger in Bewegung ein Bild hinterher.
            moveBy(Offset.Zero, delayMillis = 100)
            up()
        }
        rule.waitForIdle()
    }

    @Test
    fun mergeTilesOfWholeWords() {
        var taskId by mutableStateOf("l34-m1")
        show(TrainerWorld.Clearing) {
            val round = (pack.tasks.getValue(taskId) as SyllableMergeSpec).rounds.first()
            SyllableMergeTrainer(
                round = round, roundIndex = 0, resultSpeech = "", ttsAvailable = true, speaking = false,
                onSpeakPrompt = {}, onSpeak = {}, onResult = { _, _, _ -> },
            )
        }
        listOf("l34-m1", "l34-m2", "l29-m2", "l33-m2", "l01-t5", "l13-t3").forEach { id ->
            screens.forEach { s ->
                rule.runOnUiThread { taskId = id; screen = s; attempt++ }
                rule.waitForIdle()
                save("merge-$id")
                if ("-m" in id) {
                    val track = bounds("merge_right").left - bounds("merge_left").right
                    assertTrue("$id ${s.name}: Weg ${track}px", track >= with(rule.density) { 70.dp.toPx() })
                }
            }
        }
    }

    @Test
    fun wordBuildTrayRowsAreCentred() {
        show(TrainerWorld.Workshop) { WordBuild() }
        screens.forEach { s ->
            rule.runOnUiThread { screen = s; attempt++ }
            rule.waitForIdle()
            save("build")
            val tiles = listOf("block_Taschen", "block_lampe")
            assertRowsCentred(tiles)
            assertPictureIsClear("word_picture", "frame_0")
            val picture = bounds("word_picture").top

            // Daneben losgelassen: zurück an genau denselben Platz.
            val home = bounds("block_lampe")
            drag("block_lampe", home.center - Offset(0f, home.height * 1.2f))
            assertEquals(home.center.x, bounds("block_lampe").center.x, 1f)
            assertEquals(home.center.y, bounds("block_lampe").center.y, 1f)

            drag("block_lampe", bounds("frame_1").center)
            rule.onNodeWithTag("block_lampe").assertDoesNotExist()
            assertRowsCentred(listOf("block_Taschen"))
            drag("block_Taschen", bounds("frame_0").center)
            rule.onNodeWithTag("completed_word").assertExists()
            assertEquals("${s.name}: Bild wandert", picture, bounds("word_picture").top, 2f)
        }
    }

    @Test
    fun sentenceTrayRowsAreCentredAndThePictureStaysPut() {
        // Aus dem Pack, nicht abgeschrieben: der Content-Review ändert auch die Schreibweise.
        val words = pack.sentenceWords(pack.sentence("s-die-lampe-ist-hell"))
        show(TrainerWorld.Garden) { Sentence() }
        screens.forEach { s ->
            rule.runOnUiThread { screen = s; attempt++ }
            rule.waitForIdle()
            save("sentence")
            assertRowsCentred(words.map { "card_$it" } + "card_klein")
            assertPictureIsClear("sentence_picture", "peg_0")
            val picture = bounds("sentence_picture")

            words.forEachIndexed { index, word ->
                drag("card_$word", bounds("peg_$index").center)
                rule.onNodeWithTag("card_$word").assertDoesNotExist()
                if (index == 1) save("sentence-half")
                assertEquals("${s.name}: Bild wandert nach „$word\"", picture.top, bounds("sentence_picture").top, 2f)
            }
            save("sentence-done")
        }
    }

    /** Zwei Fehlgriffe holen „Zeig mir" — der engste Moment der Runde. */
    @Test
    fun theResolveButtonDoesNotPushThePictureIntoTheSpeaker() {
        show(TrainerWorld.Garden) { Sentence() }
        screens.forEach { s ->
            rule.runOnUiThread { screen = s; attempt++ }
            rule.waitForIdle()
            val peg = bounds("peg_0")
            repeat(2) { drag("card_klein", bounds("peg_0").center) }
            save("sentence-help")
            assertPictureIsClear("sentence_picture", "peg_0")
            assertEquals("${s.name}: Peg gestaucht", peg.height, bounds("peg_0").height, 1f)
        }
    }

    /** Der Teller bleibt unter dem Lautsprecher und über [below]. */
    private fun assertPictureIsClear(tag: String, below: String) {
        val picture = bounds(tag)
        val density = rule.density.density
        // boundsInRoot ist skaliert; der Tellerrand wird es im selben Verhältnis mit.
        val radius = maxOf(picture.width, picture.height) / 2f + TaskPictureFit.PlateExtraDp * density * pictureScale(picture)
        val top = picture.center.y - radius
        println("PLATE ${screen.name}: Speaker ${speakerBounds.rect.bottom}, Teller $top bis ${picture.center.y + radius}, $below ${bounds(below).top}")
        assertTrue("${screen.name}: Teller berührt den Lautsprecher", top >= speakerBounds.rect.bottom)
        assertTrue("${screen.name}: Teller liegt auf $below", picture.center.y + radius <= bounds(below).top + 1f)
    }

    private fun pictureScale(picture: Rect): Float {
        val natural = rule.onNodeWithTag("sentence_picture", useUnmergedTree = true).runCatching { fetchSemanticsNode() }
            .getOrElse { rule.onNodeWithTag("word_picture", useUnmergedTree = true).fetchSemanticsNode() }
        return picture.height / natural.size.height
    }
}
