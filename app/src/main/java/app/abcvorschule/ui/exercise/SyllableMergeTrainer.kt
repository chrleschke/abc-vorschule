package app.abcvorschule.ui.exercise

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.abcvorschule.content.SyllableMergeRound
import app.abcvorschule.ui.rewards.AbcSfx
import app.abcvorschule.ui.rewards.LocalAbcHaptics
import app.abcvorschule.ui.rewards.Sfx
import app.abcvorschule.ui.theme.AbcDimens
import app.abcvorschule.ui.theme.AbcMotion
import app.abcvorschule.ui.theme.LeafGreen
import app.abcvorschule.ui.theme.WarmInk
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

object MergeProgress {
    /** Contact while dragging: the tiles physically touch and merge immediately. */
    const val CommitFraction = 0.98f

    /** Release at or past this and the magnet pulls the tiles the rest of the way. */
    const val AttractFraction = 0.6f

    /** One tap nudges the tiles this much closer; two taps reach the magnet zone. */
    const val TapStep = 0.3f

    /** Shared closing progress: either tile drags it, the right one with inverted sign. */
    fun applyDrag(fraction: Float, deltaPx: Float, travelPx: Float, fromRightTile: Boolean): Float {
        if (travelPx <= 0f) return fraction
        val towardsMiddle = if (fromRightTile) -deltaPx else deltaPx
        return (fraction + towardsMiddle / travelPx).coerceIn(0f, 1f)
    }

    fun stepped(fraction: Float): Float = (fraction + TapStep).coerceIn(0f, 1f)

    fun isContact(fraction: Float): Boolean = fraction >= CommitFraction

    fun shouldAttract(fraction: Float): Boolean = fraction >= AttractFraction

    /** Visual stand-in for the intensifying sound: 0.25 at rest, 1.0 on contact. */
    fun glow(fraction: Float): Float = (0.25f + 0.75f * fraction.coerceIn(0f, 1f))
}

private val IdleNudge = 10.dp
private const val IdleNudgeDelayMs = 3_500L
private const val TrackWaveMs = 1_400

/**
 * Trainer 3 — Silben-Verschmelzer. Both tiles are slidable and converge
 * symmetrically on the middle (magnet metaphor): a dotted track with an inward
 * light wave and an idle "breathing" nudge invite the slide without any text.
 * Releasing inside the magnet zone snaps the tiles together; a tap reads the
 * sound aloud and nudges one step closer, so two taps merge without a gesture.
 * System TTS cannot stretch a phoneme continuously, so the stretched sound
 * plays once per gesture and the intensification is carried visually.
 */
@Composable
fun SyllableMergeTrainer(
    round: SyllableMergeRound,
    roundIndex: Int,
    resultSpeech: String,
    ttsAvailable: Boolean,
    speaking: Boolean,
    interactionLocked: Boolean = false,
    onSpeakPrompt: () -> Unit,
    onSpeak: (String) -> Unit,
    onResult: (correct: Boolean, resolved: Boolean, atomIds: List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val roundKey = "$roundIndex-${round.leftAtomId}-${round.rightAtomId}"
    val density = LocalDensity.current
    val idleNudgePx = with(density) { IdleNudge.toPx() }
    val scope = rememberCoroutineScope()
    val fraction = remember(roundKey) { Animatable(0f) }
    val idleNudge = remember(roundKey) { Animatable(0f) }
    var merged by remember(roundKey) { mutableStateOf(false) }
    var dragging by remember(roundKey) { mutableStateOf(false) }
    var interactions by remember(roundKey) { mutableIntStateOf(0) }
    val scoredIds = remember(roundKey) {
        listOf(round.leftAtomId, round.rightAtomId, round.resultAtomId).distinct()
    }
    val haptics = LocalAbcHaptics.current
    // Ruhen statt dimmen (PromptRest): kaum gedämpft, die Ansage-Sperre hält die Taps.
    val interactionOpacity = rememberRestOpacity()

    fun commit() {
        if (merged) return
        merged = true
        // Small collect-moment for the snap itself: der Schnapp ist ein
        // Sammel-Erfolg, kein eigener Trainer-Abschluss — der große Stern am Ende
        // kommt bewusst ohne Haptik dazu.
        haptics.tick()
        AbcSfx.play(Sfx.Snap)
        onResult(true, false, scoredIds)
    }

    // Der Anzieh-Schnapp läuft rundengebunden statt in scope.launch: eine
    // scope-Coroutine überlebte einen Chevron-Rundenwechsel während der Feder
    // (einige hundert ms) und würde ihr onResult(true) der NEUEN Runde
    // gutschreiben. Der Rundenwechsel cancelt diesen Effect stattdessen.
    //
    // Ein Zähler, kein Bool: legt das Kind während des Schnapps den Finger
    // wieder auf und zieht, präemptiert das `fraction.snapTo` aus `onDrag` die
    // laufende `animateTo`-Mutation (MutatorMutex), dieser Effect wird gecancelt
    // und `commit()` läuft nie. Ein Bool bliebe danach für den Rest der Runde
    // auf true — derselbe Wert startet den Effect nicht neu, und damit wären
    // Magnet-Pfad UND Zwei-Tipp-Pfad tot. Der Trainer hat kein „Zeig mir", das
    // Kind säße fest. Jede neue Anzieh-Bitte ist deshalb ein neuer Wert.
    var attractRequest by remember(roundKey) { mutableIntStateOf(0) }
    LaunchedEffect(roundKey, attractRequest) {
        if (attractRequest == 0) return@LaunchedEffect
        idleNudge.snapTo(0f)
        fraction.animateTo(1f, AbcMotion.Snap.spec())
        // Nur verbuchen, wenn die Feder wirklich durchgelaufen ist: ein
        // abgebrochener Schnapp ist keine verschmolzene Runde.
        if (MergeProgress.isContact(fraction.value)) commit()
    }

    fun settle() {
        dragging = false
        interactions++
        if (merged) return
        if (MergeProgress.shouldAttract(fraction.value)) {
            attractRequest++
        } else {
            scope.launch {
                // No penalty: a short pull just glides back.
                fraction.animateTo(
                    0f,
                    AbcMotion.Glide.spec(),
                )
            }
        }
    }

    // Wohin die Finger die Kacheln gerade ziehen. Kein State: gelesen und geschrieben
    // nur in den Zieh-Rückrufen, gezeichnet wird weiter aus `fraction`.
    val dragTarget = remember(roundKey) { MergeDragTarget() }

    fun speakTile(fromRightTile: Boolean) {
        onSpeak(if (fromRightTile) round.rightDisplay else round.stretchTts)
    }

    // Tap = read the sound aloud and nudge the tiles one step closer: the
    // motor-skill-friendly path to the merge, replacing the old "→|" button.
    fun nudgeTap(fromRightTile: Boolean) {
        interactions++
        speakTile(fromRightTile)
        if (merged) return
        val target = MergeProgress.stepped(fraction.value)
        if (MergeProgress.shouldAttract(target)) {
            attractRequest++
        } else {
            scope.launch {
                idleNudge.snapTo(0f)
                fraction.animateTo(
                    target,
                    AbcMotion.Bouncy.spec(),
                )
            }
        }
    }

    // travelPx ist Parameter UND pointerInput-Key: die Reisedistanz kommt jetzt aus
    // der gemessenen Bühnenbreite, und ein pointerInput fängt seine Captures beim
    // Start ein — ohne den Key rechnete eine nach Breiten-/Skalenwechsel laufende
    // Geste mit der alten Distanz weiter.
    //
    // Fällt `enabled` oder `travelPx` mitten im Zug weg, endet dieser Block ohne
    // onDragEnd/onDragCancel. Das `finally` schwingt dann genauso ein wie ein
    // Loslassen — sonst bliebe `dragging` wahr (die Einladung zum Schieben käme nie
    // wieder) und die Kacheln stünden auf dem Zwischenwert.
    fun Modifier.mergeDrag(fromRightTile: Boolean, enabled: Boolean, travelPx: Float): Modifier =
        if (!enabled) this else pointerInput(roundKey, travelPx) {
            var holding = false
            // Gibt den Zug dieses Erkenners ab; wahr, wenn damit kein Finger mehr zieht.
            fun release(): Boolean {
                if (!holding) return false
                holding = false
                dragTarget.fingers--
                return dragTarget.fingers == 0
            }
            try {
                detectDragGestures(
                    onDragStart = {
                        holding = true
                        if (dragTarget.fingers++ == 0) dragTarget.value = fraction.value
                        dragging = true
                        // Der Finger übernimmt: ein laufender Anzieh-Schnapp gibt ab
                        // (sein snapTo unten cancelt ihn ohnehin), und die Bitte wird
                        // zurückgesetzt, damit das nächste Loslassen wieder als NEUER
                        // Wert ankommt und den Effect startet.
                        attractRequest = 0
                        scope.launch { idleNudge.snapTo(0f) }
                        speakTile(fromRightTile)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        // Vom gemerkten Ziel aus weitergerechnet, nicht von `fraction.value`:
                        // das snapTo unten läuft erst später, und zwei Finger (je einer pro
                        // Kachel) im selben Ereignis läsen sonst denselben alten Wert — der
                        // Weg des ersten ginge verloren.
                        val target = MergeProgress.applyDrag(dragTarget.value, amount.x, travelPx, fromRightTile)
                        dragTarget.value = target
                        scope.launch { fraction.snapTo(target) }
                        if (MergeProgress.isContact(target)) {
                            release()
                            dragging = false
                            commit()
                        }
                    },
                    onDragEnd = { if (release()) settle() },
                    onDragCancel = { if (release()) settle() },
                )
            } finally {
                if (release()) settle()
            }
        }

    // Invitation to slide: after a quiet moment the tiles breathe towards each
    // other once, and keep reminding until the child takes over.
    val idleTurn = LocalIdleTurn.current
    LaunchedEffect(roundKey, merged, dragging, interactions) {
        if (merged || dragging) return@LaunchedEffect
        while (true) {
            delay(IdleNudgeDelayMs)
            // Nie zugleich mit dem leuchtenden Lautsprecher (IdleHint).
            idleTurn.withLock {
                idleNudge.animateTo(1f, AbcMotion.Glide.spec())
                idleNudge.animateTo(
                    0f,
                    AbcMotion.Glide.spec(),
                )
            }
        }
    }

    val resultScale = remember(roundKey) { Animatable(0.6f) }
    LaunchedEffect(merged) {
        if (merged) {
            resultScale.animateTo(1f, AbcMotion.Bouncy.spec())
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
            // Gemessen statt angenommen, wie der Wort-Detektiv: die alten festen
            // Breiten (min. 108 + 120 + 108 = 336dp, mit „sch" 366dp) überliefen
            // die ~296dp nutzbare Bühne eines 360dp-Geräts und beschnitten die
            // rechte Kachel. Breiten, Lücke, Glyph und Spur-Versatz kommen aus
            // EINER Rechnung (SyllableFrameSizing), damit die Spur-Mitte exakt
            // der Treffpunkt der Kacheln ist (§3.3-Symmetrie).
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val fontScale = LocalDensity.current.fontScale
                if (merged) {
                    val spec = SyllableFrameSizing.resultFloe(
                        availableDp = maxWidth.value,
                        label = round.resultDisplay,
                        fontScale = fontScale,
                    )
                    Floe(
                        label = round.resultDisplay,
                        widthDp = spec.widthDp,
                        glyphSp = spec.glyphSp,
                        glow = { 1f },
                        frozen = true,
                        onTap = { onSpeak(resultSpeech) },
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = resultScale.value
                                scaleY = resultScale.value
                            }
                            .testTag("merge_result"),
                    )
                } else {
                    val layout = SyllableFrameSizing.mergeLayout(
                        availableDp = maxWidth.value,
                        leftLabel = round.leftDisplay,
                        rightLabel = round.rightDisplay,
                        fontScale = fontScale,
                    )
                    // Each tile travels half the gap, so they meet in the middle;
                    // the dragged tile stays 1:1 under the finger while its
                    // partner mirrors the motion.
                    val tileTravelPx = with(density) { (layout.gapDp / 2f).dp.toPx() }
                    // Feder-Werte NUR in Lambdas, nie hier in der Komposition:
                    // ein `fraction.value` an dieser Stelle rekomponierte den
                    // ganzen Trainer pro Zieh-Frame und bei jedem Idle-Atemzug
                    // (der Loop läuft alle 3,5s endlos). Dieselbe Pflicht wie
                    // beim Peg-Morph des Satz-Architekten (§10, SlotFillMorph).
                    val inwardPx = {
                        fraction.value * tileTravelPx + idleNudge.value * idleNudgePx
                    }
                    Box(contentAlignment = Alignment.Center) {
                        MergeTrack(
                            progress = { fraction.value },
                            modifier = Modifier
                                .offset(x = layout.trackOffsetDp.dp)
                                .width(layout.gapDp.dp)
                                .height(AbcDimens.letterFrame),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Floe(
                                label = round.leftDisplay,
                                widthDp = layout.leftWidthDp,
                                glyphSp = layout.glyphSp,
                                glow = { MergeProgress.glow(fraction.value) },
                                frozen = false,
                                onTap = { nudgeTap(fromRightTile = false) },
                                enabled = !interactionLocked,
                                opacity = interactionOpacity,
                                modifier = Modifier
                                    .offset { IntOffset(inwardPx().roundToInt(), 0) }
                                    .mergeDrag(
                                        fromRightTile = false,
                                        enabled = !interactionLocked,
                                        travelPx = tileTravelPx,
                                    )
                                    .testTag("merge_left"),
                            )
                            Spacer(Modifier.width(layout.gapDp.dp))
                            Floe(
                                label = round.rightDisplay,
                                widthDp = layout.rightWidthDp,
                                glyphSp = layout.glyphSp,
                                glow = { MergeProgress.glow(fraction.value) },
                                frozen = false,
                                onTap = { nudgeTap(fromRightTile = true) },
                                enabled = !interactionLocked,
                                opacity = interactionOpacity,
                                modifier = Modifier
                                    .offset { IntOffset(-inwardPx().roundToInt(), 0) }
                                    .mergeDrag(
                                        fromRightTile = true,
                                        enabled = !interactionLocked,
                                        travelPx = tileTravelPx,
                                    )
                                    .testTag("merge_right"),
                            )
                        }
                    }
                }
            }
        },
        answers = {},
    )
}

/** Gemeinsames Zieh-Ziel beider Kacheln und wie viele Finger gerade ziehen. */
private class MergeDragTarget {
    var value = 0f
    var fingers = 0
}

/**
 * Dotted slide track between the tiles. A soft brightness wave travels from
 * both edges towards the middle — the wordless "push them together" cue —
 * and the whole track fades out as the tiles approach each other.
 */
@Composable
private fun MergeTrack(progress: () -> Float, modifier: Modifier = Modifier) {
    // Bewusst ohne `by`: Welle und Fortschritt werden erst im Canvas gelesen,
    // also in der Zeichenphase. Mit `by` rekomponierte die endlose Welle diese
    // Funktion Frame für Frame, solange die Runde läuft.
    val phase = rememberInfiniteTransition(label = "merge_track")
        .animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(TrackWaveMs, easing = LinearEasing)),
            label = "merge_track_phase",
        )
    Canvas(modifier) {
        val fade = (1f - progress()).coerceIn(0f, 1f)
        if (fade <= 0f) return@Canvas
        val dotRadius = 3.dp.toPx()
        val dotCount = 7
        val stepX = size.width / (dotCount + 1)
        val centerY = size.height / 2f
        for (i in 1..dotCount) {
            val x = stepX * i
            // 0 at the edges, 1 in the middle — the wave chases this value.
            val toMiddle = 1f - abs(x - size.width / 2f) / (size.width / 2f)
            val highlight = (1f - abs(toMiddle - phase.value) * 3f).coerceIn(0f, 1f)
            // Funken statt Punkte: kleine Lichter, die zur Mitte hin wandern.
            val center = Offset(x, centerY)
            val sparkAlpha = fade * (0.25f + 0.6f * highlight)
            drawCircle(
                brush = Brush.radialGradient(
                    0f to FireflyHalo.copy(alpha = sparkAlpha * 0.6f),
                    1f to Color.Transparent,
                    center = center,
                    radius = dotRadius * 4f,
                ),
                radius = dotRadius * 4f,
                center = center,
            )
            drawCircle(
                color = FireflyCore.copy(alpha = sparkAlpha),
                radius = dotRadius * (0.7f + 0.4f * highlight),
                center = center,
            )
        }
    }
}

private val FloeBorderWidth = 4.dp

/**
 * Glühwürmchen-Licht (Waldlichtung, PRODUCT_PRINCIPLES §10): die Silbe steht auf
 * einem hellen Kern, der Hof darum wird heller, je näher sich die beiden Lichter
 * kommen — [MergeProgress.glow] trägt die Verstärkung, die das TTS nicht kann.
 */
private val FireflyCore = Color(0xFFF4FBC8)
private val FireflyHalo = Color(0xFFE6F596)
private val FloeCoreLight = Color(0xFFFFFBE8)
private val FloeCoreMid = Color(0xFFF6EFD4)
private val FloeCoreEdge = Color(0xFFE9F3B8)
private val FloeRing = Color(0xFFD9EC7A)

@Composable
private fun Floe(
    label: String,
    /** Aus [SyllableFrameSizing] gelöst — Breite und Glyph kommen aus derselben
     * Rechnung wie Lücke und Spur, sonst driftet die Zeile wieder auseinander. */
    widthDp: Float,
    glyphSp: Float,
    /** Als Lambda, nicht als Wert: der Glühwert hängt am Zieh-Fortschritt und
     * wird ausschließlich in der Zeichenphase gelesen (§10) — als Parameter
     * rekomponierte er den ganzen Trainer pro Zieh-Frame. Der frühere
     * `animateFloatAsState`-Nachlauf entfällt damit: `fraction` ist beim Ziehen
     * ohnehin fingergenau und läuft sonst auf einer eigenen Feder. */
    glow: () -> Float,
    frozen: Boolean,
    onTap: () -> Unit,
    enabled: Boolean = true,
    opacity: Float = 1f,
    modifier: Modifier = Modifier,
) {
    // Der verschmolzene Laut bekommt den grünen Rand „richtig" (§10), das Licht bleibt.
    val borderColor = if (frozen) LeafGreen else FloeRing
    Box(
        modifier = modifier
            .width(widthDp.dp)
            .height(AbcDimens.letterFrame)
            // ModulateAlpha statt .alpha(): der Lichthof wird außerhalb der Kachel
            // gezeichnet, und eine Offscreen-Ebene schnitte ihn an der Kante ab.
            .graphicsLayer {
                alpha = opacity
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            // Fläche, Hof und Rand selbst gezeichnet statt background()/border(): nur
            // so lässt sich der Glühwert in der Zeichenphase lesen. Der Rand
            // sitzt um seine halbe Breite eingerückt und damit innen, genau wie
            // Modifier.border — dieselbe Rechnung wie am Rahmen des Wort-Bauers.
            .drawBehind {
                val g = glow().coerceIn(0f, 1f)
                val radius = size.height / 2f
                // Der Hof: ein weicher Schein um das Licht, hell mit dem Glühwert.
                val halo = size.maxDimension * (0.7f + 0.25f * g)
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to FireflyHalo.copy(alpha = 0.2f + 0.45f * g),
                        0.55f to FireflyHalo.copy(alpha = 0.1f + 0.2f * g),
                        1f to Color.Transparent,
                        center = center,
                        radius = halo,
                    ),
                    radius = halo,
                    center = center,
                )
                drawRoundRect(
                    brush = Brush.radialGradient(
                        0f to FloeCoreLight,
                        0.6f to FloeCoreMid,
                        1f to FloeCoreEdge,
                        center = Offset(size.width * 0.4f, size.height * 0.35f),
                        radius = size.maxDimension * 0.7f,
                    ),
                    cornerRadius = CornerRadius(radius),
                )
                val stroke = FloeBorderWidth.toPx()
                drawRoundRect(
                    color = borderColor.copy(alpha = 0.35f + 0.65f * g),
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius((radius - stroke / 2f).coerceAtLeast(0f)),
                    style = Stroke(width = stroke),
                )
            }
            .clickable(enabled = enabled, onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            // Effektiv auf AbcDimens.letterSp gedeckelt (SyllableFrameSizing teilt
            // durch fontScale, Muster FinaleLayout.capEffectiveSize) und auf
            // schmalen Bühnen darunter geschrumpft, damit die Zeile nie überläuft.
            fontSize = glyphSp.sp,
            // Always WarmInk on the light core, also when merged: the border, the
            // brighter halo and the scale-in carry the "merged" cue.
            color = WarmInk,
        )
    }
}
