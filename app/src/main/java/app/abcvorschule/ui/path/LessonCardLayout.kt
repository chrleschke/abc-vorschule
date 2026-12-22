package app.abcvorschule.ui.path

import kotlin.math.max
import kotlin.math.min

/**
 * Maße einer Lektionskarte in dp, ohne Compose. Die Karte ist ein gemaltes Ding in der
 * Landschaft und wächst nicht mit der Schriftgröße des Systems (dp-feste Schrift auf
 * einem Bildobjekt ist die erlaubte Ausnahme; TalkBack sagt die Laute an).
 */
internal object LessonCardLayout {
    /** Entwurfsbreite; alle Maße darin skalieren mit der wirklichen Kartenbreite. */
    const val DesignWidth = 276f
    private const val DesignHeight = 440f
    private const val MaxWidth = 340f

    /** Anteil der Bildschirmbreite: links und rechts schauen die Nachbarkarten herein. */
    private const val WidthShare = 0.65f

    /** So viel Höhe bleibt frei, damit Abzeichen und Schein nicht anstoßen. */
    private const val HeightShare = 0.92f

    /** Flacher wird die Karte nicht, sie wird dann schmaler. */
    private const val MinAspect = 1.2f

    const val PaddingDp = 16f
    const val GapDp = 12f

    /** Zeilenhöhe der Lernschrift als Vielfaches der Schriftgröße. */
    const val GlyphLine = 1.2f

    data class CardSize(val width: Float, val height: Float) {
        val unit: Float get() = width / DesignWidth
    }

    fun card(availableWidth: Float, availableHeight: Float): CardSize {
        val maxHeight = availableHeight * HeightShare
        val width = minOf(availableWidth * WidthShare, MaxWidth, maxHeight / MinAspect)
        return CardSize(width, min(width * DesignHeight / DesignWidth, maxHeight))
    }

    /** Zwei Laute nebeneinander, bei dreien steht der erste allein oben. */
    fun <T> rows(items: List<T>): List<List<T>> = when (items.size) {
        0 -> emptyList()
        1, 2 -> listOf(items)
        3 -> listOf(items.take(1), items.drop(1))
        else -> items.chunked(2)
    }

    /**
     * Schriftgröße für alle Laute der Karte. Eine gemeinsame, sonst läse sich der
     * kleinere als der unwichtigere; der breiteste („Sch") gibt sie vor.
     */
    fun glyphDp(card: CardSize, glyphs: List<String>): Float {
        val rows = rows(glyphs)
        if (rows.isEmpty()) return 0f
        val base = when (glyphs.size) {
            1 -> 116f
            2 -> 92f
            else -> 56f
        } * card.unit
        val fitting = rows.flatten().minOf { glyph -> cellWidth(card, rows.maxOf { it.size }) / glyphEm(glyph) }
        return minOf(base, fitting, cellHeight(card, rows.size) * 0.36f)
    }

    fun cellWidth(card: CardSize, columns: Int): Float =
        (card.width - (2 * PaddingDp + (columns - 1) * GapDp) * card.unit) / columns

    fun cellHeight(card: CardSize, rows: Int): Float =
        (card.height - (2 * PaddingDp + (rows - 1) * GapDp) * card.unit) / rows

    /**
     * Vorschub in em im fetten Schnitt der Lernschrift (silbo_fibel_bold.ttf). Unbekannte
     * Zeichen zählen so breit wie das breiteste, ein neues Graphem wird also eher zu klein.
     */
    private val advanceEm = mapOf(
        'A' to 0.725f, 'B' to 0.676f, 'C' to 0.676f, 'D' to 0.725f, 'E' to 0.592f, 'F' to 0.586f,
        'G' to 0.719f, 'H' to 0.74f, 'I' to 0.286f, 'J' to 0.503f, 'K' to 0.698f, 'L' to 0.552f,
        'M' to 0.906f, 'N' to 0.754f, 'O' to 0.732f, 'P' to 0.623f, 'Q' to 0.754f, 'R' to 0.674f,
        'S' to 0.607f, 'T' to 0.618f, 'U' to 0.728f, 'V' to 0.715f, 'W' to 1.042f, 'X' to 0.667f,
        'Y' to 0.666f, 'Z' to 0.61f, 'Ä' to 0.725f, 'Ö' to 0.732f, 'Ü' to 0.728f,
        'c' to 0.499f, 'f' to 0.391f, 'h' to 0.603f, 'i' to 0.312f, 'k' to 0.556f, 'p' to 0.603f,
        'u' to 0.608f, 'ß' to 0.694f,
    )

    fun glyphEm(glyph: String): Float =
        max(0.3f, glyph.sumOf { (advanceEm[it] ?: 1.042f).toDouble() }.toFloat())
}
