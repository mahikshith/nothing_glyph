package com.dotforge.ui.alerts

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dotforge.AppGraph
import com.dotforge.device.GlyphLibrary
import com.dotforge.device.Timing
import com.dotforge.device.TimingOverride
import com.dotforge.engine.Until
import com.dotforge.rules.AlertSentence
import com.dotforge.rules.CallShow
import com.dotforge.rules.GlyphChoice
import com.dotforge.rules.GlyphStyle
import com.dotforge.rules.Rule
import com.dotforge.rules.SimpleRules
import com.dotforge.rules.SoundMode
import com.dotforge.rules.WordKind
import com.dotforge.system.NothingSettings
import com.dotforge.ui.Nav
import com.dotforge.ui.Page
import com.dotforge.ui.Setup
import com.dotforge.ui.design.Chip
import com.dotforge.ui.design.Chevron
import com.dotforge.ui.design.FullSheet
import com.dotforge.ui.design.GlyphPreview
import com.dotforge.ui.design.Hint
import com.dotforge.ui.design.ListRow
import com.dotforge.ui.design.OptionRow
import com.dotforge.ui.design.PreviewSize
import com.dotforge.ui.design.RowDivider
import com.dotforge.ui.design.RowGroup
import com.dotforge.ui.design.SecondaryButton
import com.dotforge.ui.design.SectionLabel
import com.dotforge.ui.design.StatusBanner
import com.dotforge.ui.design.SwitchRow
import com.dotforge.ui.design.TimingKind
import com.dotforge.ui.design.TimingSheet
import com.dotforge.ui.design.Tokens
import com.dotforge.ui.design.rememberSnacks
import com.dotforge.ui.rememberAppLabel

/** The name a rule's row and sheet use: the app's name for a one-app rule, else the rule's. */
fun ruleTitle(r: Rule, @Suppress("UNUSED_PARAMETER") label: (String) -> String): String = r.name

/**
 * The one sheet (row 47) for an app, a person, Phone calls, Reminders or a phone moment. It reads like "if this
 * happens, this is what lights up": a 96 dp preview and one plain line; When (what it listens for); The Glyph
 * (what shows, for how long, the sound); Try it on the Glyph; More options (collapsed); Remove. Each row opens
 * the picker its word opened in the old sentence. Every change is saved at once; Done closes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RuleSheet(
    ruleId: String,
    nav: Nav,
    setup: Setup,
    banners: AlertBanners,
    onDismiss: () -> Unit,
    onSpamRules: (String) -> Unit = {},
    onDoubleLights: () -> Unit = {},
    startAdvanced: Boolean = false,
    startPicker: WordKind? = null,
    startBlock: Boolean = false,
    startMore: Boolean = false,
) {
    val rules by AppGraph.rules.rules.collectAsStateWithLifecycle()
    val r = rules.firstOrNull { it.id == ruleId } ?: return
    val label = rememberAppLabel()
    val ctx = LocalContext.current
    val snacks = rememberSnacks()
    var picker by remember { mutableStateOf(startPicker) }
    var advanced by rememberSaveable { mutableStateOf(startAdvanced) }
    var timing by remember { mutableStateOf(false) }
    var textSheet by remember { mutableStateOf<String?>(null) }
    var tryIt by remember { mutableStateOf(false) }
    var block by remember { mutableStateOf(startBlock) }
    var more by remember { mutableStateOf(startMore) }
    var callSheet by remember { mutableStateOf<String?>(null) }
    // an info panel: "people" (whose glyph wins) or "names" (where a caller's name comes from)
    var help by remember { mutableStateOf<String?>(null) }
    fun save(x: Rule) = AppGraph.rules.upsert(x)

    val title = ruleTitle(r, label)
    val pkg = r.packages.singleOrNull()
    val isApp = SimpleRules.isAppRule(r) && r.id != SimpleRules.REMINDERS
    val isPerson = SimpleRules.isPersonRule(r)
    val isGroup = SimpleRules.isGroupRule(r)
    val isCalls = r.id == SimpleRules.PHONE_CALLS
    val isReminders = r.id == SimpleRules.REMINDERS
    val moment = r.moment
    val anim = remember(r) { sheetAnimation(r, title) }
    val poster = remember(r) { posterOf(r, title) }
    val designName: (String?) -> String? = { id -> AppGraph.designs.get(id)?.name }

    FullSheet(onDismiss, title) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            GlyphPreview(anim, AlertSentence.glyphWord(r, designName, ::hasAppIcon), size = PreviewSize.MEDIUM, posterFrame = poster)
            // one short line: who · what · how long (the rows below hold the rest)
            Text(
                AlertSentence.short(r, designName, ::hasAppIcon),
                style = MaterialTheme.typography.titleMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = Tokens.Gap),
            )
            if (!r.enabled) Text(
                "Off · switch it on in the list",
                style = MaterialTheme.typography.bodyMedium, color = Tokens.Secondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = Tokens.Tiny),
            )
        }

        // what stops it showing as it should
        when {
            // only a phone without a matrix: Glyph off or Nothing OS too old have their own banners on Alerts
            banners.device == DeviceState.OTHER ->
                StatusBanner("No Glyph Matrix here. Try it plays on screen.", Modifier.padding(top = Tokens.Gap))
            isApp && banners.doubleLights -> StatusBanner("Nothing's own light shows too", Modifier.padding(top = Tokens.Gap), button = "Fix", onClick = onDoubleLights)
        }

        // ---- When: what it listens for
        if (isPerson) SectionLabel("When", infoDescription = "About people and groups") { help = "people" } else SectionLabel("When")
        RowGroup {
            when {
                isCalls -> FactRow("A call rings")
                moment != null -> FactRow(moment.sentence.replaceFirstChar { it.uppercase() })
                isReminders -> {
                    val apps = SimpleRules.reminderApps(r)
                    PickRow("From", if (apps.isEmpty()) "No apps yet" else apps.take(3).joinToString(", ") { label(it) } + if (apps.size > 3) " +${apps.size - 3}" else "") {
                        nav.push(Page.AlertApps("reminders"))
                    }
                }
                isGroup -> FactRow("Someone in ${r.name} calls or messages", "In any app")
                isPerson -> FactRow("${r.name} messages you", "In any app")
                else -> {
                    PickRow("App", AlertSentence.sourceWord(r) ?: title) { nav.push(Page.AlertApps("change:${r.id}")) }
                    RowDivider()
                    PickRow("From", AlertSentence.whoValue(r)) { picker = WordKind.WHO }
                }
            }
        }

        // ---- The Glyph: what shows, for how long, and the sound
        if (isCalls) SectionLabel("The Glyph", infoDescription = "About caller names") { help = "names" } else SectionLabel("The Glyph")
        if (isCalls) {
            Text("While it rings, show", style = MaterialTheme.typography.bodyMedium, color = Tokens.Secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Tokens.Small), modifier = Modifier.padding(bottom = Tokens.Small)) {
                CallShow.entries.forEach { s -> Chip(s.label, r.callShow == s) { save(r.copy(callShow = s)) } }
            }
            // right under the choice it affects, and only while a name is picked
            if (banners.ringtoneLights && r.callShow != CallShow.GLYPH) StatusBanner(
                "Names need ringtone lights on Sound only", Modifier.padding(bottom = Tokens.Small), button = "Change",
            ) { runCatching { ctx.startActivity(NothingSettings.glyphSettings(ctx.packageManager).intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        }
        val glyphRow = !isCalls || r.callShow != CallShow.NAME
        // the carousel is the one glyph control: the glyph in use is always in it, ringed; More opens every glyph
        if (glyphRow) GlyphQuickPicks(r, title, isApp, designName, onMore = { picker = WordKind.GLYPH }) { save(SimpleRules.withGlyph(r, it)) }
        // how long, right here as chips (no second sheet)
        if (!isCalls) ShowForChips(r) { save(it) }
        val soundRow = !isCalls && moment == null
        val callRow = isPerson && !isGroup
        if (soundRow || callRow || isReminders) RowGroup(Modifier.padding(top = Tokens.Gap)) {
            if (soundRow) {
                PickRow("Sound", AlertSentence.soundValue(r)) { picker = WordKind.SOUND }
            }
            if (callRow) {
                val needs = r.callRingtone != null && !setup.screening
                if (soundRow) RowDivider()
                PickRow(
                    "When they call",
                    if (needs) "Needs Call screening · Turn on" else r.callRingtone?.let { "Glyph ringtone: ${r.callRingtoneName ?: "chosen"}" } ?: "Their glyph",
                    red = needs,
                ) { if (needs) setup.needCallScreening() else picker = WordKind.CALL_RING }
            }
            if (isReminders) {
                // the ring before the next event or alarm lives with the other rings, in Features > Live progress
                val cal = AppGraph.liveProgress.calendarLead.collectAsStateWithLifecycle().value
                val alarm = AppGraph.liveProgress.alarmLead.collectAsStateWithLifecycle().value
                if (soundRow || callRow) RowDivider()
                PickRow(
                    "Before events and alarms",
                    when {
                        cal <= 0 && alarm <= 0 -> "Off · Set it in Live progress"
                        cal == alarm -> "$cal min before · In Live progress"
                        else -> listOfNotNull(cal.takeIf { it > 0 }?.let { "Events $it min" }, alarm.takeIf { it > 0 }?.let { "alarms $it min" }).joinToString(", ") + " · In Live progress"
                    },
                ) { nav.push(Page.Feature("progress")) }
            }
        }

        // missed and screened calls: their own glyphs (they were under Old screens > Calls)
        if (isCalls) {
            val calls by AppGraph.calls.settings.collectAsStateWithLifecycle()
            SectionLabel("Missed and stopped calls")
            RowGroup {
                PickRow("Missed calls", missedLine(calls)) { callSheet = "missed" }
                RowDivider()
                PickRow(STOPPED_TITLE, screenedLine(calls)) { callSheet = "screened" }
            }
        }

        SecondaryButton("Try it on the Glyph", Modifier.fillMaxWidth().padding(top = Tokens.Section)) { tryIt = true }

        // blocking someone happens here, in the app's own sheet (row 60)
        if (isApp && pkg != null) {
            val blocked = rules.count { SimpleRules.pattern(it)?.let { p -> p.type == com.dotforge.rules.PatternType.IS && SimpleRules.covers(p, pkg) } == true }
            val n = rules.count { SimpleRules.pattern(it) != null && it.packages.contains(pkg) }
            SectionLabel("Blocking")
            RowGroup {
                PickRow("Block a person or group", if (blocked == 0) "No light or sound for them" else "$blocked blocked in $title") { block = true }
                RowDivider()
                ListRow(if (n == 0) "Spam rules for $title" else "Spam rules for $title ($n)", trailing = { Chevron() }) { onSpamRules(pkg) }
            }
        }

        // More options (row 53): collapsed, at most 8 rows
        ListRow(
            "More options", inset = 0.dp, modifier = Modifier.padding(top = Tokens.Small),
            subtitle = if (advanced) null else when {
                isApp -> "Words, chats, days, filters, brightness"
                isCalls -> "Brightness and scroll speed"
                isPerson -> "Brightness, repeats and order"
                else -> "Brightness and timing"
            },
            trailing = { Icon(if (advanced) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = Tokens.Secondary) },
        ) { advanced = !advanced }
        if (advanced) {
            val t = r.timing?.over(Timing()) ?: Timing()
            RowGroup {
                if (isApp) {
                    val words = SimpleRules.words(r)
                    PickRow("Only with these words", if (words.isEmpty()) "Any message" else "Has any of: ${words.joinToString(", ")}") { textSheet = "words" }
                    RowDivider()
                    val chats = SimpleRules.chats(r)
                    PickRow("Only these chats", if (chats.isEmpty()) "All chats" else chats.joinToString(", ")) { textSheet = "chats" }
                    RowDivider()
                    // days, hours and "only when locked" in one row (the old Notifications page's filter, per app)
                    PickRow("Days and hours", SimpleRules.whenText(r)) { textSheet = "times" }
                    RowDivider()
                    // any field, all or any, named lists: the full filter, in sentences
                    val lists by AppGraph.rules.lists.collectAsStateWithLifecycle()
                    val g = com.dotforge.rules.MoreConditions.of(r)
                    val broken = com.dotforge.rules.MoreConditions.missingLists(g, lists).isNotEmpty()
                    PickRow(FILTER_TITLE, if (broken) LIST_REMOVED else com.dotforge.rules.MoreConditions.summary(g), red = broken) { more = true }
                    RowDivider()
                }
                // one row for the one timing sheet both open, so More options stays within 8 rows
                PickRow(
                    if (isCalls) "Brightness and scroll speed" else "Brightness and speed",
                    "${t.brightness}% · ${com.dotforge.ui.design.speedText(t.speed)}",
                ) { timing = true }
                if (isApp || isPerson) {
                    RowDivider()
                    SwitchRow("Skip repeats", "Once a minute per chat", r.noRepeat) { save(r.copy(noRepeat = it)) }
                }
                if (isPerson) {
                    RowDivider()
                    SwitchRow("Also in group chats", null, r.groupChats) { save(r.copy(groupChats = it)) }
                }
                if (isApp || isPerson) {
                    RowDivider()
                    PickRow(WHO_WINS_TITLE, "Calls, then people, then apps") { nav.push(Page.WhoWins) }
                }
            }
        }

        if (isApp || isPerson) {
            TextButton(onClick = {
                AppGraph.rules.delete(r.id)
                onDismiss()
                snacks?.show("$title removed", undo = { AppGraph.rules.upsert(r) })
            }, modifier = Modifier.heightIn(min = Tokens.Target).padding(top = Tokens.Small), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text("Remove $title", color = Tokens.AccentText, style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    when (picker) {
        WordKind.GLYPH -> GlyphPicker(r, title, isApp = isApp, onDismiss = { picker = null }) { save(SimpleRules.withGlyph(r, it)) }
        WordKind.WHO -> WhoPicker(r, title, setup, onDismiss = { picker = null }) { save(SimpleRules.withPeople(r, it)) }
        // how long is chosen inline (ShowForChips), so it opens no sheet of its own
        WordKind.SHOW_FOR -> Unit
        WordKind.SOUND -> SoundPicker(r, onDismiss = { picker = null }) { save(it) }
        WordKind.CALL_RING -> CallRingPicker(r, setup, onDismiss = { picker = null }) { save(it) }
        WordKind.APP, null -> Unit
    }
    if (timing) {
        val base = Timing(showFor = if (r.until == Until.TIMEOUT) com.dotforge.device.ShowFor.SECONDS else com.dotforge.device.ShowFor.UNTIL_CHECKED)
        val now = r.timing?.over(base) ?: base
        TimingSheet(now, TimingKind.USE, previewAnimation(r, title), title, onDismiss = { timing = false }, placeName = title) { t ->
            val until = if (t.showFor == com.dotforge.device.ShowFor.UNTIL_CHECKED) (if (r.until == Until.UNLOCK) Until.UNLOCK else Until.READ) else Until.TIMEOUT
            save(r.copy(timing = TimingOverride.diff(Timing(), t).takeUnless { it.isEmpty }, until = until))
        }
    }
    when (textSheet) {
        "words" -> ListSheet("Only with these words", null, SimpleRules.words(r), pattern = SimpleRules.wordsPattern(r), onDismiss = { textSheet = null }) { list, p -> save(SimpleRules.withWords(r, list, p)) }
        "chats" -> ListSheet("Only these chats", "As $title shows them", SimpleRules.chats(r), pattern = null, onDismiss = { textSheet = null }) { list, _ -> save(SimpleRules.withChats(r, list)) }
        "times" -> TimesSheet(r, onDismiss = { textSheet = null }) { save(it) }
    }
    if (tryIt) TryItSheet(r, title, banners.device, onDismiss = { tryIt = false })
    when (help) {
        "people" -> PeopleHelpSheet(onDismiss = { help = null })
        "names" -> CallerNamesSheet(onDismiss = { help = null })
    }
    when (callSheet) {
        "missed" -> MissedCallSheet(onDismiss = { callSheet = null })
        "screened" -> ScreenedCallSheet(onDismiss = { callSheet = null })
    }
    if (more) ConditionsSheet(
        com.dotforge.rules.MoreConditions.of(r), calls = false, apps = true, blocking = false,
        preview = { g -> com.dotforge.rules.MoreConditions.with(r, g) }, onDismiss = { more = false },
    ) { g -> save(com.dotforge.rules.MoreConditions.with(r, g)) }
    if (block && pkg != null) BlockSendersSheet(pkg, title, onDismiss = { block = false })
}

/**
 * The rule's one glyph control: a small centre carousel. The glyph in use always has a card, ringed, and the
 * carousel opens on it: the alert's own pictures (app icon, their name, bell), then a few library favourites,
 * and when the glyph in use is none of those (a library glyph like Heart, the Phone glyph, a design) its card
 * comes first. A tap uses that glyph at once; the last card, More, opens the whole library.
 */
@Composable
private fun GlyphQuickPicks(r: Rule, title: String, isApp: Boolean, designName: (String?) -> String?, onMore: () -> Unit, onPick: (GlyphChoice) -> Unit) {
    val p = AppGraph.profile
    val pkg = r.packages.singleOrNull()
    val own = buildList {
        // an app icon that can't be drawn previews its stand-in, and says so in its name
        if (isApp && pkg != null) add(GlyphStyle.APP_ICON to if (hasAppIcon(pkg)) "App icon" else "Chat bubble")
        if (r.moment == null && r.id != SimpleRules.PHONE_CALLS) add(GlyphStyle.NAME to "Their name")
        if (r.id == SimpleRules.REMINDERS) add(GlyphStyle.BELL to "Bell")
    }
    val library = remember(p) { QUICK_GLYPHS.mapNotNull { com.dotforge.device.library.AnimationLibrary.item(it) } }
    val choice = GlyphChoice.of(r)
    val ownHas = own.any { it.first == choice.style }
    val libraryHas = choice.style == GlyphStyle.ICON && library.any { it.id == choice.id }
    // the glyph in use, when no quick card is it: its own card, first
    val current: com.dotforge.ui.design.CarouselItem? = if (ownHas || libraryHas) null else {
        val item = choice.id?.takeIf { choice.style == GlyphStyle.ICON }?.let { com.dotforge.device.library.AnimationLibrary.item(it) }
        val name = item?.name ?: AlertSentence.glyphValue(r, designName, ::hasAppIcon).removeSuffix(" glyph")
        com.dotforge.ui.design.CarouselItem("current-${choice.style}-${choice.id}", name, onOpen = { onPick(choice) }) {
            if (item != null) GlyphPreview(remember(item.id, p) { item.load(p) }, name, Modifier.size(QUICK_SIZE))
            else GlyphPreview(remember(r) { posterOf(r, title) }, name, Modifier.size(QUICK_SIZE))
        }
    }
    val items = buildList {
        if (current != null) add(current)
        own.forEach { (style, name) ->
            add(com.dotforge.ui.design.CarouselItem("own-$style", name, onOpen = { onPick(GlyphChoice(style)) }) {
                GlyphPreview(remember(style, r) { posterOf(r.copy(glyph = style), title) }, name, Modifier.size(QUICK_SIZE))
            })
        }
        // a favourite that shares the current card's name would show the same glyph twice
        library.filterNot { current != null && it.name == current.title }.forEach { item ->
            add(com.dotforge.ui.design.CarouselItem(item.id, item.name, onOpen = {
                com.dotforge.ui.library.LibraryPrefs.used(item.id)
                onPick(GlyphChoice.icon(item.id))
            }) { GlyphPreview(remember(item.id, p) { item.load(p) }, item.name, Modifier.size(QUICK_SIZE)) })
        }
        add(com.dotforge.ui.design.CarouselItem("more", "More", onOpen = onMore, choosable = false) {
            com.dotforge.ui.design.IconCircle(Icons.Filled.Add)
        })
    }
    val chosen = items.indexOfFirst { item ->
        when {
            item.key.startsWith("current-") -> true
            item.key.startsWith("own-") -> choice.style.toString() == item.key.removePrefix("own-")
            item.key == "more" -> false
            else -> choice.style == GlyphStyle.ICON && choice.id == item.key
        }
    }.takeIf { it >= 0 }
    com.dotforge.ui.design.CenterCarousel(
        items, Modifier.padding(bottom = Tokens.Small), label = "Glyph",
        cardWidth = 132.dp, cardHeight = 148.dp, bleed = 0.dp, start = chosen ?: 0, pickOnTap = true, chosen = chosen,
    )
}

/** For how long, as chips right in the sheet, and for an alert that waits, Remind me under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShowForChips(r: Rule, onSave: (Rule) -> Unit) {
    val secs = SimpleRules.showSeconds(r)
    val lasts = r.moment?.lasts == true
    SheetLabel("For how long")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Tokens.Small)) {
        if (lasts) Chip("While it lasts", r.until != Until.TIMEOUT) { onSave(SimpleRules.withShowFor(r, null).copy(until = Until.UNLOCK)) }
        else if (r.moment == null) Chip("Until you check", secs == null) { onSave(SimpleRules.withShowFor(r, null)) }
        Timing.SECONDS_CHIPS.forEach { s -> Chip("$s s", secs == s) { onSave(SimpleRules.withShowFor(r, s)) } }
    }
    if (secs == null && r.moment == null) {
        SheetLabel("Remind me")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Tokens.Small)) {
            val m = SimpleRules.remindMinutes(r)
            Chip("Off", m == 0) { onSave(SimpleRules.withRemind(r, 0)) }
            Timing.REMIND_CHIPS.forEach { x -> Chip("Every $x min", m == x) { onSave(SimpleRules.withRemind(r, x)) } }
        }
    }
}

/** The library glyphs the rule's quick picks offer (ids that don't resolve are skipped). */
private val QUICK_GLYPHS = listOf("g-chat", "g-mail", "g-bell", "g-heart", "g-star", "g-phone", "g-fire", "g-smile")
private val QUICK_SIZE = 72.dp

/** A row of the sheet that opens a picker: what it sets, then its value under it ("Shows", "App icon"). */
@Composable
private fun PickRow(title: String, value: String, red: Boolean = false, onClick: () -> Unit) =
    ListRow(
        title, subtitle = value, subtitleLines = Int.MAX_VALUE,
        subtitleColor = if (red) Tokens.AccentText else Tokens.Secondary,
        trailing = { Chevron() }, onClick = onClick,
    )

/** A row of the sheet's When that can't be changed: "A call rings", "Mom messages you". */
@Composable
private fun FactRow(title: String, detail: String? = null) =
    ListRow(title, subtitle = detail, subtitleLines = Int.MAX_VALUE)

// ---------------------------------------------------------------- pickers

/** Row 92: Library and Yours tabs, four to a row. "App icon" and "Their name" come first. Tiles are stills. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlyphPicker(r: Rule, title: String, isApp: Boolean, onDismiss: () -> Unit, onPick: (GlyphChoice) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(0) }
    val designs by AppGraph.designs.designs.collectAsStateWithLifecycle()
    val height = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.62f).dp
    FullSheet(onDismiss, "Glyph", scrolls = tab == 1) {
        com.dotforge.ui.design.Segmented(listOf("Library", "Yours"), tab) { tab = it }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = Tokens.Gap)) {
        val tile = (maxWidth - Tokens.Small * (COLUMNS - 1)) / COLUMNS
        CompositionLocalProviderTile(tile) {
        if (tab == 0) {
            Column {
                // the alert's own pictures, then the shared Library browser
                fun still(style: GlyphStyle) = posterOf(r.copy(glyph = style), title)
                val app = isApp && r.packages.size == 1
                val name = r.moment == null && r.id != SimpleRules.PHONE_CALLS
                val bell = r.id == SimpleRules.REMINDERS
                if (app || name || bell) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Tokens.Small), maxItemsInEachRow = COLUMNS) {
                    if (app) GlyphTile("App icon", r.glyph == GlyphStyle.APP_ICON, { GlyphPreview(remember { still(GlyphStyle.APP_ICON) }, "App icon") }) { onPick(GlyphChoice(GlyphStyle.APP_ICON)) }
                    if (name) GlyphTile("Their name", r.glyph == GlyphStyle.NAME, { GlyphPreview(remember { still(GlyphStyle.NAME) }, "Their name") }) { onPick(GlyphChoice(GlyphStyle.NAME)) }
                    if (bell) GlyphTile("Bell", r.glyph == GlyphStyle.BELL, { GlyphPreview(remember { still(GlyphStyle.BELL) }, "Bell") }) { onPick(GlyphChoice(GlyphStyle.BELL)) }
                }
                com.dotforge.ui.library.LibraryBrowser(
                    Modifier.fillMaxWidth().height(height).padding(top = Tokens.Small),
                    selectedId = r.designId.takeIf { r.glyph == GlyphStyle.ICON }, actionLabel = "Use", picker = true,
                ) { item ->
                    com.dotforge.ui.library.LibraryPrefs.used(item.id)
                    onPick(GlyphChoice.icon(item.id))
                }
            }
        } else FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Tokens.Small), verticalArrangement = Arrangement.spacedBy(Tokens.Small), maxItemsInEachRow = COLUMNS) {
            if (designs.isEmpty()) Hint("No saved designs yet")
            else designs.forEach { d ->
                GlyphTile(d.name, r.glyph == GlyphStyle.DESIGN && r.designId == d.id, {
                    GlyphPreview(remember(d.id) { AppGraph.designAnimation(d.id)?.let(com.dotforge.device.Posters::of) }, d.name)
                }) { onPick(GlyphChoice(GlyphStyle.DESIGN, d.id)) }
            }
        }
        }
        }
    }
}

/** Glyph tiles per row: a quarter of the sheet each. */
private const val COLUMNS = 4
private val LocalTile = androidx.compose.runtime.compositionLocalOf { 72.dp }

@Composable
private fun CompositionLocalProviderTile(w: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(LocalTile provides w, content = content)

/** A picker tile: the still, then its name on up to 2 centred lines (12 sp, growing at most 1.5x). */
@Composable
private fun GlyphTile(name: String, selected: Boolean, preview: @Composable () -> Unit, onClick: () -> Unit) {
    val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val size = 12.sp * (minOf(fs, 1.5f) / fs)
    Column(
        Modifier.width(LocalTile.current).clickable(onClickLabel = "Use $name", onClick = onClick)
            .padding(vertical = Tokens.Tiny),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.heightIn(min = 48.dp).then(
                if (selected) Modifier.background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.12f), MaterialTheme.shapes.medium) else Modifier,
            ).padding(4.dp),
            contentAlignment = Alignment.Center,
        ) { preview() }
        Text(
            name, style = MaterialTheme.typography.bodySmall.copy(fontSize = size, lineHeight = size * 1.25f),
            color = if (selected) androidx.compose.ui.graphics.Color.White else Tokens.Secondary,
            maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/** From: everyone, or people picked from who wrote recently in this app, then Contacts, then typed names. */
@Composable
private fun WhoPicker(r: Rule, title: String, setup: Setup, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    var names by remember { mutableStateOf(SimpleRules.people(r)) }
    var only by remember { mutableStateOf(names.isNotEmpty()) }
    val history by AppGraph.history.entries.collectAsStateWithLifecycle()
    val recent = remember(history) {
        com.dotforge.rules.HistoryRepository.recentSenders(history, r.packages.singleOrNull()).filterNot { it.chat }.map { it.name }
    }
    val contacts = if (setup.contacts) rememberContacts() else null
    FullSheet(onDismiss, "From", half = true, onConfirm = { onSave(if (only) names else emptyList()); onDismiss() }) {
        OptionRow("Everyone", "Anything $title sends", selected = !only) { only = false }
        OptionRow("Only people I pick", if (names.isEmpty()) "Pick below" else names.joinToString(", "), selected = only) { only = true }
        if (only) {
            // names picked by hand that aren't in either list still show, ticked, at the top
            val extra = names.filter { n -> recent.none { it.equals(n, true) } && contacts.orEmpty().none { it.name.equals(n, true) } }
            PeoplePicker(
                extra + recent, contacts, picked = names.toSet(), multi = true, recentTitle = "Recent in $title",
                onAllowContacts = if (setup.contacts) null else ({ setup.needContacts() }),
            ) { n, _ -> names = if (names.any { it.equals(n, true) }) names.filterNot { it.equals(n, true) } else names + n }
        }
    }
}

@Composable
private fun SoundPicker(r: Rule, onDismiss: () -> Unit, onSave: (Rule) -> Unit) {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        @Suppress("DEPRECATION") val uri = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI) ?: return@rememberLauncherForActivityResult
        val name = runCatching { RingtoneManager.getRingtone(ctx, uri)?.getTitle(ctx) }.getOrNull()
        onSave(r.copy(sound = SoundMode.CUSTOM, soundUri = uri.toString(), soundName = name))
    }
    FullSheet(onDismiss, "Sound", half = true) {
        SoundMode.entries.forEach { m ->
            OptionRow(
                if (m == SoundMode.CUSTOM && r.soundName != null) "Custom tune: ${r.soundName}" else m.label, m.hint, selected = r.sound == m,
            ) {
                if (m == SoundMode.CUSTOM) {
                    launcher.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION))
                } else onSave(r.copy(sound = m))
            }
        }
        Hint("Never two sounds. The notification stays.")
    }
}

@Composable
private fun CallRingPicker(r: Rule, setup: Setup, onDismiss: () -> Unit, onSave: (Rule) -> Unit) {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        @Suppress("DEPRECATION") val uri = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI) ?: return@rememberLauncherForActivityResult
        val name = runCatching { RingtoneManager.getRingtone(ctx, uri)?.getTitle(ctx) }.getOrNull()
        onSave(r.copy(callRingtone = uri.toString(), callRingtoneName = name))
    }
    FullSheet(onDismiss, "When ${r.name} calls", half = true) {
        OptionRow("Their glyph", "Glyph and name while it rings", selected = r.callRingtone == null) { onSave(r.copy(callRingtone = null, callRingtoneName = null)) }
        OptionRow("A Glyph ringtone", "Nothing's ringtone light pattern", selected = r.callRingtone != null) {
            if (!setup.screening) setup.needCallScreening()
            launcher.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE))
        }
        Hint("Needs Call screening. Set ringtone lights to Sound only.")
    }
}

/** Words or chat names, one per line or comma separated. [pattern] null hides "Use pattern". */
@Composable
private fun ListSheet(title: String, hint: String?, values: List<String>, pattern: Boolean?, onDismiss: () -> Unit, onSave: (List<String>, Boolean) -> Unit) {
    var text by remember { mutableStateOf(values.joinToString(", ")) }
    var regex by remember { mutableStateOf(pattern == true) }
    val list = text.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
    val bad = regex && list.any { !com.dotforge.rules.RuleEngine.isValidPattern(it) }
    FullSheet(onDismiss, title, half = true, confirm = "Save", confirmEnabled = !bad, onConfirm = { onSave(list, regex); onDismiss() }) {
        hint?.let { Hint(it) }
        LabeledField(
            if (regex) "Pattern" else title, text, { text = it }, placeholder = if (regex) "A regular expression" else "Separate with commas",
            error = "That pattern doesn't work".takeIf { bad }, showError = bad,
        )
        if (pattern != null) SwitchRow("Use pattern", "Regular expression", regex, inset = 0.dp) { regex = it }
    }
}

@Composable
private fun TimesSheet(r: Rule, onDismiss: () -> Unit, onSave: (Rule) -> Unit) {
    var days by remember { mutableStateOf(SimpleRules.days(r).ifEmpty { (1..7).toList() }) }
    val range = SimpleRules.hours(r)?.split('-')
    fun minutes(t: String?) = t?.split(':')?.let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
    var from by remember { mutableStateOf(minutes(range?.getOrNull(0)) ?: 0) }
    var to by remember { mutableStateOf(minutes(range?.getOrNull(1)) ?: 0) }
    var locked by remember { mutableStateOf(SimpleRules.locked(r)) }
    // full height: on a small screen a half sheet would hide the locked switch below the fold
    FullSheet(onDismiss, "Days and hours", confirm = "Save", confirmEnabled = days.isNotEmpty(), onConfirm = {
        onSave(SimpleRules.withLocked(SimpleRules.withTimes(r, days, if (from == to) null else "${hhmm(from)}-${hhmm(to)}"), locked))
        onDismiss()
    }) {
        Text("Days", style = MaterialTheme.typography.titleSmall, color = Tokens.Secondary)
        DayToggles(days) { days = it }
        com.dotforge.ui.design.RowGroup(Modifier.padding(top = Tokens.Small)) {
            TimeRow("From", from) { from = it }
            com.dotforge.ui.design.RowDivider()
            TimeRow("To", to) { to = it }
        }
        Hint(if (from == to) "All day" else "From ${hhmm(from)} to ${hhmm(to)}" + if (to < from) ", overnight" else "")
        SwitchRow("Only when the phone is locked", null, locked, inset = 0.dp) { locked = it }
        // no "only when face down": face down, Nothing hides lights from apps, so such an alert would never show
    }
}

/** Shown under section labels in the sheet. */
@Composable
fun SheetLabel(text: String) = SectionLabel(text)

/** The Phone calls sheet > The Glyph > info: where the caller's name comes from. */
@Composable
fun CallerNamesSheet(onDismiss: () -> Unit) = com.dotforge.ui.design.EdgeSheet(onDismiss, "Caller names") {
    com.dotforge.ui.design.HelpPoint(1, "Contacts first", "A saved name always wins.")
    com.dotforge.ui.design.HelpPoint(2, "Then caller ID apps", "They fill in names you haven't saved.")
    com.dotforge.ui.design.HelpPoint(3, "Then the number", "When no one knows the name.")
    com.dotforge.ui.design.HelpPoint(4, "Spam", "Spam calls show the Spam glyph.")
}
