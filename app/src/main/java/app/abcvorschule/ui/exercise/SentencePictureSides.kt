package app.abcvorschule.ui.exercise

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * Welche Seite die richtige Karte des Satz-Verstehers bekommt. Deterministisch
 * aus einem Runden-Seed (Hash des Satzes), damit die Zuordnung über
 * Recompositions stabil bleibt und kein Autoren-Bias entsteht.
 *
 * [TrayOrder.arrange] ist hier bewusst NICHT wiederverwendet: es garantiert
 * "nie exakt die Lösungsreihenfolge" und würde bei zwei Karten die richtige
 * systematisch auf eine Seite legen.
 */
object SentencePictureSides {
    fun correctOnLeft(seed: Int): Boolean {
        var h = seed * 0x2545F491
        h = h xor (h ushr 13)
        return (h and 1) == 0
    }
}

/**
 * Emoji-Größe der Bildkarten: gestaffelt nach Zahl der Bilder *und*
 * gedeckelt auf die real verfügbare Kartenbreite. Compose-frei, damit die Rechnung
 * testbar bleibt; echt gemessen wird sie im `SentencePictureFitTest` (instrumentiert).
 *
 * Der Breitendeckel ist der eigentliche Fix: vorher setzte die Karte ihre Emoji-
 * Reihe fest in 110/76/56sp. Auf einem schmalen Gerät oder bei System-Schrift-
 * skalierung über 1.0 passte die Reihe dann nicht mehr in eine Zeile, und weil
 * der `Text` `maxLines = 1` hat, wurde die zweite Zeile erzeugt, aber nie
 * gezeichnet: das letzte Emoji verschwand. Bei 16 der 72 ausgelieferten Runden
 * unterscheiden sich die beiden Karten nur durch dieses letzte Emoji — dort sah
 * das Kind zwei identische Karten und konnte die Runde nicht lösen.
 */
object SentencePictureCardSizing {
    /**
     * Vorschub eines Emoji-Glyphen als Vielfaches seiner Schriftgröße. Keine Schätzung:
     * in `res/font/silbo_emoji.ttf` ist jeder Glyph 2550/2048 = 1,2451 em breit, hier
     * knapp aufgerundet, weil Skia den Vorschub der Bitmap-Glyphen auf ganze Pixel
     * rundet. `SentencePictureSidesTest` liest den Wert aus der Schriftdatei nach. Bis
     * Dezember 2026 stand hier 1.2 — zu wenig, und bei Systemschrift 1.0 schnitt die
     * Karte das letzte Bild an. (Bei 1.3 fiel es nicht auf: Android vergrößert große
     * Schrift weniger als kleine, die Reihe wurde dort schmaler als gerechnet.)
     */
    const val EmojiAdvanceEm = 1.25f

    /**
     * Absolute Untergrenze, damit nie 0 (oder Negatives) herauskommt, wenn die Breite
     * vor der ersten Messung noch 0 ist. Bewusst *unter* jeder Größe, die das
     * ausgelieferte Layout tatsächlich erzeugt (auf dem schmalsten unterstützten
     * Gerät sind es bei drei Emojis noch 31sp): ein Boden oberhalb des Breitenbudgets
     * würde genau den Überlauf zurückholen, gegen den der Deckel existiert.
     */
    const val MinEmojiSp = 12f

    /**
     * Wie viele Bilder [emojis] nebeneinander zeigt. **Nicht** die Zahl der Atome: „Eier",
     * „Äpfel" und „Bäume" tragen zwei Emojis in einem Atom, und eine Karte „Tom, Eier"
     * ist drei Bilder breit. Umgekehrt sind mehrere Codepoints oft ein Bild: Hautton und
     * Variantenwähler hängen am Vorgänger, ein ZWJ verbindet ihn mit dem Nachfolger
     * („Freund", „Eisbär", „Pirat").
     */
    fun pictureCount(emojis: String): Int {
        var count = 0
        var joined = false
        emojis.codePoints().forEach { c ->
            when {
                c == 0x200D -> joined = true
                c == 0xFE0F || c == 0x20E3 || c in 0x1F3FB..0x1F3FF -> Unit
                joined -> joined = false
                else -> count++
            }
        }
        return count
    }

    /**
     * @param pictureCount Bilder in der Reihe, siehe [pictureCount] — nicht Atome.
     * @param contentWidthDp Breite *innerhalb* der Karteninnenabstände.
     * @param fontScale System-Schriftskalierung ([androidx.compose.ui.unit.Density.fontScale]).
     * @param baseScale Faktor auf die Basisgröße. Er hebt die Basis, **nicht** den
     *   Breitendeckel. Bis Oktober 2026 fuhr ihn die Erfolgsanimation auf 1.6f (die
     *   richtige Karte wuchs in die Mitte); seit dem Bilderbuch fliegt sie stattdessen
     *   in den Rahmen, und alle Aufrufer nehmen die Vorbelegung.
     */
    fun emojiSp(
        pictureCount: Int,
        contentWidthDp: Float,
        fontScale: Float,
        baseScale: Float = 1f,
    ): Float {
        val count = pictureCount.coerceAtLeast(1)
        // Die 2er- und 3er-Werte liegen bewusst über dem, was ein 411dp-Telefon
        // durchlässt (dort deckelt die Breite auf ~67 bzw. ~45sp). Auf breiteren
        // Geräten darf die Karte den Gewinn mitnehmen; der Deckel unten ist die
        // Instanz, die Überlauf verhindert, nicht diese Staffelung.
        val base = when {
            count <= 1 -> 110f
            count == 2 -> 76f
            else -> 56f
        } * baseScale.coerceAtLeast(0f)
        val widthCap = contentWidthDp / (count * EmojiAdvanceEm)
        // Emojis sind Bilder, keine Prosa — dieselbe Begründung wie
        // FinaleLayout.capEffectiveSize: sie geben ihre fontScale-Vergrößerung als
        // Erstes wieder ab, damit die *gerenderte* Reihe (sp × fontScale) nie breiter
        // wird als das dp-Budget der Karte.
        val scaled = minOf(base, widthCap) / maxOf(fontScale, 1f)
        // Abrunden statt runden: die Näherung darf nie über das Budget rutschen,
        // dieselbe Konvention wie die Ganzzahl-Kürzung in FinaleLayout.
        return floor(scaled).coerceAtLeast(MinEmojiSp)
    }
}

/**
 * Das Wackeln der falsch getippten Bildkarte. Compose-frei, damit die Kurve
 * prüfbar ist — dasselbe Muster wie `BurstGeometry.sparkOffsets`, denn das Repo
 * hat keine androidTests.
 *
 * Bewusst *nur* Bewegung, keine Farbe: die Produktprinzipien markieren eine
 * falsche Antwort für Kinder nicht rot (§8), und `ClayRed` ist die Fehlerfarbe
 * für Erwachsenentext (§10). Ein Fehltipp ist hier kein Fehler, der benannt
 * wird, sondern eine Karte, die nicht nachgibt.
 */
object SentencePictureCardShake {
    /**
     * Größter horizontaler Ausschlag. Die Nachbarkarte ist nur 8dp entfernt und
     * `graphicsLayer` clippt nicht — 12dp überlappt sie also sichtbar, und genau
     * das macht das Wackeln auch am Rand des Blickfelds erkennbar. Mehr würde
     * die Karten verschmelzen lassen.
     */
    const val AmplitudeDp = 12f

    /** Kurz genug, dass die Wiederholung des Satzes nicht darauf warten muss. */
    const val DurationMs = 420

    /** 2.5 Zyklen = 5 Halbwellen: hin, zurück, hin, zurück, aus. */
    const val Cycles = 2.5f

    /**
     * Horizontaler Versatz in dp für [progress] 0f..1f. Sinus mit linear
     * abklingender Hüllkurve: die Karte läuft aus statt abrupt zu stoppen, und
     * sie endet exakt auf ihrer Ausgangsposition (`offsetDp(1f) == 0f`) — sonst
     * bliebe sie für den Rest der Runde schief stehen.
     *
     * Außerhalb von 0..1 geklemmt: `animateFloatAsState` kann überschwingen.
     */
    fun offsetDp(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val decay = 1f - p
        return (AmplitudeDp * decay * sin(2.0 * PI * Cycles * p)).toFloat()
    }
}
