package app.abcvorschule.ui.exercise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isFinite
import androidx.compose.ui.zIndex
import app.abcvorschule.ui.theme.AbcDimens

/** Wo der Antwortblock einer Übung sitzt. */
enum class AnswerAnchor {
    /** Am unteren Rand, mit Luft darunter — die Grundform (PRODUCT_PRINCIPLES §9). */
    Bottom,

    /**
     * Oberkante des Antwortblocks knapp unter der Bildschirmmitte. Für den
     * Satz-Versteher, dessen Aufgabenblock kein Lerninhalt zum Antippen trägt, nur
     * das Bilderbuch mit leerem Rahmen und Wort-Balken (kein Titel, keine Kacheln,
     * kein Wort — Ausnahme: ohne deutsches TTS steht der Satz als Text auf der
     * Seite, damit ein Erwachsener vorlesen kann, siehe PRODUCT_PRINCIPLES §7): am
     * unteren Rand verdeckt die tippende Hand sonst die Bildkarten, die den ganzen
     * Inhalt der Aufgabe ausmachen.
     */
    BelowCenter,
}

/**
 * Anteil der Bühnenhöhe, ab dem der Antwortblock im [AnswerAnchor.BelowCenter]-Modus
 * beginnt. Wichtig: der Bruch ist eine **Untergrenze für den Antwortblock**, keine
 * feste Höhe für den Aufgabenblock. Der Aufgabenblock behält in beiden Modi sein
 * `weight(1f)`, denn Compose misst die *ungewichteten* Kinder einer Column zuerst
 * gegen die volle Höhe — nur so kann der Antwortblock nie zusammengedrückt werden.
 * Die Untergrenze ist dann das, was seine Oberkante knapp unter die Mitte setzt:
 * passt der Inhalt in die verbleibenden 42 %, beginnt der Block exakt bei 58 %;
 * braucht er mehr (hohe Emoji-Karten, font_scale über 1.0, kurzes
 * Gerät), wächst er nach *oben* weiter statt seine letzten Kinder auf 0dp zu
 * quetschen.
 *
 * Vorher stand hier eine feste `height` für den Aufgabenblock, und genau das war
 * der Fehler: damit war der Aufgabenblock das ungewichtete Kind und der
 * Antwortblock bekam 48 % als *Maximum*. Auf 360×640dp reichte das nicht für
 * Karte + Lücke + `AbcResolveButton`, der Auflösen-Knopf wurde auf wenige dp
 * gemessen und war nach zwei Fehltipps nicht mehr tippbar.
 *
 * 58 % statt bis Oktober 2026 52 %: seit dem Bilderbuch trägt der Aufgabenblock das
 * Buch mit Rahmen und zwei Zeilen Wort-Balken, und der Antwortblock nur noch die zwei
 * Karten (kein „Zeig mir" mehr). Bei 52 % blieb unter den Karten ein leerer Tisch,
 * während der Rahmen im Buch zu flach wurde. Die Karten stehen weiter klar über dem
 * unteren Rand, wo die tippende Hand sie verdecken würde.
 */
private const val PromptHeightFraction = 0.58f

/**
 * Untergrenze des Antwortblocks im [AnswerAnchor.BelowCenter]-Modus. Der Anteil gilt,
 * solange dem Block darüber (Lautsprecher und Aufgabe) [promptMin] bleibt; auf kurzen
 * Geräten gibt zuerst der leere Platz unter den Antworten nach. Nur die Untergrenze —
 * was der Antwortblock für seinen Inhalt braucht, bekommt er in jedem Fall.
 */
internal fun belowCenterAnswersMinHeight(stage: Dp, promptMin: Dp): Dp =
    minOf(stage * (1f - PromptHeightFraction), stage - promptMin).coerceAtLeast(0.dp)

/**
 * Bühne einer Übung: Speaker-Kopfzeile ganz oben, darunter der Aufgabenblock,
 * darunter der Antwortblock, alle drei auf 420dp Breite gedeckelt, damit nichts
 * am Bildschirmrand klebt.
 *
 * [AnswerAnchor.Bottom] (Vorbelegung, die Grundform aus PRODUCT_PRINCIPLES §9):
 * der Antwortblock sitzt am unteren Rand mit 8dp Luft darunter, der Aufgabenblock
 * füllt den Rest und zentriert seinen Inhalt darin.
 *
 * [AnswerAnchor.BelowCenter]: derselbe Aufbau, aber der Antwortblock bekommt
 * zusätzlich [PromptHeightFraction] der Bühnenhöhe als Untergrenze — seine
 * Oberkante liegt damit knapp unter der Bildschirmmitte, solange sein Inhalt in
 * den Rest passt.
 *
 * @param promptChrome Kopf des Aufgabenbereichs — in allen Trainern der Speaker
 * ([TaskPromptChrome]). Eigener Slot **über** dem Aufgabenblock statt dessen
 * erstes Kind: der Aufgabenblock ist zentriert, also wanderte der Speaker mit
 * der Höhe des jeweiligen Trainerinhalts mit (gemessen: 203dp in der Jagd,
 * 305dp im Spurensucher, 425dp im Silben-Verschmelzer). Als ungewichtetes
 * erstes Kind der Bühne sitzt er in jedem Trainer auf derselben Höhe, direkt
 * unter Fortschritt und Punktestand.
 * @param promptMinHeight Nur für [AnswerAnchor.BelowCenter]: so viel Höhe sollen Kopf und
 * Aufgabenblock mindestens behalten, siehe [belowCenterAnswersMinHeight]. Vorbelegung 0:
 * es gilt allein der Anteil.
 * @param promptAboveAnswers Zeichnet den Aufgabenblock über dem Antwortblock statt
 * darunter. Named exception wie [answerAnchor]: `Column` zeichnet ihre Kinder in
 * Deklarationsreihenfolge, der Aufgabenblock kommt zuerst und liegt damit normalerweise
 * *unter* dem Antwortblock. Der Laut-Fresser zieht seine Karte aber nach **unten**, aus
 * dem Aufgabenblock heraus auf die beiden Fresser im Antwortblock — ohne diesen Schalter
 * verschwindet die Karte beim Ziehen hinter den Figuren. Vorbelegung bleibt `false`, weil
 * Wort-Bauer und Satz-Architekt in die andere Richtung ziehen, von unten nach oben in den
 * Aufgabenblock: mit `true` läge dort die Kachel dann hinter dem Aufgabenblock.
 * @param answersBackdrop Zeichnet hinter den Antwortblock, **außerhalb** des Ruhens
 * ([promptRest]): Oberkante ist die des Antwortblocks, gezeichnet werden darf auch weit
 * über ihn hinaus. Benannte Ausnahme wie [answerAnchor], nur der Satz-Versteher nutzt
 * sie — sein Lesetisch gehört zur Welt, nicht zur Aufgabe. Im Ruhe-Layer schrumpfte
 * die Tischkante beim Vorlesen um 3 % zur Mitte des Blocks und glitte beim Aufwachen
 * sichtbar zurück; die Kartenreihe selbst ruht weiter wie in jedem Trainer.
 */
@Composable
fun ExerciseStage(
    modifier: Modifier = Modifier,
    answerAnchor: AnswerAnchor = AnswerAnchor.Bottom,
    promptMinHeight: Dp = 0.dp,
    promptAboveAnswers: Boolean = false,
    answersBackdrop: (DrawScope.() -> Unit)? = null,
    promptChrome: @Composable ColumnScope.() -> Unit = {},
    prompt: @Composable ColumnScope.() -> Unit,
    answers: @Composable ColumnScope.() -> Unit,
) {
    val rest = LocalPromptRest.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Versicherung, kein aktueller Fall: unter unbeschränkter Höhe ist maxHeight
        // Dp.Infinity, `fillMaxSize` wirkungslos und eine daraus berechnete
        // Mindesthöhe unendlich. Die Kette TaskShell → Box(weight(1f)) → TrainerHost
        // ist immer beschränkt; wer diese Bühne aber einmal in eine scrollbare Spalte
        // hängt, soll ein brauchbares Layout bekommen statt eines absurden.
        val answersMinHeight = if (maxHeight.isFinite) {
            belowCenterAnswersMinHeight(maxHeight, promptMinHeight)
        } else {
            0.dp
        }
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 8.dp, end = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = promptChrome,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(if (promptAboveAnswers) Modifier.zIndex(1f) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .promptRest(rest)
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AbcDimens.blockGap),
                    content = prompt,
                )
            }
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .then(
                        when (answerAnchor) {
                            AnswerAnchor.Bottom -> Modifier
                            AnswerAnchor.BelowCenter ->
                                Modifier.heightIn(min = answersMinHeight)
                        },
                    )
                    .padding(bottom = 8.dp)
                    .then(if (answersBackdrop != null) Modifier.drawBehind(answersBackdrop) else Modifier)
                    .promptRest(rest),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = answers,
            )
        }
    }
}

/**
 * Hält den Platz eines Bauteils frei, solange es nicht [shown] ist: gemessen wird es
 * wie immer, aber nicht platziert — damit ist es weder zu sehen noch antippbar, und
 * für Vorlese-Dienste gibt es es nicht. Für „Zeig mir", das erst im Lauf einer Runde
 * erscheint: der Antwortblock hat so von Anfang an seine endgültige Höhe, und der
 * darüber zentrierte Aufgabenblock steht still (§9). Gemessen statt gerechnet, aus
 * demselben Grund wie `holdTallest` im Wort-Bauer — die Knopfhöhe hängt an der
 * Systemschriftgröße.
 */
internal fun Modifier.reserveSpace(shown: Boolean): Modifier =
    if (shown) {
        this
    } else {
        layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) {}
        }.clearAndSetSemantics {}
    }
