package com.dotforge.phone

import android.content.Context
import android.content.Intent
import android.os.Build
import com.dotforge.device.DeviceProfile
import com.dotforge.device.DeviceProfiles

/** Where the app's idea of this phone's matrix came from. */
enum class PhoneSource {
    /** Nothing's SDK (Common.is25111p(), is23112(), is20111() and the rest). */
    SDK,
    /** Build.MODEL, when the SDK is missing or threw. */
    MODEL,
    /** Picked by hand on a phone neither could name (other phones, emulators). */
    PICKED,
    /** Nothing named it and nothing was picked: Phone (3), as before multi-phone support. */
    DEFAULT,
}

/** Which matrix the app draws for, and how it knows. */
data class Resolution(val profile: DeviceProfile, val source: PhoneSource) {
    /** The phone itself said so: its matrix is real and a hand pick can't change it. */
    val detected: Boolean get() = source == PhoneSource.SDK || source == PhoneSource.MODEL
}

/**
 * Tells which Glyph Matrix phone DotForge runs on. One APK serves every phone: the SDK is asked first, Build.MODEL
 * second, and only on a phone neither can name does a hand pick (saved in the "dotforge" prefs) count. A detected
 * phone always wins over a pick, since the SDK registers only for the real matrix and a wrong pick would leave the
 * Glyph dark.
 */
object PhoneDetection {
    /**
     * Pure: [sdkSays] (null when the SDK can't tell), then [model] through [DeviceProfiles.forModel], then the
     * [stored] pick's profile id, then Phone (3).
     */
    fun resolve(sdkSays: DeviceProfile?, model: String?, stored: String?): Resolution =
        sdkSays?.let { Resolution(it, PhoneSource.SDK) }
            ?: DeviceProfiles.forModel(model)?.let { Resolution(it, PhoneSource.MODEL) }
            ?: DeviceProfiles.byId(stored)?.let { Resolution(it, PhoneSource.PICKED) }
            ?: Resolution(DeviceProfile.Phone3, PhoneSource.DEFAULT)

    /**
     * What Nothing's SDK says, or null on other phones, or when the SDK is missing or throws. The 4a Pro is asked
     * before the plain 4a and each call stands alone, so an SDK without a newer phone's check (is25131) still
     * names the others.
     */
    fun sdk(): DeviceProfile? {
        val checks: List<Pair<() -> Boolean, DeviceProfile>> = listOf(
            { com.nothing.ketchum.Common.is25111p() } to DeviceProfile.Phone4aPro,
            { com.nothing.ketchum.Common.is23112() } to DeviceProfile.Phone3,
            { com.nothing.ketchum.Common.is25111() } to DeviceProfile.Phone4a,
            { com.nothing.ketchum.Common.is25131() } to DeviceProfile.Phone4b,
            { com.nothing.ketchum.Common.is24111() } to DeviceProfile.Phone3a,
            { com.nothing.ketchum.Common.is23113() } to DeviceProfile.Phone2aPlus,
            { com.nothing.ketchum.Common.is23111() } to DeviceProfile.Phone2a,
            { com.nothing.ketchum.Common.is22111() } to DeviceProfile.Phone2,
            { com.nothing.ketchum.Common.is20111() } to DeviceProfile.Phone1,
        )
        return checks.firstOrNull { (check, _) -> runCatching(check).getOrDefault(false) }?.second
    }

    /** "Nothing Phone (4a) Pro · 13×13 matrix" / "Nothing Phone (2a) · 26 lights": the Settings row and first run's line. */
    fun describe(p: DeviceProfile): String = "${p.name} · ${matrix(p)}"

    /** "13×13 matrix", or "26 lights" on a phone without a matrix. */
    fun matrix(p: DeviceProfile): String = p.zones?.let { "${it.channelCount} lights" } ?: "${p.size}×${p.size} matrix"
}

/**
 * The phone settings, kept in the "dotforge" prefs: the hand pick (only read when the phone can't be detected),
 * whether first run's phone step was done, and Settings > "Preview as another phone". None of them goes into a
 * backup ([deviceOnly]): they describe this phone, not the user's designs.
 */
object PhoneSettings {
    const val PREFS = "dotforge"
    const val KEY_PICKED = "phone"
    const val KEY_CONFIRMED = "phone_confirmed"
    const val KEY_PREVIEW = "preview_phone"
    val KEYS = setOf(KEY_PICKED, KEY_CONFIRMED, KEY_PREVIEW)

    /** True for a setting that stays on this phone: left out of backups and kept when one is restored. */
    fun deviceOnly(file: String, key: String): Boolean = file == PREFS && key in KEYS

    /** What [detect] found at the start of this process. */
    @Volatile var resolution: Resolution = Resolution(DeviceProfile.Phone3, PhoneSource.DEFAULT)
        private set

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Detects the phone (SDK, then Build.MODEL, then the saved pick). Called once, first thing in Application.onCreate. */
    fun detect(ctx: Context): Resolution =
        PhoneDetection.resolve(PhoneDetection.sdk(), Build.MODEL, prefs(ctx).getString(KEY_PICKED, null)).also { resolution = it }

    /** First run's phone step was answered (Continue on the detected phone, or a pick). */
    fun confirmed(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_CONFIRMED, false)

    fun markConfirmed(ctx: Context) {
        prefs(ctx).edit().putBoolean(KEY_CONFIRMED, true).commit()
    }

    /**
     * Saves a hand pick (and counts as confirmed). Returns true when it differs from the matrix this process was
     * set up for, so the app has to [restart] to use it. On a detected phone the pick is saved but never wins.
     */
    fun pick(ctx: Context, p: DeviceProfile, running: DeviceProfile): Boolean {
        prefs(ctx).edit().putString(KEY_PICKED, p.id).putBoolean(KEY_CONFIRMED, true).commit()
        return !resolution.detected && p.id != running.id
    }

    /** The saved preview phone, or null for this phone's own. */
    fun preview(ctx: Context): DeviceProfile? = DeviceProfiles.byId(prefs(ctx).getString(KEY_PREVIEW, null))

    /**
     * Ends the process and opens DotForge again (as a restore does), so the driver, designs and previews all start
     * on the picked matrix. The prefs are committed before this is called.
     */
    fun restart(ctx: Context) {
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: return
        ctx.startActivity(Intent.makeRestartActivityTask(launch.component))
        Runtime.getRuntime().exit(0)
    }
}
