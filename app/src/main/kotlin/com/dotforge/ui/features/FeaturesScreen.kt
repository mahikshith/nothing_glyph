package com.dotforge.ui.features

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import com.dotforge.ui.Nav
import com.dotforge.ui.Setup
import com.dotforge.ui.design.Hint
import com.dotforge.ui.design.Chevron
import com.dotforge.ui.design.FullSheet
import com.dotforge.ui.design.RowDivider
import com.dotforge.ui.design.RowGroup
import com.dotforge.ui.design.SectionLabel
import com.dotforge.ui.design.SwitchRow
import com.dotforge.ui.design.Tokens
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.dotforge.ui.design.ListRow
import com.dotforge.ui.design.Page
import com.dotforge.ui.design.Screen
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dotforge.AppGraph
import com.dotforge.device.TimerFaces
import com.dotforge.live.LiveProgress
import com.dotforge.live.TimerShown
import com.dotforge.notify.LiveProgressRuntime
import com.dotforge.timer.GlyphTimers
import com.dotforge.ui.design.EqualTile
import com.dotforge.ui.design.LibraryGlyph
import com.dotforge.ui.design.TilePair
import com.dotforge.visualiser.LiveVisualiser
import kotlinx.coroutines.delay

/**
 * The six Features cards, in grid order (an even 2x3 grid). [key] is the [com.dotforge.ui.Page.Feature] key;
 * [what] is the page's one short line, empty where the title already says it, [options] its option rows (name to value) and [how] the points of its
 * How it works panel (a heading and one short sentence each), behind the info button in the top bar.
 */
enum class Feature(val key: String, val title: String, val what: String, val options: List<Pair<String, String>>, val how: List<Pair<String, String>>, val icon: String = "dot") {
    TIMER(
        "timer", "Timer & stopwatch", "",
        emptyList(),
        listOf(
            "Never stops early" to "Timers run in DotForge, so there's no 30 second toy limit.",
            "The next to end shows" to "Or pick one with Show on Glyph.",
            "Time's up" to "The Glyph bursts and repeats each minute until you dismiss it.",
            "Face down hides it" to "Stand the phone up to see it.",
        ),
        "g-timer",
    ),
    PROGRESS(
        "progress", "Live progress", "",
        emptyList(),
        listOf(
            "Needs an arrival time" to "It works when the app's notification shows one.",
            "The ring" to "It fills as it gets closer and pulses when it's near.",
            "Tap to open" to "Tap a row under Now to open its app.",
            "Private" to "Nothing leaves your phone.",
        ),
        "g-scooter",
    ),
    TOYS(
        "toys", "Toys", "",
        emptyList(),
        listOf(
            "Add a toy" to "Tap Add, then turn it on in Glyph Toys.",
            "Switch toys" to "Press the Glyph Button. A long press does the toy's own thing.",
            "Rests after 30 seconds" to "Nothing dims the Glyph when it isn't pressed.",
            "On the Glyph" to "Sets brightness and speed for every DotForge toy.",
        ),
        "g-football",
    ),
    MUSIC(
        "music", "Music visualiser", "",
        emptyList(),
        listOf(
            "Listens to your phone" to "It turns the sound playing into light.",
            "Microphone as backup" to "If an app won't share its sound, it listens through the microphone.",
            "Private" to "Nothing is recorded or saved.",
            "Alerts come first" to "Alerts, timers and the torch show over it.",
        ),
        "g-headphones",
    ),
    TORCH(
        "torch", "Torch", "",
        emptyList(),
        listOf(
            "Turns itself off" to "After the time you pick, so it never drains the battery.",
            "Never" to "Keeps it on until you turn it off.",
            "Brightness" to "A share of your phone's own Glyph brightness.",
            "Calls show over it" to "Nothing else does.",
        ),
        "g-torch",
    ),
    BATTERY(
        "battery", "Battery and volume", "",
        emptyList(),
        listOf(
            "When you plug in" to "The ring fills to the level, or your design plays.",
            "Volume" to "The ring slides to the new level.",
            "Nothing's lights" to "Nothing's own charging and volume lights may show first.",
            "Needs notification access" to "It keeps DotForge running for this.",
        ),
        "g-battery-full",
    ),
    INTEGRATIONS(
        "integrations", "Integrations", "Let Tasker and other apps light the Glyph",
        emptyList(),
        listOf(
            "Tasker plugin" to "Add an action, then Plugin, then DotForge.",
            "Send designs" to "Apps you allow, or Tasker with the key, can show a design.",
            "New key" to "Make one if the old key got out.",
            "Tell other apps" to "They hear what lit the Glyph, never what it said.",
        ),
        "g-gear",
    ),
    ;

    /** [what] for [p]: on a phone without the Glyph Button (Phone (4a) Pro) toys are always-on only. */
    fun what(p: com.dotforge.device.DeviceProfile): String = what

    /** [how] for [p], as [what]. */
    fun how(p: com.dotforge.device.DeviceProfile): List<Pair<String, String>> = if (this == TOYS && !p.hasGlyphTouch) TOYS_HOW_NO_BUTTON else how

    companion object {
        fun of(key: String): Feature? = entries.firstOrNull { it.key == key }

        private val TOYS_HOW_NO_BUTTON = listOf(
            "Add a toy" to "Tap Add, then pick it in Glyph Toys.",
            "Always on" to "This phone has no Glyph Button, so the toy stays on.",
            "On the Glyph" to "Sets brightness and speed for every DotForge toy.",
        )
    }
}

/**
 * Features: an equal 2-column grid of 120 dp cards (Timer & stopwatch and Live progress first), each with a dot
 * icon, its name and one status line, opening its page. Integrations, kept out of sight, is one row under them.
 */
@Composable
fun FeaturesScreen(nav: Nav, setup: Setup, state: LazyListState) {
    val status = featureStatus(setup)
    val open = { f: Feature -> nav.push(com.dotforge.ui.Page.Feature(f.key)) }
    // Glyph Toys are a Glyph Matrix feature: phones with Glyph lights have none
    val cards = Feature.entries.filter { it != Feature.INTEGRATIONS && (it != Feature.TOYS || com.dotforge.AppGraph.profile.hasToys) }
    Screen("Features", state = state) {
        cards.chunked(2).forEachIndexed { i, pair ->
            item(key = "cards$i") {
                TilePair(
                    { m -> FeatureCard(pair[0], status[pair[0]].orEmpty(), m) { open(pair[0]) } },
                    pair.getOrNull(1)?.let { f -> { m -> FeatureCard(f, status[f].orEmpty(), m) { open(f) } } },
                )
            }
        }
        item(key = "integrations") {
            RowGroup(Modifier.padding(top = Tokens.Gap)) {
                ListRow(
                    Feature.INTEGRATIONS.title, subtitle = status[Feature.INTEGRATIONS],
                    leading = { LibraryGlyph(Feature.INTEGRATIONS.icon, still = true) }, trailing = { Chevron() },
                ) { open(Feature.INTEGRATIONS) }
            }
        }
    }
}

/** One Features card: the feature's dot icon, its name and one status line; the whole card opens its page. */
@Composable
private fun FeatureCard(f: Feature, status: String, modifier: Modifier, onOpen: () -> Unit) =
    EqualTile(
        f.title, status, modifier, height = Tokens.FeatureCard, statusLines = 3, titleLines = 3,
        icon = { LibraryGlyph(f.icon, Modifier.size(32.dp), still = true) }, onOpen = onOpen,
    )

/** Each card's status line, live: "4:12 left", "Zomato · 12 min", "On", "Off". */
@Composable
private fun featureStatus(setup: Setup): Map<Feature, String> {
    val timers by GlyphTimers.state.collectAsStateWithLifecycle()
    val progressOn by AppGraph.progressRings.collectAsStateWithLifecycle()
    val items by LiveProgressRuntime.items.collectAsStateWithLifecycle()
    val live by LiveVisualiser.running.collectAsStateWithLifecycle()
    val active by AppGraph.arbiter.active.collectAsStateWithLifecycle()
    val battery by AppGraph.system.chargingMeter.collectAsStateWithLifecycle()
    val allowed by AppGraph.automation.allowed.collectAsStateWithLifecycle()
    val volume by AppGraph.system.volume.collectAsStateWithLifecycle()
    val showDesigns by AppGraph.features.showDesigns.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val toyList by androidx.compose.runtime.produceState<Map<String, Boolean>?>(null) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.dotforge.toys.ToyList.read(ctx) }
    }
    var now by remember { mutableLongStateOf(GlyphTimers.now()) }
    LaunchedEffect(timers) { while (GlyphTimers.shown() != null) { now = GlyphTimers.now(); delay(1_000) } }
    return mapOf(
        Feature.TIMER to timerStatus(timers, now),
        Feature.PROGRESS to when {
            !progressOn -> "Off"
            !setup.notificationAccess -> "Needs access"
            else -> progressStatus(items)
        },
        Feature.TOYS to toysStatus(toyList),
        Feature.MUSIC to if (live) "On" else "Off",
        Feature.TORCH to if (active.any { it.id == com.dotforge.tile.TorchTileService.ID }) "On" else "Off",
        Feature.BATTERY to batteryStatus(battery, volume),
        Feature.INTEGRATIONS to when {
            !showDesigns -> "Off"
            allowed.isEmpty() -> "Tasker and other apps"
            else -> "${allowed.size} allowed"
        },
    )
}

/** The Toys card: how many of ours are in Glyph Toys, or how many there are when the list can't be read. */
internal fun toysStatus(list: Map<String, Boolean>?): String {
    if (list == null) return "${com.dotforge.ui.Toy.entries.size} toys"
    val n = com.dotforge.ui.Toy.entries.count { list[it.cls] == true }
    return if (n == 0) "None in Glyph Toys" else "$n in Glyph Toys"
}

/** The Battery and volume card: "Charging and volume", "When charging", "Volume", "Off". */
internal fun batteryStatus(charging: Boolean, volume: Boolean): String = when {
    charging && volume -> "Charging and volume"
    charging -> "When charging"
    volume -> "Volume changes"
    else -> "Off"
}

/**
 * The Live progress card: "On" with nothing on the way, "Zomato · 12 min left" for one, and for several the count
 * and the soonest ("3 now · Uber 2 min").
 */
internal fun progressStatus(all: List<LiveProgressRuntime.Item>): String {
    if (all.isEmpty()) return "On"
    val items = all.filterNot { it.done }.ifEmpty { return "${all.first().name} · " + if (all.first().app?.kind == com.dotforge.live.TripKind.RIDE) "Arrived" else "Delivered" }
    val soonest = items.filter { it.reading.minutesLeft != null }.minByOrNull { it.reading.minutesLeft!! } ?: items.first()
    if (items.size == 1) return "${soonest.name} · " + LiveProgress.summary(soonest.reading).substringBefore(" · ")
    val r = soonest.reading
    val short = when {
        r.minutesLeft != null -> if (r.minutesLeft!! <= 0) "now" else if (r.minutesLeft!! >= 120) "${r.minutesLeft!! / 60} h" else "${r.minutesLeft} min"
        r.bar != null -> "${(r.bar!! * 100).toInt()}%"
        else -> r.stage?.label?.lowercase().orEmpty()
    }
    return "${items.size} now · ${soonest.name} $short".trim()
}

/** "4:12 left", "2 running · 4:12", "Time's up", "Stopwatch · 1:05", "Paused", or "None running". */
internal fun timerStatus(s: GlyphTimers.State, now: Long): String {
    val shown = com.dotforge.live.Timers.shown(s.all, s.watch, now) ?: return "None running"
    val running = s.all.count { it.running && !it.over(now) }
    return when (shown) {
        is TimerShown.Done -> "Time's up"
        is TimerShown.Running -> if (running > 1) "$running running · " + TimerFaces.clock(shown.leftMs) else TimerFaces.clock(shown.leftMs) + " left"
        is TimerShown.Paused -> "Paused · " + TimerFaces.clock(shown.leftMs)
        is TimerShown.Watch -> "Stopwatch · " + TimerFaces.clock(shown.elapsedMs, roundUp = false)
    }
}

/** A Features page by key. */
@Composable
fun FeaturePage(key: String, nav: Nav, setup: Setup) {
    when (Feature.of(key)) {
        Feature.TIMER -> TimerFeature(nav, setup)
        Feature.TOYS -> ToysFeature(nav, setup)
        Feature.MUSIC -> MusicFeature(nav, setup)
        Feature.TORCH -> TorchFeature(nav, setup)
        Feature.BATTERY -> BatteryFeature(nav, setup)
        Feature.PROGRESS -> ProgressFeature(nav, setup)
        Feature.INTEGRATIONS -> IntegrationsFeature(nav, setup)
        null -> Page("Features", onBack = nav::pop) { item { Hint("This feature doesn't exist any more.") } }
    }
}

/**
 * The one layout every Features page shares: a short line on what it does, one main switch, at most 5 options
 * and a "How it works" row. Until a page is built, [content] is null and the placeholder shows the same layout
 * with the switch and options greyed out.
 */
@Composable
fun FeatureLayout(feature: Feature, nav: Nav, extra: (LazyListScope.() -> Unit)? = null, content: (LazyListScope.() -> Unit)? = null) {
    var how by rememberSaveable { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val device = LocalFeatureDevice.current ?: remember { com.dotforge.ui.alerts.deviceState(ctx) }
    Page(feature.title, onBack = nav::pop, actions = { com.dotforge.ui.design.InfoButton("How it works") { how = true } }) {
        // no line that only says the title again
        feature.what(AppGraph.profile).takeIf { it.isNotBlank() }?.let { line -> item(key = "what") { Hint(line) } }
        if (device == com.dotforge.ui.alerts.DeviceState.OTHER) item(key = "device") {
            com.dotforge.ui.design.StatusBanner(NOT_PHONE3, Modifier.padding(bottom = Tokens.Gap), info = true)
        }
        if (content != null) content() else {
            item(key = "main") {
                RowGroup { SwitchRow(feature.title, "Coming in the next update", false, enabled = false) {} }
            }
            item(key = "options") {
                SectionLabel("Options")
                RowGroup {
                    feature.options.take(5).forEachIndexed { i, (name, value) ->
                        if (i > 0) RowDivider()
                        ListRow(name, subtitle = value, enabled = false, trailing = { Chevron() }) {}
                    }
                }
            }
        }
        extra?.invoke(this)
        // the end of the page, for screenshots that scroll to the bottom
        item(key = "end") { androidx.compose.foundation.layout.Spacer(Modifier.size(1.dp).testTag(FEATURE_END_TAG)) }
    }
    if (how) com.dotforge.ui.design.EdgeSheet(onDismiss = { how = false }, title = "How it works") {
        feature.how(AppGraph.profile).forEachIndexed { i, (heading, line) -> com.dotforge.ui.design.HelpPoint(i + 1, heading, line) }
    }
}

/** What a Features page says on a phone without a Glyph Matrix. */
const val NOT_PHONE3 = "No Glyph Matrix here. Previews play on screen."

/** The empty last item of every Features page. */
const val FEATURE_END_TAG = "feature-end"

/** The phone the Features pages run on; null reads it from the phone (screenshots and tests set it). */
val LocalFeatureDevice = androidx.compose.runtime.compositionLocalOf<com.dotforge.ui.alerts.DeviceState?> { null }

/**
 * The "On the Glyph" row every Features page has (Part A's pattern): what it looks like playing, one line on
 * its timing, and a chevron to the sheet with Show for, Speed, Repeat and Brightness.
 */
@Composable
fun OnTheGlyphRow(
    summary: String, preview: com.dotforge.device.Animation?, description: String, enabled: Boolean = true, tag: String = ON_THE_GLYPH_TAG, onOpen: () -> Unit,
) =
    ListRow(
        "On the Glyph", Modifier.testTag(tag), subtitle = summary, enabled = enabled, subtitleLines = 3,
        leading = { com.dotforge.ui.design.GlyphPreview(preview, description) }, trailing = { Chevron() }, onClick = onOpen,
    )

/** A row of choice chips under a sheet part. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun <T> ChipChoices(options: List<T>, selected: T?, label: (T) -> String, onPick: (T) -> Unit) =
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Tokens.Small)) {
        options.forEach { o -> com.dotforge.ui.design.Chip(label(o), o == selected) { onPick(o) } }
    }
