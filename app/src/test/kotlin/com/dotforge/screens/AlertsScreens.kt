package com.dotforge.screens

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.dotforge.AppGraph
import com.dotforge.rules.BlockPattern
import com.dotforge.rules.GlyphChoice
import com.dotforge.rules.HistoryEntry
import com.dotforge.rules.Outcome
import com.dotforge.rules.PatternType
import com.dotforge.rules.SimpleRules
import com.dotforge.rules.WordKind
import com.dotforge.rules.Where
import com.dotforge.ui.AppEntry
import com.dotforge.ui.Nav
import com.dotforge.ui.Setup
import com.dotforge.ui.Tab
import com.dotforge.ui.alerts.AlertAppsPage
import com.dotforge.ui.AppRoot
import com.dotforge.ui.alerts.AlertBanners
import com.dotforge.ui.alerts.ContactEntry
import com.dotforge.ui.alerts.LocalContacts
import com.dotforge.ui.alerts.AlertSettingsPage
import com.dotforge.ui.alerts.AlertSheet
import com.dotforge.ui.alerts.AlertsScreen
import com.dotforge.ui.alerts.DeviceState
import com.dotforge.ui.alerts.QuietPage
import com.dotforge.ui.alerts.TryItSheet
import com.dotforge.ui.alerts.WhoWinsPage
import com.dotforge.ui.design.UndoSnackbarHost
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every screen and state of Alerts: the four segments, the one sheet and its pickers, Spam, History, the pages. */
abstract class AlertsScreens : ScreenshotTest() {
    private val f = "alerts"
    private val ok = AlertBanners(device = DeviceState.PHONE3, access = true, doubleLights = false, ringtoneLights = false)

    private val contacts = listOf(
        ContactEntry("Aarav", listOf("+91 98100 11111")), ContactEntry("Dad", listOf("+44 7700 900456")),
        ContactEntry("Meera", listOf("+91 98100 22222")), ContactEntry("Mom", listOf("+44 7700 900123")),
        ContactEntry("Priya", listOf("+91 98100 33333")), ContactEntry("Rohan", listOf("+91 98100 44444")),
    )

    /** A SIM from India, so numbers read +91 (row 45). */
    private fun indianSim() {
        val tm = activity.getSystemService(android.telephony.TelephonyManager::class.java)
        org.robolectric.Shadows.shadowOf(tm).setSimCountryIso("in")
    }

    private fun setup(contactsOn: Boolean = false): Setup {
        if (contactsOn) org.robolectric.Shadows.shadowOf(activity.application).grantPermissions(android.Manifest.permission.READ_CONTACTS)
        return Setup(activity)
    }

    private fun alerts(
        nav: Nav = Nav(Tab.ALERTS), banners: AlertBanners = ok, start: AlertSheet? = null, request: String? = null,
        contactsOn: Boolean = false, over: (@androidx.compose.runtime.Composable () -> Unit)? = null,
    ) {
        indianSim()
        nav.alertsRequest = request
        val setup = setup(contactsOn)
        show {
            androidx.compose.runtime.CompositionLocalProvider(LocalContacts provides contacts) {
                UndoSnackbarHost(bottomBar = true) { AlertsScreen(nav, setup, rememberLazyListState(), banners, start) }
                over?.invoke()
            }
        }
    }

    private val now = System.currentTimeMillis()
    private val wa = SimpleRules.newApp("com.whatsapp", "WhatsApp").copy(id = "wa")
    private val mom = SimpleRules.newPerson("Mom", listOf("+44 7700 900123"), GlyphChoice.icon("heart")).copy(id = "person-mom")

    private fun manyApps() {
        AppGraph.rules.upsert(SimpleRules.newApp("com.slack", "Slack").copy(id = "slack", enabled = false))
        AppGraph.rules.upsert(SimpleRules.withShowFor(SimpleRules.newApp("com.google.android.gm", "Gmail", GlyphChoice.icon("mail")), 10).copy(id = "gmail"))
        AppGraph.rules.upsert(SimpleRules.newApp("org.telegram.messenger", "Telegram").copy(id = "tg"))
        AppGraph.rules.upsert(wa)
    }

    private fun people() {
        AppGraph.rules.upsert(SimpleRules.newPerson("Priya", glyph = GlyphChoice(com.dotforge.rules.GlyphStyle.NAME)).copy(id = "person-priya"))
        AppGraph.rules.upsert(SimpleRules.newPerson("Dad", listOf("+44 7700 900456"), GlyphChoice.icon("star")).copy(id = "person-dad", callRingtone = "content://x", callRingtoneName = "Pong"))
        AppGraph.rules.upsert(mom)
    }

    private fun blockRules() {
        AppGraph.rules.upsert(SimpleRules.blockRule(BlockPattern(PatternType.STARTS, "140", setOf(Where.CALLS, Where.SMS)), id = "block-140").copy(name = "Starts with 140"))
        AppGraph.rules.upsert(SimpleRules.blockRule(BlockPattern(PatternType.WORDS, "loan, lottery", setOf(Where.SMS, Where.WHATSAPP)), id = "block-loan"))
        AppGraph.rules.upsert(SimpleRules.blockRule(BlockPattern(PatternType.ENDS, "0000", setOf(Where.CALLS)), id = "block-0000").copy(enabled = false))
    }

    private fun history() {
        val h = AppGraph.history
        val min = 60_000L
        h.add(HistoryEntry("e1", now - 5 * min, Outcome.LIT, "App icon · until you check", "WhatsApp", "com.whatsapp", "Ravi", "Are you home?", sender = "Ravi", ruleId = "wa"))
        h.add(HistoryEntry("e2", now - 30 * min, Outcome.BLOCKED, "starts with 140", "Phone", "", "+91 140 555 0101", number = "+911405550101", call = true, ruleId = "block-140", rule = "Starts with 140"))
        h.add(HistoryEntry("e3", now - 50 * min, Outcome.SKIPPED, "Quiet", "Gmail", "com.google.android.gm", "Bank", "Your statement is ready", sender = "Bank", ruleId = "gmail"))
        h.add(HistoryEntry("e4", now - 70 * min, Outcome.SKIPPED, "phone face down", "Telegram", "org.telegram.messenger", "Sam", "lol", sender = "Sam", ruleId = "tg"))
        h.add(HistoryEntry("e7", now - 90 * min, Outcome.LIT, "App icon · until you check", "WhatsApp", "com.whatsapp", "Family", "Dinner at 8", sender = "Aunt Lata", ruleId = "wa"))
        h.add(HistoryEntry("e8", now - 100 * min, Outcome.LIT, "App icon · until you check", "WhatsApp", "com.whatsapp", "AX-LOANS", "Pre-approved loan of 5 lakh", sender = "AX-LOANS", ruleId = "wa"))
        h.add(HistoryEntry("e5", now - 26 * 60 * min, Outcome.BLOCKED, "mentions “loan, lottery”", "Messages", "com.google.android.apps.messaging", "AX-LOANS", "Pre-approved loan", ruleId = "block-loan"))
        h.add(HistoryEntry("e6", now - 27 * 60 * min, Outcome.LIT, "Heart glyph · until you check", "WhatsApp", "com.whatsapp", "Mom", "Call me", sender = "Mom", ruleId = "person-mom"))
    }

    private fun sheet(id: String, banners: AlertBanners = ok, advanced: Boolean = false, picker: WordKind? = null, block: Boolean = false, request: String? = null, contactsOn: Boolean = false) =
        alerts(banners = banners, start = AlertSheet.RuleOf(id, advanced, picker, block), request = request, contactsOn = contactsOn)

    // ---------------------------------------------------------------- Apps

    @Test fun apps() {
        alerts()
        capture(f, "01-apps")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Phone moments"))
        capture(f, "02-apps-this-phone")
    }

    @Test fun appsMany() {
        manyApps()
        AppGraph.rules.rules.value.firstOrNull { it.id == SimpleRules.REMINDERS }?.let { AppGraph.rules.upsert(it.copy(enabled = true)) }
        alerts(banners = ok.copy(doubleLights = true))
        capture(f, "03-apps-many-double-lights")
    }

    @Test fun appsEmpty() {
        AppGraph.rules.rules.value.filter(SimpleRules::isAppRule).forEach { AppGraph.rules.delete(it.id) }
        alerts()
        capture(f, "04-apps-empty")
    }

    @Test fun alertsOff() {
        alerts(banners = ok.copy(access = false, screeningLost = true))
        capture(f, "05-banner-alerts-off-screening")
    }

    @Test fun notPhone3() {
        alerts(banners = ok.copy(device = DeviceState.OTHER))
        capture(f, "06-banner-not-phone3")
    }

    @Test fun glyphOff() {
        alerts(banners = ok.copy(device = DeviceState.GLYPH_OFF))
        capture(f, "07-banner-glyph-off")
    }

    /** The real app: Alerts with the bottom bar. */
    @Test fun bottomBar() {
        manyApps()
        indianSim()
        val setup = Setup(activity)
        show { AppRoot(Nav(Tab.ALERTS), setup) }
        capture(f, "08-tab-with-bottom-bar")
    }

    @Test fun removeAppUndo() {
        manyApps()
        sheet("wa")
        rule.onAllNodes(hasScrollAction() and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)).onLast().performScrollToNode(hasText("Remove WhatsApp"))
        rule.onNodeWithText("Remove WhatsApp").performClick()
        capture(f, "09-app-removed-undo")
    }

    // ---------------------------------------------------------------- People

    @Test fun peopleEmpty() {
        alerts(request = "people")
        capture(f, "10-people-empty")
    }

    @Test fun peopleMany() {
        people()
        alerts(request = "people")
        capture(f, "11-people")
    }

    @Test fun addPersonDenied() {
        alerts(request = "people", start = AlertSheet.AddPerson)
        capture(f, "12-add-person-contacts-denied")
    }

    @Test fun addPersonContacts() {
        history()
        alerts(request = "people", start = AlertSheet.AddPerson, contactsOn = true)
        capture(f, "13-add-person-contacts")
        rule.onNode(hasSetTextAction() and hasContentDescription("Search or type a name")).performTextInput("ro")
        capture(f, "14-add-person-search")
    }

    // ---------------------------------------------------------------- the one sheet

    @Test fun sheetApp() {
        manyApps()
        blockRules()
        sheet("wa")
        capture(f, "20-sheet-app")
        rule.onAllNodes(hasScrollAction() and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)).onLast().performScrollToNode(hasText("Remove WhatsApp"))
        capture(f, "21-sheet-app-bottom")
    }

    @Test fun sheetAdvanced() {
        AppGraph.rules.upsert(SimpleRules.withWords(SimpleRules.withRemind(wa, 5), listOf("urgent")))
        sheet("wa", advanced = true)
        rule.onAllNodes(hasScrollAction() and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)).onLast().performScrollToNode(hasText("Which alert shows first"))
        capture(f, "22-sheet-app-advanced")
    }

    @Test fun sheetDoubleLights() {
        AppGraph.rules.upsert(wa)
        sheet("wa", banners = ok.copy(doubleLights = true))
        capture(f, "23-sheet-app-double-lights")
    }

    @Test fun sheetPhoneCalls() {
        sheet(SimpleRules.PHONE_CALLS, banners = ok.copy(ringtoneLights = true))
        capture(f, "24-sheet-phone-calls-sound-only")
        rule.onNodeWithText("Name").performClick()
        capture(f, "25-sheet-phone-calls-name")
    }

    @Test fun sheetPerson() {
        people()
        sheet("person-mom", request = "people")
        capture(f, "26-sheet-person")
    }

    @Test fun sheetReminders() {
        sheet(SimpleRules.REMINDERS)
        capture(f, "27-sheet-reminders")
    }

    @Test fun sheetMoment() {
        sheet("moment-alarm")
        capture(f, "28-sheet-moment-alarm")
    }

    /** "When Dad calls" needs Call screening for his Glyph ringtone. */
    @Test fun sheetPersonNeedsScreening() {
        people()
        sheet("person-dad", request = "people")
        capture(f, "29-sheet-person-needs-call-screening")
    }

    @Test fun pickerGlyph() {
        AppGraph.rules.upsert(wa)
        sheet("wa", picker = WordKind.GLYPH)
        capture(f, "30-picker-glyph")
    }

    /** How long is chosen right in the rule sheet (chips), not in a second sheet. */
    @Test fun pickerShowFor() {
        AppGraph.rules.upsert(wa)
        sheet("wa")
        scrollSheetTo("Remind me")
        capture(f, "31-show-for-inline")
    }

    @Test fun pickerSound() {
        AppGraph.rules.upsert(wa)
        sheet("wa", picker = WordKind.SOUND)
        capture(f, "32-picker-sound")
    }

    @Test fun pickerWho() {
        history()
        AppGraph.rules.upsert(SimpleRules.withPeople(wa, listOf("Mom", "Sam")))
        sheet("wa", picker = WordKind.WHO, contactsOn = true)
        capture(f, "33-picker-from")
    }

    @Test fun tryItCountdown() {
        AppGraph.rules.upsert(wa)
        rule.mainClock.autoAdvance = false
        alerts(over = { TryItSheet(wa, "WhatsApp", DeviceState.PHONE3, onDismiss = {}) })
        rule.mainClock.advanceTimeBy(500)
        capture(f, "34-try-it-countdown")
    }

    @Test fun tryItNotPhone3() {
        alerts(request = "people", over = { TryItSheet(mom, "Mom", DeviceState.OTHER, onDismiss = {}, startAt = 0) })
        capture(f, "35-try-it-on-screen-only")
    }

    @Test fun tryItFaceDown() {
        AppGraph.rules.upsert(wa)
        alerts(over = { TryItSheet(wa, "WhatsApp", DeviceState.PHONE3, onDismiss = {}, startAt = 0, faceDownNow = true) })
        capture(f, "36-try-it-face-down")
    }

    @Test fun tryItBusy() {
        AppGraph.rules.upsert(wa)
        alerts(over = { TryItSheet(wa, "WhatsApp", DeviceState.PHONE3, onDismiss = {}, startAt = 0, busyNow = "a call") })
        capture(f, "37-try-it-glyph-busy")
    }

    @Test fun blockSenders() {
        manyApps()
        history()
        sheet("wa", block = true)
        capture(f, "38-block-sender-or-group")
        rule.onAllNodes(hasText("AX-LOANS")).onFirst().performClick()
        capture(f, "39-block-sender-undo")
    }

    // ---------------------------------------------------------------- Spam

    @Test fun spam() {
        alerts(request = "spam")
        capture(f, "40-spam")
    }

    @Test fun spamRules() {
        blockRules()
        history()
        AppGraph.rules.addToList(com.dotforge.rules.RuleEngine.ALLOWED, "+919810055555")
        alerts(request = "spam")
        capture(f, "41-spam-rules-counts")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Fake caller ID"))
        capture(f, "42-spam-let-through-community")
    }

    @Test fun spamForAnApp() {
        blockRules()
        alerts(request = "spam:com.whatsapp")
        capture(f, "43-spam-for-whatsapp")
    }

    @Test fun addRule() {
        alerts(request = "spam", start = AlertSheet.AddBlock())
        capture(f, "44-add-rule-empty")
        rule.onNode(hasSetTextAction()).performTextInput("14")
        capture(f, "44b-add-rule-typed-short")
    }

    @Test fun addRuleValid() {
        blockRules()
        history()
        alerts(request = "spam", start = AlertSheet.AddBlock(editId = "block-140"))
        capture(f, "45-add-rule-valid")
    }

    @Test fun spamAlert() {
        alerts(request = "spam", start = AlertSheet.SpamAlert)
        capture(f, "46-spam-alert-sheet")
    }

    @Test fun howBlocking() {
        alerts(request = "spam", start = AlertSheet.HowBlocking)
        capture(f, "47-what-blocking-does")
    }

    @Test fun letThrough() {
        AppGraph.rules.addToList(com.dotforge.rules.RuleEngine.ALLOWED, "+919810055555")
        AppGraph.rules.addToList(com.dotforge.rules.RuleEngine.ALLOWED, "HDFC-BANK")
        alerts(request = "spam", start = AlertSheet.AllowList)
        capture(f, "48-let-through-list")
    }

    // ---------------------------------------------------------------- More conditions (any field, all or any, named lists)

    private val mc = com.dotforge.rules.MoreConditions
    private val three = com.dotforge.filter.Group(
        true,
        listOf(
            mc.condition(com.dotforge.rules.MoreConditions.Pick.TITLE, com.dotforge.rules.MoreConditions.Test.CONTAINS, "OTP"),
            mc.condition(com.dotforge.rules.MoreConditions.Pick.SENDER, com.dotforge.rules.MoreConditions.Test.IS_NOT, "Bank"),
            mc.condition(com.dotforge.rules.MoreConditions.Pick.TEXT, com.dotforge.rules.MoreConditions.Test.NOT_IN_LIST, list = "Loans"),
        ),
    )

    private fun loansList() = AppGraph.rules.putList(com.dotforge.filter.NamedList("Loans", listOf("loan", "credit", "pre-approved")))

    private fun scrollSheetTo(text: String) =
        rule.onNode(hasScrollAction() and androidx.compose.ui.test.hasAnyDescendant(hasText(text))).performScrollToNode(hasText(text))

    private fun builder(g: com.dotforge.filter.Group, edit: Int? = null, list: String? = null, base: com.dotforge.rules.Rule = wa) {
        AppGraph.rules.upsert(base)
        alerts(over = {
            com.dotforge.ui.alerts.ConditionsSheet(
                g, calls = false, apps = true, blocking = false, preview = { mc.with(wa, it) }, onDismiss = {}, startEdit = edit, startList = list,
            ) {}
        })
    }

    @Test fun moreConditionsRow() {
        manyApps()
        AppGraph.rules.upsert(mc.with(wa, three.copy(conditions = three.conditions.take(2))))
        sheet("wa", advanced = true)
        scrollSheetTo("Filter by sender, title or text")
        capture(f, "49-sheet-app-more-conditions-row")
    }

    @Test fun moreConditionsEmpty() {
        builder(com.dotforge.filter.Group())
        capture(f, "49b-more-conditions-empty")
    }

    @Test fun moreConditionsThree() {
        loansList()
        history()
        builder(three)
        capture(f, "49c-more-conditions-three")
    }

    @Test fun moreConditionsEditor() {
        loansList()
        builder(three, edit = 2)
        capture(f, "49d-condition-editor-list")
    }

    @Test fun moreConditionsListEditor() {
        loansList()
        builder(three, edit = 2, list = "Loans")
        capture(f, "49e-list-editor")
    }

    @Test fun spamRuleWithConditions() {
        history()
        val unknown = com.dotforge.filter.Group(true, listOf(mc.condition(com.dotforge.rules.MoreConditions.Pick.CONTACTS, com.dotforge.rules.MoreConditions.Test.NOT_IN_CONTACTS)))
        AppGraph.rules.upsert(SimpleRules.blockRule(BlockPattern(PatternType.WORDS, "loan", setOf(Where.SMS, Where.WHATSAPP)), id = "block-loan-unknown", more = unknown))
        alerts(request = "spam", start = AlertSheet.AddBlock(editId = "block-loan-unknown"))
        scrollSheetTo("Filter by sender, title or text")
        capture(f, "49f-spam-rule-with-conditions")
        alerts(request = "spam")
        capture(f, "49g-spam-rule-row-with-conditions")
    }

    @Test fun spamCallSwitches() {
        alerts(request = "spam")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Fake caller ID"))
        capture(f, "49h-spam-strangers-and-hidden-callers")
    }

    /** A Contacts part with History but no Contacts: "Can't count this part yet", never 0. */
    @Test fun moreConditionsCantCount() {
        history()
        builder(com.dotforge.filter.Group(true, listOf(mc.condition(com.dotforge.rules.MoreConditions.Pick.CONTACTS, com.dotforge.rules.MoreConditions.Test.NOT_IN_CONTACTS))))
        capture(f, "49i-more-conditions-cant-count")
    }

    // ---------------------------------------------------------------- what moved out of Old screens

    @Test fun whenRow() {
        AppGraph.rules.upsert(SimpleRules.withLocked(SimpleRules.withTimes(wa, listOf(1, 2, 3, 4, 5), "09:00-18:00"), true))
        sheet("wa", advanced = true)
        scrollSheetTo("Days and hours")
        capture(f, "70-sheet-app-when-row")
        rule.onNodeWithText("Days and hours").performClick()
        scrollSheetTo("Only when the phone is locked")
        capture(f, "70b-when-sheet-only-when-locked")
    }

    @Test fun phoneCallsMissedAndScreened() {
        AppGraph.calls.updateSettings { it.copy(missedGlyph = true) }
        try {
            sheet(SimpleRules.PHONE_CALLS)
            scrollSheetTo("Calls DotForge stopped")
            capture(f, "71-sheet-phone-calls-missed-and-stopped")
            rule.onNodeWithText("Missed calls").performClick()
            scrollSheetTo("Timing")
            capture(f, "71b-missed-calls-sheet")
        } finally {
            AppGraph.calls.updateSettings { it.copy(missedGlyph = false) }
        }
    }

    @Test fun screenedCalls() {
        alerts(over = { com.dotforge.ui.alerts.ScreenedCallSheet(onDismiss = {}) })
        capture(f, "71c-screened-calls-sheet")
    }

    @Test fun missedCallsOff() {
        alerts(over = { com.dotforge.ui.alerts.MissedCallSheet(onDismiss = {}) })
        capture(f, "71d-missed-calls-sheet-off")
    }

    @Test fun peopleWithAGroup() {
        people()
        AppGraph.rules.upsert(SimpleRules.newGroup("Family").copy(id = SimpleRules.GROUP_PREFIX + "family"))
        alerts(request = "people")
        capture(f, "72-people-with-a-group")
    }

    @Test fun addGroup() {
        alerts(request = "people", over = { com.dotforge.ui.alerts.AddGroupSheet(setup(), onDismiss = {}, groups = listOf("Family", "Friends", "Work")) {} })
        capture(f, "72b-add-group")
        alerts(request = "people", start = AlertSheet.AddGroup)
        capture(f, "72c-add-group-contacts-denied")
    }

    @Test fun sheetGroup() {
        AppGraph.rules.upsert(SimpleRules.newGroup("Family").copy(id = SimpleRules.GROUP_PREFIX + "family"))
        sheet(SimpleRules.GROUP_PREFIX + "family", request = "people")
        capture(f, "72d-sheet-group")
    }

    private fun screening() =
        org.robolectric.Shadows.shadowOf(activity.getSystemService(android.app.role.RoleManager::class.java)).addHeldRole(android.app.role.RoleManager.ROLE_CALL_SCREENING)

    @Test fun addRuleWhatToDo() {
        screening()
        alerts(request = "spam", start = AlertSheet.AddBlock())
        rule.onNode(hasSetTextAction() and hasContentDescription("Number")).performTextInput("140555")
        scrollSheetTo("Decline")
        rule.onNodeWithText("Decline").performClick()
        scrollSheetTo("The notification is hidden.")
        capture(f, "73-add-rule-what-to-do-decline")
    }

    /** Without the call screening role the call choices wait for it, and say why. */
    @Test fun addRuleNeedsCallScreening() {
        alerts(request = "spam", start = AlertSheet.AddBlock())
        rule.onNode(hasSetTextAction() and hasContentDescription("Number")).performTextInput("140555")
        scrollSheetTo("The notification is hidden.")
        capture(f, "73d-add-rule-needs-call-screening")
    }

    @Test fun spamMenuRestore() {
        AppGraph.rules.delete(com.dotforge.rules.RuleEngine.HIDDEN_CALLS)
        alerts(request = "spam")
        rule.onNode(hasContentDescription("More options")).performClick()
        capture(f, "73b-spam-menu-restore-starter-spam-rules")
        rule.onNodeWithText("Restore starter spam rules").performClick()
        capture(f, "73c-starter-spam-rules-restored-undo")
    }

    @Test fun appsMenuRestore() {
        AppGraph.rules.delete("preset-otp")
        AppGraph.rules.delete("preset-delivery")
        alerts()
        rule.onNode(hasContentDescription("More options")).performClick()
        capture(f, "73e-apps-menu-restore-starter-app-rules")
        rule.onNodeWithText("Restore starter app rules").performClick()
        capture(f, "73f-starter-app-rules-restored-undo")
    }

    /** Strangers switched on with neither Contacts nor Call screening: what each needs, in red, with Allow. */
    @Test fun spamStrangersNeedPermissions() {
        listOf(com.dotforge.rules.RuleEngine.UNKNOWN_CALLS, com.dotforge.rules.RuleEngine.UNKNOWN_SENDERS, com.dotforge.rules.RuleEngine.HIDDEN_CALLS).forEach { id ->
            AppGraph.rules.rules.value.firstOrNull { it.id == id }?.let { AppGraph.rules.upsert(it.copy(enabled = true)) }
        }
        alerts(request = "spam")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Fake caller ID"))
        capture(f, "74-spam-strangers-need-contacts-and-call-screening")
    }

    @Test fun alwaysLetThrough() {
        AppGraph.rules.addToList(com.dotforge.rules.RuleEngine.ALLOWED, "+919810055555")
        alerts(request = "spam", start = AlertSheet.AllowList)
        capture(f, "74b-always-let-through")
    }

    // ---------------------------------------------------------------- lists in use

    private val notBank = mc.condition(com.dotforge.rules.MoreConditions.Pick.SENDER, com.dotforge.rules.MoreConditions.Test.NOT_IN_LIST, list = "Banks")

    private fun banksInUse() {
        AppGraph.rules.putList(com.dotforge.filter.NamedList("Banks", listOf("HDFC", "ICICI", "SBI")))
        AppGraph.rules.upsert(mc.with(wa, com.dotforge.filter.Group(true, listOf(notBank))))
        AppGraph.rules.upsert(SimpleRules.blockRule(BlockPattern(PatternType.WORDS, "loan", setOf(Where.SMS)), id = "block-banks", more = com.dotforge.filter.Group(true, listOf(notBank))))
    }

    @Test fun listInUse() {
        banksInUse()
        // WhatsApp's own rule and the "loan" block rule both use "Banks"
        builder(com.dotforge.filter.Group(true, listOf(notBank)), edit = 0, list = "Banks", base = mc.with(wa, com.dotforge.filter.Group(true, listOf(notBank))))
        capture(f, "75-list-used-by-2-rules")
        rule.onNodeWithText("Delete “Banks”").performClick()
        capture(f, "75b-list-deleted-undo")
    }

    @Test fun listRemoved() {
        banksInUse()
        AppGraph.rules.deleteList("Banks")
        builder(com.dotforge.filter.Group(true, listOf(notBank)))
        capture(f, "75c-condition-list-removed")
        rule.onNodeWithText("List removed · Fix").performClick()
        capture(f, "75d-condition-editor-list-removed")
    }

    @Test fun listRemovedRows() {
        banksInUse()
        AppGraph.rules.deleteList("Banks")
        alerts()
        capture(f, "75e-app-row-list-removed")
        alerts(request = "spam")
        capture(f, "75f-block-rule-list-removed")
    }

    @Test fun newList() {
        builder(com.dotforge.filter.Group(true, listOf(mc.condition(com.dotforge.rules.MoreConditions.Pick.TEXT, com.dotforge.rules.MoreConditions.Test.IN_LIST))), edit = 0, list = "")
        rule.onNode(hasSetTextAction() and hasContentDescription("Name")).performTextInput("Greetings")
        rule.onNode(hasSetTextAction() and hasContentDescription("Entries")).performTextInput("good morning, happy birthday, best wishes,\nhappy new year, congratulations")
        capture(f, "75g-new-list-entries-grow")
    }

    @Test fun callsOnlyTakesOut() {
        alerts(
            request = "spam",
            start = AlertSheet.AddBlock(more = com.dotforge.filter.Group(true, listOf(mc.condition(com.dotforge.rules.MoreConditions.Pick.TITLE, com.dotforge.rules.MoreConditions.Test.CONTAINS, "OTP")))),
        )
        rule.onNode(hasSetTextAction() and hasContentDescription("Number")).performTextInput("140555")
        scrollSheetTo("SMS")
        rule.onNodeWithText("SMS").performClick()
        scrollSheetTo("Silence")
        capture(f, "76-add-rule-calls-only-took-out-undo")
    }

    @Test fun groupAdvanced() {
        AppGraph.rules.upsert(SimpleRules.newGroup("Family").copy(id = SimpleRules.GROUP_PREFIX + "family"))
        sheet(SimpleRules.GROUP_PREFIX + "family", request = "people", advanced = true)
        rule.onAllNodes(hasScrollAction() and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)).onLast().performScrollToNode(hasText("Which alert shows first"))
        capture(f, "72f-sheet-group-advanced")
    }

    @Test fun addGroupNone() {
        alerts(request = "people", over = { com.dotforge.ui.alerts.AddGroupSheet(setup(), onDismiss = {}, groups = emptyList()) {} })
        capture(f, "72e-add-group-no-contacts-groups")
    }

    // ---------------------------------------------------------------- History

    @Test fun historyEmpty() {
        alerts(request = "history")
        capture(f, "50-history-empty")
    }

    @Test fun historyAll() {
        blockRules()
        manyApps()
        people()
        history()
        alerts(request = "history")
        capture(f, "51-history-all")
        rule.onAllNodesWithText("Blocked").onFirst().performClick()
        capture(f, "52-history-blocked")
    }

    @Test fun historyEntryBlocked() {
        blockRules()
        history()
        alerts(request = "history", start = AlertSheet.Entry("e2"))
        capture(f, "53-history-entry-blocked-call")
    }

    @Test fun historyEntryLit() {
        manyApps()
        history()
        alerts(request = "history", start = AlertSheet.Entry("e1"))
        capture(f, "54-history-entry-lit")
        rule.onNodeWithText("Block Ravi").performClick()
        capture(f, "54b-history-blocked-undo")
    }

    @Test fun historyMenu() {
        history()
        alerts(request = "history")
        rule.onNodeWithText("History").assertExists()
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("More options")).onFirst().performClick()
        capture(f, "55-history-menu-clear")
        rule.onNodeWithText("Clear history").performClick()
        capture(f, "56-history-cleared-undo")
    }

    // ---------------------------------------------------------------- pages and sheets

    private val apps = listOf(
        AppEntry("com.google.android.calendar", "Calendar"), AppEntry("com.google.android.gm", "Gmail"),
        AppEntry("com.instagram.android", "Instagram"), AppEntry("com.google.android.apps.messaging", "Messages"),
        AppEntry("com.slack", "Slack"), AppEntry("org.telegram.messenger", "Telegram"), AppEntry("com.whatsapp", "WhatsApp"),
        AppEntry("com.zomato", "Zomato"),
    )

    @Test fun addAppLoading() {
        rule.mainClock.autoAdvance = false
        show { AlertAppsPage("app", Nav(Tab.ALERTS), preset = null, loading = true) }
        capture(f, "60-add-app-loading")
    }

    @Test fun addApp() {
        manyApps()
        history()
        show { UndoSnackbarHost { AlertAppsPage("app", Nav(Tab.ALERTS), preset = apps) } }
        capture(f, "61-add-app")
    }

    @Test fun addAppNone() {
        show { AlertAppsPage("app", Nav(Tab.ALERTS), preset = emptyList(), loading = true) }
        capture(f, "62-add-app-couldnt-list")
    }

    @Test fun alertSettings() {
        show { AlertSettingsPage(Nav(Tab.ALERTS)) }
        capture(f, "63-alert-settings")
    }

    @Test fun quiet() {
        AppGraph.filters.updateFilters { it.copy(quiet = it.quiet.copy(enabled = true, start = 23 * 60, end = 7 * 60)) }
        show { QuietPage(Nav(Tab.ALERTS)) }
        capture(f, "64-quiet")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Repeat callers"))
        capture(f, "65-quiet-bottom")
    }

    @Test fun quietTimePicker() {
        AppGraph.filters.updateFilters { it.copy(quiet = it.quiet.copy(enabled = true, start = 23 * 60, end = 7 * 60)) }
        show { QuietPage(Nav(Tab.ALERTS)) }
        rule.onNodeWithText("From").performClick()
        capture(f, "64b-quiet-time-picker")
    }

    @Test fun whoWins() {
        manyApps()
        people()
        show { WhoWinsPage(Nav(Tab.ALERTS)) }
        capture(f, "66-who-wins")
    }

    @Test fun howItWorks() {
        alerts(start = AlertSheet.HowItWorks)
        capture(f, "67-how-it-works")
    }

    @Test fun doubleLights() {
        alerts(start = AlertSheet.DoubleLights)
        capture(f, "68-stop-double-lights")
    }

    @Test fun phoneMoments() {
        AppGraph.rules.rules.value.firstOrNull { it.id == "moment-unlock" }?.let { AppGraph.rules.upsert(it.copy(enabled = true)) }
        val setup = Setup(activity)
        show { com.dotforge.ui.alerts.PhoneMomentsPage(Nav(Tab.ALERTS), setup, ok) }
        capture(f, "69-phone-moments")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ScreenshotApp::class, qualifiers = "w412dp-h917dp-xxhdpi")
class AlertsPhone3 : AlertsScreens() {
    override val sizeName = "412x917"
    override val fontScale = 1f
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ScreenshotApp::class, qualifiers = "w360dp-h640dp-xhdpi")
class AlertsSmall13 : AlertsScreens() {
    override val sizeName = "360x640-font1.3"
    override val fontScale = 1.3f
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ScreenshotApp::class, qualifiers = "w412dp-h917dp-xxhdpi")
class AlertsPhone3Font2 : AlertsScreens() {
    override val sizeName = "412x917-font2"
    override val fontScale = 2f
}
