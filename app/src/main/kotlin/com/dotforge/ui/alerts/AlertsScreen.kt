package com.dotforge.ui.alerts

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dotforge.AppGraph
import com.dotforge.rules.AlertSentence
import com.dotforge.rules.HistoryFilter
import com.dotforge.rules.Rule
import com.dotforge.rules.RuleEngine
import com.dotforge.rules.SimpleRules
import com.dotforge.rules.Where
import com.dotforge.system.NothingSettings
import com.dotforge.ui.Nav
import com.dotforge.ui.Page
import com.dotforge.ui.Setup
import com.dotforge.ui.design.AddRow
import com.dotforge.ui.design.Avatar
import com.dotforge.ui.design.Chevron
import com.dotforge.ui.design.IconCircle
import androidx.compose.material.icons.filled.Settings
import com.dotforge.ui.design.EmptyState
import com.dotforge.ui.design.FullSheet
import com.dotforge.ui.design.GlyphPreview
import com.dotforge.ui.design.Hint
import com.dotforge.ui.design.ListRow
import com.dotforge.ui.design.PrimaryButton
import com.dotforge.ui.design.RowDivider
import com.dotforge.ui.design.RowGroup
import com.dotforge.ui.design.Screen
import com.dotforge.ui.design.SecondaryButton
import com.dotforge.ui.design.SectionLabel
import com.dotforge.ui.design.Segmented
import com.dotforge.ui.design.StatusBanner
import com.dotforge.ui.design.Tokens
import com.dotforge.ui.design.rememberSnacks
import com.dotforge.ui.rememberAppLabel
import com.dotforge.ui.rememberNeedsScreening

/** What sheet is open over Alerts. */
sealed interface AlertSheet {
    /** A rule's one sheet; [picker] and [block] open one of its stacked sheets too (links and screenshots). */
    data class RuleOf(val id: String, val advanced: Boolean = false, val picker: com.dotforge.rules.WordKind? = null, val block: Boolean = false, val more: Boolean = false) : AlertSheet
    /** Add or edit a block rule; [more] and [openMore] start it with a filter (and its sheet open), for screenshots. */
    data class AddBlock(
        val editId: String? = null, val where: Set<Where> = setOf(Where.CALLS, Where.SMS), val pkg: String? = null,
        val more: com.dotforge.filter.Group = com.dotforge.filter.Group(), val openMore: Boolean = false,
        val callAction: com.dotforge.rules.Action? = null,
    ) : AlertSheet
    data class Entry(val key: String) : AlertSheet
    data object AddPerson : AlertSheet
    data object AddGroup : AlertSheet
    data object SpamAlert : AlertSheet
    data object HowItWorks : AlertSheet
    data object HowBlocking : AlertSheet
    data object DoubleLights : AlertSheet
    data object AllowList : AlertSheet
}

/** The segments: Apps · People · Spam · History (row 52, row 91). */
enum class Segment(val label: String) { APPS("Apps"), PEOPLE("People"), SPAM("Spam"), HISTORY("History") }

/**
 * Alerts: a segmented control (each segment keeps its scroll), the warnings that stop alerts working, then the
 * segment. Requests from other tabs ("history:blocked", "spam:com.whatsapp") arrive through [Nav.alertsRequest].
 * [banners] and [start] are for screenshots.
 */
@Composable
fun AlertsScreen(
    nav: Nav,
    setup: Setup,
    state: LazyListState,
    banners: AlertBanners? = null,
    start: AlertSheet? = null,
) {
    val needsScreening by rememberNeedsScreening()
    val b = banners ?: rememberAlertBanners(setup, needsScreening)
    var segment by rememberSaveable { mutableStateOf(Segment.APPS) }
    var historyFilter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    var spamApp by rememberSaveable { mutableStateOf<String?>(null) }
    var sheet by remember { mutableStateOf(start) }
    LaunchedEffect(nav.alertsRequest) {
        val req = nav.alertsRequest ?: return@LaunchedEffect
        val (seg, arg) = req.split(':', limit = 2).let { it[0] to it.getOrNull(1) }
        when (seg) {
            "history" -> { segment = Segment.HISTORY; historyFilter = HistoryFilter.of(arg) }
            "spam" -> { segment = Segment.SPAM; spamApp = arg }
            "people" -> segment = Segment.PEOPLE
            "apps" -> segment = Segment.APPS
            // "rule:<id>": a rule's sheet, over Apps (Add an app opens the new app's sheet this way)
            "rule" -> if (arg != null) { segment = Segment.APPS; sheet = AlertSheet.RuleOf(arg) }
        }
        nav.alertsRequest = null
    }
    val states = listOf(state, rememberLazyListState(), rememberLazyListState(), rememberLazyListState())
    val rules by AppGraph.rules.rules.collectAsStateWithLifecycle()
    val history by AppGraph.history.entries.collectAsStateWithLifecycle()
    val label = rememberAppLabel()
    val snacks = rememberSnacks()
    val ctx = LocalContext.current

    Screen(
        "Alerts", state = states[segment.ordinal],
        actions = {
            var open by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More options") }
                DropdownMenu(open, onDismissRequest = { open = false }, containerColor = Tokens.Raised) {
                    DropdownMenuItem({ Text("Alert settings") }, onClick = { open = false; nav.push(Page.AlertSettings) })
                    DropdownMenuItem({ Text("How it works") }, onClick = { open = false; sheet = AlertSheet.HowItWorks })
                    // the starter rules that were deleted, for this segment only: the snackbar names them, Undo takes them away again
                    if (segment == Segment.APPS) DropdownMenuItem({ Text("Restore starter app rules") }, onClick = {
                        open = false
                        restore(snacks, spam = false)
                    })
                    if (segment == Segment.SPAM) DropdownMenuItem({ Text("Restore starter spam rules") }, onClick = {
                        open = false
                        restore(snacks, spam = true)
                    })
                    if (segment == Segment.HISTORY && history.isNotEmpty()) DropdownMenuItem({ Text("Clear history") }, onClick = {
                        open = false
                        val was = AppGraph.history.clear()
                        snacks?.show("History cleared", undo = { AppGraph.history.restore(was) })
                    })
                }
            }
        },
    ) {
        item(key = "segments") {
            Segmented(Segment.entries.map { it.label }, segment.ordinal, Modifier.padding(bottom = Tokens.Gap)) { segment = Segment.entries[it] }
        }
        banners(b, setup, onScreening = { setup.needCallScreening() }, onGlyphSettings = {
            runCatching { ctx.startActivity(NothingSettings.glyphSettings(ctx.packageManager).intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
        when (segment) {
            Segment.APPS -> appsItems(rules, label, b, nav, open = { sheet = it })
            Segment.PEOPLE -> peopleItems(rules, open = { sheet = it })
            Segment.SPAM -> spamItems(rules, history, setup, spamApp, label, clearApp = { spamApp = null }, open = { sheet = it })
            Segment.HISTORY -> historyItems(history, historyFilter, label, onFilter = { historyFilter = it }, open = { sheet = it }, toApps = { segment = Segment.APPS })
        }
    }

    when (val s = sheet) {
        is AlertSheet.RuleOf -> RuleSheet(
            s.id, nav, setup, b, onDismiss = { sheet = null },
            onSpamRules = { pkg -> sheet = null; spamApp = pkg; segment = Segment.SPAM },
            onDoubleLights = { sheet = AlertSheet.DoubleLights },
            startAdvanced = s.advanced,
            startPicker = s.picker,
            startBlock = s.block,
            startMore = s.more,
        )
        is AlertSheet.AddBlock -> AddRuleSheet(s, setup, onDismiss = { sheet = null })
        is AlertSheet.Entry -> HistorySheet(s.key, label, onDismiss = { sheet = null }, open = { sheet = it })
        AlertSheet.AddPerson -> AddPersonSheet(setup, onDismiss = { sheet = null }) { r -> sheet = AlertSheet.RuleOf(r.id) }
        AlertSheet.AddGroup -> AddGroupSheet(setup, onDismiss = { sheet = null }) { r -> sheet = AlertSheet.RuleOf(r.id) }
        AlertSheet.SpamAlert -> SpamAlertSheet(onDismiss = { sheet = null })
        AlertSheet.HowItWorks -> HowItWorksSheet(onDismiss = { sheet = null })
        AlertSheet.HowBlocking -> HowBlockingSheet(onDismiss = { sheet = null })
        AlertSheet.DoubleLights -> DoubleLightsSheet(onDismiss = { sheet = null })
        AlertSheet.AllowList -> AllowListSheet(onDismiss = { sheet = null })
        null -> Unit
    }
}

/**
 * Puts back the deleted starter rules: the spam filter's ([spam]) or the Apps ones (Phone calls, Messages, OTP
 * codes, Delivery, progress bars, reminders, phone moments), with the lists they use. The snackbar names what
 * came back; Undo takes those rules and lists away again.
 */
fun restore(snacks: com.dotforge.ui.design.Snacks?, spam: Boolean) {
    val missing = AppGraph.rules.missingPresets().filter { RuleEngine.isSpamRule(it) == spam }
    if (missing.isEmpty()) {
        snacks?.show(if (spam) "The starter spam rules are all there" else "The starter app rules are all there")
        return
    }
    val restored = AppGraph.rules.restorePresets(missing)
    snacks?.show(restoredText(restored.rules.map { blockRuleTitle(it) }), undo = { AppGraph.rules.undoRestore(restored) })
}

/** "Restored OTP codes", "Restored OTP codes and Delivery", "Restored OTP codes, Delivery and 2 more". */
fun restoredText(names: List<String>): String = "Restored " + when (names.size) {
    1 -> names[0]
    2 -> "${names[0]} and ${names[1]}"
    else -> "${names[0]}, ${names[1]} and ${names.size - 2} more"
}

/** Row 67 and row 68: what stops alerts working, in words with an icon and one button. */
private fun LazyListScope.banners(b: AlertBanners, setup: Setup, onScreening: () -> Unit, onGlyphSettings: () -> Unit) {
    val list = buildList {
        if (!b.access) add(Triple("Alerts are off. Notification access was turned off.", "Turn on") { setup.needNotificationAccess(); Unit })
        if (b.screeningLost) add(Triple("Spam calls aren't being blocked", "Fix", onScreening))
        when (b.device) {
            DeviceState.OTHER -> add(Triple("DotForge lights the Glyph Matrix on Nothing Phone (3) and Phone (4a) Pro. On this phone you can still design and block spam.", null, {}))
            DeviceState.SERVICE_MISSING -> add(Triple("Update Nothing OS to use the Glyph", "Check for updates") {
                setup.openAccessSettings()
            })
            DeviceState.GLYPH_OFF -> add(Triple("The Glyph is off in Settings", "Open Glyph settings", onGlyphSettings))
            DeviceState.PHONE3 -> Unit
        }
    }
    list.forEachIndexed { i, (text, button, click) ->
        item(key = "banner$i") { StatusBanner(text, Modifier.padding(bottom = Tokens.Gap), button = button, onClick = click) }
    }
}

// ---------------------------------------------------------------- Apps

private fun LazyListScope.appsItems(rules: List<Rule>, label: (String) -> String, b: AlertBanners, nav: Nav, open: (AlertSheet) -> Unit) {
    val calls = rules.firstOrNull { it.id == SimpleRules.PHONE_CALLS }
    val apps = rules.filter(SimpleRules::isAppRule)
    item(key = "apps") {
        RowGroup {
            // every row the same way: where it listens on the left, the glyph it lights and its switch on the right
            if (calls != null) {
                val ringtone = b.ringtoneLights && calls.enabled && calls.callShow != com.dotforge.rules.CallShow.GLYPH
                RuleRow(calls, "Phone calls", if (ringtone) "To show names, set ringtone lights to Sound only" else AlertSentence.summary(calls, hasIcon = ::hasAppIcon), open)
            }
            val lists = AppGraph.rules.lists.value
            apps.forEach { r ->
                RowDivider(leading = true)
                val title = ruleTitle(r, label)
                val warn = b.doubleLights && r.enabled && r.packages.size == 1
                // a list its More conditions use was deleted: that part matches nothing until it is fixed
                val broken = com.dotforge.rules.MoreConditions.missingLists(com.dotforge.rules.MoreConditions.of(r), lists).isNotEmpty()
                when {
                    broken -> RuleRow(r, title, LIST_REMOVED, open, red = true, start = AlertSheet.RuleOf(r.id, more = true))
                    else -> RuleRow(r, title, if (warn) "Nothing's own light shows too · Fix" else AlertSentence.summary(r, hasIcon = ::hasAppIcon), open)
                }
            }
            RowDivider(leading = true)
            AddRow("Add an app") { nav.push(Page.AlertApps("app")) }
        }
    }
    if (apps.isEmpty()) item(key = "apps-empty") { Hint("Add the apps you care about. Each one lights its own glyph until you check.") }
    item(key = "phone-label") { SectionLabel("This phone") }
    item(key = "phone") {
        RowGroup {
            rules.firstOrNull { it.id == SimpleRules.REMINDERS }?.let { r ->
                RuleRow(r, r.name, if (r.enabled) AlertSentence.summary(r) else "Off · Tasks, Keep, Calendar and more", open)
                RowDivider(leading = true)
            }
            val moments = rules.filter { it.moment != null }
            ListRow(
                "Phone moments", subtitle = momentsText(moments), leading = { IconCircle(Icons.Filled.Settings) }, subtitleLines = 3,
                trailing = { Chevron() },
            ) { nav.push(Page.PhoneMoments) }
        }
    }
}

/** "Unlock, Shake" when some are on, else "Off · Unlock, shake, camera…". */
fun momentsText(moments: List<Rule>): String {
    val on = moments.filter { it.enabled }.sortedBy { it.moment!!.ordinal }
    return if (on.isEmpty()) "Off · Unlock, shake, camera…" else on.joinToString(", ") { it.name }
}

/** A rule row: where it listens, its name and line, then its glyph (40 dp still) and its own switch. The row opens the sheet. */
@Composable
private fun RuleRow(r: Rule, title: String, subtitle: String, open: (AlertSheet) -> Unit, red: Boolean = false, start: AlertSheet = AlertSheet.RuleOf(r.id)) {
    ListRow(
        title, subtitle = subtitle, leading = { SourceIcon(r, title) }, subtitleLines = Int.MAX_VALUE,
        subtitleColor = if (red) Tokens.AccentText else Tokens.Secondary,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RulePoster(r, title)
                RowSwitch(r.enabled, title) { AppGraph.rules.upsert(r.copy(enabled = it)) }
            }
        },
    ) { open(start) }
}

// ---------------------------------------------------------------- People

/**
 * People, then Groups: a person's glyph and a Contacts group's glyph show instead of the app's, for calls and
 * messages. Both add the same way, with a row at the end of their list.
 */
private fun LazyListScope.peopleItems(rules: List<Rule>, open: (AlertSheet) -> Unit) {
    val people = rules.filter { SimpleRules.isPersonRule(it) && !SimpleRules.isGroupRule(it) }
    val groups = rules.filter(SimpleRules::isGroupRule)
    if (people.isEmpty() && groups.isEmpty()) {
        item(key = "people-empty") {
            EmptyState("Give someone their own glyph. It shows when they call or message you, in any app.", glyph = "heart")
        }
    }
    item(key = "people") {
        RowGroup {
            people.forEach { r ->
                RuleRow(r, r.name, AlertSentence.summary(r), open)
                RowDivider(leading = true)
            }
            AddRow("Add a person") { open(AlertSheet.AddPerson) }
        }
    }
    item(key = "groups-label") { SectionLabel("Groups") }
    item(key = "groups") {
        RowGroup {
            groups.forEach { r ->
                RuleRow(r, r.name, "Contacts group · " + AlertSentence.summary(r), open)
                RowDivider(leading = true)
            }
            AddRow("Add a group") { open(AlertSheet.AddGroup) }
        }
    }
    item(key = "people-hint") { Hint("A person's glyph shows instead of the app's glyph. A person also comes before their group.") }
}

/**
 * "+ Add a person" (row 57): people who wrote recently first, then Contacts (asked for here, in context), with
 * a search; a name and a number can always be typed. Calls match every number, messages the name apps show.
 */
@Composable
fun AddPersonSheet(setup: Setup, onDismiss: () -> Unit, onAdded: (Rule) -> Unit) {
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    val history by AppGraph.history.entries.collectAsStateWithLifecycle()
    val rules by AppGraph.rules.rules.collectAsStateWithLifecycle()
    val have = rules.filter(SimpleRules::isPersonRule).map { it.name.lowercase() }.toSet()
    val recent = remember(history) { com.dotforge.rules.HistoryRepository.recentSenders(history, null).filterNot { it.chat }.map { it.name } }
        .filterNot { it.lowercase() in have }
    val contacts = if (setup.contacts) rememberContacts() else null
    fun add(n: String, numbers: List<String>) {
        val r = SimpleRules.newPerson(n.trim(), numbers)
        AppGraph.rules.upsert(r)
        onAdded(r)
    }
    FullSheet(onDismiss, "Add a person", confirm = "Add", confirmEnabled = name.isNotBlank(), onConfirm = {
        add(name, listOfNotNull(number.trim().takeIf { it.isNotEmpty() }))
    }) {
        PeoplePicker(
            recent, contacts, picked = emptySet(), multi = false, recentTitle = "Wrote recently",
            onAllowContacts = if (setup.contacts) null else ({ setup.needContacts() }),
        ) { n, numbers -> add(n, numbers) }
        SectionLabel("Or type a name")
        LabeledField("Name", name, { name = it }, placeholder = "As apps show it, like Mom")
        LabeledField("Number", number, { number = it }, placeholder = "Optional", keyboard = KeyboardType.Phone, helper = "Calls from any of their numbers count.")
    }
}

/**
 * "+ Add a group": the Contacts groups on this phone (Contacts asked for here, in context). A group gets one glyph
 * for everyone in it; a person added on their own still wins over it.
 */
@Composable
fun AddGroupSheet(setup: Setup, onDismiss: () -> Unit, groups: List<String>? = null, onAdded: (Rule) -> Unit) {
    val ctx = LocalContext.current
    val rules by AppGraph.rules.rules.collectAsStateWithLifecycle()
    val have = rules.filter(SimpleRules::isGroupRule).map { it.name.lowercase() }.toSet()
    val found = groups ?: remember(setup.contacts) { if (setup.contacts) runCatching { com.dotforge.calls.CallerLookup(ctx).groupTitles() }.getOrDefault(emptyList()) else emptyList() }
    FullSheet(onDismiss, "Add a group", half = true, confirm = null) {
        Hint("One glyph for everyone in a Contacts group, like Family. It shows when they call or message you.")
        when {
            groups == null && !setup.contacts -> StatusBanner("Allow Contacts to see your groups", Modifier.padding(top = Tokens.Small), button = "Allow") { setup.needContacts() }
            found.isEmpty() -> Hint("No groups in Contacts yet. Make one in your Contacts app, then come back.", Modifier.padding(top = Tokens.Small))
            else -> RowGroup(Modifier.padding(top = Tokens.Small)) {
                found.forEachIndexed { i, title ->
                    if (i > 0) RowDivider(leading = true)
                    val added = title.lowercase() in have
                    ListRow(title, subtitle = if (added) "Added" else "Contacts group", leading = { com.dotforge.ui.design.LibraryGlyph("people", still = true) }, enabled = !added) {
                        val r = SimpleRules.newGroup(title)
                        AppGraph.rules.upsert(r)
                        onAdded(r)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- explainers

/** Alerts > ⋮ > How it works (a side panel: explanations come in from the right, edits come up from the bottom): what "until you check" means, which alert shows first, face down, Nothing's lights. */
@Composable
fun HowItWorksSheet(onDismiss: () -> Unit) = com.dotforge.ui.design.EdgeSheet(onDismiss, "How alerts work") {
    HelpPoint(1, "It stays on until you check", "Open or swipe away the notification, open the app, or tap Stop on Home.")
    HelpPoint(2, "It turns off on its own", "After 4 hours, even if you haven't checked. You can change this in Alert settings.")
    HelpPoint(3, "One at a time", "Calls come first, then people, then apps. When several wait, they take turns every 3 seconds.")
    HelpPoint(4, "Face up only", "Nothing hides app lights when the phone is face down or in a pocket.")
    Hint("Tip: set Nothing's own lights to Sound only, so they don't cover yours.", Modifier.padding(top = Tokens.Gap))
}

@Composable
fun HowBlockingSheet(onDismiss: () -> Unit) = com.dotforge.ui.design.EdgeSheet(onDismiss, "What blocking does") {
    HelpPoint(1, "Calls", "They don't ring, and they stay in your call log. A rule can decline them instead.")
    HelpPoint(2, "Messages", "The notification is hidden. The message stays in its app.")
    HelpPoint(3, "Never blocked", "Contacts and repeat callers always get through. A repeat caller rings twice within 3 minutes.")
}

/** Row 51: the steps to stop Nothing lighting on top of us. */
@Composable
fun DoubleLightsSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    com.dotforge.ui.design.EdgeSheet(onDismiss, "Stop double lights") {
        Para(null, "Nothing lights its own glyph on top of yours. Turn it off in three steps.")
        HelpPoint(1, "Tap the button below", "It opens Glyph settings.")
        HelpPoint(2, "Tap Notifications", null)
        HelpPoint(3, "Choose Sound only", "Your phone still makes its sound. Only Nothing's light goes.")
        // the whole path, for finding it by hand
        Hint("Settings > Glyph Interface > Notifications > Sound only", Modifier.padding(top = Tokens.Gap))
        PrimaryButton("Open Glyph settings", Modifier.fillMaxWidth().padding(top = Tokens.Section)) {
            runCatching { ctx.startActivity(NothingSettings.glyphSettings(ctx.packageManager).intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        SecondaryButton("I've done this", Modifier.fillMaxWidth().padding(top = Tokens.Small)) {
            DoubleLights.markDone(ctx)
            onDismiss()
        }
    }
}

@Composable
fun Para(title: String?, text: String) {
    if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Tokens.Gap))
    Text(text, style = MaterialTheme.typography.bodyLarge, color = Tokens.Secondary, modifier = Modifier.padding(top = Tokens.Tiny))
}

/** A numbered point of a help sheet: its number in a small circle, a one-line heading, and one or two short sentences. */
@Composable
fun HelpPoint(number: Int, title: String, text: String?) {
    Row(Modifier.fillMaxWidth().padding(top = Tokens.Gutter), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(28.dp).background(Tokens.Raised, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("$number", style = MaterialTheme.typography.labelLarge) }
        androidx.compose.foundation.layout.Column(Modifier.weight(1f).padding(start = Tokens.Gap)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (text != null) Text(text, style = MaterialTheme.typography.bodyLarge, color = Tokens.Secondary, modifier = Modifier.padding(top = 2.dp))
        }
    }
}
