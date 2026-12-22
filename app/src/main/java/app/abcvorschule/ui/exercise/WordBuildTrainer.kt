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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.abcvorschule.content.Atom
import app.abcvorschule.content.ContentPack
import app.abcvorschule.content.WordBlock
import app.abcvorschule.content.WordBuildRound
import app.abcvorschule.progress.ScaffoldLevel
import app.abcvorschule.speech.SpeechClipText
import app.abcvorschule.ui.components.AbcResolveButton
import app.abcvorschule.ui.exercise.drag.DragCard
import app.abcvorschule.ui.exercise.drag.DragFieldState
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

object WordBuildTray {
    /** Preschoolers must be able to scan the whole tray at a glance. */
    const val MaxTrayTiles = 5

    /**
     * Der Tray nach Displays: jedes gesetzte Display nimmt das **erste** passende
     * Vorkommen heraus. Nur für Aufrufer, denen egal ist, *welche* von zwei gleichen
     * Kacheln fehlt (Tests auf die Menge) — der Trainer führt die Plätze selbst und
     * nimmt [slottedTiles].
     */
    fun tiles(round: WordBuildRound, placedDisplays: List<String>, seed: Int): List<WordBlock> {
        val arranged = arranged(round, seed)
        val placedSlots = mutableSetOf<Int>()
        placedDisplays.forEach { display ->
            arranged.withIndex()
                .firstOrNull { (slot, block) -> slot !in placedSlots && block.display == display }
                ?.let { placedSlots += it.index }
        }
        return slottedTiles(round, placedSlots, seed).map { it.value }
    }

    /**
     * Jede verbliebene Kachel mit ihrem Platz im **vollen** Tray. Der Platz ist
     * ihre feste Identität: rückt nach einem Treffer die Nachbarkachel nach, darf sie
     * weder Schlüssel noch Animationszustand (Lift, Rückflug) der eingesetzten erben —
     * bei „Hallo" flog sonst das zweite l sichtbar aus dem Rahmen zurück in den Tray.
     *
     * Entfernt wird nach [placedSlots], nicht nach Display: bei zwei gleichen Kacheln
     * („Hallo", „Spinne", „Qualle") verschwand sonst immer die vordere, auch wenn das
     * Kind die hintere gezogen hatte — der Rahmen füllte sich, aber die gezogene
     * Kachel flog in den Tray zurück und las sich wie eine Ablehnung.
     */
    fun slottedTiles(round: WordBuildRound, placedSlots: Set<Int>, seed: Int): List<IndexedValue<WordBlock>> {
        val remaining = arranged(round, seed).withIndex().filterNot { it.index in placedSlots }
        return if (remaining.none { (_, block) -> round.blocks.any { it.display == block.display } }) {
            emptyList()
        } else {
            remaining
        }
    }

    /** Der volle Tray in Anzeige-Reihenfolge; der Index ist der feste Platz der Kachel. */
    private fun arranged(round: WordBuildRound, seed: Int): List<WordBlock> =
        TrayOrder.arrange((round.blocks + round.distractors).take(MaxTrayTiles), seed) { it.display }

    /** Zeichen des längsten Bausteins, der im Tray liegen kann — für die Kachelschrift. */
    fun longestDisplayChars(round: WordBuildRound): Int =
        (round.blocks + round.distractors).take(MaxTrayTiles).maxOfOrNull { it.display.length } ?: 1

    fun frameKey(index: Int): String = "frame-$index"

    fun frameIndex(key: String): Int? = key.removePrefix("frame-").toIntOrNull()
        ?.takeIf { key.startsWith("frame-") }

    /**
     * Tray tiles are keyed by their position, not just atomId+display: a word like
     * "Hallo" offers two blocks with the identical atomId ("letter-l") and display
     * ("l"), and a key collision there makes drag state (bounds, dragOffset,
     * selectedKey) shared between them — dragging one moves both.
     */
    fun tileKey(index: Int, block: WordBlock): String = "block-$index-${block.atomId}-${block.display}"
}

/**
 * Trainer 4 — Wort-Bauer. The picture anchors the meaning, the frames carry the
 * per-atom scaffold (silhouette vs. empty), and only authored blocks are offered.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordBuildTrainer(
    round: WordBuildRound,
    roundIndex: Int,
    pack: ContentPack,
    target: Atom,
    scaffoldFor: (String) -> ScaffoldLevel,
    ttsAvailable: Boolean,
    speaking: Boolean,
    onSpeakPrompt: () -> Unit,
    onSpeak: (String) -> Unit,
    onSpeakAndAwait: suspend (String) -> Unit,
    onResult: (correct: Boolean, resolved: Boolean, atomIds: List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val roundKey = "$roundIndex-${round.targetAtomId}-${round.blocks.size}"
    val field = rememberDragFieldState(roundKey)
    val placed = remember(roundKey) { mutableStateMapOf<Int, String>() }
    // Rahmen → Platz der eingesetzten Kachel im vollen Tray: genau die gezogene
    // Kachel verlässt den Tray, nicht die erste mit gleichem Display.
    val placedSlots = remember(roundKey) { mutableStateMapOf<Int, Int>() }
    var misses by remember(roundKey) { mutableIntStateOf(0) }
    var resolved by remember(roundKey) { mutableStateOf(false) }
    var completed by remember(roundKey) { mutableStateOf(false) }
    val solution = remember(roundKey) { round.blocks.map { it.display } }
    val scoredIds = remember(roundKey) {
        (round.blocks.map { it.atomId } + round.targetAtomId).distinct()
    }
    val tiles = WordBuildTray.slottedTiles(round, placedSlots.values.toSet(), seed = round.targetAtomId.hashCode())
    val haptics = LocalAbcHaptics.current
    // Der letzte Baustein spricht erst zu Ende, dann kommt der Erfolg. Das läuft
    // in einem LaunchedEffect mit roundKey statt in scope.launch: ein Chevron-Tap
    // während der Ansage wechselt die Runde, und eine scope-Coroutine überlebte
    // das — SpeechController.stop() completet ihre Waiter, und das verspätete
    // onResult(true) würde der NEUEN Runde gutgeschrieben.
    var finalBlockSpeech by remember(roundKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(roundKey, finalBlockSpeech) {
        val speech = finalBlockSpeech ?: return@LaunchedEffect
        onSpeakAndAwait(speech)
        completed = true
        onResult(true, false, scoredIds)
    }
    // 0 = einzelne Rahmen, 1 = ein Wort (WordMergeMorph).
    val merge = remember(roundKey) { Animatable(0f) }
    LaunchedEffect(roundKey, completed) {
        if (completed) merge.animateTo(1f, tween(AbcMotion.LongMs, easing = AbcMotion.Enter))
    }
    // Die Bühne zentriert den Aufgabenblock in dem, was der Antwortblock übrig
    // lässt (ExerciseStage), also verschiebt jede Höhenänderung unten das Wort in
    // der Mitte. Der Tray verliert Reihen und läuft leer, sobald alle Bausteine
    // sitzen. Beide Blöcke halten darum ihre größte Höhe fest — gemeldet als
    // "der main content springt vertikal hin und her".
    val wordRowReserve = remember(roundKey) { mutableIntStateOf(0) }
    val trayReserve = remember(roundKey) { mutableIntStateOf(0) }

    fun place(index: Int, slot: Int, block: WordBlock) {
        if (resolved || placed[index] != null) return
        field.select(null)
        if (OrderedPlacement.isCorrectPlacement(index, block.display, solution)) {
            val placedBefore = placed.toMap()
            placed[index] = block.display
            placedSlots[index] = slot
            haptics.tick()
            val blockSpeech = SpeechClipText.forWordBlock(pack, block.atomId, block.display)
            when (
                WordBuildPlacementSpeech.blockSpeechMode(
                    placedBefore,
                    index,
                    block.display,
                    solution,
                )
            ) {
                WordBuildPlacementSpeech.BlockSpeechMode.Immediate -> onSpeak(blockSpeech)
                WordBuildPlacementSpeech.BlockSpeechMode.AwaitBeforeSuccess ->
                    finalBlockSpeech = blockSpeech
            }
        } else {
            misses += 1
            // Wie jeder andere Trainer: ein Fehlgriff ist spürbar, nicht nur hörbar —
            // die Karte fliegt dazu federnd in den Tray zurück (DragCard).
            haptics.nudge()
            AbcSfx.play(Sfx.Boing)
            // Score against the slot being practiced, not the tile the child grabbed —
            // misplacing a distractor must not downgrade the distractor's own scaffold.
            onResult(false, false, listOf(round.blocks[index].atomId))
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
            // In der Werkstatt steht das Bild auf einem hellen Teller (§10).
            TaskPicture(emoji = target.emoji, tag = "word_picture")
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val fontScale = LocalDensity.current.fontScale
                // Breite je Baustein, die Reihe passt immer auf die Bühne — Regeln
                // und Reißleine stehen in WordFrameSizing.solve. Mit fontScale, sonst
                // wächst der gerenderte Glyph aus dem festen Rahmen (live: „Mam"
                // statt „Mama" bei font_scale 1.3).
                val row = WordFrameSizing.solve(maxWidth.value, solution)
                val stageWidthPx = constraints.maxWidth
                val glyphSp = WordFrameSizing.glyphSp(row.glyphDp, fontScale)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .holdTallest(wordRowReserve),
                    contentAlignment = Alignment.Center,
                ) {
                    // `key(roundKey)`: der Aufrufort überlebt den Rundenwechsel, solange
                    // zwei Wort-Bauer aufeinander folgen (im Pack 36x). Die neue Runde
                    // beginnt mit frischen Rahmen und animiert nichts.
                    key(roundKey) {
                        WordFrames(
                            solution = solution,
                            filled = { index -> if (resolved) solution[index] else placed[index] },
                            showSilhouette = { index ->
                                scaffoldFor(round.blocks[index].atomId) == ScaffoldLevel.Beginner
                            },
                            // Nur die eigene Tat federt. Nach "Auflösen" füllen sich alle
                            // Rahmen gleichzeitig — ein Chor aus Wacklern wäre eine Feier
                            // für etwas, das das Kind nicht geschafft hat (wie beim Peg
                            // des Satz-Architekten).
                            morphOnFill = !resolved,
                            completed = completed,
                            merge = { merge.value },
                            field = field,
                            row = row,
                            widthPx = stageWidthPx,
                            glyphSp = glyphSp,
                            onTap = { index ->
                                // Nicht während eines laufenden Drags: startDrag wählt die
                                // gezogene Kachel aus, und ein zweiter Finger auf einem
                                // Rahmen setzte sie sonst, während der erste sie noch hält.
                                val filled = if (resolved) solution[index] else placed[index]
                                val selected = field.selectedKey.takeIf { field.draggingKey == null }
                                tiles
                                    .firstOrNull { (i, block) -> WordBuildTray.tileKey(i, block) == selected }
                                    ?.let { (slot, block) -> place(index, slot, block) }
                                if (filled != null) {
                                    onSpeak(SpeechClipText.forWordBlock(pack, round.blocks[index].atomId, filled))
                                }
                            },
                        )
                    }
                }
            }
        },
        answers = {
            // Nur für die Breite: die Kachelschrift wird auf den längsten Baustein
            // gedeckelt, damit keine einzelne Kachel breiter wird als der Tray
            // (WordFrameSizing.trayGlyphSp).
            BoxWithConstraints(contentAlignment = Alignment.Center) {
            val trayGlyphSp = WordFrameSizing.trayGlyphSp(
                maxWidth.value,
                WordBuildTray.longestDisplayChars(round),
                LocalDensity.current.fontScale,
            )
            FlowRow(
                // Jede Reihe steht für sich mittig, auch die kürzere nach dem Umbruch (§9).
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .holdTallest(trayReserve)
                    .testTag("word_tray"),
            ) {
                if (!resolved && !completed) {
                    tiles.forEach { (index, block) ->
                        val key = WordBuildTray.tileKey(index, block)
                        DragCard(
                            state = field,
                            key = key,
                            onTap = {
                                field.select(key)
                                onSpeak(SpeechClipText.forWordBlock(pack, block.atomId, block.display))
                            },
                            onDropped = { zoneKey ->
                                WordBuildTray.frameIndex(zoneKey ?: "")?.let { place(it, index, block) }
                            },
                            modifier = Modifier
                                .defaultMinSize(
                                    minWidth = AbcDimens.tileMinWidth,
                                    minHeight = AbcDimens.kidTouch,
                                )
                                // Ein heller Holzklotz auf der Werkbank: Ahorn mit Kante und
                                // Schatten, damit er auf dem dunklen Holz liegt statt klebt.
                                .shadow(elevation = 6.dp, shape = RoundedCornerShape(22.dp))
                                .background(
                                    // SkyBlue, nicht LeafGreen: die Auswahl ist ein
                                    // unvalidierter Aktiv-Zustand, kein "richtig" —
                                    // Grün ist für erledigte Slots reserviert (§10:
                                    // eine Bedeutung pro Farbe).
                                    brush = if (field.selectedKey == key) SolidColor(SkyBlue) else MapleBlock,
                                    shape = RoundedCornerShape(22.dp),
                                )
                                .padding(horizontal = WordFrameSizing.TrayTilePaddingDp.dp, vertical = 12.dp)
                                .testTag("block_${block.display}"),
                        ) {
                            Text(
                                text = block.display,
                                fontSize = trayGlyphSp.sp,
                                maxLines = 1,
                                // Cream on SkyBlue ~3.88:1 (large glyph; Herleitung wie
                                // SymbolHuntTrainer's TilePalette, see Color.kt);
                                // WarmInk on CreamElevated ~8.9:1.
                                color = if (field.selectedKey == key) Cream else WarmInk,
                            )
                        }
                    }
                }
            }
            }
            // „Zeig mir" verschwindet, sobald die Lösung steht — nicht erst, wenn
            // `completed` nach dem Vorsprechen des fertigen Wortes gesetzt wird.
            // Dazwischen liegt das Timeout von `onSpeakAndAwait` (bis zu 10s), und
            // ein Tipp in diesem Fenster verbucht die RICHTIG gelöste Runde als
            // aufgelöst: keine Punkte, Scaffold-Abwertung, Auflösen-Zeremonie.
            // Alle anderen Trainer nehmen ihren Erfolgszustand genauso in die
            // Bedingung auf (SymbolInWordTrainer, SymbolHuntTrainer, …).
            val solutionStands = completed || OrderedPlacement.isSolved(placed.toMap(), solution)
            if (misses >= 2 && !resolved && !solutionStands) {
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

/**
 * Filled-slot border colour, dedicated and darker than [LeafGreen]: the border sits
 * flush against the frame's own [CreamElevated] fill (no page background in between),
 * and [LeafGreen] at full opacity only reaches 2.87:1 there — under the 3:1
 * UI-component floor. This shade clears it at 3.79:1 against CreamElevated (4.71:1
 * against the page's Cream).
 */
private val SlotBorderGreen = Color(0xFF3A7A44)

/** Ruheradius der Rahmenecke — dieselbe Rundung wie die Kacheln im Tray. */
private val FrameCornerRadius = 22.dp

private val FrameBorderWidth = 3.dp

/**
 * Höhe, die ein Block behält, sobald er sie einmal gebraucht hat: [reserved] ist
 * die größte je gemessene Höhe und wird als Untergrenze zurückgegeben. Gemessen
 * statt gerechnet, weil die Blöcke von Wort-Bauer und Satz-Architekt von Dingen abhängen, die die
 * Geometrie nicht kennt — Zeilenumbruch des Trays, Zeilenhöhe der Schrift,
 * System-Schriftgröße.
 *
 * Der Zähler ist monoton (nur `>` schreibt), also konvergiert die Messung nach
 * einem Durchgang: mit der neuen Untergrenze misst derselbe Block dieselbe Höhe.
 * Er hängt an `remember(roundKey)`, damit die nächste Runde frisch messen darf.
 */
@Composable
internal fun Modifier.holdTallest(reserved: MutableIntState): Modifier =
    heightIn(min = with(LocalDensity.current) { reserved.intValue.toDp() })
        .onSizeChanged { if (it.height > reserved.intValue) reserved.intValue = it.height }

/**
 * Die Rahmenreihe samt fertigem Wort. Alle Flächen zeichnet die **Reihe**, nicht der
 * einzelne Rahmen: beim Verschmelzen liegen sie Kante an Kante, und ein Rahmen, der seine
 * Fläche über den Nachbarn zöge, schnitte dessen Buchstaben an. Alles Bewegte wird in der
 * Zeichenphase gelesen; die Rahmen selbst (Drop-Zonen) rühren sich nie.
 */
@Composable
private fun WordFrames(
    solution: List<String>,
    filled: (Int) -> String?,
    showSilhouette: (Int) -> Boolean,
    morphOnFill: Boolean,
    completed: Boolean,
    merge: () -> Float,
    field: DragFieldState,
    row: WordFrameSizing.Row,
    widthPx: Int,
    glyphSp: Float,
    onTap: (Int) -> Unit,
) {
    val word = solution.joinToString("")
    val density = LocalDensity.current
    val style = LocalTextStyle.current.copy(fontSize = glyphSp.sp)
    val measurer = rememberTextMeasurer()
    // Wohin die Bausteine rücken: ihre Plätze im als Ganzes gesetzten Wort.
    val letters = remember(measurer, solution, style, density, widthPx) {
        val setWord = measurer.measure(word, style, softWrap = false, maxLines = 1)
        val starts = solution.runningFold(0) { at, part -> at + part.length }.dropLast(1)
            .map { setWord.getHorizontalPosition(it, usePrimaryDirection = true) }
        WordMergeMorph.letters(widthPx.toFloat(), starts, setWord.size.width.toFloat())
    }
    val frames = with(density) {
        WordMergeMorph.frames(
            available = widthPx.toFloat(),
            widths = row.frameWidthsDp.map { it.dp.roundToPx().toFloat() },
            gap = row.gapDp.dp.roundToPx().toFloat(),
        )
    }
    // Squish-Settle wie beim Peg des Satz-Architekten: dieselbe Tat (ein Baustein rastet
    // ein), dieselbe Antwort.
    val settles = solution.indices.map { index ->
        key(index) { rememberSlotFillSettle(filled = filled(index) != null, morphOnFill = morphOnFill) }
    }
    val colors = solution.indices.map { index ->
        val isFilled = filled(index) != null
        // SkyBlue-Wash wie die armierte Kachel im Tray: "hier kann die gewählte
        // Kachel hin" ist ein Aktiv-Signal, kein "richtig" — LeafGreen bleibt dem
        // gefüllten Slot (§10).
        val armed = field.selectedKey != null && !isFilled
        FrameColors(
            fill = if (armed) SkyBlue.copy(alpha = 0.22f) else CreamElevated,
            // Deviates from the literal mapping (LeafGreen.copy(0.7f) / WarmMuted.copy(0.5f)):
            // both fail the 3:1 UI-component floor once composited over CreamElevated
            // (2.06:1 / 1.77:1). WarmMuted at alpha 0.9f clears 3:1 against CreamElevated
            // itself (3.11:1). LeafGreen at full opacity still only reaches 2.87:1 against
            // CreamElevated (it's calibrated against Cream, see Color.kt) — SlotBorderGreen
            // is the dedicated darker fix for that case (3.79:1).
            border = if (isFilled) SlotBorderGreen else WarmMuted.copy(alpha = 0.9f),
        )
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(row.gapDp.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                // Fertig ist es ein Wort, kein Satz Rahmen — auch für TalkBack.
                if (completed) {
                    Modifier.clearAndSetSemantics {
                        contentDescription = word
                        testTag = "completed_word"
                    }
                } else {
                    Modifier
                },
            )
            .drawBehind { drawFrames(frames, letters, colors, merge()) { settles[it].value } },
    ) {
        solution.forEachIndexed { index, expected ->
            val shift = letters[index].center - frames[index].center
            Frame(
                expected = expected,
                filled = filled(index),
                showSilhouette = showSilhouette(index),
                // Ein Tipp aufs fertige Wort darf das Lob nicht abschneiden.
                enabled = !completed,
                onTap = { onTap(index) },
                registerWith = field,
                index = index,
                frameWidthDp = row.frameWidthsDp.getOrElse(index) { WordFrameSizing.MinFrameDp },
                frameHeightDp = row.frameHeightDp,
                glyphSp = glyphSp,
                settle = { settles[index].value },
                shiftPx = { shift * merge() },
            )
        }
    }
}

private class FrameColors(val fill: Color, val border: Color)

private fun DrawScope.drawFrames(
    frames: List<WordMergeMorph.Span>,
    letters: List<WordMergeMorph.Span>,
    colors: List<FrameColors>,
    merge: Float,
    settle: (Int) -> Float,
) {
    // Die Ränder gehen zuerst: aneinanderstoßende Linien wären Fugen im Wort.
    val borderAlpha = (1f - 2f * merge).coerceAtLeast(0f)
    frames.indices.forEach { index ->
        val span = WordMergeMorph.plate(frames, letters, index, WordMergeMorph.WordPaddingDp.dp.toPx(), merge)
        val resting = SlotFillMorph.cornerRadius(
            settle = settle(index),
            resting = FrameCornerRadius.toPx(),
            gain = SlotFillMorph.CornerGainDp.dp.toPx(),
            min = SlotFillMorph.MinCornerRadiusDp.dp.toPx(),
        )
        // Innen werden die Ecken eckig, außen behält das Wort die Rundung der Rahmen.
        val inner = resting * (1f - merge)
        val left = if (index == 0) resting else inner
        val right = if (index == frames.lastIndex) resting else inner
        // Ein Hauch Überlappung, sonst schimmert zwischen zwei Flächen die Welt durch.
        val overlap = if (index < frames.lastIndex) merge * SeamOverlapPx else 0f
        fun outline(inset: Float) = Path().apply {
            val l = CornerRadius((left - inset).coerceAtLeast(0f))
            val r = CornerRadius((right - inset).coerceAtLeast(0f))
            addRoundRect(
                RoundRect(
                    left = span.left + inset,
                    top = inset,
                    right = span.right + overlap - inset,
                    bottom = size.height - inset,
                    topLeftCornerRadius = l,
                    topRightCornerRadius = r,
                    bottomRightCornerRadius = r,
                    bottomLeftCornerRadius = l,
                ),
            )
        }
        scale(
            scaleX = SlotFillMorph.scaleX(settle(index)),
            scaleY = SlotFillMorph.scaleY(settle(index)),
            pivot = Offset(span.center, size.height / 2f),
        ) {
            drawPath(outline(0f), colors[index].fill)
            if (borderAlpha > 0f) {
                // Der Rand wird um seine halbe Breite eingerückt gezeichnet, damit er wie
                // Modifier.border innen sitzt und nicht halb über die Kante malt.
                val stroke = FrameBorderWidth.toPx()
                drawPath(outline(stroke / 2f), colors[index].border, alpha = borderAlpha, style = Stroke(stroke))
            }
        }
    }
}

private const val SeamOverlapPx = 1f

@Composable
private fun Frame(
    expected: String,
    filled: String?,
    showSilhouette: Boolean,
    enabled: Boolean,
    onTap: () -> Unit,
    registerWith: DragFieldState,
    index: Int,
    frameWidthDp: Float,
    frameHeightDp: Float,
    glyphSp: Float,
    settle: () -> Float,
    shiftPx: () -> Float,
) {
    DropZone(
        state = registerWith,
        key = WordBuildTray.frameKey(index),
        onTap = onTap,
        enabled = enabled,
        modifier = Modifier
            .width(frameWidthDp.dp)
            .defaultMinSize(minHeight = frameHeightDp.dp)
            .graphicsLayer {
                scaleX = SlotFillMorph.scaleX(settle())
                scaleY = SlotFillMorph.scaleY(settle())
                translationX = shiftPx()
            }
            .padding(
                horizontal = WordFrameSizing.FramePaddingDp.dp,
                vertical = WordFrameSizing.FramePaddingDp.dp,
            )
            .testTag("frame_$index"),
    ) {
        when {
            filled != null -> Text(text = filled, fontSize = glyphSp.sp, color = WarmInk, maxLines = 1)
            showSilhouette -> Text(
                text = expected,
                fontSize = glyphSp.sp,
                color = WarmInk,
                maxLines = 1,
                modifier = Modifier.alpha(0.22f),
            )
            else -> Text(
                text = "_",
                fontSize = glyphSp.sp,
                // Decorative empty-slot marker, not reading content — alpha bumped +0.1
                // (0.45f -> 0.55f) over the dark-theme value, same pattern as the other
                // muted alphas in this task, not held to the 3:1/4.5:1 floors.
                color = WarmMuted.copy(alpha = 0.55f),
                maxLines = 1,
            )
        }
    }
}

/** Ahorn: hell genug für Tinte (≈ 9:1), warm genug, um Holz zu sein. */
private val MapleBlock = Brush.verticalGradient(listOf(Color(0xFFF7E7C4), Color(0xFFE2C58F)))
