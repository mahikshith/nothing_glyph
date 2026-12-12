package com.dotforge.device

import kotlin.math.max
import kotlin.math.min

/**
 * Moves full-grid frames between matrix sizes (Phone 3's 25x25 and the 4a Pro's 13x13).
 *
 * Each target LED covers a square of the source grid; its value is the average of the source LEDs
 * under that square, weighted by how much of each source cell the square overlaps. A source cell
 * without an LED does not count, so edges are not darkened by the round mask. Going down a size,
 * a lone bright pixel keeps showing ([keepThinLines]) instead of fading to a dim smudge.
 */
object Resample {
    /** Returns [pixels] (a [from] full grid) redrawn on [to]'s grid. Same profile: a copy. */
    fun adapt(pixels: IntArray, from: DeviceProfile, to: DeviceProfile, keepThinLines: Boolean = true): IntArray {
        require(pixels.size == from.cellCount) { "frame must have ${from.cellCount} cells, got ${pixels.size}" }
        if (from === to || (from.size == to.size && from.radiusSquared == to.radiusSquared)) return pixels.copyOf()
        val out = IntArray(to.cellCount)
        val scale = from.size.toDouble() / to.size
        val down = scale > 1.0
        for (ty in 0 until to.size) for (tx in 0 until to.size) {
            val t = ty * to.size + tx
            if (!to.mask[t]) continue
            val x0 = tx * scale; val x1 = (tx + 1) * scale
            val y0 = ty * scale; val y1 = (ty + 1) * scale
            var sum = 0.0; var weight = 0.0; var peak = 0
            for (sy in y0.toInt() until min(from.size, kotlin.math.ceil(y1).toInt())) {
                val wy = min(y1, sy + 1.0) - max(y0, sy.toDouble())
                if (wy <= 0) continue
                for (sx in x0.toInt() until min(from.size, kotlin.math.ceil(x1).toInt())) {
                    val wx = min(x1, sx + 1.0) - max(x0, sx.toDouble())
                    if (wx <= 0) continue
                    val s = sy * from.size + sx
                    if (!from.mask[s]) continue
                    val w = wx * wy
                    sum += pixels[s] * w; weight += w
                    if (pixels[s] > peak) peak = pixels[s]
                }
            }
            if (weight <= 0.0) {
                // target LED sits over masked source cells only: take the nearest source LED
                val sx = ((tx + 0.5) * scale).toInt().coerceIn(0, from.size - 1)
                val sy = ((ty + 0.5) * scale).toInt().coerceIn(0, from.size - 1)
                out[t] = nearestLed(pixels, from, sx, sy)
                continue
            }
            var v = sum / weight
            // a 1-pixel line on 25x25 covers about half of a 13x13 cell: lift it so lines stay visible
            if (down && keepThinLines && peak > 0) v = max(v, peak * 0.75)
            out[t] = kotlin.math.round(v).toInt().coerceIn(0, 255)
        }
        return out
    }

    /** [Frame] form of [adapt]. */
    fun adapt(frame: Frame, to: DeviceProfile): Frame =
        if (frame.profile === to) frame else Frame(to, adapt(frame.pixels, frame.profile, to))

    /** Every frame of [animation] redrawn on [to]'s grid; durations are kept. */
    fun adapt(animation: Animation, to: DeviceProfile): Animation =
        if (animation.profile === to) animation
        else Animation(to, animation.frames.map { AnimFrame(adapt(it.frame, to), it.durationMs) })

    /**
     * Full-grid [pixels] of any known size drawn on [to]: frames sized for another known profile are
     * resampled, frames already sized for [to] are returned as they are. Unknown sizes throw.
     */
    fun toProfile(pixels: IntArray, to: DeviceProfile): IntArray {
        if (pixels.size == to.cellCount) return pixels
        val from = DeviceProfiles.forCellCount(pixels.size)
            ?: throw IllegalArgumentException("no matrix profile has ${pixels.size} cells")
        return adapt(pixels, from, to)
    }

    private fun nearestLed(pixels: IntArray, p: DeviceProfile, x: Int, y: Int): Int {
        var best = Int.MAX_VALUE; var value = 0
        for (cell in p.ledCells) {
            val dx = cell % p.size - x; val dy = cell / p.size - y
            val d = dx * dx + dy * dy
            if (d < best) { best = d; value = pixels[cell] }
        }
        return value
    }
}
