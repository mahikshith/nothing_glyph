package com.dotforge.ui.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/**
 * Motion for the whole app, after Emil Kowalski's rules: UI motion stays under 300 ms, only transform and
 * opacity move, things enter with a strong ease-out and leave faster than they came, every element leaves the way
 * it entered, and each animation has a reduce-motion version (no movement, at most a fade).
 */
object Motion {
    /** Things that enter or answer a touch: fast start, soft landing. */
    val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    /** Things that move from one place on screen to another (a sliding indicator). */
    val EaseInOut = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)
    /** Panels and pages that slide in from an edge (the iOS drawer curve). */
    val Drawer = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    const val PressMs = 140
    const val FastMs = 180
    const val StandardMs = 220
    const val EnterMs = 260
    const val ExitMs = 180
    /** The gap between items that come in one after another. */
    const val StaggerMs = 40

    fun <T> enter(reduce: Boolean, ms: Int = EnterMs): FiniteAnimationSpec<T> = if (reduce) snap() else tween(ms, easing = Drawer)
    fun <T> exit(reduce: Boolean, ms: Int = ExitMs): FiniteAnimationSpec<T> = if (reduce) snap() else tween(ms, easing = EaseOut)
    fun <T> move(reduce: Boolean, ms: Int = StandardMs): FiniteAnimationSpec<T> = if (reduce) snap() else tween(ms, easing = EaseOut)
}

// ---------------------------------------------------------------- touch

/** A pressed card or button shrinks to 97% and springs back (140 ms ease-out), so a tap feels answered. */
fun Modifier.pressScale(interaction: InteractionSource, scale: Float = 0.97f): Modifier = composed {
    val pressed by interaction.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val s by animateFloatAsState(if (pressed && !reduce) scale else 1f, tween(Motion.PressMs, easing = Motion.EaseOut), label = "press")
    graphicsLayer { scaleX = s; scaleY = s }
}

/**
 * Comes in once, the first time this screen shows in a session: up 8 dp and from transparent in 220 ms, [index]
 * x 40 ms after the first (capped at the fifth, so a long page never waits). Seen keys never animate again, so
 * going back to a tab is instant.
 */
fun Modifier.staggerIn(key: String, index: Int): Modifier = composed {
    val reduce = LocalReduceMotion.current
    val first = remember(key) { !reduce && Entrance.seen.add(key) }
    val progress = remember(key) { Animatable(if (first) 0f else 1f) }
    LaunchedEffect(key) {
        if (progress.value < 1f) {
            delay((index.coerceIn(0, STAGGER_CAP) * Motion.StaggerMs).toLong())
            progress.animateTo(1f, tween(STAGGER_MS, easing = Motion.EaseOut))
        }
    }
    val lift = with(LocalDensity.current) { 8.dp.toPx() }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * lift
    }
}

private const val STAGGER_MS = 220
private const val STAGGER_CAP = 4

/** Which one-time entrances have played since the app started. */
object Entrance {
    val seen = mutableSetOf<String>()
}

/** Lets a full-width row (a carousel) reach past the list's side padding of [by] on each side. */
fun Modifier.bleed(by: Dp): Modifier = layout { measurable, c ->
    val px = by.roundToPx()
    val wide = if (c.hasBoundedWidth) c.copy(minWidth = c.minWidth + 2 * px, maxWidth = c.maxWidth + 2 * px) else c
    val p = measurable.measure(wide)
    val w = (p.width - 2 * px).coerceIn(c.minWidth, c.maxWidth)
    layout(w, p.height) { p.place(-px, 0) }
}

// ---------------------------------------------------------------- panels from an edge

/** The side of the screen a panel slides in from (and back out to). */
enum class Edge { START, END, TOP, BOTTOM }

/**
 * A panel that slides in from one [edge] over a dimmed screen and leaves through the same edge: back, a tap on the
 * dim, the close button or a drag towards the edge closes it. Help and explanations come from the side (END), so
 * they read as "more about this", while edits keep using bottom sheets.
 */
@Composable
fun EdgeSheet(
    onDismiss: () -> Unit,
    title: String,
    edge: Edge = Edge.END,
    subtitle: String? = null,
    /** A full-width button pinned at the bottom that closes the panel, so a short panel never looks empty; null hides it. */
    action: String? = "Got it",
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    // how far the panel is dragged towards its edge, and its size that way: the dim fades as it goes
    val drag = remember { Animatable(0f) }
    val extent = remember { IntArray(1) { 1 } }
    var closing by remember { mutableStateOf(false) }
    fun close() { closing = true; shown.targetState = false }
    LaunchedEffect(shown.currentState, shown.isIdle, closing) {
        if (closing && shown.isIdle && !shown.currentState) onDismiss()
    }
    Dialog(
        onDismissRequest = ::close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(shown, enter = fadeIn(Motion.enter(reduce)), exit = fadeOut(Motion.exit(reduce))) {
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer { alpha = (1f - drag.value / extent[0].coerceAtLeast(1)).coerceIn(0f, 1f) }
                        .background(Color.Black.copy(alpha = 0.6f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = ::close),
                )
            }
            val align = when (edge) {
                Edge.START -> Alignment.CenterStart
                Edge.END -> Alignment.CenterEnd
                Edge.TOP -> Alignment.TopCenter
                Edge.BOTTOM -> Alignment.BottomCenter
            }
            AnimatedVisibility(
                shown,
                modifier = Modifier.align(align),
                enter = edgeEnter(edge, reduce),
                exit = edgeExit(edge, reduce),
            ) {
                EdgePanel(edge, title, subtitle, action, drag, extent, onClose = ::close, content = content)
            }
        }
    }
}

private fun edgeEnter(edge: Edge, reduce: Boolean): EnterTransition {
    if (reduce) return fadeIn(tween(Motion.FastMs))
    val spec = tween<androidx.compose.ui.unit.IntOffset>(Motion.EnterMs, easing = Motion.Drawer)
    return when (edge) {
        Edge.START -> slideInHorizontally(spec) { -it }
        Edge.END -> slideInHorizontally(spec) { it }
        Edge.TOP -> slideInVertically(spec) { -it }
        Edge.BOTTOM -> slideInVertically(spec) { it }
    }
}

private fun edgeExit(edge: Edge, reduce: Boolean): ExitTransition {
    if (reduce) return fadeOut(tween(Motion.FastMs))
    val spec = tween<androidx.compose.ui.unit.IntOffset>(Motion.ExitMs, easing = Motion.EaseOut)
    return when (edge) {
        Edge.START -> slideOutHorizontally(spec) { -it }
        Edge.END -> slideOutHorizontally(spec) { it }
        Edge.TOP -> slideOutVertically(spec) { -it }
        Edge.BOTTOM -> slideOutVertically(spec) { it }
    }
}

@Composable
private fun EdgePanel(
    edge: Edge,
    title: String,
    subtitle: String?,
    action: String?,
    drag: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    extent: IntArray,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val side = edge == Edge.START || edge == Edge.END
    val r = Tokens.SheetRadius
    val shape = when (edge) {
        Edge.START -> RoundedCornerShape(topEnd = r, bottomEnd = r)
        Edge.END -> RoundedCornerShape(topStart = r, bottomStart = r)
        Edge.TOP -> RoundedCornerShape(bottomStart = r, bottomEnd = r)
        Edge.BOTTOM -> RoundedCornerShape(topStart = r, topEnd = r)
    }
    // a drag towards the panel's own edge pulls it along; let go past a third (or with a flick) and it closes
    val scope = rememberCoroutineScope()
    val toEdge = if (edge == Edge.START || edge == Edge.TOP) -1f else 1f
    val dragState = rememberDraggableState { d -> scope.launch { drag.snapTo((drag.value + d * toEdge).coerceAtLeast(0f)) } }
    BoxWithConstraints {
        val wide = if (side) minOf(maxWidth * 0.88f, 400.dp) else maxWidth
        Column(
            Modifier
                .then(if (side) Modifier.width(wide).fillMaxHeight() else Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.85f))
                .onSizeChanged { extent[0] = if (side) it.width else it.height }
                .graphicsLayer {
                    val o = drag.value * toEdge
                    if (side) translationX = o else translationY = o
                }
                .draggable(
                    dragState, if (side) Orientation.Horizontal else Orientation.Vertical,
                    onDragStopped = { v ->
                        if (drag.value > extent[0] / 3f || v * toEdge > 1500f) onClose()
                        else drag.animateTo(0f, tween(Motion.StandardMs, easing = Motion.EaseOut))
                    },
                )
                .background(Tokens.Sheet, shape)
                .border(1.dp, Tokens.Hairline, shape)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .semantics { paneTitle = title },
        ) {
            Row(Modifier.fillMaxWidth().padding(start = Tokens.Gutter + Tokens.Tiny, end = Tokens.Tiny, top = Tokens.Small), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = Tokens.Small)) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    subtitle?.let { Text(it, Modifier.padding(top = Tokens.Tiny), style = MaterialTheme.typography.bodyMedium, color = Tokens.Secondary) }
                }
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White) }
            }
            Column(
                // a side panel's content takes the height, so the button sits at the very bottom
                Modifier.fillMaxWidth().weight(1f, fill = side).verticalScroll(rememberScrollState())
                    .padding(
                        start = Tokens.Gutter + Tokens.Tiny, end = Tokens.Gutter + Tokens.Tiny, top = Tokens.Small,
                        bottom = if (action != null) Tokens.Gap else Tokens.Section,
                    ),
                content = content,
            )
            if (action != null) PrimaryButton(
                action,
                Modifier.fillMaxWidth().padding(start = Tokens.Gutter + Tokens.Tiny, end = Tokens.Gutter + Tokens.Tiny, bottom = Tokens.Gutter),
                onClick = onClose,
            )
        }
    }
}

// ---------------------------------------------------------------- a note from the top

/** Short confirmations ("Showing on the Glyph") that drop in from the top and leave on their own. */
@Stable
class TopNotices {
    /** The last message (kept while it slides out). */
    var text by mutableStateOf("")
        private set
    var visible by mutableStateOf(false)
        private set
    internal var id by mutableStateOf(0)
        private set

    fun show(message: String) { text = message; visible = true; id++ }
    internal fun clear() { visible = false }
}

val LocalTopNotices = staticCompositionLocalOf<TopNotices?> { null }

@Composable
fun rememberTopNotices(): TopNotices? = LocalTopNotices.current

/** Draws the current top notice over [content]: in from the top (300 ms), gone after 2 s, out the same way. */
@Composable
fun TopNoticeHost(content: @Composable () -> Unit) {
    val notices = remember { TopNotices() }
    val reduce = LocalReduceMotion.current
    LaunchedEffect(notices.id) {
        if (notices.visible) { delay(TOP_NOTICE_MS); notices.clear() }
    }
    CompositionLocalProvider(LocalTopNotices provides notices) {
        Box(Modifier.fillMaxSize()) {
            content()
            AnimatedVisibility(
                notices.visible,
                modifier = Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = Tokens.Small),
                enter = edgeEnter(Edge.TOP, reduce) + fadeIn(tween(Motion.FastMs)),
                exit = edgeExit(Edge.TOP, reduce) + fadeOut(tween(Motion.ExitMs)),
            ) {
                Row(
                    Modifier.background(Color.White, CircleShape).padding(horizontal = Tokens.Gutter + Tokens.Tiny, vertical = Tokens.Gap)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).background(Tokens.Accent, CircleShape))
                    Spacer(Modifier.width(Tokens.Small + 2.dp))
                    Text(notices.text, style = MaterialTheme.typography.labelLarge, color = Color.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private const val TOP_NOTICE_MS = 2_000L

// ---------------------------------------------------------------- centre carousel

/** One card in a [CenterCarousel]: a live Glyph preview, a title and a short line (empty hides it), and what a tap on it opens. */
class CarouselItem(
    val key: String,
    val title: String,
    val line: String = "",
    val onOpen: () -> Unit,
    /** False for a card that opens something (More) rather than being a choice: a tap opens it where it is. */
    val choosable: Boolean = true,
    val preview: @Composable () -> Unit,
)

/**
 * A centred carousel: the card in the middle is full size and plays its preview, its neighbours shrink to 90% and
 * fade to 35% with their words gone, so only their pictures peek and the eye lands on one choice at a time.
 * Swipe to browse; tap the middle card to open it, or a side card to bring it to the middle. Cards grow taller
 * rather than clip at large text, and past 1.5x drop their line. A tick of haptics marks each settle, and dots under it show where you are.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CenterCarousel(
    items: List<CarouselItem>,
    modifier: Modifier = Modifier,
    label: String,
    cardWidth: Dp = 240.dp,
    cardHeight: Dp = 248.dp,
    bleed: Dp = Tokens.Gutter,
    start: Int = 0,
    /** For choosing (a glyph): any tap picks that card and brings it to the middle, instead of a side tap only browsing. */
    pickOnTap: Boolean = false,
    /** The card shown as chosen (a white ring), if any. */
    chosen: Int? = null,
) {
    if (items.isEmpty()) return
    val reduce = LocalReduceMotion.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = start.coerceIn(0, items.lastIndex)) { items.size }
    // past 1.5x font size the card keeps only its picture and title, so nothing clips
    val bigText = LocalDensity.current.fontScale > 1.5f
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.drop(1).collect { haptics.tick() } }
    // a choice made elsewhere (the library behind More) brings its card to the middle
    val chosenKey = chosen?.let { items.getOrNull(it)?.key }
    LaunchedEffect(chosenKey) {
        val to = chosen ?: return@LaunchedEffect
        if (to in items.indices && pager.currentPage != to) pager.animateScrollToPage(to, animationSpec = Motion.enter(reduce))
    }
    Column(modifier.bleed(bleed).fillMaxWidth().semantics { contentDescription = label }) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val side = ((maxWidth - cardWidth) / 2).coerceAtLeast(0.dp)
            HorizontalPager(
                pager,
                contentPadding = PaddingValues(horizontal = side),
                pageSpacing = Tokens.Gap,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxWidth().heightIn(min = cardHeight),
                key = { items[it].key },
            ) { page ->
                val item = items[page]
                val centred = pager.settledPage == page
                val interaction = remember { MutableInteractionSource() }
                // 0 in the middle, 1 a whole card away (read while drawing, so a swipe doesn't recompose)
                fun away() = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = cardHeight)
                        .graphicsLayer {
                            val t = away()
                            val s = lerp(1f, SIDE_SCALE, t)
                            scaleX = s; scaleY = s
                            alpha = lerp(1f, SIDE_ALPHA, t)
                        }
                        .pressScale(interaction)
                        .background(Tokens.Card, Tokens.CardShape)
                        .dotGrid(alpha = 0.05f)
                        .border(
                            if (chosen == page) 2.dp else 1.dp,
                            when { chosen == page -> Color.White; centred -> Tokens.Hairline; else -> Color.Transparent },
                            Tokens.CardShape,
                        )
                        .clickable(
                            interactionSource = interaction, indication = null, role = Role.Button,
                            onClickLabel = if (pickOnTap) "Use ${item.title}" else "Open ${item.title}",
                        ) {
                            if (pickOnTap && !item.choosable) { haptics.confirm(); item.onOpen() }
                            else if (pickOnTap) {
                                haptics.confirm(); item.onOpen()
                                if (pager.currentPage != page) scope.launch { pager.animateScrollToPage(page, animationSpec = Motion.enter(reduce)) }
                            } else if (pager.currentPage == page) { haptics.confirm(); item.onOpen() }
                            else scope.launch { pager.animateScrollToPage(page, animationSpec = Motion.enter(reduce)) }
                        }
                        .semantics(mergeDescendants = true) {
                            stateDescription = (if (chosen == page) "In use, " else "") + "${page + 1} of ${items.size}"
                        }
                        .padding(Tokens.Gutter),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.fillMaxWidth().padding(bottom = Tokens.Small), contentAlignment = Alignment.Center) {
                        // only the middle card animates: one moving thing at a time
                        CompositionLocalProvider(LocalPreviewsPaused provides (!centred || pager.isScrollInProgress)) { item.preview() }
                    }
                    // the words belong to the middle card only: on a side card they fade out and the picture peeks
                    val words = Modifier.graphicsLayer { alpha = 1f - away() }
                    Text(item.title, words, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item.line.isNotEmpty() && !bigText) Text(
                        item.line, words.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = Tokens.Secondary,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
        PagerDots(items.size, pager.currentPage, Modifier.align(Alignment.CenterHorizontally).padding(top = Tokens.Gap))
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** A side card's size and opacity in a [CenterCarousel]. */
private const val SIDE_SCALE = 0.90f
private const val SIDE_ALPHA = 0.35f

/**
 * Where you are in a carousel: a dot per card, the current one stretched into a short white bar.
 * Past nine cards the dots are hard to count (Apple's page-control guidance), so only a window of
 * seven shows, and the end dots shrink to say there are more beyond them.
 */
@Composable
fun PagerDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val window = if (count > 9) 7 else count
    val first = (current - window / 2).coerceIn(0, (count - window).coerceAtLeast(0))
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in first until first + window) {
            val on = i == current
            val edge = (i == first && first > 0) || (i == first + window - 1 && first + window < count)
            val size = if (edge) 4.dp else 6.dp
            val w by animateDpAsState(if (on) 18.dp else size, Motion.move(reduce), label = "dot")
            Box(Modifier.width(w).height(size).background(if (on) Color.White else Tokens.DotOff, CircleShape))
        }
    }
}
