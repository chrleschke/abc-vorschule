package app.abcvorschule.ui.exercise

/**
 * Das fertige Wort des Wort-Bauers: die Rahmen schließen ihre Lücken und werden **eine**
 * Fläche, die Bausteine rücken in ihr zum Wort zusammen (PRODUCT_PRINCIPLES §10).
 *
 * Bis Dezember 2026 blendete die Rahmenreihe weg und eine schmalere, niedrigere Textzeile
 * darüber ein — zwei Größen übereinander, und das Bild sprang. Jetzt bleiben Höhe,
 * Schrift und Mitte stehen; es gibt keinen Tausch mehr, nur diesen einen Weg.
 *
 * Der Satz-Architekt nimmt denselben Weg: seine Bausteine sind Wörter, seine Rahmen Pegs.
 *
 * Alles in px, waagerecht, im Koordinatensystem der Reihe. Compose-frei wie [SlotFillMorph].
 */
object WordMergeMorph {
    /** Fläche links und rechts vom fertigen Wort. */
    const val WordPaddingDp = 18f

    data class Span(val left: Float, val right: Float) {
        val center: Float get() = (left + right) / 2f
        val width: Float get() = right - left
    }

    /** Wo die Rahmen stehen: mittig, wie `Row` mit `spacedBy(gap, CenterHorizontally)`. */
    fun frames(available: Float, widths: List<Float>, gap: Float): List<Span> {
        var x = (available - widths.sum() - gap * (widths.size - 1).coerceAtLeast(0)) / 2f
        return widths.map { w -> Span(x, x + w).also { x += w + gap } }
    }

    /**
     * Wo die Bausteine im fertigen Wort stehen. [starts] sind ihre Anfänge im gesetzten
     * Wort (mit Unterschneidung), [wordWidth] dessen Breite.
     */
    fun letters(available: Float, starts: List<Float>, wordWidth: Float): List<Span> {
        val left = (available - wordWidth) / 2f
        return starts.indices.map { i ->
            Span(left + starts[i], left + (starts.getOrNull(i + 1) ?: wordWidth))
        }
    }

    /** Die Fläche des Bausteins [index] bei [merge] (0 = Rahmen, 1 = Teil der Wortfläche). */
    fun plate(frames: List<Span>, letters: List<Span>, index: Int, padding: Float, merge: Float): Span {
        val from = frames[index]
        val to = letters[index]
        val toLeft = if (index == 0) to.left - padding else to.left
        val toRight = if (index == frames.lastIndex) to.right + padding else to.right
        return Span(lerp(from.left, toLeft, merge), lerp(from.right, toRight, merge))
    }

    fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t
}
