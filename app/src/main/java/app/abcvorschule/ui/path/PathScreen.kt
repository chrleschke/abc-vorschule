package app.abcvorschule.ui.path

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.abcvorschule.R
import app.abcvorschule.content.Lesson
import app.abcvorschule.content.LessonSign
import app.abcvorschule.progress.LessonGating
import app.abcvorschule.progress.LessonState
import app.abcvorschule.ui.components.IconGrid
import app.abcvorschule.ui.shell.AbcTopBar
import app.abcvorschule.ui.shell.ParentGateButton
import app.abcvorschule.ui.shell.TopBarExtraTop
import app.abcvorschule.ui.shell.TopBarFloatingActionSize
import app.abcvorschule.ui.shell.TopBarFloatingActionTop
import app.abcvorschule.ui.shell.TopBarHeight
import app.abcvorschule.ui.theme.AbcDimens
import app.abcvorschule.ui.theme.AbcMotion
import app.abcvorschule.ui.theme.StarGold
import app.abcvorschule.ui.world.LocalChromeColors
import app.abcvorschule.ui.world.NightChrome
import app.abcvorschule.ui.world.rememberReduceMotion
import app.abcvorschule.ui.world.rememberWorldSeconds
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Die Startseite: ein Karussell aus großen Bildkarten in Fibel-Reihenfolge vor der
 * Abendlandschaft ([PathBackground]) mit ihren Himmelslaternen. Bis Dezember 2026 war es
 * ein Schlangenweg aus Klötzen; Kinder hielten ihn für ein Spiel, das sie nicht
 * verstanden, statt für eine Auswahl.
 *
 * Die Karte in der Mitte öffnet sich auf einen Tipp, eine Karte am Rand holt der Tipp
 * erst in die Mitte.
 *
 * @param advanceFromLessonId Die Lektion, aus der das Kind gerade kommt; ihre Karte steht
 * beim Öffnen vorn. [onAdvanceAnimated] gibt die Angabe zurück, damit sie einmal wirkt.
 * @param advanceFinished Ob sie zu Ende gespielt wurde. Dann feiert ihre Karte, und das
 * Karussell wandert danach zur nächsten.
 */
@Composable
fun PathScreen(
    lessons: List<Lesson>,
    states: Map<String, LessonState>,
    signsByLessonId: Map<String, LessonSign>,
    highlightedLessonId: String?,
    advanceFromLessonId: String?,
    advanceFinished: Boolean,
    points: Int,
    /**
     * Alles geschafft ([LessonGating.allFinished]): [highlightedLessonId] ist dann nur
     * noch der Ort, an dem das Karussell steht, und keine Karte leuchtet als nächste.
     */
    allFinished: Boolean = false,
    onOpenLesson: (String) -> Unit,
    onAdvanceAnimated: () -> Unit,
    onParentGateUnlocked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lanternLoops = remember { LanternLoops() }
    val scope = rememberCoroutineScope()
    var indexOpen by rememberSaveable { mutableStateOf(false) }

    // Einmal beim Öffnen festgehalten: die Angaben werden gelöscht, sobald sie wirken.
    val startPage = remember { CarouselFocus.startPage(lessons, advanceFromLessonId, highlightedLessonId) }
    val celebratePage = remember { startPage.takeIf { advanceFinished && advanceFromLessonId != null } }
    val pagerState = rememberPagerState(initialPage = startPage) { lessons.size }
    val still = rememberReduceMotion()
    val seconds = rememberWorldSeconds(still)
    val celebration = remember { Animatable(0f) }

    LaunchedEffect(Unit) { if (advanceFromLessonId != null) onAdvanceAnimated() }
    LaunchedEffect(Unit) {
        if (celebratePage == null || still) return@LaunchedEffect
        delay(PathCelebration.DelayMillis)
        celebration.animateTo(1f, tween(PathCelebration.DurationMillis, easing = LinearEasing))
    }
    val untouched = remember { lessons.isNotEmpty() && startPage == 0 && states.values.all { it == LessonState.Available } }
    CarouselEntry(
        pagerState = pagerState,
        target = remember {
            CarouselFocus.advanceTarget(
                startPage = startPage,
                headIndex = CarouselFocus.indexOf(lessons, highlightedLessonId),
                finished = celebratePage != null,
                allFinished = allFinished,
            )
        },
        tease = untouched && !still,
        still = still,
    )
    BackHandler(enabled = indexOpen) { indexOpen = false }

    Box(
        modifier
            .fillMaxSize()
            // Laternen antippen: sie liegen hinter dem Karussell, also hört der
            // Eltern-Knoten mit (Final-Pass). Ein Tipp, den eine Karte schon verbraucht
            // hat, und jedes Wischen zählen nicht.
            .pointerInput(lanternLoops) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                    var moved = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                        if (!change.pressed) {
                            if (!moved && !change.isConsumed) {
                                lanternLoops.tap(
                                    at = change.position,
                                    size = Size(size.width.toFloat(), size.height.toFloat()),
                                    minRadiusPx = LanternTouchRadius.toPx(),
                                )
                            }
                            break
                        }
                    }
                }
            },
    ) {
        PathBackground(loops = lanternLoops)

        val behindIndex = if (indexOpen) Modifier.clearAndSetSemantics {} else Modifier
        Column(
            Modifier
                .fillMaxSize()
                .then(behindIndex)
                .padding(
                    // Derselbe Inset wie in AbcTopBar: im Vollbild ist der Status-Bar-Inset
                    // null, ein Display-Ausschnitt nicht.
                    top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + TopBarExtraTop + TopBarHeight,
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                ),
        ) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val card = LessonCardLayout.card(maxWidth.value, maxHeight.value)
                HorizontalPager(
                    state = pagerState,
                    pageSize = PageSize.Fixed(card.width.dp),
                    contentPadding = PaddingValues(horizontal = (maxWidth - card.width.dp) / 2),
                    pageSpacing = CardSpacing,
                    beyondViewportPageCount = 1,
                    key = { lessons[it].id },
                    // Ein kräftiger Wisch darf ein paar Karten weit tragen: es sind 34.
                    flingBehavior = PagerDefaults.flingBehavior(pagerState, PagerSnapDistance.atMost(MaxFlingCards)),
                    // Sonst fängt die Zurück-Geste den Wisch am Bildschirmrand ab und
                    // schließt die App.
                    modifier = Modifier.fillMaxSize().systemGestureExclusion().testTag("lesson_carousel"),
                ) { page ->
                    val lesson = lessons[page]
                    val celebrates = page == celebratePage
                    LessonCard(
                        sign = signsByLessonId[lesson.id] ?: LessonSign(blocks = emptyList(), review = false),
                        tag = lesson.nodeLabel,
                        tone = LessonCardTones.forGroup(LessonCardTones.groupOf(lesson.phase)),
                        state = states[lesson.id] ?: LessonState.Available,
                        current = lesson.id == highlightedLessonId && !allFinished,
                        card = card,
                        distance = { pagerState.position() - page },
                        seconds = { seconds.value },
                        lift = { if (celebrates) PathCelebration.signLift(celebration.value) else 0f },
                        onClick = {
                            if (abs(pagerState.position() - page) < CenteredWithin) {
                                onOpenLesson(lesson.id)
                            } else {
                                scope.launch { pagerState.moveTo(page, still) }
                            }
                        },
                        // Die Sterne der Feier kommen hinter ihrer Karte hervor und fliegen
                        // über die Nachbarkarten.
                        modifier = Modifier
                            .zIndex(if (celebrates) 1f else 0f)
                            .drawWithContent {
                                if (celebrates) drawCelebration(center, celebration.value)
                                drawContent()
                            },
                    )
                }
            }
            LessonChain(
                groups = remember(lessons) { lessons.map { LessonCardTones.groupOf(it.phase) } },
                states = lessons.map { states[it.id] ?: LessonState.Available },
                page = { pagerState.position() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(ChainHeight),
            )
            Spacer(Modifier.height(ChainBottom))
        }

        if (indexOpen) {
            LetterIndexOverlay(
                entries = remember(lessons, signsByLessonId) { LetterIndex.entries(lessons, signsByLessonId) },
                onPick = { page ->
                    indexOpen = false
                    scope.launch { pagerState.scrollToPage(page) }
                },
                onDismiss = { indexOpen = false },
                contentTop = TopBarExtraTop + TopBarHeight,
            )
        }

        // Der Abendhimmel ist dunkel: Stern und Zahl stehen hell auf ihm, wie in den
        // Nachtwelten der Trainer (NightChrome). Gold braucht dort keine Kontur.
        CompositionLocalProvider(LocalChromeColors provides NightChrome) {
            AbcTopBar(
                points = points,
                starOutline = StarGold,
                modifier = Modifier.align(Alignment.TopStart),
            )
        }

        // Schweben über der Kopfzeile statt in ihr, auf der Mittelachse der Titelzeile und
        // am selben Inset wie die Leiste (safeDrawing, nicht statusBars).
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                )
                .padding(top = TopBarFloatingActionTop, end = AbcDimens.screenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LetterIndexButton(open = indexOpen, onClick = { indexOpen = !indexOpen })
            ParentGateButton(onUnlocked = onParentGateUnlocked)
        }
    }
}

/** Öffnet die Anlauttabelle und schließt sie an derselben Stelle wieder. */
@Composable
private fun LetterIndexButton(open: Boolean, onClick: () -> Unit) {
    val label = stringResource(if (open) R.string.letter_index_close else R.string.letter_index_open)
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = CircleShape,
        shadowElevation = 4.dp,
        modifier = Modifier
            .size(TopBarFloatingActionSize)
            .semantics { contentDescription = label }
            .testTag("letter_index_button"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (open) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
            } else {
                IconGrid(tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/**
 * Was das Karussell nach dem Öffnen von selbst tut: nach einer beendeten Lektion zur
 * nächsten wandern ([target]), beim allerersten Start einmal kurz zur Seite zupfen
 * ([tease]), damit man sieht, dass dort noch mehr liegt. Sobald das Kind selbst wischt
 * oder eine Karte antippt, hört beides auf.
 */
@Composable
private fun CarouselEntry(pagerState: PagerState, target: Int?, tease: Boolean, still: Boolean) {
    val density = LocalDensity.current
    LaunchedEffect(Unit) {
        val own = launch {
            if (target != null) {
                delay(CarouselFocus.AdvanceDelayMillis)
                if (!pagerState.isScrollInProgress) pagerState.moveTo(target, still)
            } else if (tease) {
                delay(TeaseDelayMillis)
                if (pagerState.isScrollInProgress || pagerState.currentPage != 0) return@launch
                val step = with(density) { TeaseDistance.toPx() }
                val spec = tween<Float>(AbcMotion.CelebrateMs, easing = AbcMotion.Enter)
                pagerState.animateScrollBy(step, spec)
                delay(TeaseHoldMillis)
                pagerState.animateScrollBy(-step, spec)
            }
        }
        pagerState.interactionSource.interactions.first { it is DragInteraction.Start }
        own.cancel()
    }
}

private suspend fun PagerState.moveTo(page: Int, still: Boolean) {
    if (still) {
        scrollToPage(page)
    } else {
        animateScrollToPage(page, animationSpec = tween(AbcMotion.CelebrateMs, easing = AbcMotion.Enter))
    }
}

/** Seite samt Bruchteil. */
private fun PagerState.position(): Float = currentPage + currentPageOffsetFraction

/** Trefferradius für ferne, kleine Laternen: ein Kinderfinger trifft keine 12dp. */
private val LanternTouchRadius = 28.dp

private val CardSpacing = 16.dp
private val ChainHeight = 44.dp
private val ChainBottom = 28.dp
private const val MaxFlingCards = 3

/** So nah an der Mitte gilt eine Karte als vorn, auch wenn sie noch ausrollt. */
private const val CenteredWithin = 0.35f

private const val TeaseDelayMillis = 1200L
private const val TeaseHoldMillis = 300L
private val TeaseDistance = 64.dp
