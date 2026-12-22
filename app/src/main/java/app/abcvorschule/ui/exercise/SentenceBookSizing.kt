package app.abcvorschule.ui.exercise

/**
 * Wie das Bilderbuch des Satz-Verstehers seine Höhe verteilt (PRODUCT_PRINCIPLES §9/§10,
 * „Leseecke"). Compose-frei, damit die Rechnung prüfbar ist (`SentenceBookSizingTest`).
 *
 * Der gestrichelte Bildrahmen ist das Ziel beim Ziehen und darf nicht verschwinden. Bis
 * Dezember 2026 waren alle Abstände fest und der Rahmen nahm den Rest: auf 360×640 dp
 * blieben ihm 11 dp, mit drei Zeilen Balken null. Jetzt behält er [MinFrameDp], und die
 * Luft gibt nach — alle Abstände zugleich und im selben Verhältnis ([squeeze]), damit
 * die Seite dieselben Proportionen behält. Wo genug Höhe ist, ist [squeeze] 0 und
 * alles steht auf den großzügigen Maßen.
 *
 * Ein Maß für das ganze Buch, gerechnet mit [ReferenceRows] Zeilen: sonst wechselte der
 * Einband beim Umblättern seine Größe, je nachdem wie lang der nächste Satz ist.
 */
internal data class SentenceBookSizing(
    /** 0 = großzügig, 1 = so eng, wie das Buch noch gut aussieht. */
    val squeeze: Float,
) {
    /**
     * Luft zwischen Lautsprecher und Oberkante des Einbands. Ohne sie klebte das Buch am
     * Lautsprecher (Nutzer-Feedback Oktober 2026), mit dem Leuchtring des Nacht-Chromes
     * wirkte der Knopf wie aufs Buch gelegt.
     */
    val topGapDp get() = between(14f, 6f)

    /** Einband über und unter der Seite. */
    val coverDp get() = between(8f, 6f)

    /** Luft unter dem Buch bis zur Kartenreihe; die Tischkante liegt darin. */
    val bottomGapDp get() = between(22f, 14f)

    // Innenrand der Seite und Luft zwischen Rahmen und Balken. Großzügiger als im ersten
    // Wurf (20/18): mit zwei Zeilen Balken soll die Seite wie eine Buchseite mit Rand
    // lesen, nicht wie ein bis an die Kanten gefülltes Formular.
    val pagePadVerticalDp get() = between(26f, 14f)
    val frameToBarsDp get() = between(28f, 14f)

    val barRowGapDp get() = between(SentenceBarSizing.RowGapDp, 14f)

    /** Luft zwischen Rahmen und Bild; enger, damit das Bild im flachen Rahmen groß bleibt. */
    val pictureInsetDp get() = between(14f, 6f)

    /** Alles über und unter Rahmen und Balken bzw. Satz. */
    val chromeDp get() = topGapDp + bottomGapDp + 2 * coverDp + 2 * pagePadVerticalDp + frameToBarsDp

    private fun between(roomy: Float, tight: Float): Float = roomy + (tight - roomy) * squeeze

    companion object {
        /** Niedriger liest der gestrichelte Rahmen nicht mehr als Platz für ein Bild. */
        const val MinFrameDp = 64f

        /** Mehr Zeilen Balken braucht kein ausgelieferter Satz (`SentenceBarSizingTest`). */
        const val ReferenceRows = 3

        /**
         * So viel Höhe verlangt der Trainer von der Bühne für Lautsprecher und Buch, bevor
         * der Antwortblock seinen Leerraum unter den Karten bekommt. Erreicht ab rund
         * 740 dp Bildschirmhöhe allein durch die 58 % aus `ExerciseStage`; darunter rücken
         * die Karten so weit nach unten, wie es fehlt.
         */
        const val StagePromptDp = 328f

        private val Roomy = SentenceBookSizing(0f)
        private val Tight = SentenceBookSizing(1f)

        /**
         * @param heightDp Höhe, die das Buch samt seiner Luft bekommt.
         * @param sentenceDp Höhe des Satzes als Text (ohne deutsches TTS), `null` mit Balken.
         */
        fun fit(heightDp: Float, sentenceDp: Float? = null): SentenceBookSizing {
            fun frame(sizing: SentenceBookSizing) =
                heightDp - sizing.chromeDp - (sentenceDp ?: barsDp(sizing.barRowGapDp))
            val roomy = frame(Roomy)
            if (roomy >= MinFrameDp) return Roomy
            // Alle Maße hängen linear an squeeze, also auch die Rahmenhöhe.
            return SentenceBookSizing(((MinFrameDp - roomy) / (frame(Tight) - roomy)).coerceIn(0f, 1f))
        }

        private fun barsDp(rowGapDp: Float) =
            ReferenceRows * SentenceBarSizing.BarHeightDp + (ReferenceRows - 1) * rowGapDp

        /**
         * Schriftgrößen des Satzes ohne deutsches TTS, größte zuerst (`headlineSmall`). Die
         * erste, bei der dem Rahmen [MinFrameDp] bleibt, gewinnt: auf einem kurzen Gerät mit
         * großer Systemschrift ist der Satz sonst vier Zeilen hoch und der Rahmen weg. Den
         * Satz liest ein Erwachsener vor; 16sp wachsen weiter mit der Systemschrift.
         */
        val SentenceSp = listOf(24f, 22f, 20f, 18f, 16f)

        /** Zeilenhöhe des Satzes als Vielfaches der Schriftgröße (`headlineSmall`: 32/24). */
        const val SentenceLineEm = 32f / 24f
    }
}
