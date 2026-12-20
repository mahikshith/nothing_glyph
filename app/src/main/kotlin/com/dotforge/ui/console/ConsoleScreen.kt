package com.dotforge.ui.console

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dotforge.AppGraph
import com.dotforge.device.Animation
import com.dotforge.device.ConsoleMix
import com.dotforge.device.MixMotion
import com.dotforge.device.library.AnimationLibrary
import com.dotforge.device.library.Categories
import com.dotforge.device.library.Category
import com.dotforge.device.library.LibraryItem
import com.dotforge.engine.DisplayRequest
import com.dotforge.engine.Priority
import com.dotforge.ui.Nav
import com.dotforge.ui.Page
import com.dotforge.ui.design.DotSlider
import com.dotforge.ui.design.EdgeSheet
import com.dotforge.ui.design.GlyphPreview
import com.dotforge.ui.design.GlyphToggle
import com.dotforge.ui.design.HelpPoint
import com.dotforge.ui.design.InfoButton
import com.dotforge.ui.design.LibraryGlyph
import com.dotforge.ui.design.LocalPreviewsPaused
import com.dotforge.ui.design.LocalReduceMotion
import com.dotforge.ui.design.MonoLabel
import com.dotforge.ui.design.Motion
import com.dotforge.ui.design.PreviewSize
import com.dotforge.ui.design.PrimaryButton
import com.dotforge.ui.design.SecondaryButton
import com.dotforge.ui.design.Segmented
import com.dotforge.ui.design.Tokens
import com.dotforge.ui.design.dotGrid
import com.dotforge.ui.design.glyphGlow
import com.dotforge.ui.design.pressScale
import com.dotforge.ui.design.rememberHaptics
import com.dotforge.ui.design.rememberSnacks
import com.dotforge.ui.features.Feature
import com.dotforge.ui.library.LibraryActions
import com.dotforge.ui.library.LibraryItemSheet
import com.dotforge.ui.library.Poster
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/** The Console's three decks: browse sets, mix one, reach a feature. */
enum class Deck(val label: String) { SETS("Sets"), MIX("Mix"), FEATURES("Features") }

/**
 * The Console: one screen to play with the Glyph. A big live Glyph on dot-grid paper at the top, and under it a
 * dial you slide: Sets (every category this phone lists), Mix (a base, a motion, speed and level) and Features
 * (one slide to each feature). Whatever sits in the middle of the dial plays on the big Glyph at once, and on the
 * real one while Live is on. Words stay to a name and a small mono readout; the rest is behind the info button.
 */
@Composable
fun ConsoleScreen(nav: Nav) {
    BackHandler(onBack = nav::pop)
    val profile = AppGraph.profile
    val reduce = LocalReduceMotion.current
    val snacks = rememberSnacks()
    var deck by rememberSaveable { mutableStateOf(Deck.SETS) }
    var live by rememberSaveable { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    var sheetFor by remember { mutableStateOf<LibraryItem?>(null) }
    var useFor by remember { mutableStateOf<com.dotforge.studio.Design?>(null) }

    // Sets: the categories this phone lists, its own presets first
    val categories = remember(profile) { ConsoleModel.categories(profile) }
    var category by rememberSaveable { mutableStateOf(categories.first().id) }
    val sets = remember(category, profile) { AnimationLibrary.itemsOn(categories.first { it.id == category }, profile) }
    var setIndex by rememberSaveable(category) { mutableIntStateOf(0) }

    // Mix: a base from the presets and featured designs, and what moves it
    val bases = remember(profile) { ConsoleModel.bases(profile) }
    var baseIndex by rememberSaveable { mutableIntStateOf(0) }
    var motion by rememberSaveable { mutableStateOf(MixMotion.AS_MADE) }
    var speed by rememberSaveable { mutableFloatStateOf(1f) }
    var level by rememberSaveable { mutableFloatStateOf(1f) }
    val mix = ConsoleMix(motion, speed, level)

    // Features: one tile each (Toys only where the phone has them)
    val features = remember(profile) { ConsoleModel.features(profile) }
    var featureIndex by rememberSaveable { mutableIntStateOf(0) }

    val setItem = sets.getOrNull(setIndex.coerceIn(0, (sets.size - 1).coerceAtLeast(0)))
    val baseItem = bases.getOrNull(baseIndex)
    val shown: Animation? = remember(deck, setItem, baseItem, mix, featureIndex) {
        when (deck) {
            Deck.SETS -> setItem?.let(LibraryActions::animation)
            Deck.MIX -> baseItem?.let { mix.render(LibraryActions.animation(it)) }
            Deck.FEATURES -> features.getOrNull(featureIndex)?.let { f -> com.dotforge.device.GlyphLibrary.get(f.icon)?.animation(profile) }
        }
    }
    val name = when (deck) {
        Deck.SETS -> setItem?.name.orEmpty()
        Deck.MIX -> baseItem?.name.orEmpty()
        Deck.FEATURES -> features.getOrNull(featureIndex)?.title.orEmpty()
    }
    val readout = when (deck) {
        Deck.SETS -> "${categories.first { it.id == category }.title.uppercase()} · ${ConsoleModel.count(setIndex, sets.size)}"
        Deck.MIX -> mix.readout
        Deck.FEATURES -> "FEATURE · ${ConsoleModel.count(featureIndex, features.size)}"
    }

    // Live: what's in the middle of the dial plays on the Glyph; leaving the Console takes it off
    val hardware = AppGraph.device.isHardware
    LaunchedEffect(live, shown, deck) {
        if (live && hardware && deck != Deck.FEATURES && shown != null) {
            AppGraph.arbiter.post(DisplayRequest(ConsoleModel.LIVE_ID, Priority.STUDIO_PREVIEW, shown, loop = true, timeoutMs = ConsoleModel.LIVE_MS, label = "Console: $name"))
        } else AppGraph.arbiter.remove(ConsoleModel.LIVE_ID)
    }
    DisposableEffect(Unit) { onDispose { AppGraph.arbiter.remove(ConsoleModel.LIVE_ID) } }

    Column(Modifier.fillMaxSize().background(Tokens.Background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = Tokens.Tiny), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = nav::pop) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text(
                "Console", Modifier.weight(1f).padding(start = Tokens.Tiny).semantics { heading() },
                style = MaterialTheme.typography.headlineMedium, maxLines = 1,
            )
            InfoButton("About the Console") { help = true }
            Box(Modifier.padding(end = Tokens.Small)) {
                GlyphToggle(
                    on = live && hardware, live = live && hardware && deck != Deck.FEATURES,
                    state = when { !hardware -> "No Glyph here"; live -> "Live on Glyph"; else -> "Off" },
                    enabled = hardware,
                ) { live = !live }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Hero(shown, name, readout, live = live && hardware && deck != Deck.FEATURES)
            Segmented(Deck.entries.map { it.label }, deck.ordinal, Modifier.padding(horizontal = Tokens.Gutter, vertical = Tokens.Gap)) { deck = Deck.entries[it] }
            AnimatedContent(
                deck,
                transitionSpec = { fadeIn(Motion.enter(reduce, Motion.FastMs)) togetherWith fadeOut(Motion.exit(reduce, Motion.ExitMs)) },
                label = "deck",
            ) { d ->
                Column(Modifier.fillMaxWidth()) {
                    when (d) {
                        Deck.SETS -> {
                            CategoryStrip(categories, category) { category = it }
                            Dial(
                                count = sets.size, key = { sets[it].id }, label = "Designs in ${categories.first { it.id == category }.title}",
                                index = setIndex, onIndex = { setIndex = it },
                            ) { i -> Poster(sets[i], Modifier.size(DIAL_GLYPH)) }
                        }
                        Deck.MIX -> {
                            MonoCaption("BASE")
                            Dial(count = bases.size, key = { bases[it].id }, label = "Base design", index = baseIndex, onIndex = { baseIndex = it }) { i ->
                                Poster(bases[i], Modifier.size(DIAL_GLYPH))
                            }
                            MonoCaption("MOTION")
                            MotionStrip(motion) { motion = it }
                            val speedText = "${"%.1f".format(java.util.Locale.ROOT, speed).removeSuffix(".0")}×"
                            val levelText = "${(level * 100).toInt()}%"
                            MonoCaption("SPEED  $speedText")
                            DotSlider("Speed", speed, 0.5f..2f, Modifier.padding(horizontal = Tokens.Gutter), steps = 5, readout = speedText) { speed = it }
                            MonoCaption("LEVEL  $levelText")
                            DotSlider("Level", level, 0.2f..1f, Modifier.padding(horizontal = Tokens.Gutter), steps = 7, readout = levelText) { level = it }
                        }
                        Deck.FEATURES -> Dial(
                            count = features.size, key = { features[it].key }, label = "Features", index = featureIndex, onIndex = { featureIndex = it },
                            onOpen = { i -> nav.push(Page.Feature(features[i].key)) },
                        ) { i -> LibraryGlyph(features[i].icon, Modifier.size(DIAL_GLYPH), still = true) }
                    }
                }
            }
            Spacer(Modifier.height(Tokens.Gutter))
        }
        // one action per deck, always in the same place
        Row(Modifier.fillMaxWidth().padding(Tokens.Gutter), horizontalArrangement = Arrangement.spacedBy(Tokens.Gap)) {
            when (deck) {
                Deck.SETS -> PrimaryButton("Use this", Modifier.weight(1f), enabled = setItem != null) { sheetFor = setItem }
                Deck.MIX -> {
                    SecondaryButton("Reset", Modifier.weight(1f)) { motion = MixMotion.AS_MADE; speed = 1f; level = 1f }
                    PrimaryButton("Save mix", Modifier.weight(1f), enabled = shown != null && baseItem != null) {
                        val a = shown ?: return@PrimaryButton
                        val d = ConsoleModel.design(baseItem!!.name, mix, a)
                        AppGraph.designs.save(d)
                        snacks?.show("Saved to your designs", "Use for…") { useFor = d }
                    }
                }
                Deck.FEATURES -> PrimaryButton("Open", Modifier.weight(1f), enabled = features.isNotEmpty()) {
                    features.getOrNull(featureIndex)?.let { nav.push(Page.Feature(it.key)) }
                }
            }
        }
    }
    if (help) EdgeSheet(onDismiss = { help = false }, title = "Console") {
        HelpPoint(1, "Slide the dial", "What's in the middle plays on the big Glyph.")
        HelpPoint(2, "Live", "Turn it on to play it on the phone's Glyph too.")
        HelpPoint(3, "Mix", "Pick a base, then how it moves, its speed and level.")
        HelpPoint(4, "Features", "Every feature, one slide apart.")
    }
    sheetFor?.let { item -> LibraryItemSheet(item, nav, onDismiss = { sheetFor = null }) { d -> sheetFor = null; useFor = d } }
    useFor?.let { d -> com.dotforge.ui.studio.UseForSheet(d, nav, fresh = true, unsaved = false) { useFor = null } }
}

private val DIAL_GLYPH = 64.dp
private val DIAL_TILE = 96.dp

/** The big Glyph: the phone's own matrix or lights on dot-grid paper, glowing while it shows on the phone. */
@Composable
private fun Hero(animation: Animation?, name: String, readout: String, live: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Tokens.Gutter)) {
        val side = minOf(maxWidth, 300.dp)
        Column(
            Modifier.fillMaxWidth().background(Tokens.Card, Tokens.CardShape).border(1.dp, Tokens.Hairline, Tokens.CardShape)
                .dotGrid().padding(vertical = Tokens.Section),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(side * 0.86f).glyphGlow(if (live) 1f else 0.45f), contentAlignment = Alignment.Center) {
                GlyphPreview(animation, name, Modifier.size(side * 0.78f), PreviewSize.LARGE, userPlay = true)
            }
            Text(
                name, Modifier.padding(top = Tokens.Gap, start = Tokens.Gutter, end = Tokens.Gutter),
                style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
            Row(Modifier.padding(top = Tokens.Tiny), verticalAlignment = Alignment.CenterVertically) {
                if (live) Box(Modifier.size(6.dp).background(Tokens.Accent, CircleShape))
                if (live) Spacer(Modifier.width(6.dp))
                Text(readout, style = MonoLabel, color = Tokens.Secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A small caps mono label over a dial. */
@Composable
private fun MonoCaption(text: String) =
    Text(text, Modifier.padding(start = Tokens.Gutter, top = Tokens.Gap, bottom = Tokens.Tiny).clearAndSetSemantics { }, style = MonoLabel, color = Tokens.Secondary)

/** The categories as mono chips in one sliding row; the chosen one is filled white. */
@Composable
private fun CategoryStrip(categories: List<Category>, chosen: String, onPick: (String) -> Unit) {
    val haptics = rememberHaptics()
    LazyRow(contentPadding = PaddingValues(horizontal = Tokens.Gutter), horizontalArrangement = Arrangement.spacedBy(Tokens.Small)) {
        itemsIndexed(categories, key = { _, c -> c.id }) { _, c ->
            val on = c.id == chosen
            MonoChip(c.title, on) { if (!on) { haptics.tick(); onPick(c.id) } }
        }
    }
}

/** The motions as mono chips; the chosen one is filled white. */
@Composable
private fun MotionStrip(chosen: MixMotion, onPick: (MixMotion) -> Unit) {
    val haptics = rememberHaptics()
    LazyRow(contentPadding = PaddingValues(horizontal = Tokens.Gutter), horizontalArrangement = Arrangement.spacedBy(Tokens.Small)) {
        itemsIndexed(MixMotion.entries.toList(), key = { _, m -> m.name }) { _, m ->
            MonoChip(m.label, m == chosen) { if (m != chosen) { haptics.tick(); onPick(m) } }
        }
    }
}

@Composable
private fun MonoChip(text: String, on: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.heightIn(min = Tokens.Target).pressScale(interaction)
            .background(if (on) Color.White else Tokens.Raised, RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick)
            .semantics { stateDescription = if (on) "Selected" else "" }
            .padding(horizontal = Tokens.Gutter),
        contentAlignment = Alignment.Center,
    ) { Text(text.uppercase(), style = MonoLabel, color = if (on) Color.Black else Tokens.Text, maxLines = 1) }
}

/**
 * The dial: tiles that snap to the middle as you slide, over a tuner scale whose ticks move with your finger and a
 * fixed red needle in the middle. The middle tile is full size and lit; its neighbours shrink and fade. A tick of
 * haptics marks each settle. A tap on a side tile brings it to the middle; [onOpen] runs on a tap of the middle one.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Dial(
    count: Int,
    key: (Int) -> Any,
    label: String,
    index: Int,
    onIndex: (Int) -> Unit,
    onOpen: ((Int) -> Unit)? = null,
    tile: @Composable (Int) -> Unit,
) {
    if (count == 0) return
    val reduce = LocalReduceMotion.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = index.coerceIn(0, count - 1)) { count }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { haptics.tick(); onIndex(it) }
    }
    // a choice changed elsewhere (a new category resets to its first) brings the dial along
    LaunchedEffect(index, count) { if (index in 0 until count && pager.settledPage != index && !pager.isScrollInProgress) pager.scrollToPage(index) }
    Column(Modifier.fillMaxWidth().padding(top = Tokens.Gap).semantics { contentDescription = label }) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val side = ((maxWidth - DIAL_TILE) / 2).coerceAtLeast(0.dp)
            HorizontalPager(
                pager, contentPadding = PaddingValues(horizontal = side), pageSpacing = Tokens.Gap,
                beyondViewportPageCount = 2, modifier = Modifier.fillMaxWidth().height(DIAL_TILE),
                key = { key(it) },
            ) { page ->
                val interaction = remember { MutableInteractionSource() }
                fun away() = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 2f)
                val centred = pager.settledPage == page
                Box(
                    Modifier.size(DIAL_TILE)
                        .graphicsLayer { val t = (away() / 2f); val s = 1f - 0.18f * t; scaleX = s; scaleY = s; alpha = 1f - 0.6f * t }
                        .pressScale(interaction)
                        .background(Tokens.Card, RoundedCornerShape(18.dp))
                        .border(1.dp, if (centred) Color.White.copy(alpha = 0.6f) else Tokens.Hairline, RoundedCornerShape(18.dp))
                        .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                            if (pager.currentPage == page) { haptics.confirm(); onOpen?.invoke(page) }
                            else scope.launch { pager.animateScrollToPage(page, animationSpec = Motion.move(reduce)) }
                        }
                        .semantics { stateDescription = "${page + 1} of $count" },
                    contentAlignment = Alignment.Center,
                ) {
                    CompositionLocalProvider(LocalPreviewsPaused provides true) { tile(page) }
                }
            }
        }
        TunerScale(pager, Modifier.fillMaxWidth().height(28.dp).padding(top = Tokens.Small))
    }
}

/** The scale under the dial: four ticks a tile, a tall one at each tile, sliding with the pager; the needle stays. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TunerScale(pager: PagerState, modifier: Modifier) {
    Canvas(modifier) {
        val spacing = (DIAL_TILE + Tokens.Gap).toPx()
        val pos = pager.currentPage + pager.currentPageOffsetFraction
        val mid = size.width / 2
        val minor = spacing / 4
        val first = kotlin.math.floor((pos * spacing - mid) / minor).toInt() - 1
        val last = kotlin.math.ceil((pos * spacing + mid) / minor).toInt() + 1
        for (k in first..last) {
            val x = mid + k * minor - pos * spacing
            val major = k % 4 == 0 && k / 4 in 0 until pager.pageCount
            val fade = (1f - (kotlin.math.abs(x - mid) / mid)).coerceIn(0f, 1f)
            val h = if (major) size.height * 0.62f else size.height * 0.32f
            drawLine(Color.White.copy(alpha = (if (major) 0.55f else 0.22f) * fade), Offset(x, size.height - h), Offset(x, size.height), strokeWidth = 1.dp.toPx())
        }
        drawLine(Tokens.Accent, Offset(mid, 0f), Offset(mid, size.height), strokeWidth = 2.dp.toPx())
    }
}

/** The Console's choices, apart from the screen. */
object ConsoleModel {
    const val LIVE_ID = "console-live"
    /** How long Live keeps one choice on the Glyph if nothing else changes. */
    const val LIVE_MS = 120_000L

    /** Categories this phone lists, its presets (or light patterns) first; Featured and empty ones left out. */
    fun categories(p: com.dotforge.device.DeviceProfile): List<Category> {
        val first = AnimationLibrary.presetCategory(p)
        return (listOf(first) + Categories.all.filter { it != first && it != Categories.Featured })
            .filter { AnimationLibrary.itemsOn(it, p).isNotEmpty() }
    }

    /** Mix bases: this phone's presets, then the featured designs it lists. */
    fun bases(p: com.dotforge.device.DeviceProfile): List<LibraryItem> =
        (AnimationLibrary.itemsOn(AnimationLibrary.presetCategory(p), p) + AnimationLibrary.itemsOn(Categories.Featured, p)).distinctBy { it.id }

    /** Features on the dial: every card of Features, Toys only on a phone with Glyph Toys. */
    fun features(p: com.dotforge.device.DeviceProfile): List<Feature> =
        Feature.entries.filter { it != Feature.TOYS || p.hasToys }

    /** "07/23". */
    fun count(i: Int, n: Int): String = if (n == 0) "00/00" else "%02d/%02d".format(java.util.Locale.ROOT, i + 1, n)

    /** A mix as one of your designs, named for its base and motion. */
    fun design(baseName: String, mix: ConsoleMix, a: Animation): com.dotforge.studio.Design {
        val moving = if (mix.motion == MixMotion.AS_MADE) "" else " · ${mix.motion.label}"
        return com.dotforge.studio.Design(
            name = "$baseName$moving".take(40), animated = a.frames.size > 1, frames = a.toMuseumJson(), updatedAt = System.currentTimeMillis(),
        )
    }
}
