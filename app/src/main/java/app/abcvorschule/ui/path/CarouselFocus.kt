package app.abcvorschule.ui.path

import app.abcvorschule.content.Lesson
import kotlin.math.abs

/**
 * Welche Karte des Karussells vorn steht. Reine Mathematik, ohne Compose.
 */
internal object CarouselFocus {
    /** Nach der Feier ([PathCelebration]) wandert das Karussell weiter. */
    const val AdvanceDelayMillis = 1150L

    /** Verkleinerung und Abdunklung einer Karte, die nicht vorn steht. */
    private const val SideShrink = 0.12f
    private const val SideShade = 0.34f

    fun indexOf(lessons: List<Lesson>, lessonId: String?): Int? =
        lessonId?.let { id -> lessons.indexOfFirst { it.id == id }.takeIf { it >= 0 } }

    /**
     * Die Karte beim Öffnen: die, von der das Kind gerade kommt, sonst die markierte
     * Lektion ([app.abcvorschule.progress.LessonGating.nextLesson]).
     */
    fun startPage(lessons: List<Lesson>, fromLessonId: String?, highlightedLessonId: String?): Int =
        indexOf(lessons, fromLessonId) ?: indexOf(lessons, highlightedLessonId) ?: 0

    /**
     * Wohin das Karussell nach dem Öffnen von selbst weiterläuft, oder null, wenn es
     * stehen bleibt. Nur eine zu Ende gespielte Lektion führt weiter: wer mittendrin
     * herausgeht, findet seine Karte dort wieder, wo er sie verlassen hat. Ist alles
     * geschafft, gibt es kein nächstes Ziel mehr.
     */
    fun advanceTarget(startPage: Int, headIndex: Int?, finished: Boolean, allFinished: Boolean): Int? =
        headIndex.takeIf { finished && !allFinished && it != startPage }

    /** @param distance Abstand der Karte von der Mitte, in Karten. */
    fun scale(distance: Float): Float = 1f - SideShrink * abs(distance).coerceAtMost(1f)

    fun shade(distance: Float): Float = SideShade * abs(distance).coerceAtMost(1f)
}
