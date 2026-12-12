package com.dotforge.device.library

import com.dotforge.device.Animation
import com.dotforge.device.DeviceProfile
import com.dotforge.device.Frame
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Love and emoji faces, drawn from scratch. */
internal object OrigLove {
    // Faces on a compact grid (13x13): the rim on the outer ring, eyes two dots tall two dots either side of the
    // middle, a three-dot-deep smile; offsets are halved. Phone (3) keeps its 25x25 numbers.

    private fun face(f: Frame, p: DeviceProfile, dx: Double = 0.0, dy: Double = 0.0) {
        if (p.isCompact) f.ring(p.mid() + dx / 2, p.mid() + dy / 2, 5.5, 0.45, 255) else f.ring(p.mid() + dx, p.mid() + dy, 10.5, 0.6, 255)
    }

    /** A compact eye at column [x]: two dots tall when open, a three-dot lid when closed. */
    private fun smallEye(f: Frame, x: Int, y: Int, open: Boolean) {
        if (open) { f.put(x, y, 255); f.put(x, y + 1, 255) } else for (dx in -1..1) f.put(x + dx, y + 1, 255)
    }

    private fun eyes(f: Frame, p: DeviceProfile, open: Boolean = true, left: Boolean = true, right: Boolean = true, dy: Double = 0.0) {
        if (p.isCompact) {
            val c = p.mid().toInt(); val y = (p.mid() - 2 + dy / 2).roundToInt()
            if (left) smallEye(f, c - 2, y, open)
            if (right) smallEye(f, c + 2, y, open)
            return
        }
        val y = p.mid() - 3 + dy
        if (left) if (open) f.disc(p.mid() - 4, y, 1.3, 255) else f.line(p.mid() - 5.5, y, p.mid() - 2.5, y, 255)
        if (right) if (open) f.disc(p.mid() + 4, y, 1.3, 255) else f.line(p.mid() + 2.5, y, p.mid() + 5.5, y, 255)
    }

    private fun smile(f: Frame, p: DeviceProfile, depth: Double = 3.5, dy: Double = 3.0, v: Int = 255) {
        if (p.isCompact) {
            for (k in -6..6) { val x = k / 6.0; f.put((p.mid() + x * 2.6).roundToInt(), (p.mid() + dy / 2 + (1 - x * x) * depth * 0.45 - 0.3).roundToInt(), v) }
            return
        }
        for (k in -12..12) { val x = k / 12.0; f.put((p.mid() + x * 5.5).roundToInt(), (p.mid() + dy + (1 - x * x) * depth - 0.5).roundToInt(), v) }
    }

    fun heartFill(p: DeviceProfile) = p.frames(48, 55) { _, t ->
        val level = if (t < 0.8) t / 0.8 else 1.0
        val outline = Frame.blank(p).also { it.art(Art.HEART, p.mid().toInt(), p.mid().toInt(), p.artScale()) }
        val top = p.mid() + p.pick(8.0, 4.0); val bottom = p.mid() - 8
        val rows = p.pick(17.0, 9.0)
        p.cells { x, y -> val v = outline.pixels[p.index(x, y)]; if (v == 0) 0 else if (y >= top - level * rows) 255 else 60 }
    }

    fun heartRain(p: DeviceProfile): Animation {
        val cols = if (p.isCompact) List(3) { doubleArrayOf(2.5 + it * 3.8, it * 0.33, 1.0 + it % 2) } else List(6) { doubleArrayOf(3.0 + it * 3.6, it * 0.17, 1.0 + it % 2) }
        return p.frames(60, 60) { _, t ->
            val f = Frame.blank(p)
            for ((x, o, k) in cols) {
                val y = ((t * k + o) % 1.0) * (p.size + 6) - 3
                f.art(listOf(".#.#.", "#####", ".###.", "..#.."), x.roundToInt(), y.roundToInt())
            }
            f
        }
    }

    fun brokenHeart(p: DeviceProfile) = p.frames(48, 60) { _, t ->
        val gap = smooth((t - 0.3) / 0.4) * p.pick(3.0, 1.5)
        val f = Frame.blank(p)
        val src = Frame.blank(p).also { it.art(Art.HEART, p.mid().toInt(), p.mid().toInt() - 1, p.artScale()) }
        val jag = p.pick(3, 2)
        for (cell in p.ledCells) {
            val v = src.pixels[cell]; if (v == 0) continue
            val x = cell % p.size; val y = cell / p.size
            val left = x < p.mid() + (y - p.mid()) * 0.3 * 0 + (if ((y / jag) % 2 == 0) 0.5 else -0.5)
            f.put(x + (if (left) -gap.roundToInt() else gap.roundToInt()), y + (gap * (if (left) 0.3 else 0.8)).roundToInt(), v)
        }
        f
    }

    fun heartArrow(p: DeviceProfile) = p.frames(36, 55) { _, t ->
        val f = Frame.blank(p)
        val flash = if (t > 0.45 && t < 0.6) 255 else 190
        f.art(Art.HEART, p.mid().toInt(), p.mid().toInt(), p.artScale())
        for (i in f.pixels.indices) if (f.pixels[i] > 0) f.pixels[i] = flash
        if (p.isCompact) {
            val h = -3 + smooth(t / 0.5) * (p.size + 4)
            f.line(h - 5, p.size - 3.0 - (h - 5) * 0.6, h, p.size - 3.0 - h * 0.6, 255)
            f.put(h.roundToInt() + 1, (p.size - 3 - h * 0.6).roundToInt() - 1, 255)
            return@frames f
        }
        val x = -4 + smooth(t / 0.5) * (p.size + 6)
        val h = x.coerceAtMost(p.size + 6.0)
        f.line(h - 10, p.size - 5.0 - (h - 10) * 0.6 + 0, h, p.size - 5.0 - h * 0.6 + 0, 255)
        f.put(h.roundToInt() + 1, (p.size - 5 - h * 0.6).roundToInt() - 1, 255)
        f
    }

    fun kiss(p: DeviceProfile) = p.frames(48, 60) { _, t ->
        val f = Frame.blank(p)
        face(f, p, -2.0, 1.0); eyes(f, p, true, true, false, 1.0)
        if (p.isCompact) {
            // a closed right eye, puckered lips, a small heart floating up and away
            eyes(f, p, false, false, true, 1.0)
            f.put(p.mid().toInt() - 1, p.mid().toInt() + 2, 255); f.put(p.mid().toInt(), p.mid().toInt() + 3, 255); f.put(p.mid().toInt() - 1, p.mid().toInt() + 4, 255)
            val k = (t * 1.2) % 1.0
            f.art(listOf("#.#", "###", ".#."), (p.mid() + 2 + k * 4).roundToInt(), (p.mid() + 2 - k * 8).roundToInt())
            return@frames f
        }
        f.line(p.mid() - 8, p.mid() - 1, p.mid() - 5, p.mid() - 3, 255)
        f.disc(p.mid() - 3, p.mid() + 5, 1.2, 255)
        val k = (t * 1.2) % 1.0
        f.art(listOf(".#.#.", "#####", ".###.", "..#.."), (p.mid() + 3 + k * 7).roundToInt(), (p.mid() + 3 - k * 14).roundToInt())
        f
    }

    fun wink(p: DeviceProfile) = p.frames(48, 70) { i, t ->
        val f = Frame.blank(p); face(f, p)
        val winking = t in 0.4..0.65
        eyes(f, p, true, true, !winking)
        if (winking) { if (p.isCompact) eyes(f, p, false, false, true) else f.line(p.mid() + 2.5, p.mid() - 3, p.mid() + 5.5, p.mid() - 3, 255) }
        smile(f, p); f
    }

    fun cryLaugh(p: DeviceProfile) = p.frames(36, 55) { i, t ->
        val shake = if (i % 2 == 0) 1.0 else -1.0
        val f = Frame.blank(p); face(f, p, shake * 0.0 + shake, 0.0)
        if (p.isCompact) {
            // laughing eyes as two carets, tears flying out from their corners, a wide open mouth
            val c = p.mid().toInt(); val s = if (i % 2 == 0) 0 else -1
            for (e in listOf(-2, 2)) { f.put(c + e + s - 1, c - 1, 255); f.put(c + e + s, c - 2, 255); f.put(c + e + s + 1, c - 1, 255) }
            for (k in 0 until 2) { val r = (t * 2 + k * 0.5) % 1.0
                val ty = (p.mid() - 1 + r * 3 - 2.5 * r * (1 - r)).roundToInt()
                f.put((p.mid() - 3.5 - r * 2.5).roundToInt() + s, ty, br(1 - r)); f.put((p.mid() + 3.5 + r * 2.5).roundToInt() + s, ty, br(1 - r)) }
            f.disc(p.mid() + s * 0.5, p.mid() + 2.4, 1.2, 255)
            return@frames f
        }
        eyes(f, p, false, dy = 0.0); f.line(p.mid() - 5.5 + shake, p.mid() - 2, p.mid() - 2.5 + shake, p.mid() - 4, 255); f.line(p.mid() + 5.5 + shake, p.mid() - 2, p.mid() + 2.5 + shake, p.mid() - 4, 255)
        for (k in 0 until 3) { val r = (t * 2 + k * 0.33) % 1.0
            f.put((p.mid() - 6 - r * 5).roundToInt(), (p.mid() - 2 + r * 4 - 5 * r * (1 - r)).roundToInt(), br(1 - r)); f.put((p.mid() + 6 + r * 5).roundToInt(), (p.mid() - 2 + r * 4 - 5 * r * (1 - r)).roundToInt(), br(1 - r)) }
        f.disc(p.mid() + shake, p.mid() + 5, 2.6, 255)
        f
    }

    fun sleepyZzz(p: DeviceProfile) = p.frames(60, 70) { _, t ->
        if (p.isCompact) {
            // a smaller face low on the left leaves room for the Z rising on the right
            val f = Frame.blank(p)
            val cx = p.mid() - 1.5; val cy = p.mid() + 1.5
            f.ring(cx, cy, 4.2, 0.45, 255)
            for (e in listOf(-1.5, 1.5)) for (dx in -1..0) f.put((cx + e).roundToInt() + dx, cy.roundToInt() - 1, 255)
            for (dx in -1..1) f.put(cx.roundToInt() + dx, cy.roundToInt() + 2, 200)
            for (k in 0 until 2) { val r = (t + k / 2.0) % 1.0; f.art(listOf("##.", ".#.", ".##"), (p.mid() + 3.5 + r * 2).roundToInt(), (p.mid() - 1 - r * 4.5).roundToInt()) }
            return@frames f
        }
        val f = Frame.blank(p); face(f, p, -3.0, 3.0)
        eyes(f, p, false, dy = 1.5); f.line(p.mid() - 5, p.mid() + 6, p.mid() - 1, p.mid() + 6, 255)
        for (k in 0 until 3) { val r = (t * 1.0 + k / 3.0) % 1.0; f.art(Art.ZZZ, (p.mid() + 6 + r * 4).roundToInt(), (p.mid() - 2 - r * 10).roundToInt(), 1.0); if (k == 2) break }
        f
    }

    fun surprise(p: DeviceProfile) = p.frames(36, 70) { _, t ->
        val f = Frame.blank(p); face(f, p)
        val up = if (t in 0.3..0.7) -1.5 else 0.0
        if (p.isCompact) {
            // eyes, brows that jump up, a round "o" mouth
            val c = p.mid().toInt(); val u = if (up < 0) -1 else 0
            for (e in listOf(-2, 2)) { f.put(c + e, c - 2 + u, 255); f.put(c + e, c - 1 + u, 255); for (dx in -1..1) f.put(c + e + dx, c - 4 + u, 200) }
            f.ring(p.mid(), p.mid() + 2, 1.0, 0.4, 255)
            return@frames f
        }
        f.ring(p.mid() - 4, p.mid() - 3 + up, 1.9, 0.5, 255); f.ring(p.mid() + 4, p.mid() - 3 + up, 1.9, 0.5, 255)
        f.disc(p.mid() - 4, p.mid() - 3 + up, 0.7, 255); f.disc(p.mid() + 4, p.mid() - 3 + up, 0.7, 255)
        f.line(p.mid() - 6, p.mid() - 7 + up, p.mid() - 2, p.mid() - 7 + up, 255); f.line(p.mid() + 2, p.mid() - 7 + up, p.mid() + 6, p.mid() - 7 + up, 255)
        f.ring(p.mid(), p.mid() + 6, 1.8, 0.5, 255)
        f
    }

    fun eyeTracker(p: DeviceProfile) = p.frames(60, 50) { _, t ->
        val f = Frame.blank(p)
        val half = p.pick(10, 5); val tall = p.pick(6.0, 3.3)
        for (x in -half..half) { val h = Math.sqrt((1 - (x / half.toDouble()) * (x / half.toDouble())).coerceAtLeast(0.0)) * tall; f.put(p.mid().toInt() + x, (p.mid() - h).roundToInt(), 255); f.put(p.mid().toInt() + x, (p.mid() + h).roundToInt(), 255) }
        val px = p.pick(4.5, 2.2) * sin(TAU * t); val py = p.pick(1.8, 0.8) * sin(TAU * t * 2)
        f.disc(p.mid() + px, p.mid() + py, p.pick(3.2, 1.6), 255); f.disc(p.mid() + px, p.mid() + py, p.pick(1.4, 0.5), 0)
        f
    }

    fun thumbsUp(p: DeviceProfile) = p.frames(36, 55) { _, t ->
        val f = Frame.blank(p)
        val pop = thump(t * 1.0, 1)
        f.art(Art.THUMB, p.mid().toInt(), p.mid().toInt() + 1 - (pop * p.pick(2, 1)).roundToInt(), p.artScale())
        for (k in 0 until 4) { val a = TAU * k / 4 + PI / 4; val r = p.pick(9.0, 4.6) + pop * p.pick(3.0, 1.0); if (pop > 0.2) f.put((p.mid() + r * cos(a)).roundToInt(), (p.mid() - p.pick(4.0, 1.5) + r * sin(a)).roundToInt(), br(pop)) }
        f
    }

    fun sparkleCheer(p: DeviceProfile): Animation {
        val spots = if (p.isCompact) List(5) { Triple(2 + (it * 5) % 9, 2 + (it * 4 + 3) % 9, it) } else List(7) { Triple(4 + (it * 7) % 17, 4 + (it * 11) % 15, it) }
        return p.frames(48, 60) { i, t ->
            val f = Frame.blank(p)
            for ((x, y, k) in spots) { val ph = ((t * 2 + k / spots.size.toDouble()) % 1.0); val s = if (ph < 0.5) tri(ph * 2) else 0.0
                if (s > 0.1) { f.put(x, y, 255); if (s > 0.5) { f.put(x + 1, y, 160); f.put(x - 1, y, 160); f.put(x, y + 1, 160); f.put(x, y - 1, 160) } } }
            f
        }
    }

    fun roseSpin(p: DeviceProfile) = p.frames(48, 60) { _, t ->
        val f = Frame.blank(p)
        val w = abs(cos(TAU * t))
        val src = Frame.blank(p).also { it.art(Art.ROSE, p.mid().toInt(), p.mid().toInt(), p.artScale()) }
        for (cell in p.ledCells) {
            val v = src.pixels[cell]; if (v == 0) continue
            val x = cell % p.size; val y = cell / p.size
            f.put((p.mid() + (x - p.mid()) * w.coerceAtLeast(0.15)).roundToInt(), y, v)
        }
        f
    }
}
