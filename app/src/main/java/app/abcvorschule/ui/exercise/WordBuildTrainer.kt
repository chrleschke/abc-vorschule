package app.abcvorschule.ui.exercise

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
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
import app.abcvorschule.ui.theme.SilboEmoji
import app.abcvorschule.ui.theme.SkyBlue
import app.abcvorschule.ui.theme.WarmInk
import app.abcvorschule.ui.theme.WarmMuted
import app.abcvorschule.ui.world.lightIsland
import app.abcvorschule.ui.world.lightPlate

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
    interactionLocked: Boolean = false,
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
    // Ruhen statt dimmen (PromptRest): kaum gedämpft, die Ansage-Sperre hält die Taps.
    val interactionOpacity = rememberRestOpacity()
    // Die Bühne zentriert den Aufgabenblock in dem, was der Antwortblock übrig
    // lässt (ExerciseStage), also verschiebt jede Höhenänderung unten das Wort in
    // der Mitte. Im Lauf einer Runde passiert das zweimal: der Tray läuft leer,
    // sobald alle Bausteine sitzen, und die Rahmenreihe wird zur fertigen
    // Textzeile. Beide Blöcke halten darum ihre größte Höhe fest — gemeldet als
    // "der main content springt vertikal hin und her", drei Positionen.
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
            Text(
                text = target.emoji,
                fontFamily = SilboEmoji,
                fontSize = TaskPromptSizing.pictureSp(LocalDensity.current.fontScale).sp,
                // In der Werkstatt steht das Bild auf einem hellen Teller (§10).
                modifier = Modifier.testTag("word_picture").lightPlate(),
            )
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val fontScale = LocalDensity.current.fontScale
                // Breite je Baustein, die Reihe passt immer auf die Bühne — Regeln
                // und Reißleine stehen in WordFrameSizing.solve. Mit fontScale, sonst
                // wächst der gerenderte Glyph aus dem festen Rahmen (live: „Mam"
                // statt „Mama" bei font_scale 1.3).
                val row = WordFrameSizing.solve(maxWidth.value, solution)
                val gap = row.gapDp
                val glyphSp = WordFrameSizing.glyphSp(row.glyphDp, fontScale)
                // Der Kasten hält die Höhe der Rahmenreihe, damit das fertige
                // Wort danach genau dort steht, wo die Rahmen standen, statt den
                // ganzen Block hochzuziehen.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .holdTallest(wordRowReserve),
                    contentAlignment = Alignment.Center,
                ) {
                    // `key(roundKey)` ist der Fix gegen "die Platzhalter bauen
                    // sich auf": AnimatedContent merkt sich seinen Zustand in
                    // einem ungekeyten `remember`, und der Aufrufort überlebt den
                    // Rundenwechsel, solange zwei Wort-Bauer aufeinander folgen
                    // (im ausgelieferten Pack 36x, z. B. l02-t7 -> l02-t8). Ohne
                    // Schlüssel stand die Transition beim Laden noch auf "fertig",
                    // während der neue Rundenzustand schon "leer" war — die Bühne
                    // spielte den Eintritt der leeren Rahmen ab und sah nach
                    // Fehler aus. Über den Weiter-Chevron fiel es nicht auf, weil
                    // die Runde dort vor `completed` verlassen wird.
                    key(roundKey) {
                        AnimatedContent(
                            targetState = completed,
                            transitionSpec = { fadeIn(tween(AbcMotion.ShortMs)) togetherWith fadeOut(tween(AbcMotion.QuickMs)) },
                            contentAlignment = Alignment.Center,
                            label = "word_complete",
                        ) { isComplete ->
                            if (isComplete) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(solution.joinToString(""), fontSize = glyphSp.sp, color = WarmInk, modifier = Modifier.testTag("completed_word").lightIsland())
                                }
                            } else Row(
                                horizontalArrangement = Arrangement.spacedBy(gap.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                solution.forEachIndexed { index, expected ->
                                    val filled = if (resolved) expected else placed[index]
                                    val atomId = round.blocks[index].atomId
                                    Frame(
                                        expected = expected,
                                        filled = filled,
                                        showSilhouette = scaffoldFor(atomId) == ScaffoldLevel.Beginner,
                                        armed = field.selectedKey != null && filled == null,
                                        // Nur die eigene Tat federt. Nach
                                        // "Auflösen" füllen sich alle Rahmen
                                        // gleichzeitig — ein Chor aus Wacklern
                                        // wäre eine Feier für etwas, das das Kind
                                        // nicht geschafft hat (wie beim Peg des
                                        // Satz-Architekten).
                                        morphOnFill = !resolved,
                                        onTap = {
                                            // Nicht während eines laufenden Drags:
                                            // startDrag wählt die gezogene Kachel aus,
                                            // und ein zweiter Finger auf einem Rahmen
                                            // setzte sie sonst, während der erste sie
                                            // noch hält.
                                            val selected = field.selectedKey
                                                .takeIf { field.draggingKey == null }
                                            tiles
                                                .firstOrNull { (i, block) ->
                                                    WordBuildTray.tileKey(i, block) == selected
                                                }
                                                ?.let { (slot, block) -> place(index, slot, block) }
                                            if (filled != null) {
                                                onSpeak(
                                                    SpeechClipText.forWordBlock(
                                                        pack,
                                                        round.blocks[index].atomId,
                                                        filled,
                                                    ),
                                                )
                                            }
                                        },
                                        registerWith = field,
                                        index = index,
                                        frameWidthDp = row.frameWidthsDp.getOrElse(index) {
                                            WordFrameSizing.MinFrameDp
                                        },
                                        frameHeightDp = row.frameHeightDp,
                                        glyphSp = glyphSp,
                                        enabled = !interactionLocked,
                                        opacity = interactionOpacity,
                                    )
                                }
                            }
                        }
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
                horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                            enabled = !interactionLocked,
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
                                .alpha(interactionOpacity)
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
 * statt gerechnet, weil beide Blöcke des Wort-Bauers von Dingen abhängen, die die
 * Geometrie nicht kennt — Zeilenumbruch des Trays, Zeilenhöhe der Schrift,
 * System-Schriftgröße.
 *
 * Der Zähler ist monoton (nur `>` schreibt), also konvergiert die Messung nach
 * einem Durchgang: mit der neuen Untergrenze misst derselbe Block dieselbe Höhe.
 * Er hängt an `remember(roundKey)`, damit die nächste Runde frisch messen darf.
 */
@Composable
private fun Modifier.holdTallest(reserved: MutableIntState): Modifier =
    heightIn(min = with(LocalDensity.current) { reserved.intValue.toDp() })
        .onSizeChanged { if (it.height > reserved.intValue) reserved.intValue = it.height }

@Composable
private fun Frame(
    expected: String,
    filled: String?,
    showSilhouette: Boolean,
    armed: Boolean,
    morphOnFill: Boolean,
    onTap: () -> Unit,
    registerWith: DragFieldState,
    index: Int,
    frameWidthDp: Float,
    frameHeightDp: Float,
    glyphSp: Float,
    enabled: Boolean = true,
    opacity: Float = 1f,
) {
    // Squish-Settle wie beim Peg des Satz-Architekten: dieselbe Tat (ein Baustein
    // rastet ein), dieselbe Antwort. Bewusst nicht `by` — der Wert wird
    // ausschließlich in graphicsLayer und drawBehind gelesen, also in der
    // Zeichenphase, sonst zittern die registrierten Drop-Zonen unter dem Finger.
    val settle = rememberSlotFillSettle(filled = filled != null, morphOnFill = morphOnFill)

    // SkyBlue-Wash wie die armierte Kachel im Tray: "hier kann die gewählte
    // Kachel hin" ist ein Aktiv-Signal, kein "richtig" — LeafGreen bleibt dem
    // gefüllten Slot (§10).
    val fill = if (armed) SkyBlue.copy(alpha = 0.22f) else CreamElevated
    // Deviates from the literal mapping (LeafGreen.copy(0.7f) / WarmMuted.copy(0.5f)):
    // both fail the 3:1 UI-component floor once composited over CreamElevated
    // (2.06:1 / 1.77:1). WarmMuted at alpha 0.9f clears 3:1 against CreamElevated
    // itself (3.11:1). LeafGreen at full opacity still only reaches 2.87:1 against
    // CreamElevated (it's calibrated against Cream, see Color.kt) — SlotBorderGreen
    // is the dedicated darker fix for that case (3.79:1).
    val borderColor = if (filled != null) SlotBorderGreen else WarmMuted.copy(alpha = 0.9f)

    DropZone(
        state = registerWith,
        key = WordBuildTray.frameKey(index),
        onTap = onTap,
        enabled = enabled,
        modifier = Modifier
            .width(frameWidthDp.dp)
            .defaultMinSize(minHeight = frameHeightDp.dp)
            .graphicsLayer {
                scaleX = SlotFillMorph.scaleX(settle.value)
                scaleY = SlotFillMorph.scaleY(settle.value)
                alpha = opacity
            }
            .drawBehind {
                val radius = SlotFillMorph.cornerRadius(
                    settle = settle.value,
                    resting = FrameCornerRadius.toPx(),
                    gain = SlotFillMorph.CornerGainDp.dp.toPx(),
                    min = SlotFillMorph.MinCornerRadiusDp.dp.toPx(),
                )
                drawRoundRect(color = fill, cornerRadius = CornerRadius(radius))
                // Der Rand wird um seine halbe Breite eingerückt gezeichnet, damit
                // er wie Modifier.border innen sitzt und nicht halb über die Kante
                // malt.
                val stroke = FrameBorderWidth.toPx()
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius((radius - stroke / 2f).coerceAtLeast(0f)),
                    style = Stroke(width = stroke),
                )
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
