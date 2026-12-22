package app.abcvorschule.ui.shell

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * Was die Aufgabe sagt, solange noch die Rundenansage läuft (PRODUCT_PRINCIPLES §7,
 * „Bauen während der Ansage"). Im Wort-Bauer, Satz-Architekten und Silben-Verschmelzer
 * darf das Kind sofort greifen; die Stimme redet dabei weder über sich selbst noch bricht
 * sie ab: ein Echo wartet, bis die Ansage zu Ende ist, und nur das **letzte** wird dann
 * gesprochen — drei nachgeholte Silben hinkten der Hand hinterher. Die sofortige Antwort
 * auf die Tat sind Klang, Haptik und Bewegung.
 *
 * Eine Instanz je Runde. Compose-frei, nur vom Main-Thread benutzt.
 *
 * @param holds false für Runden mit Ansage-Sperre: dort läuft alles wie immer durch.
 */
internal class PromptEcho(private val holds: Boolean, private val speakNow: (String) -> Unit) {
    private val announcing = MutableStateFlow(false)
    private var held: String? = null
    private var closing = false

    fun promptStarted() {
        announcing.value = holds
    }

    fun promptEnded() {
        announcing.value = false
    }

    fun speak(text: String) {
        when {
            !announcing.value -> speakNow(text)
            // Der Erfolg wartet schon auf das Ende der Ansage; nichts darf ihm dazwischenreden.
            closing -> Unit
            else -> held = text
        }
    }

    /** Vor Lob und letztem Baustein: wartet die Ansage ab und verwirft das wartende Echo. */
    suspend fun awaitPrompt() {
        if (!announcing.value) return
        held = null
        closing = true
        try {
            announcing.first { !it }
        } finally {
            closing = false
        }
    }

    /** Spricht das wartende Echo nach jeder Ansage. Läuft, solange die Runde steht. */
    suspend fun releaseHeld() {
        announcing.collect { running ->
            if (!running) held?.let { text ->
                held = null
                speakNow(text)
            }
        }
    }
}
