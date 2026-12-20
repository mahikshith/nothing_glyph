package com.dotforge.toys

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.dotforge.device.DeviceProfile

/**
 * Which DF toys Nothing's toy manager sees. Each toy is a service component; a disabled one is gone from the
 * Glyph Button carousel (and, on a phone without the button, from the always-on toy list). Only [DEFAULT_ON]
 * start enabled (the manifest says so); the Toys page switches the rest.
 */
object ToyComponents {
    val DEFAULT_ON = setOf("ClockToy", "BatteryToy", "NowPlayingToy")

    /**
     * The toys that declare com.nothing.glyph.toy.aod_support (the manifest says so; a test keeps the two equal):
     * the only ones a phone with [DeviceProfile.aodToysOnly] (the (4a) Pro) can show, as its always-on Glyph Toy.
     */
    val AOD = setOf(
        "ClockToy", "BatteryToy", "PlayerToy", "GalleryToy", "HubToy", "NowPlayingToy", "TimerToy",
        "WeatherToy", "DayDotsToy", "MoonToy",
    )

    /**
     * Whether [simpleName] can show on [profile]: every toy on a Phone (3), only always-on ones on a (4a) Pro, none on a
     * phone with Glyph lights instead of a matrix (the SDK has no Glyph Toys there).
     */
    fun availableOn(profile: DeviceProfile, simpleName: String): Boolean =
        profile.hasToys && (!profile.aodToysOnly || simpleName in AOD)

    fun component(ctx: Context, simpleName: String) = ComponentName(ctx.packageName, "com.dotforge.toys.$simpleName")

    /** On or off from the component's state; the manifest default when the user never changed it. */
    fun isOn(state: Int, simpleName: String): Boolean = when (state) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> simpleName in DEFAULT_ON
        else -> false
    }

    /** The state to write for [on]: back to the manifest default when that matches, so updates keep working. */
    fun stateFor(on: Boolean, simpleName: String): Int = when {
        on == simpleName in DEFAULT_ON -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        on -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    fun isOn(ctx: Context, simpleName: String): Boolean =
        isOn(ctx.packageManager.getComponentEnabledSetting(component(ctx, simpleName)), simpleName)

    /** Hidden on purpose ("Hide from Glyph Toys list"), not just never added. */
    fun hiddenByUser(ctx: Context, simpleName: String): Boolean =
        ctx.packageManager.getComponentEnabledSetting(component(ctx, simpleName)) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED

    fun set(ctx: Context, simpleName: String, on: Boolean) =
        ctx.packageManager.setComponentEnabledSetting(component(ctx, simpleName), stateFor(on, simpleName), PackageManager.DONT_KILL_APP)
}
