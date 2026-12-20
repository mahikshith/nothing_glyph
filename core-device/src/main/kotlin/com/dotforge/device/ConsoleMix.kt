package com.dotforge.device

import kotlin.math.roundToInt

/** The Console's Mix deck: what moves a base design. [AS_MADE] keeps the base's own motion. */
enum class MixMotion(val label: String, val move: MoveEffect?) {
    AS_MADE("As made", null),
    PULSE("Pulse", MoveEffect.PULSE),
    BREATHE("Breathe", MoveEffect.BREATHE),
    BLINK("Blink", MoveEffect.BLINK),
    SPIN("Spin", MoveEffect.SPIN),
    SPARKLE("Sparkle", MoveEffect.SPARKLE),
    WIPE("Wipe", MoveEffect.WIPE),
    GROW("Grow", MoveEffect.GROW),
}

/**
 * One mix on the Console: a base design, a motion over it, its speed and its level. [speed] 0.5-2 (2 is twice as
 * fast), [level] 0.2-1 of full brightness.
 */
data class ConsoleMix(val motion: MixMotion = MixMotion.AS_MADE, val speed: Float = 1f, val level: Float = 1f) {
    /**
     * [base] mixed: a motion is made from the base's poster (its fullest still), then sped up or slowed down and
     * dimmed. On a phone with Glyph lights the result still goes through the lights, like everything else.
     */
    fun render(base: Animation): Animation {
        val p = base.profile
        val moving = motion.move?.make(Posters.of(base)) ?: base
        val k = 1f / speed.coerceIn(0.5f, 2f)
        val l = level.coerceIn(0.2f, 1f)
        return Animation(p, moving.frames.map { f ->
            val px = if (l >= 1f) f.frame.pixels else IntArray(p.cellCount) { (f.frame.pixels[it] * l).roundToInt() }
            AnimFrame(Frame.of(p, px), (f.durationMs * k).roundToInt().coerceIn(Animation.MIN_FRAME_MS, Animation.MAX_FRAME_MS))
        })
    }

    /** The readout under the Console's Mix deck: "PULSE · 1.5× · 80%". */
    val readout: String
        get() = "${motion.label.uppercase()} · ${"%.1f".format(java.util.Locale.ROOT, speed).removeSuffix(".0")}× · ${(level * 100).roundToInt()}%"
}
