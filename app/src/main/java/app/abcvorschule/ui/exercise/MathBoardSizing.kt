package app.abcvorschule.ui.exercise

/**
 * Maße der Antwortreihe im Rechen-Trainer (§8), in gerenderten dp. Die drei Kacheln
 * stehen in **einer** Reihe und behalten ihre volle Trefferfläche; wird es eng, gibt der
 * Abstand nach, nicht die Kachel. Seit den Zahlentürmen zeigen die Kacheln nur noch die
 * Zahl, die Emoji-Rechnung von früher entfällt.
 */
object MathBoardSizing {
    /** Bequemer Abstand zwischen zwei Kacheln. */
    const val TileGapDp = 12f

    /** Enger Abstand, wenn drei volle Kacheln sonst nicht in die Reihe passen. */
    const val MinTileGapDp = 4f

    /** `AbcDimens.kidTouch`: kleinste Kachel. */
    const val MinTileDp = 80f

    /** `ExerciseStage` deckelt auf 420dp und polstert 12dp je Seite. */
    const val MaxStageWidthDp = 420f
    const val SideGutterDp = 12f

    /** Breite, die einem Block auf einer [stageWidthDp] breiten Bühne bleibt. */
    fun availableWidthDp(stageWidthDp: Float): Float =
        minOf(stageWidthDp, MaxStageWidthDp) - 2 * SideGutterDp

    /**
     * Abstand zwischen den Kacheln: [TileGapDp], solange drei Kacheln mit voller
     * Trefferfläche damit in die Reihe passen, sonst [MinTileGapDp].
     */
    fun tileGapDp(stageWidthDp: Float): Float =
        if (3 * MinTileDp + 2 * TileGapDp <= availableWidthDp(stageWidthDp)) TileGapDp else MinTileGapDp

    /**
     * Bis zu dieser Systemschrift-Skalierung wachsen die Zahlen des Rechnens mit (1.3 ist
     * das Testgerät — dort verschiebt sich nichts), darüber nicht mehr. Eine Zahl auf
     * einer Kachel oder Taste ist ein Zeichen in einer festen Fläche, keine Prosa: bei
     * 2.0 passten drei zweistellige Kacheln nicht mehr in die Reihe.
     */
    const val MaxFontScale = 1.3f

    /**
     * Deckelt die *effektiv gerenderte* Größe (= Rückgabe × [fontScale]) auf
     * [baseSp] × [MaxFontScale] — das Muster von `TaskPromptSizing.capEffectiveSize`
     * (dort privat und bei 1.0 gedeckelt): bis zum Deckel unverändert, darüber schrumpft
     * der sp-Wert so, dass das Produkt konstant bleibt.
     */
    fun cappedSp(baseSp: Float, fontScale: Float): Float =
        if (fontScale <= MaxFontScale) baseSp else baseSp * MaxFontScale / fontScale

    /** Innenabstand einer Zahl-Kachel, links und rechts zusammen. */
    const val TilePaddingDp = 32f

    /** Breite, die jeder der drei Kacheln in der Reihe höchstens zusteht. */
    fun tileBudgetDp(stageWidthDp: Float): Float =
        (availableWidthDp(stageWidthDp) - 2 * tileGapDp(stageWidthDp)) / 3f

    /** Breite einer Kachel mit [digits] Ziffern in [textSp] (wie [NumberPadInput.fieldWidthDp]). */
    fun tileWidthDp(digits: Int, textSp: Float, fontScale: Float): Float =
        (digits * textSp * fontScale * NumberPadInput.DigitAspect + TilePaddingDp).coerceAtLeast(MinTileDp)

    /**
     * Schriftgröße der Zahl auf einer Kachel: [baseSp], gedeckelt bei [MaxFontScale] und
     * zusätzlich so, dass drei Kacheln mit [digits] Ziffern in die Reihe passen
     * ([tileBudgetDp]) — auf einem 320-dp-Gerät reicht der Deckel allein nicht.
     */
    fun tileTextSp(baseSp: Float, stageWidthDp: Float, fontScale: Float, digits: Int): Float {
        val capped = cappedSp(baseSp, fontScale)
        val room = tileBudgetDp(stageWidthDp) - TilePaddingDp
        val fitting = room / (digits.coerceAtLeast(1) * NumberPadInput.DigitAspect * fontScale)
        return minOf(capped, fitting).coerceAtLeast(1f)
    }
}
