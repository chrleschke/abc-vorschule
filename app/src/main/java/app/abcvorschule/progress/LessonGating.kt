package app.abcvorschule.progress

import app.abcvorschule.content.ContentPack
import app.abcvorschule.content.Lesson
import app.abcvorschule.content.LessonStatus

enum class LessonState {
    /** Declared in the Fibel order, content not authored yet. */
    Planned,

    /** Previous lesson not mastered yet. */
    Locked,

    /** Unlocked, never attempted. */
    Available,

    /** Attempted, at least one trainer still unsolved. */
    InProgress,

    /** Every trainer solved at least once. Stays replayable for review. */
    Mastered,
}

/**
 * Lesson unlocking derived entirely from stored task stats — no extra persistence.
 * An authored lesson opens once the previous authored lesson is **completed**
 * ([isCompleted]) — durchgespielt, nicht zwingend fehlerfrei. [LessonState.Mastered]
 * ist davon getrennt: es sagt „alles allein gelöst" und färbt das Schild, hält den
 * Pfad aber nicht mehr auf.
 */
object LessonGating {
    /**
     * [unlockAll] is the parent override: it lifts the progress lock, not the absence of
     * content — a [LessonState.Planned] lesson has no taskIds and would open an empty
     * trainer list, so it stays unplayable.
     */
    fun isPlayable(state: LessonState, unlockAll: Boolean = false): Boolean =
        state == LessonState.Available || state == LessonState.InProgress ||
            state == LessonState.Mastered || (unlockAll && state == LessonState.Locked)

    fun isMastered(pack: ContentPack, lesson: Lesson, progress: LearnerProgress): Boolean {
        val playableIds = pack.tasksOf(lesson).map { it.id }
        return playableIds.isNotEmpty() &&
            playableIds.all { (progress.taskStats[it]?.correct ?: 0) > 0 }
    }

    /**
     * Durchgespielt: jeder spielbare Trainer wurde zu Ende gebracht — richtig gelöst
     * **oder** über „Zeig mir" aufgelöst.
     *
     * Das ist die Bedingung, an der die Kette hängt, [isMastered] ist es
     * ausdrücklich nicht. 183 der 226 spielbaren Trainer im ausgelieferten Pack
     * haben genau eine Runde; ein einziges „Zeig mir" ließ dort `correct` für immer
     * auf 0 und sperrte die Folgelektion, obwohl das Kind die Lektion samt Feier zu
     * Ende gespielt hat — eine unsichtbare Strafe genau für das Kind, das die Hilfe
     * gebraucht hat, und ohne jeden Hinweis, wie sie aufzuheben wäre (PRODUCT_PRINCIPLES §8:
     * keine Strafen).
     *
     * Der Unterschied bleibt trotzdem sichtbar: das Schild wird erst
     * [LessonState.Mastered], wenn jeder Trainer wirklich allein gelöst wurde —
     * aufgelöst heißt weiterhin [LessonState.InProgress].
     */
    fun isCompleted(pack: ContentPack, lesson: Lesson, progress: LearnerProgress): Boolean {
        val playableIds = pack.tasksOf(lesson).map { it.id }
        return playableIds.isNotEmpty() &&
            playableIds.all {
                val stats = progress.taskStats[it]
                ((stats?.correct ?: 0) + (stats?.resolves ?: 0)) > 0
            }
    }

    fun isTouched(pack: ContentPack, lesson: Lesson, progress: LearnerProgress): Boolean =
        pack.tasksOf(lesson).map { it.id }.any { (progress.taskStats[it]?.attempts ?: 0) > 0 }

    fun stateOf(pack: ContentPack, progress: LearnerProgress, lessonId: String): LessonState =
        states(pack, progress).getValue(lessonId)

    /**
     * Deliberately checks the lesson's own progress *before* the order lock: with the
     * parent's "Reihenfolge frei wählbar" the child can play a lesson whose predecessor
     * is untouched, and what it did there is the stronger fact. Locked first meant a
     * finished lesson kept reporting [LessonState.Locked] — a dimmed sign with faint
     * silhouettes that never acknowledged the completion.
     *
     * [LessonState.Locked] therefore means "not reached in the Fibel order *and*
     * nothing done here yet". Two consequences, both intended:
     * - mastering a lesson out of order unlocks the one after it, since the chain
     *   below reads the same state;
     * - a lesson touched out of order stays playable after the parent switch goes
     *   off again. The child has already seen it; re-locking it would read as the
     *   app taking something away.
     */
    fun states(pack: ContentPack, progress: LearnerProgress): Map<String, LessonState> {
        var previousCompleted = true
        return pack.lessons.associate { lesson ->
            val completed = isCompleted(pack, lesson, progress)
            val state = when {
                lesson.status == LessonStatus.planned -> LessonState.Planned
                isMastered(pack, lesson, progress) -> LessonState.Mastered
                isTouched(pack, lesson, progress) -> LessonState.InProgress
                !previousCompleted -> LessonState.Locked
                else -> LessonState.Available
            }
            // Geplante Lektionen reichen den Stand ihres Vorgängers durch. Eine autorierte
            // Lektion hat immer Trainer (`ContentValidator`: beginnt mit letter_trace).
            if (lesson.status == LessonStatus.authored) previousCompleted = completed
            lesson.id to state
        }
    }

    /**
     * The lesson the path should highlight: the first **open** authored lesson — playable
     * in the Fibel order and not yet [isCompleted] — after the one the child finished
     * last ([LearnerProgress.lastFinishedLessonId]); without one, or with nothing open
     * after it, the first open lesson overall.
     *
     * Completed, not mastered: a lesson played to the end with „Zeig mir" stays
     * [LessonState.InProgress], and as long as the highlight waited for mastery it
     * stood still on exactly the lesson the child had just finished. Children tap the
     * marked sign, so they played it again and again.
     *
     * The parent's unlock switch does not widen the candidates (a locked lesson is
     * never "next"), but a lesson the child finished out of order moves the highlight
     * on from there — the child hopped ahead, and pointing back to the first gap
     * would read as being sent back.
     */
    fun nextPlayable(pack: ContentPack, progress: LearnerProgress): Lesson? {
        val states = states(pack, progress)
        val lessons = pack.authoredLessons
        val open = openIndices(pack, progress, states)
        val finishedAt = lessons.indexOfFirst { it.id == progress.lastFinishedLessonId }
        val index = open.firstOrNull { finishedAt >= 0 && it > finishedAt } ?: open.firstOrNull()
        return index?.let(lessons::get) ?: lessons.lastOrNull { isPlayable(states.getValue(it.id)) }
    }

    /**
     * Alles geschafft: keine autorierte Lektion ist mehr offen. [nextPlayable] fällt dann
     * auf die letzte spielbare Lektion zurück, damit der Pfad weiß, wo er steht — eine
     * Aufforderung ist das aber nicht mehr: Pfeil und Nebelring bleiben in diesem Fall
     * aus, sonst bäten sie dauerhaft darum, die letzte Lektion noch einmal zu spielen.
     */
    fun allFinished(pack: ContentPack, progress: LearnerProgress): Boolean =
        pack.authoredLessons.isNotEmpty() && openIndices(pack, progress, states(pack, progress)).isEmpty()

    /** Indizes (in `authoredLessons`) der offenen Lektionen: erreicht, spielbar, nicht durchgespielt. */
    private fun openIndices(
        pack: ContentPack,
        progress: LearnerProgress,
        states: Map<String, LessonState>,
    ): List<Int> {
        val lessons = pack.authoredLessons
        return lessons.indices.filter { i ->
            val state = states.getValue(lessons[i].id)
            (state == LessonState.Available || state == LessonState.InProgress) &&
                !isCompleted(pack, lessons[i], progress)
        }
    }
}
