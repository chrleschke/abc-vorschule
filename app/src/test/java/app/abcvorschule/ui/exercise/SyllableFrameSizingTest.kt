package app.abcvorschule.ui.exercise

import app.abcvorschule.content.ContentRepository
import app.abcvorschule.content.SyllableMergeSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyllableFrameSizingTest {
    /**
     * Real stage widths, measured through TaskShell (20dp/side) into ExerciseStage
     * (widthIn 420 + 12dp/side): 360dp phone, 352dp, Pixel-class 393dp, 411dp —
     * same convention as WordFrameSizingTest. 296 is the width the old fixed row
     * (min. 108 + 120 + 108 = 336dp, with "sch" 366dp) demonstrably overflowed.
     */
    private val stageWidths = listOf(296f, 320f, 360f, 411f)

    private val fontScales = listOf(1f, 1.3f, 2f)

    /** Every segment shape the shipped syllable_merge content produces, longest first. */
    private val pairs = listOf(
        "sch" to "u",
        "qu" to "a",
        "m" to "ei",
        "st" to "e",
        "a" to "m",
        "m" to "a",
    )

    @Test fun compoundSyllablesReceiveMoreRoomThanSingleLetters() {
        assertTrue(SyllableFrameSizing.widthDp("Schu") > SyllableFrameSizing.widthDp("u"))
    }

    @Test fun widthDpKeepsItsShippedValues() {
        // Die Silben-Rahmen hängen daran — die ausgelieferten Zahlen
        // (chars x 34 + 36, Untergrenze 108) dürfen nicht driften.
        assertEquals(108f, SyllableFrameSizing.widthDp("u"), 0.01f)
        assertEquals(138f, SyllableFrameSizing.widthDp("sch"), 0.01f)
        assertEquals(172f, SyllableFrameSizing.widthDp("Schu"), 0.01f)
    }

    @Test
    fun everyPairFitsEveryStageWidthAtEveryFontScale() {
        stageWidths.forEach { available ->
            fontScales.forEach { scale ->
                pairs.forEach { (left, right) ->
                    val layout = SyllableFrameSizing.mergeLayout(available, left, right, scale)
                    val used = layout.leftWidthDp + layout.gapDp + layout.rightWidthDp
                    assertTrue(
                        "'$left'+'$right' at scale $scale needs ${used}dp of ${available}dp",
                        used <= available + 0.01f,
                    )
                }
            }
        }
    }

    @Test
    fun tilesKeepTheirComfortableFloorAndTheTrackKeepsItsMinimum() {
        stageWidths.forEach { available ->
            fontScales.forEach { scale ->
                pairs.forEach { (left, right) ->
                    val layout = SyllableFrameSizing.mergeLayout(available, left, right, scale)
                    assertTrue(layout.leftWidthDp >= SyllableFrameSizing.MinWidthDp)
                    assertTrue(layout.rightWidthDp >= SyllableFrameSizing.MinWidthDp)
                    assertTrue(
                        "gap ${layout.gapDp}dp must stay a usable slide track",
                        layout.gapDp >= SyllableFrameSizing.MinGapDp,
                    )
                    assertTrue(layout.gapDp <= SyllableFrameSizing.MaxGapDp)
                }
            }
        }
    }

    @Test
    fun theRenderedGlyphFitsInsideItsTile() {
        stageWidths.forEach { available ->
            fontScales.forEach { scale ->
                pairs.forEach { (left, right) ->
                    val layout = SyllableFrameSizing.mergeLayout(available, left, right, scale)
                    listOf(left to layout.leftWidthDp, right to layout.rightWidthDp)
                        .forEach { (label, width) ->
                            val rendered =
                                label.length * layout.glyphSp * scale * SyllableFrameSizing.GlyphAspect
                            assertTrue(
                                "'$label' at scale $scale renders ${rendered}dp in ${width}dp",
                                rendered <= width + 0.01f,
                            )
                        }
                    assertTrue(layout.glyphSp >= WordFrameSizing.MinGlyphSp)
                }
            }
        }
    }

    @Test
    fun theEffectiveGlyphNeverOutgrowsItsBaseSize() {
        // capEffectiveSize pattern: sp x fontScale stays at the fontScale-1.0 size,
        // so the tiles do not swell on the font_scale-1.3 test device.
        fontScales.forEach { scale ->
            val layout = SyllableFrameSizing.mergeLayout(360f, "m", "a", scale)
            assertTrue(layout.glyphSp * scale <= SyllableFrameSizing.MaxGlyphSp + 0.01f)
        }
    }

    @Test
    fun theTrackCentresOnTheMeetingPointNotTheStage() {
        // Equal tiles: meeting point IS the row centre.
        val even = SyllableFrameSizing.mergeLayout(360f, "m", "a", 1f)
        assertEquals(0f, even.trackOffsetDp, 0.01f)
        // "sch" + "u": the left tile is wider, so the gap's middle sits right of
        // the row's middle by half the width difference — the track must follow,
        // or the inward light wave points beside where the tiles actually meet.
        val uneven = SyllableFrameSizing.mergeLayout(360f, "sch", "u", 1f)
        assertEquals(
            (uneven.leftWidthDp - uneven.rightWidthDp) / 2f,
            uneven.trackOffsetDp,
            0.01f,
        )
        assertTrue(uneven.trackOffsetDp > 0f)
    }

    @Test
    fun aRoomyStageKeepsTheComfortableTrack() {
        val layout = SyllableFrameSizing.mergeLayout(396f, "m", "a", 1f)
        assertEquals(SyllableFrameSizing.MaxGapDp, layout.gapDp, 0.01f)
        assertEquals(SyllableFrameSizing.MaxGlyphSp, layout.glyphSp, 0.01f)
    }

    @Test
    fun theNarrowStageGivesUpTrackBeforeItShrinksTheGlyph() {
        // 296dp with "sch"+"u": comfort widths 138+108 fit once the track yields
        // (gap 50dp) — the glyph must still be at its full base size.
        val layout = SyllableFrameSizing.mergeLayout(296f, "sch", "u", 1f)
        assertEquals(SyllableFrameSizing.MaxGlyphSp, layout.glyphSp, 0.01f)
        assertTrue(layout.gapDp < SyllableFrameSizing.MaxGapDp)
    }

    /** Alle Wort-Paare des ausgelieferten Packs (Phase 8), nicht von Hand gepflegt. */
    private val wordPairs: List<Pair<String, String>> by lazy {
        ContentRepository.fromClasspath(javaClass.classLoader!!).load().tasks.values
            .filterIsInstance<SyllableMergeSpec>()
            .flatMap { it.rounds }
            .map { it.leftDisplay to it.rightDisplay }
            .filter { (l, r) -> minOf(l.length, r.length) >= SyllableFrameSizing.WordMinChars }
            .distinct()
    }

    @Test
    fun wholeWordsKeepAVisibleSlideTrackOnPhones() {
        assertTrue("Müll" to "tonne" in wordPairs && "Taschen" to "lampe" in wordPairs)
        // 296dp = 360dp-Telefon, 347dp = 411dp-Telefon (je 32dp Rand pro Seite).
        listOf(296f, 347f, 396f).forEach { available ->
            fontScales.forEach { scale ->
                wordPairs.forEach { (left, right) ->
                    val layout = SyllableFrameSizing.mergeLayout(available, left, right, scale)
                    val case = "'$left'+'$right' auf ${available}dp bei $scale"
                    assertTrue("$case: Weg nur ${layout.gapDp}dp", layout.gapDp >= SyllableFrameSizing.WordGapDp - 0.01f)
                    val used = layout.leftWidthDp + layout.gapDp + layout.rightWidthDp
                    assertTrue("$case: braucht ${used}dp", used <= available + 0.01f)
                    assertTrue(
                        "$case: Schrift ${layout.glyphSp * scale}dp",
                        layout.glyphSp * scale >= WordFrameSizing.MinGlyphSp,
                    )
                }
            }
        }
    }

    @Test
    fun wholeWordsLookTheSameAtEverySystemFontScale() {
        val base = SyllableFrameSizing.mergeLayout(296f, "Taschen", "lampe", 1f)
        fontScales.forEach { scale ->
            val scaled = SyllableFrameSizing.mergeLayout(296f, "Taschen", "lampe", scale)
            assertEquals(base.gapDp, scaled.gapDp, 0.01f)
            assertEquals(base.glyphSp, scaled.glyphSp * scale, 0.01f)
        }
    }

    @Test
    fun shortSyllablesKeepTheirShippedLayout() {
        // Der Weg für ganze Wörter darf die Silben nicht anfassen.
        val ma = SyllableFrameSizing.mergeLayout(347f, "m", "a", 1f)
        assertEquals(108f, ma.leftWidthDp, 0.01f)
        assertEquals(120f, ma.gapDp, 0.01f)
        val schu = SyllableFrameSizing.mergeLayout(296f, "sch", "u", 1f)
        assertEquals(138f, schu.leftWidthDp, 0.01f)
        assertEquals(50f, schu.gapDp, 0.01f)
    }

    @Test
    fun anOverlongWordPairGivesUpTrackBeforeItBecomesIllegible() {
        // Länger als alles Autorierte, auf einem 320dp-Gerät: die Schrift bleibt am
        // Lesbarkeits-Boden, der Weg gibt nach, die Zeile passt trotzdem.
        val layout = SyllableFrameSizing.mergeLayout(256f, "schwerer", "kuchen", 2f)
        assertEquals(WordFrameSizing.MinGlyphSp, layout.glyphSp * 2f, 0.01f)
        assertTrue(layout.gapDp in SyllableFrameSizing.MinGapDp..SyllableFrameSizing.WordGapDp)
        assertTrue(layout.leftWidthDp + layout.gapDp + layout.rightWidthDp <= 256.01f)
    }

    @Test
    fun theResultTileFitsEveryStageAtEveryFontScale() {
        val results = listOf("schu", "qua", "mei", "am", "ma")
        stageWidths.forEach { available ->
            fontScales.forEach { scale ->
                results.forEach { label ->
                    val spec = SyllableFrameSizing.resultFloe(available, label, scale)
                    assertTrue(
                        "'$label' at scale $scale needs ${spec.widthDp}dp of ${available}dp",
                        spec.widthDp <= available + 0.01f,
                    )
                    assertTrue(
                        label.length * spec.glyphSp * scale * SyllableFrameSizing.GlyphAspect <=
                            spec.widthDp + 0.01f,
                    )
                }
            }
        }
    }
}
