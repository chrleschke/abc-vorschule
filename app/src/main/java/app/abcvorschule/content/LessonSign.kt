package app.abcvorschule.content

/**
 * One sound on a lesson card, in its capital form, with its picture.
 *
 * @param emoji The Anlaut picture from the lesson's own Spurensucher round for this
 * sound ("M wie Mond" → 🌙), or null when the lesson does not trace it.
 */
data class SignBlock(val atomId: String, val glyph: String, val emoji: String?)

/**
 * What the card of a lesson shows: every focus sound with its picture, plus a
 * "Wiederholung" flag for the ↻ badge.
 */
data class LessonSign(val blocks: List<SignBlock>, val review: Boolean)

/**
 * Derives a lesson's [LessonSign] from the pack.
 *
 * Deterministic by design — no Random, no shuffling. The same lesson always yields
 * the same blocks in the same order, so the start screen does not rearrange itself between
 * two launches.
 *
 * Until October 2026 a sign showed the authored `nodeLabel` ("M a", "Ei w" — first
 * sound capital, the rest small, which read like a word that is none) and three
 * picture words from the lesson's later trainers, which named no sound at all. The
 * blocks now come from [Lesson.focusAtomIds] in their capital form (`ck` and `ß`
 * have none), and the picture is the Spurensucher's reward for that very sound: the
 * child hears "M wie Mond" after tracing and finds the same 🌙 on the card.
 * Showing the reward up front is deliberate now — it is the anchor, not a spoiler.
 */
object LessonSigns {
    /** Wiederholungslektionen tragen im autorierten Label ein „+" („M a+"). */
    private const val ReviewMarker = '+'

    fun forLesson(pack: ContentPack, lesson: Lesson): LessonSign {
        // Unbekannte taskIds bleiben stillschweigend liegen (der Validator meldet sie
        // an anderer Stelle) — deshalb hier selbst aus pack.tasks lesen statt tasksOf
        // zu rufen, das auf einer unbekannten Id wirft.
        val traceRounds = lesson.taskIds
            .mapNotNull { pack.tasks[it] as? LetterTraceSpec }
            .flatMap { it.rounds }
        val blocks = lesson.focusAtomIds.mapNotNull { atomId ->
            val atom = pack.atoms[atomId] ?: return@mapNotNull null
            SignBlock(
                atomId = atomId,
                glyph = atom.display,
                emoji = traceRounds.firstOrNull { it.atomId == atomId }?.rewardEmoji?.takeIf { it.isNotBlank() },
            )
        }
        return LessonSign(
            blocks = blocks.ifEmpty { fallbackBlocks(lesson.nodeLabel) },
            review = lesson.nodeLabel.trimEnd().endsWith(ReviewMarker),
        )
    }

    /**
     * A lesson without focus atoms (only a `planned` one can be) still needs blocks,
     * or its card would be empty: the label's tokens, capitalised, without
     * pictures.
     */
    private fun fallbackBlocks(nodeLabel: String): List<SignBlock> =
        nodeLabel.split(' ')
            .map { it.trim().trimEnd(ReviewMarker) }
            .filter { it.isNotEmpty() && it != "?" }
            .map { token ->
                SignBlock(atomId = "", glyph = token.replaceFirstChar { it.uppercase() }, emoji = null)
            }
}
