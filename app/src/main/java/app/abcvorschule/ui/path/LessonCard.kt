package app.abcvorschule.ui.path

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.abcvorschule.R
import app.abcvorschule.content.LessonSign
import app.abcvorschule.content.SignBlock
import app.abcvorschule.progress.LessonState
import app.abcvorschule.ui.components.IconRepeat
import app.abcvorschule.ui.components.IconStar
import app.abcvorschule.ui.theme.DuskSkyTop
import app.abcvorschule.ui.theme.SilboEmoji
import app.abcvorschule.ui.theme.SilboFibel
import app.abcvorschule.ui.theme.SkyBlueLight
import app.abcvorschule.ui.theme.StarGold
import app.abcvorschule.ui.theme.WoodDark
import app.abcvorschule.ui.theme.WoodDarkShade
import kotlin.math.PI
import kotlin.math.min

/** Papierton einer Karte, von der Mitte zum Rand. */
internal data class PaperTone(val center: Color, val mid: Color, val edge: Color)

/**
 * Vier Papiertöne, einer je Abschnitt der Fibel (erste Laute, Doppellaute,
 * Wiederholung, Wörter). Kein Code zum Lernen, nur ein Gefühl von „hier hinten sieht es
 * anders aus". Die Lernschrift in [WoodDark] steht auch am dunkelsten Rand über 5,5:1.
 */
internal object LessonCardTones {
    private val tones = listOf(
        PaperTone(Color(0xFFFBECCB), Color(0xFFE9C998), Color(0xFFCFA06B)),
        PaperTone(Color(0xFFFAE3CF), Color(0xFFE7B795), Color(0xFFC98D6D)),
        PaperTone(Color(0xFFE6EBEE), Color(0xFFB9C7D3), Color(0xFF8FA3B5)),
        PaperTone(Color(0xFFEAEFD6), Color(0xFFC2CDA0), Color(0xFF98A878)),
    )

    /** Abschnitt einer Lektion nach ihrer Curriculum-Phase (1…8). */
    fun groupOf(phase: Int): Int = when {
        phase <= 2 -> 0
        phase <= 5 -> 1
        phase <= 7 -> 2
        else -> 3
    }

    fun forGroup(group: Int): PaperTone = tones[group.coerceIn(tones.indices)]
}

/**
 * Der atmende Schein der aktuellen Karte: die eine Ruhe-Bewegung der Startseite, eigene
 * Zahlen nach AbcMotions Regel 3. Sie ersetzt Nebelring, Pfeil und Würfeldrehung.
 */
internal object CardBreath {
    const val PeriodS = 3.6f

    /** 0 … 1 … 0 über eine Periode; beginnt bei 0. */
    fun at(seconds: Float): Float = (1f - kotlin.math.cos(seconds / PeriodS * 2f * PI.toFloat())) / 2f

    fun scale(seconds: Float): Float = 1f + 0.02f * at(seconds)
}

/**
 * Eine Lektion als große Bildkarte: das Anlautbild in einem kleinen Nachtfenster,
 * darunter der Laut. Das Bild ist die Hauptsache, ein Kind ohne Buchstaben sucht „die mit
 * dem Mond".
 *
 * @param current Die Lektion, die jetzt dran ist: warmer, atmender Schein.
 * @param distance Abstand von der Mitte in Karten; erst beim Zeichnen gelesen.
 * @param seconds Uhr des Atmens; erst beim Zeichnen gelesen.
 * @param lift Sprung der Feier, 0 … 1.
 * @param tag Feste Kennung für Tests.
 */
@Composable
internal fun LessonCard(
    sign: LessonSign,
    tag: String,
    tone: PaperTone,
    state: LessonState,
    current: Boolean,
    card: LessonCardLayout.CardSize,
    distance: () -> Float,
    seconds: () -> Float,
    lift: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stateDesc = stringResource(
        when (state) {
            LessonState.Mastered -> R.string.lesson_mastered
            LessonState.InProgress -> R.string.lesson_started
            LessonState.Available -> R.string.lesson_available
        },
    )
    val currentDesc = if (current) ", ${stringResource(R.string.lesson_current)}" else ""
    val spoken = "${stringResource(R.string.path_node)} ${sign.blocks.joinToString(", ") { it.glyph }}, $stateDesc$currentDesc"
    val shape = RoundedCornerShape((26f * card.unit).dp)
    Box(
        modifier
            .width(card.width.dp)
            .height(card.height.dp)
            .graphicsLayer {
                val s = CarouselFocus.scale(distance()) * (if (current) CardBreath.scale(seconds()) else 1f)
                scaleX = s
                scaleY = s
                translationY = -lift() * PathCelebration.SignJumpDp.dp.toPx()
            }
            .drawBehind { if (current) drawHalo(0.6f + 0.4f * CardBreath.at(seconds()), (26f * card.unit).dp.toPx()) },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .shadow(12.dp, shape)
                .clip(shape)
                .clickable(onClick = onClick)
                .semantics { contentDescription = spoken }
                .testTag("path_node_$tag")
                .paper(tone, grains = 260)
                // Eine Karte am Rand liegt im Dunkeln. Als Schleier und nicht als
                // Transparenz, sonst schienen die Laternen durch das Papier.
                .drawWithContent {
                    drawContent()
                    drawRect(DuskSkyTop.copy(alpha = CarouselFocus.shade(distance())))
                },
        ) {
            CardSounds(sign.blocks, card)
        }
        CardBadges(state, sign.review)
    }
}

@Composable
private fun CardSounds(blocks: List<SignBlock>, card: LessonCardLayout.CardSize) {
    val u = card.unit
    val rows = LessonCardLayout.rows(blocks)
    val glyphDp = LessonCardLayout.glyphDp(card, blocks.map { it.glyph })
    Column(
        Modifier
            .fillMaxSize()
            .padding((LessonCardLayout.PaddingDp * u).dp)
            .clearAndSetSemantics {},
        verticalArrangement = Arrangement.spacedBy((LessonCardLayout.GapDp * u).dp),
    ) {
        rows.forEach { row ->
            Row(
                Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy((LessonCardLayout.GapDp * u).dp),
            ) {
                row.forEach { block ->
                    SoundPicture(
                        block = block,
                        width = LessonCardLayout.cellWidth(card, row.size),
                        height = LessonCardLayout.cellHeight(card, rows.size),
                        glyphDp = glyphDp,
                        corner = (18f * u).dp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Bild im Nachtfenster, darunter der Laut auf Papier. Alle Maße in dp. */
@Composable
internal fun SoundPicture(
    block: SignBlock,
    width: Float,
    height: Float,
    glyphDp: Float,
    corner: Dp,
    modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale
    val lineDp = glyphDp * LessonCardLayout.GlyphLine
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .drawBehind { drawNightWindow(CornerRadius(corner.toPx())) },
            contentAlignment = Alignment.Center,
        ) {
            block.emoji?.let {
                Text(
                    text = it,
                    fontFamily = SilboEmoji,
                    fontSize = (min(width, height - lineDp) * 0.72f / fontScale).sp,
                    color = Color.Unspecified,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Box(Modifier.height(lineDp.dp), contentAlignment = Alignment.Center) {
            Text(
                text = block.glyph,
                fontFamily = SilboFibel,
                fontWeight = FontWeight.Bold,
                fontSize = (glyphDp / fontScale).sp,
                lineHeight = (lineDp / fontScale).sp,
                color = WoodDark,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Stern (geschafft) oder halbe Scheibe (angefangen) oben rechts, ↻ für eine
 * Wiederholung oben links. Kein Abzeichen: hier noch nichts getan.
 *
 * „Angefangen" heißt auch: zu Ende gespielt, aber mit „Zeig mir" oder übersprungenen
 * Trainern, also noch nicht alles allein gelöst.
 */
@Composable
private fun CardBadges(state: LessonState, review: Boolean) {
    Box(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        val right = Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-12).dp).size(BadgeSize)
        when (state) {
            LessonState.Mastered -> Badge(StarGold, right) {
                IconStar(tint = StarGold, outline = StarGold, size = 26.dp)
            }
            // Himmelblau = Fortschritt (§10), hell, weil es auf dunklem Holz sitzt. Der
            // Rand hält die halbe Scheibe davon ab, wie ein Mond auszusehen.
            LessonState.InProgress -> Badge(SkyBlueLight, right) {
                Canvas(Modifier.size(24.dp)) {
                    drawArc(SkyBlueLight, startAngle = -90f, sweepAngle = 180f, useCenter = true)
                }
            }
            LessonState.Available -> Unit
        }
        if (review) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-8).dp, y = (-12).dp)
                    .size(BadgeSize)
                    .background(SkyBlueLight, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                IconRepeat(tint = WoodDark, size = 30.dp)
            }
        }
    }
}

@Composable
private fun Badge(rim: Color, modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .background(WoodDarkShade, CircleShape)
            .border(2.dp, rim, CircleShape),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Mattes Papier, von innen warm beleuchtet, mit feinem Korn. Fest verteilt, damit nichts flimmert. */
internal fun Modifier.paper(tone: PaperTone, grains: Int): Modifier = drawWithCache {
    val brush = Brush.radialGradient(
        0f to tone.center,
        0.72f to tone.mid,
        1f to tone.edge,
        center = Offset(size.width * 0.5f, size.height * 0.4f),
        radius = size.maxDimension * 0.78f,
    )
    val rnd = java.util.Random(7)
    val dots = List(grains) {
        Triple(Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height), 0.4f + rnd.nextFloat() * 0.9f, rnd.nextFloat())
    }
    onDrawBehind {
        drawRect(brush)
        dots.forEach { (at, radius, strength) ->
            drawCircle(PaperGrain.copy(alpha = 0.05f + 0.13f * strength), radius.dp.toPx(), at)
        }
    }
}

/** Das Bild steht im Abendhimmel: so leuchten Mond und Sonne wie die Laternen draußen. */
private fun DrawScope.drawNightWindow(corner: CornerRadius) {
    drawRoundRect(
        Brush.radialGradient(
            0f to Color(0xFFE0A679),
            0.38f to Color(0xFFB87775),
            0.74f to Color(0xFF74486F),
            1f to Color(0xFF46315F),
            center = center,
            radius = size.maxDimension * 0.72f,
        ),
        cornerRadius = corner,
    )
    drawRoundRect(
        Color.Black.copy(alpha = 0.22f),
        cornerRadius = corner,
        style = Stroke(1.5.dp.toPx()),
    )
}

/** Laternenlicht hinter der aktuellen Karte: übereinander gelegte Säume in Kartenform. */
private fun DrawScope.drawHalo(strength: Float, corner: Float) {
    repeat(HaloSteps) { i ->
        val grow = HaloReach.toPx() * (i + 1) / HaloSteps
        // Nach außen immer dünner, sonst endet der Schein an einer sichtbaren Kante.
        val inner = 1f - i.toFloat() / HaloSteps
        drawRoundRect(
            CardGlow.copy(alpha = 0.09f * strength * inner * inner),
            topLeft = Offset(-grow, -grow),
            size = Size(size.width + 2 * grow, size.height + 2 * grow),
            cornerRadius = CornerRadius(corner + grow),
        )
    }
}

private const val HaloSteps = 20
private val HaloReach = 52.dp
private val BadgeSize = 44.dp
private val CardGlow = Color(0xFFFFBE64)
private val PaperGrain = Color(0xFF4D331A)
