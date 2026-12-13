package com.dotforge.filter

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.service.notification.StatusBarNotification
import com.dotforge.AppGraph
import com.dotforge.R
import com.dotforge.engine.AlertGlyph
import com.dotforge.engine.AlertQueue
import com.dotforge.engine.Until
import com.dotforge.ringtones.NotificationSound
import com.dotforge.rules.Conditions
import com.dotforge.rules.GlyphStyle
import com.dotforge.rules.NotificationInfo
import com.dotforge.rules.RuleEngine
import java.time.LocalDateTime

/** What rules do on the phone: the spam alert, silencing and hiding notifications, vibrating, the phone's state. */
object FilterActions {
    const val SILENCED_CHANNEL = "silenced"
    const val SPAM_MS = 2_000L

    /** The phone's state for conditions and filters. */
    fun conditions(context: Context): Conditions {
        val now = LocalDateTime.now()
        return Conditions(
            now = now,
            dnd = context.getSystemService(NotificationManager::class.java).currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL,
            locked = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked,
            faceDown = AppGraph.faceDown.faceDown,
            charging = context.getSystemService(BatteryManager::class.java)?.isCharging,
            screenOn = context.getSystemService(android.os.PowerManager::class.java)?.isInteractive,
            bedtime = runCatching { com.dotforge.system.NothingSettings.bedtime(context.contentResolver)?.isActive(now) }.getOrNull() == true,
        )
    }

    /** The spam alert: the spam glyph (unless switched off) and the spam sound (when one is chosen). */
    /**
     * The spam glyph and sound. A spam call ([call]) is a call alert held until unlock: the ringtone lights cover
     * app frames while it rings, so the glyph shows once ringing stops and stays until the phone is unlocked.
     */
    fun spamAlert(context: Context, who: String, key: String = "spam:$who:${System.currentTimeMillis()}", call: Boolean = false) {
        val s = AppGraph.filters.spam.value
        if (s.glyphOn && s.glyph != GlyphStyle.NONE) {
            val info = NotificationInfo(key, "", "Spam", who, "", 0, sender = who)
            val anim = RuleEngine.animation(s.glyph, s.designId, info, AppGraph.profile, AppGraph::designAnimation)
            AppGraph.alerts.offer(
                AlertQueue.Alert(
                    key, "spam:$who", isCall = call, until = if (call) Until.UNLOCK else Until.TIMEOUT, item = AlertGlyph(anim, "Spam: $who"),
                    // row 66: a short Blocked glyph, 2 s, once
                    showMs = SPAM_MS,
                ),
            )
        }
        s.soundUri?.let { NotificationSound.play(context, it) }
    }

    fun vibrate(context: Context) {
        val v = context.getSystemService(Vibrator::class.java) ?: return
        runCatching { v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 120, 90, 120), -1)) }
    }

    /**
     * Silences a notification: Android can't mute another app's notification, so it is removed (which stops its
     * sound and vibration) and a quiet copy that opens the same thing goes in DotForge's "Silenced" channel.
     * Without the notifications permission the copy can't be posted, so it ends up hidden.
     */
    fun silence(context: Context, sbn: StatusBarNotification, cancel: (String) -> Unit, spam: Boolean) {
        com.dotforge.notify.AlertRuntime.cancelling(sbn.key)
        cancel(sbn.key)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        nm.createNotificationChannel(
            NotificationChannel(SILENCED_CHANNEL, "Silenced and spam", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Quiet copies of notifications your rules silenced or marked as spam"
            },
        )
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val label = runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }
            .getOrDefault(sbn.packageName)
        val copy = Notification.Builder(context, SILENCED_CHANNEL)
            .setSmallIcon(R.drawable.ic_toy)
            .setContentTitle(if (spam) "Spam · $title" else title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSubText(label)
            .setContentIntent(sbn.notification.contentIntent)
            .setAutoCancel(true)
            .setGroup(SILENCED_CHANNEL)
            .setWhen(sbn.postTime)
            .setShowWhen(true)
            // keep the original's lock-screen privacy: a secret or private notification stays hidden there
            .setVisibility(sbn.notification.visibility)
            .setPublicVersion(
                sbn.notification.publicVersion ?: Notification.Builder(context, SILENCED_CHANNEL)
                    .setSmallIcon(R.drawable.ic_toy)
                    .setContentTitle(if (spam) "Spam" else "Silenced")
                    .setSubText(label)
                    .build(),
            )
            .build()
        runCatching { nm.notify(sbn.key, 0, copy) }
    }
}
