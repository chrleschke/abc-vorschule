package app.abcvorschule.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.abcvorschule.R
import app.abcvorschule.ui.exercise.IdleHint
import app.abcvorschule.ui.exercise.LocalPromptNudge
import app.abcvorschule.ui.exercise.LocalSpeakerBounds
import app.abcvorschule.ui.theme.AbcDimens
import app.abcvorschule.ui.theme.AbcMotion
import app.abcvorschule.ui.theme.Cream
import app.abcvorschule.ui.theme.LeafGreen
import app.abcvorschule.ui.world.LocalChromeColors
import app.abcvorschule.ui.world.rememberReduceMotion
import kotlinx.coroutines.delay

/**
 * Primary action aligned to the trailing edge.
 * Icons are vector/ASCII only — never emoji.
 */
@Composable
fun AbcContinueButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.continue_label),
    enabled: Boolean = true,
    centered: Boolean = false,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.End,
    ) {
        // Ein großer runder Knopf mit Pfeil, ohne Text: das Kind liest „Weiter" nicht,
        // es erkennt den Pfeil (§2). Grün, weil es nach dem Geschafften weitergeht.
        // Das Wort bleibt als Beschreibung für TalkBack.
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .size(ContinueButtonSize)
                .semantics { contentDescription = label },
            colors = ButtonDefaults.buttonColors(
                containerColor = LeafGreen,
                contentColor = Cream,
            ),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
        ) {
            IconArrowForward(tint = Cream, size = 40.dp)
        }
    }
}

/** Größer als [AbcDimens.kidTouch]: der wichtigste Knopf des End-Screens. */
private val ContinueButtonSize = 88.dp

@Composable
fun AbcResolveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.resolve),
) {
    // Ruhige Sekundäraktion in einer Rolle: WarmMuted (4.45:1 auf Cream) für Glyph
    // und Label. Vorher erbte das Label primary (= LeafGreen, „richtig/erledigt")
    // und das Icon secondary (= SkyBlue, „Fortschritt") — zwei Bedeutungsfarben
    // auf einem Aufgeben-Weg, und Auflösen darf nicht grün sein (§8, §10).
    //
    // 56dp und nicht AbcDimens.kidTouch: 56dp ist der Hitbox-Boden des Design-Systems
    // (WordFrameSizing.MinFrameDp, SentencePegSizing.MinPegWidthDp, §9 „jeder Peg
    // bleibt tippbar (56dp)"), kidTouch der bequeme Zielwert dort, wo Platz ist. Hier
    // ist keiner: der Knopf erscheint nach zwei Fehlversuchen *zusätzlich* im
    // Antwortblock von acht Trainern, und der steht in einer Bühne, die weder scrollt
    // noch beschneidet (ExerciseStage). Genau dieser Knopf wurde dort schon einmal
    // auf wenige dp zusammengedrückt (siehe ExerciseStage-Kommentar zu
    // PromptHeightFraction); 24dp mehr je Trainer wären derselbe Fehler noch einmal.
    TextButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 56.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = LocalChromeColors.current.resolve),
    ) {
        IconUnlock(tint = LocalChromeColors.current.resolve, size = 22.dp)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun AbcSpeakerButton(
    enabled: Boolean,
    speaking: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val desc = stringResource(R.string.speaker)
    val chrome = LocalChromeColors.current
    // Solange er spricht, atmet der Knopf sanft mit; tippt das Kind während der
    // Ansage auf die Aufgabe, leuchtet er einmal auf — „hör zu" (PromptRest).
    val speakingPulse = if (speaking) {
        rememberInfiniteTransition(label = "speaker_pulse").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(AbcMotion.BreathMs), RepeatMode.Reverse),
            label = "speaker_pulse_value",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val nudge = LocalPromptNudge.current
    val speakerBounds = LocalSpeakerBounds.current
    val flash = remember { Animatable(0f) }
    val seenNudge = remember { intArrayOf(nudge.count) }
    val still = rememberReduceMotion()
    LaunchedEffect(nudge) {
        if (nudge.count == seenNudge[0]) return@LaunchedEffect
        seenNudge[0] = nudge.count
        if (nudge.gentle) {
            if (still) {
                // Ohne Animationen fiele das Auf und Ab auf null Frames zusammen. Der
                // Hinweis bleibt als ruhiges Licht, unten ohne Größenänderung.
                flash.snapTo(1f)
                delay(IdleHint.GlowMs)
                flash.snapTo(0f)
            } else {
                flash.animateTo(1f, tween(AbcMotion.BreathMs, easing = AbcMotion.Enter))
                flash.animateTo(0f, tween(AbcMotion.BreathMs, easing = AbcMotion.Enter))
            }
            return@LaunchedEffect
        }
        flash.snapTo(1f)
        flash.animateTo(0f, tween(AbcMotion.LongMs, easing = AbcMotion.Exit))
    }
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 56.dp)
            .onGloballyPositioned { coords -> speakerBounds?.rect = coords.boundsInRoot() }
            .graphicsLayer {
                val s = 1f + 0.05f * speakingPulse.value + (if (still) 0f else 0.12f * flash.value)
                scaleX = s
                scaleY = s
            }
            // Auf der Nacht ein Leuchtring: der Knopf „Nochmal hören" soll der
            // hellste Punkt der Seite sein, nicht der unauffälligste (§10).
            .drawBehind {
                if (chrome.speakerGlow.alpha > 0f) {
                    val boost = 1f + 0.6f * speakingPulse.value + 1.6f * flash.value
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.55f to chrome.speakerGlow.copy(alpha = (chrome.speakerGlow.alpha * boost).coerceAtMost(1f)),
                            1f to Color.Transparent,
                            center = center,
                            radius = size.minDimension * 0.85f,
                        ),
                        radius = size.minDimension * 0.85f,
                    )
                }
            }
            .semantics { contentDescription = desc },
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = chrome.speakerContainer,
        ),
    ) {
        IconSpeaker(
            tint = if (enabled) chrome.speakerIcon else chrome.speakerIcon.copy(alpha = 0.35f),
            speaking = speaking,
            size = 26.dp,
        )
    }
}

@Composable
fun AbcNavChevron(
    forward: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    // Ohne Gehäuse: Vor/Zurück ist ein Rückfallweg für Erwachsene, kein Angebot
    // ans Kind — vorwärts kommt es durch Lösen. Die Trefferfläche bleibt trotzdem
    // bei 48 dp, sonst wäre der Rückfallweg auf dem Gerät nicht bedienbar.
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        // Der Glyph trägt die 3:1-Grenze für UI-Bauteile allein: ohne Gehäuse gibt
        // es keine zweite Fläche, an der man den Knopf erkennen könnte. 0.55 lag
        // über Cream bei #B5AA98 = 2.08:1 — zu wenig für den einzigen Weg zurück in
        // eine Runde. 0.8 komponiert zu #958976 = 3.11:1 und bleibt sichtbar unter
        // den 4.45:1 des vollen WarmMuted: gedämpft wie in §9 gewollt, nur eben
        // nicht unsichtbar.
        // Der Aus-Zustand bleibt bei 0.2 (#E2D9C8, 1.27:1): deaktivierte Bauteile
        // nimmt WCAG 1.4.11 ausdrücklich aus, und ein Rückfallweg, der gerade
        // nirgendwohin führt, soll auch nicht danach aussehen.
        val chevron = LocalChromeColors.current.chevron
        val tint = if (enabled) chevron else chevron.copy(alpha = 0.2f)
        if (forward) {
            IconChevronRight(tint = tint)
        } else {
            IconChevronLeft(tint = tint)
        }
    }
}
