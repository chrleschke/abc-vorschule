package app.abcvorschule.ui.exercise

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path

/** Ein Hauch Überlappung, sonst schimmert zwischen zwei Flächen die Welt durch. */
internal const val SeamOverlapPx = 1f

/** Ein Stück der verschmelzenden Fläche ([WordMergeMorph]), links und rechts verschieden gerundet. */
internal fun mergedPlatePath(
    left: Float,
    right: Float,
    height: Float,
    inset: Float,
    leftRadius: Float,
    rightRadius: Float,
): Path = Path().apply {
    val l = CornerRadius((leftRadius - inset).coerceAtLeast(0f))
    val r = CornerRadius((rightRadius - inset).coerceAtLeast(0f))
    addRoundRect(
        RoundRect(
            left = left + inset,
            top = inset,
            right = right - inset,
            bottom = height - inset,
            topLeftCornerRadius = l,
            topRightCornerRadius = r,
            bottomRightCornerRadius = r,
            bottomLeftCornerRadius = l,
        ),
    )
}
