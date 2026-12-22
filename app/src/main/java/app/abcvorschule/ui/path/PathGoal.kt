package app.abcvorschule.ui.path

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import app.abcvorschule.ui.theme.TreeCrown
import app.abcvorschule.ui.theme.TreeTrunk

/**
 * Das Ziel am Ende des Pfads: ein kleines Haus, in dem schon Licht brennt. Der Weg führt
 * hinter der letzten Lektion bis vor die Tür — man kommt abends zu Hause an.
 *
 * Reine Landschaft wie die Bäume auf den Hügeln: keine Aufgabe, keine Bewegung, nicht
 * antippbar, für TalkBack unsichtbar. Es steht auf dem Platz, den das nächste Schild
 * hätte ([PathGeometry.points] mit einem Punkt mehr), so schwingt der Weg einfach weiter.
 */
internal object PathGoal {
    /** Platz unter der Türschwelle bis zum Ende des Scroll-Inhalts. */
    const val BottomDp = 56f

    const val WidthDp = 84f
    const val WallDp = 44f
    const val RoofDp = 40f
}

private val GoalWall = Color(0xFF6B4C55)
private val GoalWallShade = Color(0xFF4A3444)
private val GoalRoof = Color(0xFF33243A)
private val GoalLight = Color(0xFFFFD58A)
private val GoalGlow = Color(0xFFFFC878)

/** @param foot Mitte der Türschwelle. */
internal fun DrawScope.drawPathGoal(foot: Offset) {
    val u = 1.dp.toPx()
    val half = PathGoal.WidthDp / 2f * u
    val wallTop = foot.y - PathGoal.WallDp * u
    val roofTop = wallTop - PathGoal.RoofDp * u

    // Derselbe warme Schein wie hinter den Schildern, nur weiter.
    val glowCenter = Offset(foot.x, foot.y - 30f * u)
    val glowRadius = 104f * u
    drawCircle(
        brush = Brush.radialGradient(
            0.2f to GoalGlow.copy(alpha = 0.30f),
            1f to Color.Transparent,
            center = glowCenter,
            radius = glowRadius,
        ),
        radius = glowRadius,
        center = glowCenter,
    )

    // Ein Baum hinter dem Haus, gebaut wie die auf den Hügeln.
    val treeX = foot.x + half + 8f * u
    drawRect(TreeTrunk, topLeft = Offset(treeX - 3f * u, foot.y - 34f * u), size = Size(6f * u, 34f * u))
    drawCircle(TreeCrown, radius = 19f * u, center = Offset(treeX, foot.y - 48f * u))
    drawCircle(TreeCrown, radius = 14f * u, center = Offset(treeX + 11f * u, foot.y - 36f * u))

    // Schornstein vor dem Dach gezeichnet, also dahinter.
    drawRect(GoalWallShade, topLeft = Offset(foot.x + 15f * u, roofTop + 2f * u), size = Size(11f * u, 26f * u))
    val wallHalf = half - 8f * u
    drawRect(
        Brush.verticalGradient(0f to GoalWallShade, 0.5f to GoalWall, startY = wallTop, endY = foot.y),
        topLeft = Offset(foot.x - wallHalf, wallTop),
        size = Size(wallHalf * 2f, foot.y - wallTop),
    )
    drawPath(
        Path().apply {
            moveTo(foot.x - half, wallTop + 3f * u)
            quadraticTo(foot.x - 14f * u, wallTop - 14f * u, foot.x, roofTop)
            quadraticTo(foot.x + 14f * u, wallTop - 14f * u, foot.x + half, wallTop + 3f * u)
            close()
        },
        GoalRoof,
    )

    // Licht: rundes Dachfenster, zwei Fenster, die offene Tür.
    drawCircle(GoalLight, radius = 5f * u, center = Offset(foot.x, wallTop - 11f * u))
    val door = CornerRadius(8f * u)
    drawRoundRect(GoalLight, Offset(foot.x - 9f * u, foot.y - 31f * u), Size(18f * u, 31f * u), door)
    drawRect(GoalLight, Offset(foot.x - 9f * u, foot.y - 10f * u), Size(18f * u, 10f * u))
    listOf(-22f, 22f).forEach { dx ->
        val c = Offset(foot.x + dx * u, foot.y - 24f * u)
        drawRoundRect(GoalLight, c - Offset(6f * u, 7f * u), Size(12f * u, 14f * u), CornerRadius(2f * u))
        drawRect(GoalWallShade, c - Offset(0.75f * u, 7f * u), Size(1.5f * u, 14f * u))
        drawRect(GoalWallShade, c - Offset(6f * u, 0.75f * u), Size(12f * u, 1.5f * u))
    }

    // Der Lichtschein der Tür auf dem Weg.
    drawOval(
        Brush.radialGradient(
            0f to GoalLight.copy(alpha = 0.45f),
            1f to Color.Transparent,
            center = Offset(foot.x, foot.y + 3f * u),
            radius = 28f * u,
        ),
        topLeft = Offset(foot.x - 28f * u, foot.y - 1f * u),
        size = Size(56f * u, 12f * u),
    )
}
