package app.abcvorschule.ui.exercise

import app.abcvorschule.progress.ParentMode
import app.abcvorschule.progress.ScaffoldLevel
import kotlin.random.Random

object MathHinting {
    /** So weit liegt eine falsche Zahl höchstens neben der richtigen. */
    const val MaxDistractorDistance = 3

    /** Zahlenraum der Kacheln, wie der Deckel im ContentValidator. */
    private val ChoiceRange = 1..30

    /**
     * Drei verschiedene Zahlen samt Lösung, in zufälliger Reihenfolge. Zuerst wird
     * gewürfelt, ob die Lösung die kleinste, mittlere oder größte ist: mit festen
     * Nachbarn (n−1, n, n+1) war sie immer die mittlere und damit ohne Rechnen zu finden.
     */
    fun threeChoices(answer: Int, random: Random): List<Int> {
        val below = (answer - MaxDistractorDistance until answer).filter { it in ChoiceRange }
        val above = (answer + 1..answer + MaxDistractorDistance).filter { it in ChoiceRange }
        val smallerCount = (0..2).filter { it <= below.size && 2 - it <= above.size }.random(random)
        val distractors = below.shuffled(random).take(smallerCount) +
            above.shuffled(random).take(2 - smallerCount)
        return (distractors + answer).shuffled(random)
    }

    /**
     * Ab diesem Ergebnis wird getippt statt gewählt — das Band `hard`
     * (ProgressionEngine.bandFor) beginnt bei 11.
     */
    const val TypedAnswerFrom = 11

    /** Lobt die Erfolgs-Zeremonie diesen Versuch? Nur eine selbst gefundene Antwort. */
    fun praises(attempt: MathAttempt): Boolean =
        attempt.correct && !attempt.resolved

    /**
     * Getippt wird bei fortgeschrittenem Scaffold — oder sobald das Ergebnis über
     * zehn liegt. Die zweite Hälfte prüft den *Eltern-Modus*, nicht das abgeleitete
     * Scaffold: der Default ist [ParentMode.Auto], und dort startet ein frisches Kind
     * auf [ScaffoldLevel.Beginner]. Gegen das Scaffold geprüft würde die Regel beim
     * Normalnutzer also nie greifen. Nur ein ausdrücklich gesetztes
     * [ParentMode.Beginner] behält überall die Kacheln — Elternentscheidung schlägt
     * Aufgabenschwere.
     */
    fun inputFor(scaffold: ScaffoldLevel, parentMode: ParentMode, answer: Int): MathInputMode {
        val typed = scaffold == ScaffoldLevel.Advanced ||
            (parentMode != ParentMode.Beginner && answer >= TypedAnswerFrom)
        return if (typed) MathInputMode.Typed else MathInputMode.Tiles
    }
}

/** Wie die Antwort einer Rechenrunde eingegeben wird. */
enum class MathInputMode { Tiles, Typed }
