package com.dotforge.calls

import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.telecom.TelecomManager
import com.dotforge.AppGraph
import com.dotforge.device.Effects
import com.dotforge.engine.AlertGlyph
import com.dotforge.engine.AlertQueue
import com.dotforge.engine.Until
import com.dotforge.filter.Caller
import com.dotforge.filter.FilterActions
import com.dotforge.filter.PhoneState
import com.dotforge.filter.Subject
import com.dotforge.rules.Action
import com.dotforge.rules.RuleEngine

/**
 * Screens incoming calls with the rules for calls, the same engine and spam rules as notifications (DotForge
 * must hold the call screening role). Lets a call ring, silences or rejects it; blocked calls go to the Spam
 * log with a short glyph. Android only passes calls from saved contacts to a screening app that can read
 * Contacts.
 */
class GlyphCallScreeningService : CallScreeningService() {
    private val lookup by lazy { CallerLookup(this) }
    private val main = Handler(Looper.getMainLooper())

    override fun onScreenCall(details: Call.Details) {
        if (details.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(details, CallResponse.Builder().build())
            return
        }
        Thread({
            // Telecom waits for exactly one answer: give it one even if anything below throws, and never let an
            // error here take the whole app (and its notification listener) down while the phone rings
            val answered = java.util.concurrent.atomic.AtomicBoolean(false)
            val respond: (CallResponse) -> Unit = { r -> if (answered.compareAndSet(false, true)) respondToCall(details, r) }
            try {
                screen(details, respond)
            } catch (t: Throwable) {
                android.util.Log.w("DotForge", "Call screening failed; letting the call ring", t)
            } finally {
                if (!answered.get()) runCatching { respond(CallResponse.Builder().build()) }
            }
        }, "DotForgeScreen").start()
    }

    private fun isEmergency(raw: String): Boolean =
        raw.isNotBlank() && runCatching { getSystemService(android.telephony.TelephonyManager::class.java)?.isEmergencyNumber(raw) == true }.getOrDefault(false)

    private fun screen(details: Call.Details, respond: (CallResponse) -> Unit) {
        val calls = AppGraph.calls
        val raw = details.handle?.schemeSpecificPart.orEmpty()
        val hidden = details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED || raw.isBlank()
        val number = if (hidden) null else lookup.key(raw)
        val nowMs = System.currentTimeMillis()
        val window = calls.settings.value.repeatMinutes * 60_000L
        val conditions = FilterActions.conditions(this)
        var caller: Caller? = null
        val subject = Subject(
            isCall = true,
            app = "phone",
            appLabel = "Phone",
            number = number,
            fromPerson = !hidden,
            hidden = hidden,
            unverified = details.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED,
            at = conditions.now,
            region = lookup.region(),
            contact = { if (hidden) null else lookup.caller(raw).also { caller = it } },
            repeated = { isRepeatedCall(number, nowMs, calls.recent, window) },
            spamList = AppGraph.spamList::contains,
            state = { PhoneState(conditions.locked, conditions.dnd, conditions.charging, AppGraph.filters.filters.value.quiet.isActive(conditions.now)) },
        )
        // emergency services are never silenced or declined, whatever the rules or the spam list say
        val gate = if (isEmergency(raw)) null else runCatching { RuleEngine.decide(subject, AppGraph.rules.rules.value, AppGraph.rules.lists.value).gate }.getOrNull()
        val action = gate?.rule?.let(CallActions::of)?.takeIf { it.blocks } ?: Action.ALLOW
        respond(response(action))
        // a caller blocked as spam doesn't count towards Repeated callers, or calling twice would get spam through
        if (!(action != Action.ALLOW && gate?.rule?.action == Action.SPAM)) calls.noteCall(number, nowMs)
        if (action == Action.ALLOW) {
            // the call rings: its name scrolls (a better name from the phone app may replace it live)
            val formatted = if (hidden) null else runCatching { android.telephony.PhoneNumberUtils.formatNumber(raw, lookup.region() ?: "US") }.getOrNull() ?: raw
            val contact = if (hidden) null else (caller ?: runCatching { lookup.caller(raw) }.getOrNull())?.name
            main.post { com.dotforge.notify.AlertRuntime.call.ringing(formatted, contact) }
            return
        }

        // it was the user's choice not to hear it: its missed call doesn't light again
        calls.screened.note(number, caller?.name, nowMs)
        val who = caller?.name ?: number ?: "Hidden number"
        AppGraph.history.add(
            com.dotforge.rules.HistoryEntry(
                key = "call:$nowMs", at = nowMs, outcome = com.dotforge.rules.Outcome.BLOCKED,
                detail = gate?.rule?.let(com.dotforge.rules.HistoryText::blockedDetail).orEmpty(),
                appLabel = "Phone", title = who, sender = caller?.name.orEmpty(), number = number.orEmpty(), call = true,
                ruleId = gate?.rule?.id, rule = gate?.rule?.name, action = action, locked = conditions.locked,
            ),
        )
        main.post {
            when {
                gate?.rule?.action == Action.SPAM -> FilterActions.spamAlert(this, who, key = "call:$nowMs", call = true)
                calls.settings.value.screenedGlyph -> {
                    val p = AppGraph.profile
                    val s = calls.settings.value
                    val (built, verb) = if (action == Action.SILENCE) Effects.callSilenced(p) to "Silenced" else Effects.callBlocked(p) to "Blocked"
                    // the glyph picked on the Phone calls sheet, else the built-in one
                    val anim = s.screenedStyle?.let { style ->
                        val info = com.dotforge.rules.NotificationInfo("call:$nowMs", "", "Phone", who, "", 0, sender = who)
                        runCatching { com.dotforge.rules.RuleEngine.animation(style, s.screenedDesign, info, p, AppGraph::designAnimation) }.getOrNull()
                    } ?: built
                    AppGraph.alerts.offer(AlertQueue.Alert("call:$nowMs", "screened:$who", isCall = true, until = Until.UNLOCK, item = AlertGlyph(anim, "$verb: $who")))
                }
            }
        }
    }

    private fun response(action: Action): CallResponse {
        val f = CallActions.flags(action)
        val b = CallResponse.Builder()
        if (f.silence) b.setSilenceCall(true)
        if (f.disallow) b.setDisallowCall(true).setRejectCall(f.reject).setSkipCallLog(f.skipLog).setSkipNotification(f.skipNotification)
        return b.build()
    }

}
