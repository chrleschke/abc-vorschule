package app.abcvorschule.ui.exercise

import app.abcvorschule.content.ContentRepository
import app.abcvorschule.content.WordBuildRound
import app.abcvorschule.content.WordBuildSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordFrameSizingTest {
    /** ExerciseStage caps content at 420.dp and pads 12.dp per side. */
    private val stageWidth = 396f

    /** A 360.dp phone, minus AbcDimens.screenHorizontal and the stage padding. */
    private val narrowPhone = 296f

    /** Ein 320-dp-Telefon, gleiche Abzüge: schmaler als fünf volle Trefferflächen. */
    private val tinyPhone = 256f

    /** Bühnenbreiten des gemeldeten Fehlers: 320-, 360- und ein 404-dp-Gerät. */
    private val reportedWidths = listOf(tinyPhone, narrowPhone, 340f)

    private val fontScales = listOf(1f, 1.3f, 1.5f, 2f)

    private val pack = ContentRepository.fromClasspath().load()

    private fun authoredRounds(): List<WordBuildRound> =
        pack.tasks.values.filterIsInstance<WordBuildSpec>().flatMap { it.rounds }

    private fun displays(round: WordBuildRound) = round.blocks.map { it.display }

    /** Gerenderte Breite eines Bausteins in dp. */
    private fun renderedWidth(glyphSp: Float, chars: Int, scale: Float): Float =
        glyphSp * scale * WordFrameSizing.GlyphAspect * chars

    // --- Die eigentliche Zusicherung, über den ausgelieferten Pack -------------

    @Test
    fun everyAuthoredWordFitsEveryStageAtEveryFontScale() {
        val rounds = authoredRounds()
        assertTrue("der Pack liefert Wort-Bauer-Runden", rounds.size > 50)
        rounds.forEach { round ->
            val blocks = displays(round)
            (reportedWidths + stageWidth).forEach { available ->
                val row = WordFrameSizing.solve(available, blocks)
                val label = "${blocks.joinToString("·")} auf ${available}dp"
                assertEquals(label, blocks.size, row.frameWidthsDp.size)
                assertTrue(
                    "$label braucht ${row.widthDp}dp",
                    row.widthDp <= available + 0.01f,
                )
                fontScales.forEach { scale ->
                    val glyphSp = WordFrameSizing.glyphSp(row.glyphDp, scale)
                    blocks.forEachIndexed { index, block ->
                        val inner = row.frameWidthsDp[index] - 2 * WordFrameSizing.FramePaddingDp
                        val glyph = renderedWidth(glyphSp, block.length, scale)
                        assertTrue(
                            "$label, Schrift $scale: „$block“ rendert ${glyph}dp in ${inner}dp Innenbreite",
                            glyph <= inner + 0.01f,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun noAuthoredFrameCollapsesAndEveryGlyphStaysLegible() {
        // Die Reißleine darf den 56-dp-Boden unterschreiten, aber nur knapp: 48 dp ist
        // Androids eigenes Minimum. Und der Glyph bleibt über der Lesbarkeitsschwelle
        // — ein neu autoriertes Wort, das zu lang ist, bricht den Test, nicht den
        // Bildschirm.
        authoredRounds().forEach { round ->
            val blocks = displays(round)
            (reportedWidths + stageWidth).forEach { available ->
                val row = WordFrameSizing.solve(available, blocks)
                val label = "${blocks.joinToString("·")} auf ${available}dp"
                assertTrue(
                    "$label: schmalster Rahmen ${row.frameWidthsDp.min()}dp",
                    row.frameWidthsDp.min() >= 48f - 0.01f,
                )
                assertTrue(
                    "$label: Glyph ${row.glyphDp}dp",
                    row.glyphDp >= WordFrameSizing.MinGlyphSp,
                )
            }
        }
    }

    @Test
    fun framesKeepTheFullTouchTargetWhereverFiveOfThemFit() {
        // Ab 296 dp passen fünf Rahmen à 56 dp mit engem Abstand; nur das 320-dp-Gerät
        // zieht die Reißleine.
        authoredRounds().forEach { round ->
            listOf(narrowPhone, 340f, stageWidth).forEach { available ->
                val row = WordFrameSizing.solve(available, displays(round))
                assertTrue(
                    "${displays(round)} auf ${available}dp: ${row.frameWidthsDp.min()}dp",
                    row.frameWidthsDp.min() >= WordFrameSizing.MinFrameDp - 0.01f,
                )
            }
        }
    }

    @Test
    fun everyAuthoredTrayTileFitsTheTrayAtEveryFontScale() {
        // Der Tray ist 24 dp breiter als die Rahmenreihe (kein Stage-Polster).
        authoredRounds().forEach { round ->
            val longest = WordBuildTray.longestDisplayChars(round)
            reportedWidths.map { it + 24f }.forEach { available ->
                fontScales.forEach { scale ->
                    val sp = WordFrameSizing.trayGlyphSp(available, longest, scale)
                    val tile = renderedWidth(sp, longest, scale) + 2 * WordFrameSizing.TrayTilePaddingDp
                    assertTrue(
                        "${round.targetAtomId} auf ${available}dp, Schrift $scale: Kachel ${tile}dp",
                        tile <= available + 0.01f,
                    )
                    assertTrue(
                        "${round.targetAtomId}: Kachelschrift rendert ${sp * scale}dp",
                        sp * scale >= WordFrameSizing.MinGlyphSp,
                    )
                }
            }
        }
    }

    // --- Der gemeldete Fehler, als Zahl ---------------------------------------

    @Test
    fun theFifthFrameNoLongerGetsTheLeftovers() {
        // Vorher: 5 x 56 dp + 4 x 4 dp = 296 dp auf 256 dp Bühne, die Row gab dem
        // fünften Rahmen die restlichen 16 dp.
        listOf(
            listOf("W", "o", "l", "k", "e"),
            listOf("H", "äu", "s", "e", "r"),
            listOf("Sp", "i", "n", "n", "e"),
        ).forEach { blocks ->
            val row = WordFrameSizing.solve(tinyPhone, blocks)
            assertTrue("${row.widthDp}dp", row.widthDp <= tinyPhone + 0.01f)
            assertTrue("letzter Rahmen ${row.frameWidthsDp.last()}dp", row.frameWidthsDp.last() >= 48f - 0.01f)
        }
    }

    @Test
    fun aLongBlockNoLongerSetsTheWidthOfEveryFrame() {
        // „Qua·l·l·e" auf 296 dp: vorher vier Rahmen auf Breite von „Qua" — bei
        // Systemschrift 1.5 breiter als die Bühne, das „e" fiel heraus.
        val row = WordFrameSizing.solve(narrowPhone, listOf("Qua", "l", "l", "e"))
        assertTrue(row.widthDp <= narrowPhone + 0.01f)
        assertTrue("„Qua“ ist breiter als ein einzelnes l", row.frameWidthsDp[0] > row.frameWidthsDp[1])
        assertEquals(row.frameWidthsDp[1], row.frameWidthsDp[3], 0.01f)
    }

    @Test
    fun theRenderedRowIsTheSameAtEveryFontScale() {
        val row = WordFrameSizing.solve(narrowPhone, listOf("Qua", "l", "l", "e"))
        val rendered = fontScales.map { WordFrameSizing.glyphSp(row.glyphDp, it) * it }
        rendered.forEach { assertEquals(row.glyphDp, it, 0.01f) }
    }

    // --- Der bequeme Fall bleibt, wie er war ----------------------------------

    @Test
    fun shortWordsKeepTheComfortableMaximumWidth() {
        val row = WordFrameSizing.solve(stageWidth, listOf("Ma", "ma"))
        row.frameWidthsDp.forEach { assertEquals(WordFrameSizing.MaxFrameDp, it, 0.01f) }
        assertEquals(WordFrameSizing.MaxGapDp, row.gapDp, 0.01f)
        assertEquals(WordFrameSizing.MaxGlyphSp, WordFrameSizing.glyphSp(row.glyphDp, 1f), 3f)
    }

    @Test
    fun fiveSingleLettersShareTheStageEvenly() {
        // Wie vor der Umstellung: (396 - 4 x 12) / 5 = 69,6 dp je Rahmen.
        val row = WordFrameSizing.solve(stageWidth, listOf("W", "o", "l", "k", "e"))
        row.frameWidthsDp.forEach { assertEquals(69.6f, it, 0.01f) }
        assertEquals(stageWidth, row.widthDp, 0.01f)
    }

    @Test
    fun theGapOnlyTightensWhenTheGlyphWouldDropBelowTheLegibleSize() {
        assertEquals(WordFrameSizing.MaxGapDp, WordFrameSizing.solve(stageWidth, listOf("N", "e", "s", "t")).gapDp, 0.01f)
        assertEquals(WordFrameSizing.MinGapDp, WordFrameSizing.solve(tinyPhone, listOf("W", "o", "l", "k", "e")).gapDp, 0.01f)
    }

    @Test
    fun theRowHeightFollowsTheNarrowestFrame() {
        val row = WordFrameSizing.solve(narrowPhone, listOf("Qua", "l", "l", "e"))
        assertEquals(row.frameWidthsDp.min(), row.frameHeightDp, 0.01f)
        // Zwei lange Bausteine: die Höhe wächst nicht mit ihrer Breite.
        val compound = WordFrameSizing.solve(stageWidth, listOf("Schnee", "mann"))
        assertEquals(WordFrameSizing.MaxFrameDp, compound.frameHeightDp, 0.01f)
    }

    @Test
    fun aDegenerateWordFallsBackToAnEmptyRow() {
        val row = WordFrameSizing.solve(stageWidth, emptyList())
        assertTrue(row.frameWidthsDp.isEmpty())
        assertEquals(0f, row.widthDp, 0.01f)
    }

    @Test
    fun theTrayGlyphKeepsItsDesignSizeWhileTheTileFits() {
        assertEquals(WordFrameSizing.MaxGlyphSp, WordFrameSizing.trayGlyphSp(narrowPhone, 2, 1f), 0.01f)
        // „Taschen" (7 Zeichen) braucht bei 46 sp x 1.3 rund 337 dp — mehr als die
        // 320 dp, die der Tray eines 360-dp-Geräts hat.
        assertTrue(WordFrameSizing.trayGlyphSp(320f, 7, 1.3f) < WordFrameSizing.MaxGlyphSp)
    }

    /** Sucht die engsten Fälle des Packs — die Zahlen stehen im Assert-Text, falls sie kippen. */
    @Test
    fun worstCaseOfTheShippedPackStaysInsideTheDocumentedBounds() {
        var narrowest = Float.MAX_VALUE
        var smallestGlyph = Float.MAX_VALUE
        authoredRounds().forEach { round ->
            reportedWidths.forEach { available ->
                val row = WordFrameSizing.solve(available, displays(round))
                narrowest = minOf(narrowest, row.frameWidthsDp.min())
                smallestGlyph = minOf(smallestGlyph, row.glyphDp)
            }
        }
        println("WordFrameSizing worst case: Rahmen ${narrowest}dp, Glyph ${smallestGlyph}dp")
        assertTrue("schmalster Rahmen ${narrowest}dp", narrowest >= 48f - 0.01f)
        assertTrue("kleinster Glyph ${smallestGlyph}dp", smallestGlyph >= WordFrameSizing.MinGlyphSp)
    }
}
