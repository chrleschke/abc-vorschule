package app.abcvorschule.ui.exercise

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.abcvorschule.content.SentenceOrderRound
import app.abcvorschule.content.WordBlock
import app.abcvorschule.progress.ScaffoldLevel
import app.abcvorschule.ui.components.AbcResolveButton
import app.abcvorschule.ui.exercise.drag.DragCard
import app.abcvorschule.ui.exercise.drag.DropZone
import app.abcvorschule.ui.exercise.drag.rememberDragFieldState
import app.abcvorschule.ui.rewards.AbcSfx
import app.abcvorschule.ui.rewards.LocalAbcHaptics
import app.abcvorschule.ui.rewards.Sfx
import app.abcvorschule.ui.theme.AbcDimens
import app.abcvorschule.ui.theme.AbcMotion
import app.abcvorschule.ui.theme.Cream
import app.abcvorschule.ui.theme.CreamElevated
import app.abcvorschule.ui.theme.LeafGreen
import app.abcvorschule.ui.theme.SkyBlue
import app.abcvorschule.ui.theme.WarmInk
import app.abcvorschule.ui.theme.WarmMuted
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

object SentenceOrderTray {
    /** A sentence can need more cards than a word, but the tray stays scannable. */
    const val MaxTrayTiles = 6

    fun cards(
        words: List<String>,
        atomIds: List<String>,
        distractors: List<WordBlock>,
        placedDisplays: List<String>,
        seed: Int,
    ): List<WordBlock> {
        // Nach Display: das erste passende Vorkommen geht — nur für Aufrufer, denen
        // egal ist, welche von zwei gleichen Karten fehlt (wie `WordBuildTray.tiles`).
        val arranged = arranged(words, atomIds, distractors, seed)
        val placedSlots = mutableSetOf<Int>()
        placedDisplays.forEach { display ->
            arranged.withIndex()
                .firstOrNull { (slot, card) -> slot !in placedSlots && card.display == display }
                ?.let { placedSlots += it.index }
        }
        return slottedCards(words, atomIds, distractors, placedSlots, seed).map { it.value }
    }

    /**
     * Die verbliebenen Karten mit festem Platz im vollen Tray, entfernt nach
     * [placedSlots] statt nach Display — Begründung bei `WordBuildTray.slottedTiles`
     * (bei „Mama ist Mama" verschwand sonst die vordere Karte, wenn das Kind die
     * hintere aufhängte).
     */
    fun slottedCards(
        words: List<String>,
        atomIds: List<String>,
        distractors: List<WordBlock>,
        placedSlots: Set<Int>,
        seed: Int,
    ): List<IndexedValue<WordBlock>> {
        val remaining = arranged(words, atomIds, distractors, seed)
            .withIndex()
            .filterNot { it.index in placedSlots }
        return if (remaining.none { (_, card) -> words.any { it == card.display } }) {
            emptyList()
        } else {
            remaining
        }
    }

    /** Der volle Tray in Anzeige-Reihenfolge; der Index ist der feste Platz der Karte. */
    private fun arranged(
        words: List<String>,
        atomIds: List<String>,
        distractors: List<WordBlock>,
        seed: Int,
    ): List<WordBlock> {
        val solution = words.mapIndexed { index, word ->
            WordBlock(atomId = atomIds.getOrElse(index) { word }, display = word)
        }
        return TrayOrder.arrange((solution + distractors).take(MaxTrayTiles), seed) { it.display }
    }

    fun pegKey(index: Int): String = "peg-$index"

    fun pegIndex(key: String): Int? =
        if (key.startsWith("peg-")) key.removePrefix("peg-").toIntOrNull() else null
}

/**
 * Trainer 5 — Satz-Architekt. Word cards are hung on a clothesline in reading
 * order. A one-word round is the same mechanic with a single peg, which is how the
 * curriculum introduces word-to-picture matching in the first lessons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SentenceOrderTrainer(
    round: SentenceOrderRound,
    roundIndex: Int,
    words: List<String>,
    atomIds: List<String>,
    illustrationEmoji: String?,
    scaffoldFor: (String) -> ScaffoldLevel,
    ttsAvailable: Boolean,
    speaking: Boolean,
    onSpeakPrompt: () -> Unit,
    onSpeak: (String) -> Unit,
    onResult: (correct: Boolean, resolved: Boolean, atomIds: List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val roundKey = "$roundIndex-${round.sentenceId}"
    val field = rememberDragFieldState(roundKey)
    val placed = remember(roundKey) { mutableStateMapOf<Int, String>() }
    // Peg → Platz der aufgehängten Karte im vollen Tray: genau die gezogene Karte
    // verlässt den Tray, nicht die erste mit gleichem Wort.
    val placedSlots = remember(roundKey) { mutableStateMapOf<Int, Int>() }
    var misses by remember(roundKey) { mutableIntStateOf(0) }
    var resolved by remember(roundKey) { mutableStateOf(false) }
    var completed by remember(roundKey) { mutableStateOf(false) }
    val scoredIds = remember(roundKey) { atomIds.distinct() }
    val cards = SentenceOrderTray.slottedCards(
        words,
        atomIds,
        round.distractors,
        placedSlots.values.toSet(),
        seed = round.sentenceId.hashCode(),
    )
    val haptics = LocalAbcHaptics.current
    // 0 = einzelne Pegs, 1 = ein Satz (WordMergeMorph). Die letzte Karte rastet erst ein.
    val merge = remember(roundKey) { Animatable(0f) }
    LaunchedEffect(roundKey, completed) {
        if (completed) {
            merge.animateTo(
                1f,
                tween(AbcMotion.LongMs, delayMillis = AbcMotion.QuickMs, easing = AbcMotion.Enter),
            )
        }
    }
    // Wie im Wort-Bauer: der Tray verliert Reihen und läuft leer, das Bild gibt
    // nach. Beide Blöcke halten ihre größte Höhe, sonst wandern Bild und Leine (§9).
    val lineReserve = remember(roundKey) { mutableIntStateOf(0) }
    val trayReserve = remember(roundKey) { mutableIntStateOf(0) }

    fun place(index: Int, slot: Int, card: WordBlock) {
        if (resolved || placed[index] != null) return
        field.select(null)
        if (OrderedPlacement.isCorrectPlacement(index, card.display, words)) {
            placed[index] = card.display
            placedSlots[index] = slot
            haptics.tick()
            onSpeak(card.display)
            if (OrderedPlacement.isSolved(placed.toMap(), words)) {
                completed = true
                onResult(true, false, scoredIds)
            }
        } else {
            misses += 1
            // Wie jeder andere Trainer: ein Fehlgriff ist spürbar, nicht nur hörbar —
            // die Karte fliegt dazu federnd in den Tray zurück (DragCard).
            haptics.nudge()
            AbcSfx.play(Sfx.Boing)
            // Score against the peg being practiced, not the card the child grabbed —
            // misplacing a distractor must not downgrade the distractor's own scaffold.
            onResult(false, false, listOf(atomIds.getOrElse(index) { card.atomId }))
        }
    }

    ExerciseStage(
        modifier = modifier,
        promptChrome = {
            TaskPromptChrome(
                title = null,
                ttsAvailable = ttsAvailable,
                speaking = speaking,
                onSpeakPrompt = onSpeakPrompt,
            )
        },
        prompt = {
            if (!illustrationEmoji.isNullOrBlank()) {
                // Das Bild steht auf einem hellen Teller über der Leine (Garten-Welt).
                TaskPicture(emoji = illustrationEmoji, tag = "sentence_picture")
            }
            val density = LocalDensity.current
            val window = LocalWindowInfo.current.containerSize
            val line = remember(roundKey) { ClothesLineState() }
            val sagPx = with(density) { ClothesLineGeometry.SagDp.dp.toPx() }
            val insetPx = with(density) { ClothesLineGeometry.PoleInsetDp.dp.toPx() }
            // `key(roundKey)` bindet die Federn der Pegs an die Runde: sie merken sich
            // ihren Zustand in ungekeyten `remember`, und der Aufrufort überlebt einen
            // Rundenwechsel. Dagegen steht SentenceOrderRoundSwitchTest.
            key(roundKey) {
                // Die Leine hängt am Rahmen um die Reihe, nicht an der Reihe selbst: sie
                // bleibt stehen, wenn die Pegs zum Satz verschmelzen.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .holdTallest(lineReserve)
                        .clothesLine(line, window.width.toFloat(), window.height.toFloat())
                        .padding(top = ClothesLineGeometry.PinRiseDp.dp, bottom = ClothesLineGeometry.SagDp.dp),
                ) {
                    // Die Bühne wird gemessen, nicht geraten: die Peg-Reihe bricht nie um
                    // (Produktentscheidung), also ist die gemessene Breite die einzige
                    // Größe, gegen die Glyph und Peg-Breiten gelöst werden dürfen.
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        val widthPx = with(density) { maxWidth.toPx() }
                        // Eine Glyphgröße für den ganzen Satz (gemischte Größen lesen
                        // sich nicht als Satz), aber eine eigene Breite je Peg — die
                        // Silhouette des Wortes, und der Grund, warum die Reihe
                        // überhaupt in eine Zeile passt. Herleitung und der alte
                        // Überlauf stehen in SentencePegSizing.
                        // Auf der Leine darf ein langer Satz über die Bühne hinaus
                        // hängen (solveOnLine); requiredWidth zentriert die Reihe dann
                        // über der Bühne, statt die letzten Pegs zu stauchen.
                        val row = SentencePegSizing.solveOnLine(maxWidth.value, words)
                        val glyphSp = SentencePegSizing.glyphSp(row.glyphDp, density.fontScale)
                        val geometry = rememberSentenceMerge(words, row, glyphSp)
                        val rowLeftPx = (widthPx - geometry.rowWidth) / 2f
                        val sentence = words.joinToString(" ")
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(row.gapDp.dp),
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .requiredWidth(row.widthDp.dp)
                                .then(
                                    // Fertig ist es ein Satz, keine Reihe Karten — auch für TalkBack.
                                    if (completed) {
                                        Modifier.clearAndSetSemantics {
                                            contentDescription = sentence
                                            testTag = "completed_sentence"
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            words.forEachIndexed { index, expected ->
                                val filled = if (resolved) expected else placed[index]
                                val atomId = atomIds.getOrElse(index) { expected }
                                Peg(
                                    index = index,
                                    expected = expected,
                                    filled = filled,
                                    showGhost = scaffoldFor(atomId) == ScaffoldLevel.Beginner,
                                    armed = field.selectedKey != null && filled == null,
                                    // Nur die eigene Tat federt. Nach „Auflösen"
                                    // fallen alle Pegs gleichzeitig — fünf Wackler
                                    // im Chor wären eine Feier für etwas, das das
                                    // Kind nicht geschafft hat.
                                    morphOnFill = !resolved,
                                    // Ein Tipp auf den fertigen Satz darf das Lob nicht abschneiden.
                                    enabled = !completed,
                                    onTap = {
                                        // Nicht während eines laufenden Drags:
                                        // ein zweiter Finger auf einem Peg hängte
                                        // sonst die Karte auf, die der erste noch
                                        // hält (startDrag wählt sie aus).
                                        val selected = field.selectedKey
                                            .takeIf { field.draggingKey == null }
                                        val card = cards
                                            .firstOrNull { (i, c) -> cardKey(i, c) == selected }
                                        if (card != null) place(index, card.index, card.value)
                                        if (filled != null) onSpeak(filled)
                                    },
                                    registerWith = field,
                                    pegWidthDp = row.pegWidthsDp.getOrElse(index) {
                                        SentencePegSizing.MinPegWidthDp
                                    },
                                    glyphSp = glyphSp,
                                    geometry = geometry,
                                    merge = { merge.value },
                                    hang = {
                                        // Einzeln folgt jede Karte dem Durchhang, als Satz
                                        // hängen alle auf der Höhe der Mitte.
                                        WordMergeMorph.lerp(
                                            line.sagAt(rowLeftPx + geometry.pegs[index].center, insetPx, sagPx),
                                            line.sagAt(widthPx / 2f, insetPx, sagPx),
                                            merge.value,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        answers = {
            FlowRow(
                // Jede Reihe steht für sich mittig, auch die kürzere nach dem Umbruch (§9).
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .holdTallest(trayReserve)
                    .testTag("sentence_tray"),
            ) {
                if (!resolved && !completed) {
                    cards.forEach { (cardIndex, card) ->
                        val key = cardKey(cardIndex, card)
                        DragCard(
                            state = field,
                            key = key,
                            onTap = {
                                field.select(key)
                                onSpeak(card.display)
                            },
                            onDropped = { zoneKey ->
                                SentenceOrderTray.pegIndex(zoneKey ?: "")?.let { place(it, cardIndex, card) }
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = AbcDimens.kidTouch - 8.dp)
                                .shadow(6.dp, RoundedCornerShape(18.dp))
                                .background(
                                    // SkyBlue, nicht LeafGreen: die Auswahl ist ein
                                    // unvalidierter Aktiv-Zustand, kein "richtig" —
                                    // Grün ist für gefüllte Pegs reserviert (§10:
                                    // eine Bedeutung pro Farbe).
                                    color = if (field.selectedKey == key) SkyBlue else CreamElevated,
                                    shape = RoundedCornerShape(18.dp),
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("card_${card.display}"),
                        ) {
                            Text(
                                text = card.display,
                                style = MaterialTheme.typography.headlineSmall,
                                // Cream on SkyBlue ~3.88:1 (large glyph; Herleitung wie
                                // SymbolHuntTrainer's TilePalette, see Color.kt);
                                // WarmInk on CreamElevated ~8.9:1.
                                color = if (field.selectedKey == key) Cream else WarmInk,
                            )
                        }
                    }
                }
            }
            // `!completed` wie überall sonst: nach dem gelösten Satz bliebe der
            // Knopf sichtbar, und ein Tipp darauf verbuchte die eben richtig
            // gelöste Runde nachträglich als aufgelöst.
            if (misses >= 2 && !resolved && !completed) {
                AbcResolveButton(
                    onClick = {
                        resolved = true
                        onResult(false, true, scoredIds)
                    },
                )
            }
        },
    )
}

// Mit festem Tray-Platz (slottedCards) wie WordBuildTray.tileKey: zwei Karten mit gleichem Wort teilen
// sich sonst selectedKey/draggingKey/Bounds — "dragging one moves both".
private fun cardKey(index: Int, card: WordBlock): String =
    "card-$index-${card.atomId}-${card.display}"

/**
 * Filled-peg border colour, dedicated and darker than [LeafGreen] — same fix as
 * WordBuildTrainer's `SlotBorderGreen` (identical situation: the border sits flush
 * against the peg's own [CreamElevated] fill, where full-opacity [LeafGreen] only
 * reaches 2.87:1). 3.79:1 against CreamElevated, 4.71:1 against the page's Cream.
 */
private val PegBorderGreen = Color(0xFF3A7A44)

/**
 * Ruheradius der Peg-Ecke. Werte und Begründung des Morphs selbst stehen in
 * [SlotFillMorph] — geteilt mit den Rahmen des Wort-Bauers, weil dort dieselbe
 * Tat dieselbe Antwort bekommt.
 */
private val PegCornerRadius = 16.dp
private val PegBorderWidth = 3.dp

/**
 * Ausschlag des Nachschwingens. 8° statt anfangs 4° auf der schnellen `Wobble`-Feder:
 * das las sich wie Zittern, nicht wie eine Karte an der Leine (Nutzer-Feedback). Bei
 * langen Sätzen berühren sich Nachbarn dabei kurz; das ist an der Leine erlaubt.
 */
private const val PegSwingDegrees = 8f

/** Anstoß beim Antippen, in Grad pro Sekunde — auf der `Glide`-Feder rund 7° Ausschlag. */
private const val PegTapKick = 160f

/** Wo die Pegs hängen und wohin sie im fertigen Satz rücken — px, ab dem linken Rand der Reihe. */
private class SentenceMerge(
    val rowWidth: Float,
    val pegs: List<WordMergeMorph.Span>,
    val slices: List<WordMergeMorph.Span>,
    val wordCenters: List<Float>,
)

@Composable
private fun rememberSentenceMerge(words: List<String>, row: SentencePegSizing.Row, glyphSp: Float): SentenceMerge {
    val density = LocalDensity.current
    val style = MaterialTheme.typography.headlineSmall.copy(fontSize = glyphSp.sp)
    val measurer = rememberTextMeasurer()
    return remember(measurer, words, row, style, density) {
        val set = measurer.measure(words.joinToString(" "), style, softWrap = false, maxLines = 1)
        fun x(offset: Int) = set.getHorizontalPosition(offset, usePrimaryDirection = true)
        val offsets = words.runningFold(0) { at, word -> at + word.length + 1 }.dropLast(1)
        val rowWidth = with(density) { row.widthDp.dp.roundToPx().toFloat() }
        val slices = WordMergeMorph.letters(rowWidth, offsets.map(::x), set.size.width.toFloat())
        SentenceMerge(
            rowWidth = rowWidth,
            pegs = with(density) {
                val widths = row.pegWidthsDp.map { it.dp.roundToPx().toFloat() }
                val gap = row.gapDp.dp.roundToPx().toFloat()
                WordMergeMorph.frames(widths.sum() + gap * (widths.size - 1).coerceAtLeast(0), widths, gap)
            },
            slices = slices,
            // Die Fläche eines Wortes reicht bis zum nächsten, das Wort selbst nur bis zum Leerzeichen.
            wordCenters = words.indices.map { i ->
                slices[i].left + (x(offsets[i] + words[i].length) - x(offsets[i])) / 2f
            },
        )
    }
}

@Composable
private fun Peg(
    index: Int,
    expected: String,
    filled: String?,
    showGhost: Boolean,
    armed: Boolean,
    morphOnFill: Boolean,
    onTap: () -> Unit,
    registerWith: app.abcvorschule.ui.exercise.drag.DragFieldState,
    pegWidthDp: Float,
    glyphSp: Float,
    enabled: Boolean,
    geometry: SentenceMerge,
    /** 0 = eigene Karte, 1 = Teil des Satzes; nur beim Platzieren und Zeichnen gelesen. */
    merge: () -> Float,
    /** Durchhang der Leine an diesem Peg, in px — nur beim Platzieren gelesen, nie in der Komposition. */
    hang: () -> Float,
) {
    // Bewusst nicht `by`: der Wert wird ausschließlich in graphicsLayer und
    // drawBehind gelesen, also in der Zeichenphase.
    val settle = rememberSlotFillSettle(filled = filled != null, morphOnFill = morphOnFill)
    // Frisch aufgehängt schwingt die Karte an ihrer Klammer nach wie ein Pendel:
    // die langsame `Glide`-Feder, nicht das schnelle `Wobble`.
    val swing = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(filled != null) {
        if (filled != null && morphOnFill) {
            swing.snapTo(PegSwingDegrees)
            swing.animateTo(0f, AbcMotion.Glide.spec())
        }
    }

    // SkyBlue-Wash wie die armierte Karte im Tray: "hier kann die gewählte Karte
    // hin" ist ein Aktiv-Signal, kein "richtig" — LeafGreen bleibt dem gefüllten
    // Peg (§10).
    // Auf der dunklen Garten-Welt: ein leerer Platz ist ein gestrichelter, fast
    // durchsichtiger Umriss, erst die aufgehängte Karte ist hell.
    val fill = when {
        armed -> SkyBlue.copy(alpha = 0.35f)
        filled != null -> CreamElevated
        else -> Cream.copy(alpha = 0.12f)
    }
    // Same deviation as WordBuildTrainer's Frame() border (identical pattern, "wie
    // WordBuild-Slots" per the brief): the literal LeafGreen.copy(0.7f) /
    // WarmMuted.copy(0.32f) fail the 3:1 UI-component floor once composited over
    // CreamElevated. WarmMuted at alpha 0.9f clears 3:1 against CreamElevated
    // itself (3.11:1). LeafGreen at full opacity still only reaches 2.87:1 against
    // CreamElevated — PegBorderGreen is the dedicated darker fix for that case
    // (3.79:1).
    val borderColor = if (filled != null) PegBorderGreen else Cream.copy(alpha = 0.6f)
    val dashed = filled == null

    // Der Durchhang ist ein Versatz beim Platzieren, außen um die DropZone: sie meldet
    // ihre Bounds und nimmt Tipps am äußeren Knoten an, vor dem übergebenen Modifier.
    // Als translationY im graphicsLayer hing die Karte bis zu 14dp tiefer,
    // als sie Tipps und Karten annahm — der untere Rand eines mittleren Pegs war taub.
    Box(Modifier.offset { IntOffset(0, hang().roundToInt()) }) {
    val shift = geometry.wordCenters[index] - geometry.pegs[index].center
    DropZone(
        state = registerWith,
        enabled = enabled,
        key = SentenceOrderTray.pegKey(index),
        // Jeder Tipp stupst die Karte an der Leine an: sie schaukelt kurz, voll wie leer.
        onTap = {
            scope.launch { swing.animateTo(0f, AbcMotion.Glide.spec(), initialVelocity = PegTapKick) }
            onTap()
        },
        modifier = Modifier
            .width(pegWidthDp.dp)
            .defaultMinSize(minHeight = 64.dp)
            .graphicsLayer {
                scaleX = SlotFillMorph.scaleX(settle.value)
                scaleY = SlotFillMorph.scaleY(settle.value)
                // Als Teil des Satzes schwingt nichts mehr einzeln, sonst klaffen Fugen.
                rotationZ = swing.value * (1f - merge())
                translationX = shift * merge()
                // An der Klammer aufgehängt: der Drehpunkt sitzt oben in der Mitte.
                transformOrigin = TransformOrigin(0.5f, 0f)
            }
            .drawBehind {
                val radius = SlotFillMorph.cornerRadius(
                    settle = settle.value,
                    resting = PegCornerRadius.toPx(),
                    gain = SlotFillMorph.CornerGainDp.dp.toPx(),
                    min = SlotFillMorph.MinCornerRadiusDp.dp.toPx(),
                )
                val m = merge()
                val span = WordMergeMorph.plate(
                    geometry.pegs, geometry.slices, index, WordMergeMorph.WordPaddingDp.dp.toPx(), m,
                )
                // Der Knoten ist schon um `shift` gerückt, die Fläche rechnet ab seinem Rand.
                val origin = geometry.pegs[index].left + shift * m
                val inner = radius * (1f - m)
                val last = index == geometry.pegs.lastIndex
                fun outline(inset: Float) = mergedPlatePath(
                    left = span.left - origin,
                    right = span.right - origin + if (last) 0f else m * SeamOverlapPx,
                    height = size.height,
                    inset = inset,
                    leftRadius = if (index == 0) radius else inner,
                    rightRadius = if (last) radius else inner,
                )
                drawPath(outline(0f), fill)
                // Der Rand wird um seine halbe Breite eingerückt gezeichnet, damit er
                // wie Modifier.border innen sitzt und nicht halb über die Kante malt.
                // Er geht zuerst, wie im Wort-Bauer: sonst bleiben Fugen im Satz.
                val single = (1f - 2f * m).coerceAtLeast(0f)
                if (single > 0f) {
                    val stroke = PegBorderWidth.toPx()
                    drawPath(
                        outline(stroke / 2f),
                        borderColor,
                        alpha = single,
                        style = Stroke(
                            width = if (dashed) stroke * 0.7f else stroke,
                            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(stroke * 2.2f, stroke * 1.6f)) else null,
                        ),
                    )
                    drawClothesPin(alpha = single)
                }
            }
            .padding(
                horizontal = SentencePegSizing.PegPaddingDp.dp,
                vertical = SentencePegSizing.PegPaddingDp.dp,
            )
            .testTag("peg_$index"),
    ) {
        when {
            filled != null -> Text(
                text = filled,
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = glyphSp.sp),
                color = WarmInk,
                maxLines = 1,
            )
            showGhost -> Text(
                text = expected,
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = glyphSp.sp),
                color = Cream,
                maxLines = 1,
                modifier = Modifier.alpha(0.4f),
            )
            else -> Text(
                text = "_",
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = glyphSp.sp),
                // Decorative empty-peg marker, not reading content — alpha bumped +0.1
                // (0.45f -> 0.55f), same pattern as WordBuildTrainer's Frame().
                color = Cream.copy(alpha = 0.55f),
                maxLines = 1,
            )
        }
    }
    }
}
