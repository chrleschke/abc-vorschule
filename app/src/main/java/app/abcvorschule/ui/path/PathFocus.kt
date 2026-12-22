package app.abcvorschule.ui.path

import app.abcvorschule.content.Lesson
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where the path's attention sits: which node the fog ring ("you are here") stands
 * on, how long it takes to move to the next one, and how far the trail has to scroll
 * to keep it in view. "Marker" below is that position — until October 2026 a pin
 * that hopped, now the ring that fades out at the old sign and grows in at the new.
 *
 * Pure math on purpose — the whole focus logic is JVM-unit-testable, and nothing
 * here may depend on Compose.
 */
internal object PathFocus {
    /** Millis per node hopped, clamped so a multi-node jump stays a hop, not a trek. */
    private const val HopMillisPerNode = 750f
    const val MinHopMillis = 600
    const val MaxHopMillis = 1500

    /**
     * Beat before the hop starts. The point of the animation is "I came from there,
     * that one is next", and that needs the eye to land on the old sign first — a ring
     * that has already moved by the time the path is on screen shows only the second
     * half of the sentence.
     */
    const val HopStartDelayMillis = 400L

    /**
     * After a lesson played to the end the old sign celebrates first
     * ([PathCelebration]); the hop waits until its stars are on their way out.
     */
    const val FinishedHopStartDelayMillis = 1150L

    fun hopStartDelayMillis(finished: Boolean): Long =
        if (finished) FinishedHopStartDelayMillis else HopStartDelayMillis

    /**
     * Where in the viewport the focused node is parked, as a fraction of its height.
     * Above the middle, because the trail runs downwards: the sign the child is
     * walking *towards* is always the one below, and it has to come into view with
     * the marker.
     */
    private const val ViewportAnchor = 0.42f

    /**
     * The node the marker stands on: the highlighted lesson
     * ([app.abcvorschule.progress.LessonGating.nextLesson]), or -1 on an empty path.
     *
     * The same index doubles as the trail's warm/cold boundary: finishing a lesson
     * moves the highlight to the next sign, and the trail lights up along with it.
     * That stretch — the dots between the finished sign and the next one — is exactly
     * "where you came from and what's next".
     */
    fun headIndex(lessons: List<Lesson>, highlightedLessonId: String?): Int =
        indexOf(lessons, highlightedLessonId) ?: -1

    fun indexOf(lessons: List<Lesson>, lessonId: String?): Int? =
        lessonId?.let { id -> lessons.indexOfFirst { it.id == id }.takeIf { it >= 0 } }

    /**
     * The node the marker takes its very first frame on when the path is entered.
     *
     * Normally the sign the child just came back from ([fromIndex]), so the hop to
     * [headIndex] reads as "I finished this one, that one is next". A from-lesson
     * *ahead* of the head — one the child picked further along and left again — must
     * not play that hop: on the first frame the trail would be warm all the way out to the
     * far sign, and the marker would then visibly walk BACKWARDS along it, which
     * reads as progress being taken away (§2: no punishment language, visual or
     * otherwise). The marker starts directly on the head instead; the detour lesson
     * shows its own progress on its own sign.
     *
     * Dasselbe gilt für einen Weg über mehr als [MaxHopNodes] Schilder — eine frühe
     * Lektion noch einmal gespielt, während das Ziel weit hinten liegt (alle 34 fertig,
     * Lektion 3 wiederholt: 31 Bögen und ~5200 dp Scroll in 1,5 s). Das ist kein
     * „von dort nach hier" mehr, sondern ein Rasen über den ganzen Pfad; der Marker
     * steht dann sofort auf dem Ziel.
     */
    fun markerStartIndex(fromIndex: Int?, headIndex: Int): Int =
        if (fromIndex != null && fromIndex in 0 until headIndex && hops(fromIndex.toFloat(), headIndex)) {
            fromIndex
        } else {
            headIndex
        }

    /** Weiter als so viele Schilder hüpft der Marker nicht — er steht dann direkt am Ziel. */
    const val MaxHopNodes = 3

    /** Ob der Marker den Weg von [from] zum Schild [to] läuft (true) oder springt (false). */
    fun hops(from: Float, to: Int): Boolean = abs(to - from) <= MaxHopNodes

    fun hopMillis(from: Float, to: Float): Int =
        (abs(to - from) * HopMillisPerNode).roundToInt().coerceIn(MinHopMillis, MaxHopMillis)

    /**
     * Scroll offset that parks [nodeY] at [ViewportAnchor] of the viewport, clamped
     * to what the content actually allows — the first and last nodes simply sit
     * wherever the ends of the trail put them.
     */
    fun scrollTarget(nodeY: Float, viewportHeight: Int, maxScroll: Int): Int {
        if (maxScroll <= 0) return 0
        return (nodeY - viewportHeight * ViewportAnchor).roundToInt().coerceIn(0, maxScroll)
    }

    /**
     * Scroll offset for *entering* the path while a hop is still pending.
     *
     * [scrollTarget] alone parks the NEW head sign at [ViewportAnchor] — but the
     * hop starts on the OLD sign, one node spacing (~168dp) further up plus the
     * sign and its badges ([hopHeadroom], ~66dp) above its node. At anchor 0.42
     * that start is cut off on any viewport below ~557dp and completely off
     * screen below ~400dp: the hop would play where nobody can see it, and
     * "where the child came from" (§5) is the whole point of the hop. This target
     * additionally keeps the hop's start inside the viewport; the caller then
     * animates from here to [scrollTarget] in step with the hop, which is still
     * the entry scroll — not a yank back of a child who scrolled ahead.
     *
     * `min`, not a replacement: on viewports tall enough that the plain target
     * already shows the hop's start, this IS the plain target, and the follow-up
     * animation degenerates to nothing.
     */
    fun entryScrollTarget(
        fromNodeY: Float,
        headNodeY: Float,
        hopHeadroom: Float,
        viewportHeight: Int,
        maxScroll: Int,
    ): Int {
        if (maxScroll <= 0) return 0
        val headTarget = scrollTarget(headNodeY, viewportHeight, maxScroll)
        val hopStartTop = (minOf(fromNodeY, headNodeY) - hopHeadroom).roundToInt()
        return minOf(headTarget, hopStartTop).coerceIn(0, maxScroll)
    }

    /**
     * The sign that turns its cubes: of the [eligible] ones, the one whose node lies
     * nearest to [ViewportAnchor] — the same line [scrollTarget] parks the head on, so
     * after entering the path it is the current sign, and a child who scrolls hands
     * the turn on to whatever sign comes to rest there. Measured on the node, not on
     * the sign's middle: the sign stands above its node, and its middle would hand a
     * resting head's turn to the sign below it.
     *
     * While the path rests where [scrollTarget] parked the head, the head turns even if
     * another node lies closer to the line: at both ends of the path the scroll clamps,
     * and the first sign can never reach the line. Without this the second sign would
     * turn on a fresh install, right below the one the arrow points at.
     *
     * Null when no eligible node is inside the viewport — nothing turns off screen.
     *
     * @param nodeYs Node positions in scroll-content coordinates.
     */
    fun turningIndex(
        nodeYs: List<Float>,
        eligible: List<Boolean>,
        scroll: Int,
        viewportHeight: Int,
        maxScroll: Int,
        headIndex: Int,
    ): Int? {
        if (viewportHeight <= 0) return null
        val headY = nodeYs.getOrNull(headIndex)
        if (headY != null && eligible.getOrElse(headIndex) { false } &&
            scroll == scrollTarget(headY, viewportHeight, maxScroll)
        ) {
            return headIndex
        }
        val anchor = scroll + viewportHeight * ViewportAnchor
        return nodeYs.indices
            .filter { eligible.getOrElse(it) { false } && nodeYs[it] in scroll.toFloat()..(scroll + viewportHeight).toFloat() }
            .minByOrNull { abs(nodeYs[it] - anchor) }
    }
}
