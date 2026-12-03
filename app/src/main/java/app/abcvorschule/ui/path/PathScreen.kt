package app.abcvorschule.ui.path

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.abcvorschule.content.Lesson
import app.abcvorschule.content.LessonSign
import app.abcvorschule.progress.LessonGating
import app.abcvorschule.progress.LessonState
import app.abcvorschule.ui.shell.AbcTopBar
import app.abcvorschule.ui.shell.ParentGateButton
import app.abcvorschule.ui.shell.TopBarExtraTop
import app.abcvorschule.ui.shell.TopBarFloatingActionTop
import app.abcvorschule.ui.shell.TopBarHeight
import app.abcvorschule.ui.theme.AbcDimens
import app.abcvorschule.ui.theme.Cream
import app.abcvorschule.ui.theme.StarGold
import app.abcvorschule.ui.world.LocalChromeColors
import app.abcvorschule.ui.world.NightChrome
import app.abcvorschule.ui.world.rememberReduceMotion
import app.abcvorschule.ui.world.rememberWorldSeconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/**
 * Fibel path: the app's start screen. A dotted trail winds through a dusk
 * landscape (lantern sky, see [PathBackground]) from signpost to signpost. Node labels stay minimal (a letter, a
 * syllable, a grapheme) — never an instruction the child would have to read.
 *
 * @param advanceFromLessonId The lesson the child just came back from. When the
 * highlight has moved on since, the fog ring starts there and moves over (fades out
 * at the old sign, grows in at the new one, while the trail between them warms up)
 * instead of appearing on the new sign out of nowhere — that is what makes "I
 * finished this one, that one is next" readable without a word of text.
 * [onAdvanceAnimated] hands the flag back so the move plays once and not again on
 * the next recomposition.
 *
 * @param advanceFinished Whether that lesson was played to the end (back via the end
 * screen) rather than left midway. Then the old sign celebrates first — it jumps and
 * throws a ring of stars — and only after that does the arrow hop on to the next sign.
 */
@Composable
fun PathScreen(
    lessons: List<Lesson>,
    states: Map<String, LessonState>,
    unlockAllLessons: Boolean,
    signsByLessonId: Map<String, LessonSign>,
    highlightedLessonId: String?,
    advanceFromLessonId: String?,
    advanceFinished: Boolean,
    points: Int,
    /**
     * Alles geschafft ([LessonGating.allFinished]): [highlightedLessonId] ist dann nur
     * noch der Ort, an dem der Pfad steht (letztes Schild), keine Aufforderung — Pfeil
     * und Nebelring bleiben aus.
     */
    allFinished: Boolean = false,
    onOpenLesson: (String) -> Unit,
    onLockedTap: () -> Unit,
    onAdvanceAnimated: () -> Unit,
    onParentGateUnlocked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val lanternLoops = remember { LanternLoops() }

    Box(
        modifier
            .fillMaxSize()
            // Laternen antippen: sie liegen hinter dem Scroll-Bereich, also hört der
            // Eltern-Knoten mit (Final-Pass). Ein Tipp, den ein Schild schon verbraucht
            // hat, und jedes Ziehen (Scrollen) zählen nicht.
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
        PathBackground(
            scrollOffset = { scrollState.value },
            maxScroll = { scrollState.maxValue },
            loops = lanternLoops,
        )

        val density = LocalDensity.current
        val safeDrawingTop = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        val navigationBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        // Die Schilder laufen unter der durchsichtigen Kopfzeile durch und werden
        // erst an der physischen Bildschirmkante beschnitten — deshalb füllt der
        // Scroll-Bereich den ganzen Screen, statt unter der Leiste anzufangen.
        // Stand er in einer Column unter ihr, schnitt seine Oberkante die Schilder
        // mitten im Bild ab, an einer Linie, die der Hintergrund nicht erklärt.
        // Den Platz, den die Leiste einnimmt, hält der Inhalt selbst frei — und zwar
        // genau den, den sie wirklich einnimmt: `safeDrawing` (nicht `statusBars`)
        // plus die feste Handbreit über der Titelzeile plus die Leistenhöhe. Die
        // Leiste rechnet in AbcTopBar mit demselben Inset, und im Sticky-Immersive-
        // Vollbild ist der Status-Bar-Inset null, während der Display-Ausschnitt
        // bleibt. Mit `statusBars` fehlte hier deshalb immer mindestens die
        // Handbreit, und der damalige „Du bist hier"-Pin über dem ersten Schild
        // rutschte ins Leistenband.
        //
        val contentTop = safeDrawingTop + TopBarExtraTop + TopBarHeight
        val contentTopPx = with(density) { contentTop.toPx() }
        val spacingPx = with(density) { PathGeometry.DefaultSpacing.dp.toPx() }
        val marginPx = with(density) { PathGeometry.DefaultMargin.dp.toPx() }
        val horizontalMarginPx = with(density) { PathGeometry.DefaultHorizontalMargin.dp.toPx() }
        val dotSpacingPx = with(density) { PathTrail.DefaultDotSpacing.dp.toPx() }
        val dotRadiusPx = with(density) { PathTrail.DefaultDotRadius.dp.toPx() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .testTag("path_scroll"),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(contentTop))
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(
                            with(density) {
                                PathGeometry.contentHeight(lessons.size, spacingPx, marginPx).toDp()
                            },
                        ),
                ) {
                    val widthPx = with(density) { maxWidth.toPx() }
                    // PathGeometry.points and PathTrail.polyline are pure-math but not
                    // cheap (a 26-node path yields a 601-point polyline; the pack holds 34 lessons today), so both are
                    // memoized on exactly the primitives they depend on — recomputing
                    // them on every recomposition (e.g. one triggered by an unrelated
                    // state change elsewhere on screen) would be pointless churn.
                    val nodePoints = remember(lessons.size, widthPx, spacingPx, marginPx, horizontalMarginPx) {
                        PathGeometry.points(lessons.size, widthPx, spacingPx, marginPx, horizontalMarginPx)
                    }
                    // PathTrail.dots() maps each dot onto the node chain by dividing
                    // its polyline sample index by samplesPerSegment, which is only
                    // correct if polyline() and dots() were built with the SAME one.
                    // Neither call below passes one, so both fall back to
                    // PathTrail.SamplesPerSegment — do not give one of them a custom
                    // value without giving the other the matching one, or the
                    // warm/cold boundary silently drifts off the actual node.
                    // nodePoints is a key of its own, not just the primitives it was
                    // built from: this remember consumes the list, and the day either
                    // key set gains or loses an entry the two stop lining up and this
                    // one silently serves a stale polyline. A few dozen equals() beat
                    // rebuilding a spline of several hundred points.
                    val dots = remember(
                        nodePoints,
                        lessons.size,
                        widthPx,
                        spacingPx,
                        marginPx,
                        horizontalMarginPx,
                    ) {
                        PathTrail.dots(
                            polyline = PathTrail.polyline(nodePoints),
                            spacing = dotSpacingPx,
                            radius = dotRadiusPx,
                        )
                    }

                    val headIndex = PathFocus.headIndex(lessons, states, highlightedLessonId)
                    // Starts on the sign the child came back from, so the very first
                    // frame after a finished lesson still shows the old position; the
                    // effect below then walks it to the new one. A from-lesson AHEAD
                    // of the head (free-order detour) starts on the head instead —
                    // see PathFocus.markerStartIndex — so the marker never hops
                    // backwards. Deliberately key-less remember: leaving the path
                    // disposes this composable, so the flag from the session state is
                    // the only thing that can carry "where we came from" across that
                    // gap.
                    val markerStartIndex = remember {
                        PathFocus.markerStartIndex(
                            fromIndex = PathFocus.indexOf(lessons, advanceFromLessonId),
                            headIndex = headIndex,
                        ).coerceAtLeast(0)
                    }
                    val markerIndex = remember { Animatable(markerStartIndex.toFloat()) }
                    // Captured once, like markerStartIndex: the flags are cleared as soon
                    // as the path has picked them up.
                    val celebrateIndex = remember {
                        if (advanceFinished) PathFocus.indexOf(lessons, advanceFromLessonId) ?: -1 else -1
                    }
                    val hopDelayMillis = remember { PathFocus.hopStartDelayMillis(finished = celebrateIndex >= 0) }

                    // Der Nebelring unter dem aktuellen Schild ersetzt die Stecknadel. Eine
                    // Uhr für alle Ringe und den Pfeil; gelesen wird sie nur in der Zeichenphase.
                    val ringStill = rememberReduceMotion()
                    val ringSeconds = rememberWorldSeconds(ringStill)
                    // Where on the clock the arrow last touched down, so its bounce starts
                    // from the ground after a hop instead of mid-air.
                    var bounceOrigin by remember { mutableFloatStateOf(0f) }
                    val celebration = remember { Animatable(0f) }
                    LaunchedEffect(Unit) {
                        if (celebrateIndex < 0 || ringStill) return@LaunchedEffect
                        delay(PathCelebration.DelayMillis)
                        celebration.animateTo(
                            1f,
                            tween(durationMillis = PathCelebration.DurationMillis, easing = LinearEasing),
                        )
                    }
                    // The sign the ring leaves while markerIndex walks to the head.
                    var ringFrom by remember { mutableIntStateOf(markerStartIndex) }
                    LaunchedEffect(headIndex) {
                        if (headIndex < 0) return@LaunchedEffect
                        val target = headIndex.toFloat()
                        if (markerIndex.value == target) return@LaunchedEffect
                        // Zu weit für einen Hüpfer (PathFocus.MaxHopNodes): direkt hinstellen.
                        if (!PathFocus.hops(markerIndex.value, headIndex)) {
                            ringFrom = headIndex
                            markerIndex.snapTo(target)
                            bounceOrigin = ringSeconds.value
                            return@LaunchedEffect
                        }
                        ringFrom = markerIndex.value.roundToInt()
                        delay(hopDelayMillis)
                        markerIndex.animateTo(
                            targetValue = target,
                            animationSpec = tween(
                                durationMillis = PathFocus.hopMillis(markerIndex.value, target),
                                easing = FastOutSlowInEasing,
                            ),
                        )
                        bounceOrigin = ringSeconds.value
                    }
                    // Consumed as soon as the marker has taken its start position: the
                    // hop above is driven by the Animatable from here on, so clearing
                    // the flag cannot cut it short — and a recomposition (or a return
                    // to the path later on) must not replay it.
                    LaunchedEffect(Unit) {
                        if (advanceFromLessonId != null) onAdvanceAnimated()
                    }
                    val blockCounts = remember(lessons, signsByLessonId) {
                        lessons.map { signsByLessonId[it.id]?.blocks?.size ?: 0 }
                    }
                    AutoScrollToHead(scrollState, nodePoints, contentTopPx, headIndex, markerStartIndex, blockCounts, hopDelayMillis)

                    // Walked footprints are warm gold and nearly opaque, the ones
                    // still ahead are a faint warm grey — on a light landscape the
                    // "already done" half has to be the *stronger* mark, where over
                    // the night sky it was the brighter one. Both are decoration:
                    // what the trail says is said again by the signs it connects.
                    Canvas(Modifier.fillMaxSize()) {
                        // Read inside the draw lambda, so a hop frame repaints the
                        // dots without recomposing the path.
                        val head = markerIndex.value
                        dots.forEach { dot ->
                            drawCircle(
                                color = if (dot.nodeProgress <= head) {
                                    StarGold.copy(alpha = 0.8f)
                                } else {
                                    // Noch nicht gegangen: helle Punkte auf dem
                                    // Abendhimmel, leise, aber sichtbar.
                                    Cream.copy(alpha = 0.32f)
                                },
                                radius = dot.radius,
                                center = Offset(dot.x, dot.y),
                            )
                        }
                    }

                    val canTurn = remember(lessons, states, signsByLessonId) {
                        lessons.map { lesson ->
                            signsByLessonId[lesson.id]?.let { sign ->
                                signCanTurn(states[lesson.id] ?: LessonState.Locked, sign)
                            } ?: false
                        }
                    }
                    // Derived, so scrolling recomposes the signs only when the turn
                    // actually passes to another one.
                    val turningIndex by remember(nodePoints, canTurn, contentTopPx) {
                        derivedStateOf {
                            PathFocus.turningIndex(
                                nodeYs = nodePoints.map { it.y + contentTopPx },
                                eligible = canTurn,
                                scroll = scrollState.value,
                                viewportHeight = scrollState.viewportSize,
                            )
                        }
                    }
                    // The first sign in focus waits for the child to find the fog ring;
                    // after that, a sign scrolled into focus turns sooner.
                    var entryTurnDone by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        delay(SignTurnChoreo.FirstDelayMs)
                        entryTurnDone = true
                    }

                    PathSigns(
                        lessons = lessons,
                        states = states,
                        unlockAllLessons = unlockAllLessons,
                        signsByLessonId = signsByLessonId,
                        // „Aktuell" gibt es nicht mehr, wenn alles geschafft ist.
                        highlightedLessonId = highlightedLessonId.takeUnless { allFinished },
                        turningIndex = turningIndex,
                        turnDelayMs = if (entryTurnDone) SignTurnChoreo.FocusDelayMs else SignTurnChoreo.FirstDelayMs,
                        points = nodePoints,
                        onOpenLesson = onOpenLesson,
                        onLockedTap = onLockedTap,
                        lift = { index -> if (index == celebrateIndex) PathCelebration.signLift(celebration.value) else 0f },
                        ringFor = { index ->
                            if (allFinished || headIndex < 0 || (index != headIndex && index != ringFrom)) {
                                null
                            } else {
                                FogRing(
                                    seconds = { ringSeconds.value },
                                    presence = { FogRingTransfer.presence(index, markerIndex.value, ringFrom, headIndex) },
                                    grows = index == headIndex,
                                    still = ringStill,
                                )
                            }
                        },
                    )

                    if (celebrateIndex >= 0) {
                        val center = nodePoints.getOrNull(celebrateIndex)?.let { node ->
                            val tower = with(density) { PathSignDimens.height(blockCounts[celebrateIndex]).toPx() }
                            Offset(node.x, node.y - tower / 2f)
                        }
                        if (center != null) {
                            Canvas(Modifier.fillMaxSize()) {
                                drawCelebration(center, celebration.value)
                            }
                        }
                    }

                    if (headIndex >= 0 && !allFinished) {
                        val arrowTips = remember(nodePoints, blockCounts, density) {
                            with(density) {
                                val above = PathSignDimens.Headroom.toPx() + PathArrowMotion.GapDp.dp.toPx()
                                nodePoints.mapIndexed { i, node ->
                                    Offset(node.x, node.y - PathSignDimens.height(blockCounts[i]).toPx() - above)
                                }
                            }
                        }
                        val arcPx = with(density) { PathArrowMotion.HopArcDp.dp.toPx() }
                        val headLesson = lessons[headIndex]
                        val headPlayable = LessonGating.isPlayable(
                            states[headLesson.id] ?: LessonState.Locked,
                            unlockAllLessons,
                        )
                        // Still in the air while waiting for, or doing, the hop.
                        val grounded = { !markerIndex.isRunning && markerIndex.value == headIndex.toFloat() }
                        PathArrow(
                            tip = { PathArrowMotion.tip(markerIndex.value, arrowTips, arcPx) },
                            lift = {
                                if (ringStill || !grounded()) 0f else PathArrowMotion.bounce(ringSeconds.value - bounceOrigin)
                            },
                            squash = {
                                if (ringStill || !grounded()) 0f else PathArrowMotion.squash(ringSeconds.value - bounceOrigin)
                            },
                            onClick = { if (headPlayable) onOpenLesson(headLesson.id) else onLockedTap() },
                        )
                    }
                }
                // Das letzte Schild muss sich über die Nav-Bar schieben lassen;
                // die Landschaft läuft darunter weiter durch.
                Spacer(Modifier.height(navigationBarBottom))
            }
        }

        // Über dem Scroll-Inhalt, nicht darüber gestapelt: die Leiste ist
        // durchsichtig, die Schilder wandern unter ihr hindurch.
        // Der Abendhimmel ist dunkel: Stern und Zahl stehen hell auf ihm, wie in
        // den Nachtwelten der Trainer (NightChrome). Gold braucht dort keine Kontur.
        CompositionLocalProvider(LocalChromeColors provides NightChrome) {
            AbcTopBar(
                points = points,
                starOutline = StarGold,
                modifier = Modifier.align(Alignment.TopStart),
            )
        }

        // Schwebt über der Kopfzeile statt in ihr: die drei Punkte sind kein
        // Bar-Element, sondern die Elterntür. Sie sitzen auf der Mittelachse der
        // Titelzeile — am anderen Ende derselben Zeile wie der Punktestand — und
        // hängen an demselben Inset wie die Leiste (safeDrawing, nicht statusBars:
        // im Vollbild ist der Status-Bar-Inset null, ein Display-Ausschnitt nicht,
        // und die Leiste daneben rutscht dann unter ihm weg).
        ParentGateButton(
            onUnlocked = onParentGateUnlocked,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                )
                .padding(top = TopBarFloatingActionTop, end = AbcDimens.screenHorizontal),
        )
    }
}

/**
 * Keeps the marker's sign in view. Without this the current lesson is simply off
 * screen for most of the Fibel — the pack's 34 signs are well over 4400dp of trail — and both the
 * indicator and its hop would happen where nobody is looking.
 *
 * Entering the path with a hop still pending ([hopStartIndex] != [headIndex]) is
 * special: parking the NEW sign at the anchor puts the OLD sign — the hop's start
 * — off screen on ordinary phone viewports (see [PathFocus.entryScrollTarget]),
 * and the hop would show only its landing. So the entry jump lands where the hop's
 * start is visible, and a second, animated scroll carries the view to the usual
 * target in step with the hop. Both are the *entry* scroll — after it, this only
 * ever scrolls when the marker's node changes (or the layout itself did): a child
 * who scrolled ahead to look at the later signs must not be yanked back.
 */
@Composable
private fun AutoScrollToHead(
    scrollState: ScrollState,
    nodePoints: List<PathPoint>,
    contentTopPx: Float,
    headIndex: Int,
    hopStartIndex: Int,
    blockCounts: List<Int>,
    hopDelayMillis: Long,
) {
    // Everything that has to be on screen above the hop's start node: the sign
    // standing on it (one row of blocks or two) plus its badges.
    val hopHeadroomPx = with(LocalDensity.current) {
        (PathSignDimens.height(blockCounts.getOrElse(hopStartIndex) { 0 }) + PathSignDimens.Headroom).toPx()
    }
    var lastScrolledHead by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(headIndex, nodePoints, contentTopPx) {
        // Knoten-y ist Pfad-Koordinate; der Scroll-Inhalt beginnt aber erst unter
        // dem Platz, den die Kopfzeile freihält. Ohne diesen Versatz parkt jedes
        // Ziel um Status-Bar plus Leiste zu hoch.
        val nodeY = nodePoints.getOrNull(headIndex)?.y?.plus(contentTopPx) ?: return@LaunchedEffect
        // The scroll container does not know its size (nor its maxValue) until the
        // first layout pass, and this effect can run before it — a target computed
        // from a zero viewport would park the sign at the very top.
        val viewport = snapshotFlow { scrollState.viewportSize }.first { it > 0 }
        val target = PathFocus.scrollTarget(nodeY, viewport, scrollState.maxValue)
        val hopFromY = nodePoints.getOrNull(hopStartIndex)?.y?.plus(contentTopPx)
        when {
            // First scroll with a hop pending: show the hop's start, then follow
            // the ring down to the new sign. Delay and duration mirror the marker
            // animation in PathScreen, so ring and viewport travel together.
            lastScrolledHead == null && hopStartIndex != headIndex && hopFromY != null -> {
                val entry = PathFocus.entryScrollTarget(
                    fromNodeY = hopFromY,
                    headNodeY = nodeY,
                    hopHeadroom = hopHeadroomPx,
                    viewportHeight = viewport,
                    maxScroll = scrollState.maxValue,
                )
                scrollState.scrollTo(entry)
                if (entry != target) {
                    delay(hopDelayMillis)
                    scrollState.animateScrollTo(
                        target,
                        tween(
                            durationMillis = PathFocus.hopMillis(
                                hopStartIndex.toFloat(),
                                headIndex.toFloat(),
                            ),
                            easing = FastOutSlowInEasing,
                        ),
                    )
                }
            }
            // Animated only for an actual move to a new sign, so it reads as
            // following the hop. Entering the path without a pending hop (or
            // re-laying it out) jumps straight there.
            lastScrolledHead == null || lastScrolledHead == headIndex ->
                scrollState.scrollTo(target)
            else -> scrollState.animateScrollTo(target)
        }
        lastScrolledHead = headIndex
    }
}

@Composable
private fun PathSigns(
    lessons: List<Lesson>,
    states: Map<String, LessonState>,
    unlockAllLessons: Boolean,
    signsByLessonId: Map<String, LessonSign>,
    highlightedLessonId: String?,
    turningIndex: Int?,
    turnDelayMs: Long,
    points: List<PathPoint>,
    onOpenLesson: (String) -> Unit,
    onLockedTap: () -> Unit,
    lift: (Int) -> Float,
    ringFor: (Int) -> FogRing?,
) {
    val density = LocalDensity.current
    val halfWidth = with(density) { (PathSignDimens.Width / 2).toPx() }

    lessons.forEachIndexed { index, lesson ->
        val point = points.getOrNull(index) ?: return@forEachIndexed
        val state = states[lesson.id] ?: LessonState.Locked
        val playable = LessonGating.isPlayable(state, unlockAllLessons)
        val sign = signsByLessonId[lesson.id] ?: LessonSign(blocks = emptyList(), review = false)
        // The geometry point is the tower's foot, so the sign is drawn fully above it
        // and the trail arrives at the fog ring under the blocks.
        val fullHeight = with(density) { PathSignDimens.height(sign.blocks.size).toPx() }
        PathSignNode(
            sign = sign,
            tag = lesson.nodeLabel,
            state = state,
            playable = playable,
            highlighted = lesson.id == highlightedLessonId,
            turning = index == turningIndex,
            turnDelayMs = turnDelayMs,
            index = index,
            ring = ringFor(index),
            modifier = Modifier
                .offset(
                    x = with(density) { (point.x - halfWidth).toDp() },
                    y = with(density) { (point.y - fullHeight).toDp() },
                )
                // Read in the layer, so the jump repaints without recomposing the path.
                .graphicsLayer {
                    val l = lift(index)
                    translationY = -l * PathCelebration.SignJumpDp.dp.toPx()
                    scaleX = 1f + 0.06f * l
                    scaleY = 1f + 0.06f * l
                    transformOrigin = TransformOrigin(0.5f, 1f)
                },
            onClick = {
                if (playable) onOpenLesson(lesson.id) else onLockedTap()
            },
        )
    }
}

/** Trefferradius für ferne, kleine Laternen — ein Kinderfinger trifft keine 12dp. */
private val LanternTouchRadius = 28.dp
