package app.abcvorschule.ui.path

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.abcvorschule.progress.LessonState
import app.abcvorschule.ui.theme.Cream
import kotlin.math.floor

/** Wo die Lichter der Kette hängen. Reine Mathematik, ohne Compose. */
internal object LessonChainLayout {
    /** Zusätzlicher Abstand zwischen zwei Abschnitten, in Lichtabständen. */
    private const val GroupGap = 0.55f

    /**
     * Platz jedes Lichts als Anteil 0…1 der Kettenlänge, von links nach rechts.
     *
     * @param groups Abschnitt jeder Lektion ([LessonCardTones.groupOf]).
     */
    fun fractions(groups: List<Int>): List<Float> {
        if (groups.size <= 1) return groups.map { 0f }
        var x = 0f
        val raw = groups.mapIndexed { i, group ->
            if (i > 0) x += if (group == groups[i - 1]) 1f else 1f + GroupGap
            x
        }
        return raw.map { it / raw.last() }
    }

    /** Platz des „hier bist du"-Rings; [page] ist gebrochen, solange das Kind wischt. */
    fun at(fractions: List<Float>, page: Float): Float {
        if (fractions.isEmpty()) return 0f
        val p = page.coerceIn(0f, fractions.lastIndex.toFloat())
        val i = floor(p).toInt()
        val next = fractions.getOrElse(i + 1) { fractions[i] }
        return fractions[i] + (next - fractions[i]) * (p - i)
    }
}

/**
 * Die Lichterkette unter den Karten: ein Licht pro Lektion, am Ende das Haus. Sie zeigt,
 * wie weit der Weg schon ist und wo die Karte in der Mitte liegt. Nur Anzeige: 34
 * Lichter auf einer Bildschirmbreite trifft kein Kinderfinger. Für TalkBack unsichtbar,
 * die Karten sagen dasselbe.
 *
 * @param page Seite des Karussells samt Bruchteil, erst beim Zeichnen gelesen.
 */
@Composable
internal fun LessonChain(
    groups: List<Int>,
    states: List<LessonState>,
    page: () -> Float,
    modifier: Modifier = Modifier,
) {
    val fractions = remember(groups) { LessonChainLayout.fractions(groups) }
    Canvas(modifier) {
        val u = 1.dp.toPx()
        val y = size.height * 0.6f
        val left = 9f * u
        val length = size.width - left - HouseRoomDp * u
        fractions.forEachIndexed { i, f ->
            val center = Offset(left + f * length, y)
            when (states.getOrElse(i) { LessonState.Available }) {
                LessonState.Mastered -> {
                    drawCircle(LightOn.copy(alpha = 0.28f), radius = 6f * u, center = center)
                    drawCircle(LightOn, radius = 3.4f * u, center = center)
                }
                LessonState.InProgress -> drawCircle(LightOn.copy(alpha = 0.7f), radius = 2.8f * u, center = center)
                LessonState.Available -> drawCircle(Cream.copy(alpha = 0.42f), radius = 2.6f * u, center = center)
            }
        }
        drawCircle(
            color = RingLight,
            radius = 8f * u,
            center = Offset(left + LessonChainLayout.at(fractions, page()) * length, y),
            style = Stroke(2.5f * u),
        )
        drawHouse(foot = Offset(size.width - 17f * u, y + 9f * u))
    }
}

/** Das Ziel am Ende der Fibel: ein kleines Haus, in dem schon Licht brennt. */
private fun DrawScope.drawHouse(foot: Offset) {
    val u = 0.72f * 1.dp.toPx()
    drawCircle(
        Brush.radialGradient(
            0f to LightOn.copy(alpha = 0.35f),
            1f to Color.Transparent,
            center = foot - Offset(0f, 14f * u),
            radius = 38f * u,
        ),
        radius = 38f * u,
        center = foot - Offset(0f, 14f * u),
    )
    drawRect(HouseWall, foot + Offset(-17f * u, -24f * u), Size(34f * u, 24f * u))
    drawPath(
        Path().apply {
            moveTo(foot.x - 23f * u, foot.y - 22f * u)
            quadraticTo(foot.x - 8f * u, foot.y - 32f * u, foot.x, foot.y - 46f * u)
            quadraticTo(foot.x + 8f * u, foot.y - 32f * u, foot.x + 23f * u, foot.y - 22f * u)
            close()
        },
        HouseRoof,
    )
    drawRoundRect(HouseLight, foot + Offset(-5f * u, -16f * u), Size(10f * u, 16f * u), CornerRadius(5f * u))
    drawRect(HouseLight, foot + Offset(-14f * u, -17f * u), Size(6f * u, 7f * u))
    drawRect(HouseLight, foot + Offset(8f * u, -17f * u), Size(6f * u, 7f * u))
}

/** Platz rechts der Kette für das Haus. */
private const val HouseRoomDp = 48f

private val LightOn = Color(0xFFFFD27A)
private val RingLight = Color(0xFFFFF3C4)
private val HouseWall = Color(0xFF6B4C55)
private val HouseRoof = Color(0xFF33243A)
private val HouseLight = Color(0xFFFFD58A)
