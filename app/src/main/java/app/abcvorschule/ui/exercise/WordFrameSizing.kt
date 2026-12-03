package app.abcvorschule.ui.exercise

/**
 * Frame and glyph sizing for the Wort-Bauer, in plain dp/sp magnitudes so the
 * maths stays unit-testable (same Compose-free convention as [TraceGeometry]).
 *
 * A fixed frame width overflowed the stage as soon as a word needed five blocks
 * ("Häuser": 5 x 84 + 4 x 12 = 468 dp against 396 dp of usable width), and worse
 * on a narrow phone. Frames therefore shrink to fit, down to a floor that still
 * clears the 56 dp hit-box minimum from the design spec.
 *
 * **Seit Dezember 2026 löst [solve] die ganze Reihe**, nach dem Vorbild von
 * [SentencePegSizing]. Die frühere Kette (gleiche Breite für alle Rahmen, gelöst
 * gegen den längsten Baustein, Boden bei [MinFrameDp], danach `fittedFrameWidthDp`)
 * konnte die Reihe breiter machen als die Bühne — und eine `Row` gibt dem letzten
 * Kind dann nur den Rest: auf einem 320-dp-Gerät (Bühne 256 dp) war der fünfte
 * Rahmen von „Wolke" 16 dp breit, auf 360 dp mit Systemschrift 1.5 verschwand das
 * „e" von „Qualle", ab 1.8 waren Wörter unlösbar. Rangfolge jetzt:
 *
 * 1. **Die Reihe passt**, auf jeder Breite und bei jeder Systemschriftgröße.
 * 2. **Jeder Rahmen fasst seinen Glyphen** — kein Rahmen kollabiert, nichts wird
 *    abgeschnitten.
 * 3. **Jeder Rahmen ist so breit wie sein eigener Baustein** („Qua" zahlt nicht
 *    mehr für drei einzelne Buchstaben mit), mindestens [MinFrameDp].
 * 4. Reicht selbst das nicht (fünf Rahmen à 56 dp auf 256 dp), schrumpft die ganze
 *    Reihe gleichmäßig — Schrift und Rahmen. Nur dort gibt [MinFrameDp] nach.
 */
object WordFrameSizing {
    /** Comfortable width when the word is short enough to afford it. */
    const val MaxFrameDp = 84f

    /** Floor: the design spec's hard hit-box minimum. Gibt nur in der Reißleine von
     * [solve] nach (Reihe physikalisch breiter als die Bühne). */
    const val MinFrameDp = 56f

    /** Preferred horizontal gap between two frames. */
    const val MaxGapDp = 12f

    /** Tightened gap, used only to keep the frames above [MinFrameDp]. */
    const val MinGapDp = 4f

    /** Padding inside a frame, per side. */
    const val FramePaddingDp = 8f

    /** Matches AbcDimens.syllableSp — the size a single glyph gets when there is room. */
    const val MaxGlyphSp = 46f

    /** Below this a preschooler cannot read the block reliably. Kein Layout-Floor
     * mehr (ein Floor war der Überlauf), sondern die Schwelle, ab der [solve] den
     * Abstand auf [MinGapDp] zieht — und die Grenze, gegen die `WordFrameSizingTest`
     * den ausgelieferten Pack prüft. */
    const val MinGlyphSp = 20f

    /** Rough advance width of one glyph, as a fraction of its font size — a little
     * over the typical Roboto average-case advance, so real-font rendering has
     * some headroom against the estimate rather than sitting right at the edge. */
    const val GlyphAspect = 0.72f

    /** Polster einer Tray-Kachel, je Seite — die Kachel selbst lebt im Trainer. */
    const val TrayTilePaddingDp = 18f

    /**
     * Gelöste Rahmenreihe: eine gerenderte Glyphgröße für das ganze Wort (dp, also
     * unabhängig von der Systemschriftgröße — [glyphSp] rechnet um) und eine eigene
     * Breite je Rahmen.
     */
    data class Row(
        val glyphDp: Float,
        val gapDp: Float,
        val frameWidthsDp: List<Float>,
    ) {
        val widthDp: Float
            get() = frameWidthsDp.sum() + gapDp * (frameWidthsDp.size - 1).coerceAtLeast(0)

        /**
         * Mindesthöhe aller Rahmen: der schmalste Rahmen ist quadratisch, breitere
         * („Qua", „Schnee") werden nicht höher als er — sonst stünde die Reihe auf
         * verschiedenen Höhen.
         */
        val frameHeightDp: Float
            get() = (frameWidthsDp.minOrNull() ?: MaxFrameDp).coerceAtMost(MaxFrameDp)
    }

    /**
     * Löst die Rahmenreihe für [displays] auf [availableDp].
     *
     * Die Wasserfüllung (Glyph gegen die freie Breite, Boden bei [MinFrameDp],
     * Abstand erst bequem, dann eng, zuletzt die Reißleine) ist dieselbe wie beim
     * Satz-Architekten und wird von dort genommen statt kopiert — die Konstanten
     * beider Objekte sind absichtlich identisch. Zwei Schritte kommen dazu:
     *
     * - **Bequeme Breite.** Bleibt Platz, wachsen die schmalsten Rahmen gemeinsam
     *   bis höchstens [MaxFrameDp]. Ein Wort aus lauter Einzelbuchstaben sieht damit
     *   aus wie vorher (zwei Rahmen à 84 dp statt à 56 dp).
     * - **Glyph gegen den engsten Rahmen.** Die Reißleine skaliert Rahmen samt
     *   Polster, das Polster im Rahmen ist aber fest ([FramePaddingDp]); der Glyph
     *   wird darum zuletzt gegen die tatsächliche Innenbreite jedes Rahmens gedeckelt.
     */
    fun solve(availableDp: Float, displays: List<String>): Row {
        if (displays.isEmpty()) return Row(MaxGlyphSp, MaxGapDp, emptyList())
        val pegs = SentencePegSizing.solve(availableDp, displays)
        val gaps = pegs.gapDp * (displays.size - 1)
        val widths = widenedToComfort(pegs.pegWidthsDp, availableDp - gaps)
        val glyphDp = widths.indices.minOf { index ->
            (widths[index] - 2 * FramePaddingDp) / (GlyphAspect * displays[index].length.coerceAtLeast(1))
        }.coerceIn(1f, pegs.glyphDp)
        return Row(glyphDp, pegs.gapDp, widths)
    }

    /**
     * `sp`-Wert, der bei [fontScale] genau [glyphDp] groß rendert. Beide Budgets
     * sind dp, also teilt die Systemschriftgröße das Ergebnis — ohne die Division
     * wächst der *gerenderte* Glyph aus dem Rahmen (live: „Mam" statt „Mama" bei
     * font_scale 1.3). Unter 1.0 wird nicht hochskaliert.
     */
    fun glyphSp(glyphDp: Float, fontScale: Float): Float =
        SentencePegSizing.glyphSp(glyphDp, fontScale)

    /**
     * Schriftgröße der Tray-Kacheln, eine für den ganzen Tray. Der Tray bricht um
     * (`FlowRow`), also kann nur eine *einzelne* Kachel zu breit werden: „Taschen"
     * braucht bei 46 sp rund 268 dp und lief ab Systemschrift 1.3 über den Tray
     * eines 360-dp-Geräts (320 dp), bei 2.0 über jeden. Anders als die Rahmen folgt der Tray der
     * Systemschriftgröße weiter (46 sp), nur gedeckelt auf die Breite, die der
     * längste Baustein samt [TrayTilePaddingDp] noch hat.
     */
    fun trayGlyphSp(availableDp: Float, longestDisplayChars: Int, fontScale: Float): Float {
        val chars = longestDisplayChars.coerceAtLeast(1)
        val budgetDp = (availableDp - 2 * TrayTilePaddingDp).coerceAtLeast(1f) / (GlyphAspect * chars)
        return (budgetDp / fontScale.coerceAtLeast(1f)).coerceAtMost(MaxGlyphSp)
    }

    /**
     * Hebt die schmalsten Rahmen gemeinsam an, bis [budgetDp] verbraucht oder
     * [MaxFrameDp] erreicht ist. Jeder Durchlauf kann die Marke nur senken (ein
     * Rahmen, der schon über ihr liegt, zählt nicht mehr zu den Wachsenden), also
     * endet die Schleife nach höchstens einem Durchlauf je Rahmen.
     */
    private fun widenedToComfort(widthsDp: List<Float>, budgetDp: Float): List<Float> {
        var level = MaxFrameDp
        repeat(widthsDp.size + 1) {
            val keeping = widthsDp.filter { it >= level }
            val growing = widthsDp.size - keeping.size
            if (growing == 0) return widthsDp.map { it.coerceAtLeast(level) }
            val next = ((budgetDp - keeping.sum()) / growing).coerceAtMost(level)
            if (next >= level) return widthsDp.map { it.coerceAtLeast(level) }
            level = next
        }
        return widthsDp.map { it.coerceAtLeast(level) }
    }
}
