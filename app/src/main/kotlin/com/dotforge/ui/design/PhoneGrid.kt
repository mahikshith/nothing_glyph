package com.dotforge.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.dotforge.AppGraph
import com.dotforge.device.Animation
import com.dotforge.device.DeviceProfile
import com.dotforge.device.DeviceProfiles
import com.dotforge.device.Resample

/**
 * The UI's view of the matrix size: Phone (3) is 25x25, Phone (4a) Pro is 13x13. Screens draw and edit on
 * [AppGraph.profile]; previews follow [AppGraph.previewProfile]. Frames of the other size are resampled here.
 */
object PhoneGrid {
    /**
     * [pixels] (declared as a [from] frame) drawn on [to]. A frame whose length doesn't match [from] is taken
     * as whichever known phone has that many cells. Already the right size: the same array. Unknown size: null.
     */
    fun fit(pixels: IntArray?, from: DeviceProfile, to: DeviceProfile): IntArray? {
        if (pixels == null) return null
        val source = if (pixels.size == from.cellCount) from else DeviceProfiles.forCellCount(pixels.size) ?: return null
        if (source.size == to.size) return pixels
        return Resample.adapt(pixels, source, to)
    }

    /** [pixels] of any known size drawn on [to] (null when no phone has that many cells). */
    fun fit(pixels: IntArray?, to: DeviceProfile): IntArray? = fit(pixels, to, to)

    /**
     * Dot Hub / Glyph Museum JSON read for [to]: as [to]'s own size first, then as any other known phone's,
     * resampled to [to]. Null when no phone reads it.
     */
    fun museum(json: String, to: DeviceProfile = AppGraph.profile): Animation? {
        runCatching { Animation.fromMuseumJson(to, json) }.getOrNull()?.let { return it }
        for (p in DeviceProfiles.matrices) {
            if (p === to) continue
            val a = runCatching { Animation.fromMuseumJson(p, json) }.getOrNull() ?: continue
            return Resample.adapt(a, to)
        }
        return null
    }

    /** "25×25" / "13×13", or "this phone's 26 lights" on a phone with Glyph lights. */
    fun grid(p: DeviceProfile = AppGraph.profile): String = p.zones?.let { "this phone's ${it.channelCount} lights" } ?: "${p.size}×${p.size}"

    /** "Phone (3)" / "Phone (4a) Pro": the profile's name without "Nothing". */
    fun phone(p: DeviceProfile = AppGraph.profile): String = p.name.removePrefix("Nothing ").trim()

    /** The phones whose Glyph DotForge lights, for "needs a … " lines. */
    const val PHONES = "Nothing phone with Glyph lights"

    /** This phone has the Glyph Button (Phone (3)). Phone (4a) Pro has none: its toys are always-on only. */
    val hasGlyphButton: Boolean get() = AppGraph.profile.hasGlyphTouch

    /** The one line on how a toy that is in Glyph Toys gets onto the Glyph. */
    val toyShows: String
        get() = if (hasGlyphButton) "Press the Glyph Button on the back until it shows."
        else "Shows when it's the always-on toy in Glyph Toys."
}

/** The phone the on-screen previews draw, as Compose state. */
@Composable
fun rememberPreviewProfile(): DeviceProfile {
    val p by AppGraph.previewProfile.collectAsState()
    return p
}
