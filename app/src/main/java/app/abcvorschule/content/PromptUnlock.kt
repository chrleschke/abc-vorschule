package app.abcvorschule.content

/**
 * Welcher Index von [round]s gesprochenen Prompt-Teilen (siehe
 * SessionViewModel.currentPromptParts) die Interaktion freigibt — nachfolgende
 * Teile laufen unabhängig davon zu Ende weiter.
 *
 * Wort-Detektiv ist die einzige Runde, deren Ansage nach dem eigentlichen Inhalt
 * (Ziel-Buchstabe/-Laut, Index 1) noch weiterläuft: Konnektor + Wort folgen. Bei
 * jeder anderen Runde IST die ganze Ansage der eigentliche Inhalt, ihr letzter Teil
 * ist also zugleich ihr Freigabe-Punkt.
 */
object PromptUnlock {
    /**
     * Ruht die Aufgabe während der Ansage (PRODUCT_PRINCIPLES §7)? Nur, wo das Gesuchte
     * allein in der Stimme steckt und jeder Tipp davor Raten wäre. Wort-Bauer,
     * Satz-Architekt und Silben-Verschmelzer zeigen ihre Aufgabe: Bild, Rahmen und
     * Kacheln liegen da, das Kind darf sofort greifen.
     */
    fun locksDuringPrompt(round: TrainerRound?): Boolean = when (round) {
        is WordBuildRound, is SentenceOrderRound, is SyllableMergeRound -> false
        else -> true
    }

    fun unlockIndex(round: TrainerRound, parts: List<String>): Int {
        if (parts.isEmpty()) return 0
        return when (round) {
            is SymbolInWordRound -> 1.coerceAtMost(parts.lastIndex)
            else -> parts.lastIndex
        }
    }
}
