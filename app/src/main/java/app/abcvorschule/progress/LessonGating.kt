package app.abcvorschule.progress

import app.abcvorschule.content.ContentPack
import app.abcvorschule.content.Lesson

enum class LessonState {
    /** Hier hat das Kind noch nichts getan. Genauso antippbar wie alle anderen. */
    Available,

    /** Angefangen, oder zu Ende gespielt, aber nicht jeder Trainer allein gelöst. */
    InProgress,

    /** Jeder Trainer mindestens einmal allein gelöst. */
    Mastered,
}

/**
 * Was der Pfad über die Lektionen weiß. Seit Dezember 2026 sperrt er nichts mehr: jede
 * autorierte Lektion ist immer spielbar. Übrig sind drei getrennte Fragen:
 *
 * - **Zustand** ([states]): Was hat das Kind hier getan? Er bestimmt das Abzeichen.
 * - **Beendet** ([finishedIds]): Hat es das Ende der Lektion erreicht, egal wie viele
 *   Trainer es übersprungen hat? Daran hängt, welche Karte als nächste leuchtet.
 * - **Weiter** ([nextLesson]): Welche Lektion markiert die Startseite?
 *
 * Geplante Lektionen ohne Inhalt kommen hier nicht vor und stehen nicht auf dem Pfad.
 */
object LessonGating {
    fun isMastered(pack: ContentPack, lesson: Lesson, progress: LearnerProgress): Boolean {
        val playableIds = pack.tasksOf(lesson).map { it.id }
        return playableIds.isNotEmpty() &&
            playableIds.all { (progress.taskStats[it]?.correct ?: 0) > 0 }
    }

    /**
     * Die zu Ende gespielten Lektionen.
     *
     * Spielstände von vor Dezember 2026 führen die Liste noch nicht
     * ([LearnerProgress.finishedLessonIds] ist null). Für sie gilt die alte Regel: jeder
     * Trainer gelöst oder über „Zeig mir" aufgelöst, dazu die zuletzt beendete Lektion.
     */
    fun finishedIds(pack: ContentPack, progress: LearnerProgress): Set<String> =
        progress.finishedLessonIds ?: pack.authoredLessons
            .filter { it.id == progress.lastFinishedLessonId || everyTaskEnded(pack, it, progress) }
            .mapTo(mutableSetOf()) { it.id }

    private fun everyTaskEnded(pack: ContentPack, lesson: Lesson, progress: LearnerProgress): Boolean {
        val tasks = pack.tasksOf(lesson)
        return tasks.isNotEmpty() && tasks.all {
            val stats = progress.taskStats[it.id]
            stats != null && stats.correct + stats.resolves > 0
        }
    }

    fun states(pack: ContentPack, progress: LearnerProgress): Map<String, LessonState> {
        val finished = finishedIds(pack, progress)
        return pack.authoredLessons.associate { lesson ->
            val begun = lesson.id in finished ||
                lesson.id in progress.pausedSessions ||
                pack.tasksOf(lesson).any { (progress.taskStats[it.id]?.attempts ?: 0) > 0 }
            lesson.id to when {
                isMastered(pack, lesson, progress) -> LessonState.Mastered
                begun -> LessonState.InProgress
                else -> LessonState.Available
            }
        }
    }

    /**
     * Die Lektion, die der Pfad markiert: die erste noch nicht beendete **hinter** der
     * zuletzt beendeten; gibt es dahinter keine, die erste nicht beendete überhaupt.
     * Ist alles beendet, die letzte — dort steht der Pfad dann nur noch
     * ([allFinished]).
     *
     * Beendet, nicht gemeistert: solange die Markierung auf fehlende Sterne wartete,
     * blieb sie auf der gerade gespielten Lektion stehen, und Kinder tippen das
     * markierte Schild an. Sie spielten dieselbe Lektion immer wieder.
     */
    fun nextLesson(pack: ContentPack, progress: LearnerProgress): Lesson? {
        val lessons = pack.authoredLessons
        val finished = finishedIds(pack, progress)
        val lastFinished = lessons.indexOfFirst { it.id == progress.lastFinishedLessonId }
        return lessons.drop(lastFinished + 1).firstOrNull { it.id !in finished }
            ?: lessons.firstOrNull { it.id !in finished }
            ?: lessons.lastOrNull()
    }

    fun finishedCount(pack: ContentPack, progress: LearnerProgress): Int {
        val finished = finishedIds(pack, progress)
        return pack.authoredLessons.count { it.id in finished }
    }

    /**
     * Alles beendet. Der Schein um die aktuelle Karte bleibt dann aus, sonst bäte er dauerhaft
     * darum, die letzte Lektion noch einmal zu spielen.
     */
    fun allFinished(pack: ContentPack, progress: LearnerProgress): Boolean =
        pack.authoredLessons.isNotEmpty() && finishedCount(pack, progress) == pack.authoredLessons.size

    /** Das Ende der Lektion ist erreicht: sie zählt als beendet und beginnt nächstes Mal von vorn. */
    fun finish(pack: ContentPack, progress: LearnerProgress, lessonId: String): LearnerProgress =
        progress.copy(
            unfinishedSession = null,
            pausedSessions = progress.pausedSessions - lessonId,
            lastFinishedLessonId = lessonId,
            finishedLessonIds = finishedIds(pack, progress) + lessonId,
        )

    /**
     * Merkt sich, wo das Kind in einer Lektion steht. Der Anfang einer Lektion ist keine
     * Lesestelle: ein versehentlich geöffnetes Schild gilt nicht als angefangen.
     *
     * Hält nebenbei [LearnerProgress.finishedLessonIds] fest. Ab der ersten geöffneten
     * Lektion zählt damit nur noch das erreichte Ende, nicht mehr die alte Ableitung —
     * die hielte eine Lektion schon für beendet, wenn das Kind sie mitten im letzten
     * Trainer verlässt.
     */
    fun pause(pack: ContentPack, progress: LearnerProgress, session: SessionSnapshot): LearnerProgress {
        val atStart = session.trainerIndex == 0 && session.roundIndex == 0
        return progress.copy(
            unfinishedSession = session,
            pausedSessions = if (atStart) {
                progress.pausedSessions - session.lessonId
            } else {
                progress.pausedSessions + (session.lessonId to session)
            },
            finishedLessonIds = finishedIds(pack, progress),
        )
    }

    /** Die Lesestelle einer Lektion, oder null, wenn sie von vorn beginnt. */
    fun pausedSession(pack: ContentPack, progress: LearnerProgress, lessonId: String): SessionSnapshot? {
        // Ältere Spielstände kennen nur die eine zuletzt verlassene Lektion.
        val session = progress.pausedSessions[lessonId]
            ?: progress.unfinishedSession?.takeIf { it.lessonId == lessonId }
        return session?.takeIf { it.packId == pack.manifest.packId }
    }
}
