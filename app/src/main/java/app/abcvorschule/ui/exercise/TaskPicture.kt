package app.abcvorschule.ui.exercise

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.abcvorschule.ui.theme.SilboEmoji
import app.abcvorschule.ui.world.lightPlate
import kotlin.math.roundToInt

/** Rechnung hinter [TaskPicture], Compose-frei und damit unit-testbar. */
object TaskPictureFit {
    /** Rand des Tellers um das Bild — die Vorbelegung von `lightPlate`. */
    const val PlateExtraDp = 14f

    /** Durchmesser des Tellers; er ragt über die Textbox des Bildes hinaus. */
    fun plateDiameter(width: Float, height: Float, extra: Float): Float =
        maxOf(width, height) + 2 * extra

    /** 1, solange der Teller in [available] passt, sonst genau so klein, dass er passt. */
    fun scale(available: Float, diameter: Float): Float =
        if (diameter <= 0f || available >= diameter) 1f else (available / diameter).coerceAtLeast(0f)
}

/**
 * Das Aufgabenbild auf seinem hellen Teller über Rahmen bzw. Leine. Es nimmt nur die
 * Höhe, die der Rest des Aufgabenblocks übrig lässt: auf kurzen Geräten (360×640dp) mit
 * zwei Kachelreihen schrumpft es samt Teller, statt den Lautsprecher zu berühren oder die
 * Rahmen zu stauchen. Ist Platz, belegt es wie bisher nur seine Textbox.
 */
@Composable
fun ColumnScope.TaskPicture(emoji: String, tag: String) {
    Text(
        text = emoji,
        fontFamily = SilboEmoji,
        fontSize = TaskPromptSizing.pictureSp(LocalDensity.current.fontScale).sp,
        modifier = Modifier
            .weight(1f, fill = false)
            .layout { measurable, constraints ->
                val picture = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                val diameter = TaskPictureFit.plateDiameter(
                    picture.width.toFloat(), picture.height.toFloat(), TaskPictureFit.PlateExtraDp.dp.toPx(),
                )
                val scale = if (constraints.hasBoundedHeight) {
                    TaskPictureFit.scale(constraints.maxHeight.toFloat(), diameter)
                } else {
                    1f
                }
                val height = if (scale < 1f) constraints.maxHeight else picture.height
                layout(picture.width, height) {
                    picture.placeWithLayer(0, ((height - picture.height) / 2f).roundToInt()) {
                        scaleX = scale
                        scaleY = scale
                    }
                }
            }
            .testTag(tag)
            .lightPlate(extra = TaskPictureFit.PlateExtraDp.dp),
    )
}
