package app.abcvorschule.ui.exercise

/**
 * Die Trommel-Sperre: nach einem Fehlversuch zählen weitere Fehlversuche [windowMs] lang
 * nicht. Fünf schnelle Tipps auf dieselbe falsche Kachel waren sonst fünf gemeldete
 * Fehler und fünfmal der Klang, und im Satz-Versteher begann der Satz jedes Mal neu.
 * Ein richtiger Treffer geht nie durch diese Regel — er zählt immer sofort.
 *
 * Compose-frei, die Uhr kommt vom Aufrufer; pro Runde eine neue Instanz.
 */
class MissLockout(private val windowMs: Long = DefaultWindowMs) {
    private var lockedUntilMs = Long.MIN_VALUE

    /**
     * Meldet einen Fehlversuch zum Zeitpunkt [nowMs]. `true`: er zählt (und sperrt ab
     * jetzt); `false`: er fällt in die Sperre und wird verschluckt. Verschluckte Tipps
     * verlängern die Sperre nicht — Dauertrommeln gibt höchstens einen Klang je Fenster.
     */
    fun registerMiss(nowMs: Long): Boolean {
        if (nowMs < lockedUntilMs) return false
        lockedUntilMs = nowMs + windowMs
        return true
    }

    companion object {
        const val DefaultWindowMs = 300L
    }
}
