package app.abcvorschule.ui.exercise

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.abcvorschule.speech.GermanNumberWord
import app.abcvorschule.ui.components.IconBackspace
import app.abcvorschule.ui.components.IconChevronRight
import app.abcvorschule.ui.rewards.AbcSfx
import app.abcvorschule.ui.rewards.LocalAbcHaptics
import app.abcvorschule.ui.rewards.Sfx
import app.abcvorschule.ui.theme.AbcMotion
import app.abcvorschule.ui.theme.Cream
import app.abcvorschule.ui.theme.CreamElevated
import app.abcvorschule.ui.theme.LeafGreen
import app.abcvorschule.ui.theme.SkyBlue
import app.abcvorschule.ui.theme.SunCoral
import app.abcvorschule.ui.theme.WarmInk
import app.abcvorschule.ui.theme.WarmMuted

/**
 * Der Kinder-Ziffernblock (PRODUCT_PRINCIPLES §8). Bis September 2026 tippte das Kind
 * seine Rechenantwort in die System-Zahlentastatur — Erwachsenen-UI mit Komma, Minus,
 * Leertaste und „Fertig", die von selbst aufklappte, die Aufgabe verdeckte und auf
 * jedem Gerät anders aussah. Sie kam in fast der Hälfte aller Rechenrunden (Ergebnis
 * ab 11).
 *
 * Jetzt gehört der Block der App: oben das Antwortfeld zwischen Löschen und Absenden,
 * darunter zwei Fünferreihen Ziffern (1–5, 6–0) — dieselbe Fünfer-Gliederung wie das
 * Zählfeld und zwei Hände. Jede Taste federt beim Drücken ein, gibt `tick`-Haptik und
 * **spricht die Zahl, die jetzt im Feld steht** („eins", dann „zwölf"): ein Kind, das
 * zweistellige Ziffern noch nicht liest, hört so, was es getippt hat.
 */
@Composable
fun NumberPad(
    onSubmit: (Int) -> Unit,
    /** Changing this clears the field — a new round, or another wrong try. */
    resetToken: String,
    modifier: Modifier = Modifier,
    /** True once the typed number turned out to be the answer — the field confirms in green. */
    solved: Boolean = false,
    /** False during the audio lock — the whole block is non-interactive and dimmed. */
    enabled: Boolean = true,
    /** Spricht die Zahl im Feld nach jedem Tastendruck (Zählkanal). */
    onSpeakValue: (String) -> Unit = {},
) {
    var value by remember(resetToken) { mutableStateOf("") }
    val haptics = LocalAbcHaptics.current
    // Ruhen statt dimmen (PromptRest): kaum gedämpft, die Ansage-Sperre hält die Taps.
    val opacity = rememberRestOpacity()
    val interactive = enabled && !solved

    fun submit() {
        value.toIntOrNull()?.let(onSubmit)
    }

    fun type(digit: Int) {
        val next = NumberPadInput.append(value, digit)
        if (next == value) {
            // Schon drei Ziffern: spürbar „voll", kein Fehler.
            haptics.nudge()
            return
        }
        value = next
        haptics.tick()
        AbcSfx.play(Sfx.Tap)
        next.toIntOrNull()?.let { onSpeakValue(GermanNumberWord.of(it)) }
    }


    BoxWithConstraints(modifier = modifier.fillMaxWidth().alpha(opacity), contentAlignment = Alignment.Center) {
        val key = NumberPadInput.keySizeDp(maxWidth.value).dp
        val gap = NumberPadInput.keyGapDp(maxWidth.value).dp
        val topGap = gap + NumberPadInput.TopRowExtraGapDp.dp
        // Die Ziffern wachsen mit der Systemschrift nur bis zum Deckel: die Taste ist
        // eine feste Fläche, und eine 56-sp-Ziffer passt in keine 56-dp-Taste.
        val fontScale = LocalDensity.current.fontScale
        val keyStyle = MaterialTheme.typography.headlineMedium.cappedFor(fontScale, NumberPadInput::keyTextSp)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(topGap),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(topGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PadKey(
                    size = key,
                    enabled = interactive && value.isNotEmpty(),
                    color = CreamElevated,
                    onClick = {
                        haptics.tick()
                        AbcSfx.play(Sfx.Tap)
                        value = NumberPadInput.backspace(value)
                    },
                    modifier = Modifier.testTag("number_erase").semantics { contentDescription = "Löschen" },
                ) {
                    IconBackspace(tint = WarmMuted, size = key * 0.5f)
                }
                AnswerField(
                    value = value,
                    solved = solved,
                    height = key,
                )
                PadKey(
                    size = key,
                    enabled = interactive && value.isNotEmpty(),
                    color = SunCoral,
                    onClick = ::submit,
                    modifier = Modifier.testTag("number_submit"),
                ) {
                    IconChevronRight(tint = Cream, size = key * 0.45f)
                }
            }
            NumberPadInput.KeyRows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { digit ->
                        PadKey(
                            size = key,
                            enabled = interactive,
                            color = CreamElevated,
                            onClick = { type(digit) },
                            modifier = Modifier.testTag("number_key_$digit"),
                        ) {
                            Text(
                                text = "$digit",
                                style = keyStyle,
                                color = WarmInk,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Das Antwortfeld: zeigt, was getippt ist, oder ein blasses „?" — die Aufgabe fragt ja. */
@Composable
private fun AnswerField(
    value: String,
    solved: Boolean,
    height: Dp,
) {
    // Breite aus der effektiven Textgröße statt fest: bei großer System-Schrift
    // passte die Antwort sonst nicht mehr ins Feld (NumberPadInput.fieldWidthDp). Die
    // Schrift selbst ist gedeckelt (fieldTextSp), sonst wüchse das Feld weiter und
    // quetschte die Absende-Taste.
    val fontScale = LocalDensity.current.fontScale
    val style = MaterialTheme.typography.displayLarge.cappedFor(fontScale, NumberPadInput::fieldTextSp)
    val width = NumberPadInput.fieldWidthDp(
        textSp = style.fontSize.value,
        fontScale = fontScale,
    ).dp
    // Grün heißt nur eins: richtig (§8). Während des Tippens neutral im Aktiv-Blau.
    val borderColor = if (solved) LeafGreen else SkyBlue
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Cream,
        border = BorderStroke(3.dp, borderColor),
        modifier = Modifier
            .width(width)
            .height(height)
            .testTag("number_input"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = value.ifEmpty { "?" },
                style = style,
                color = if (value.isEmpty()) WarmMuted.copy(alpha = 0.5f) else WarmInk,
                maxLines = 1,
            )
        }
    }
}

/**
 * Eine Taste. Federt beim Drücken ein und wieder heraus (Squash wie die Jagd-Kugeln,
 * Feder `Bouncy`) — eine Taste, die sich nicht bewegt, fühlt sich für Kinder kaputt an.
 */
@Composable
private fun PadKey(
    size: Dp,
    enabled: Boolean,
    color: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val squash by animateFloatAsState(
        targetValue = if (pressed) KeyPressedScale else 1f,
        animationSpec = AbcMotion.Bouncy.spec(),
        label = "pad_key_squash",
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = color,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = squash
                scaleY = squash
                alpha = if (enabled) 1f else DisabledKeyAlpha
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/** Der Stil mit gedeckelter Größe; die Zeilenhöhe schrumpft im selben Verhältnis mit. */
private fun TextStyle.cappedFor(fontScale: Float, cap: (Float, Float) -> Float): TextStyle {
    val sp = cap(fontSize.value, fontScale)
    return copy(fontSize = sp.sp, lineHeight = (lineHeight.value * sp / fontSize.value).sp)
}

private const val KeyPressedScale = 0.88f
private const val DisabledKeyAlpha = 0.4f
