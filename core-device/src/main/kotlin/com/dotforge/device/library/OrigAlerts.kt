package com.dotforge.device.library

import com.dotforge.device.AnimFrame
import com.dotforge.device.Animation
import com.dotforge.device.DeviceProfile
import com.dotforge.device.Frame
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Alerts, notifications and weather. All drawn from scratch for DotForge. */
internal object OrigAlerts {
    fun ripplePing(p: DeviceProfile) = p.frames(36, 45) { i, t ->
        val f = Frame.blank(p)
        val r = t * 1.4 * p.size / 2
        if (r < p.size / 2.0 + 2) f.ring(p.mid(), p.mid(), r, 1.0, br(1 - r / (p.size / 2.0 + 2)))
        f.disc(p.mid(), p.mid(), 1.0 + (if (i < 3) 1.0 else 0.0), 255)
        f
    }

    fun edgeChase(p: DeviceProfile) = p.frames(60, 35) { i, _ ->
        val f = Frame.blank(p)
        val ring = p.ring
        val tail = p.pick(14, 7)
        for (k in 0 until tail) f.pixels[ring[Math.floorMod(i * ring.size / 60 - k, ring.size)]] = br(1 - k / tail.toDouble())
        f
    }

    fun pulseThump(p: DeviceProfile) = p.frames(36, 40) { _, t ->
        val k = thump(t, 2)
        val f = Frame.blank(p)
        f.disc(p.mid(), p.mid(), 2 + k * (p.size / 2.0 - 3), br(0.35 + 0.65 * k))
        f
    }

    fun callRings(p: DeviceProfile) = p.frames(36, 55) { _, t ->
        val f = Frame.blank(p)
        for (k in 0 until 3) {
            val on = ((t * 3 - k * 0.5) % 1.0).let { if (it < 0.6) 1.0 - it / 0.6 else 0.0 }
            if (p.isCompact) f.ring(p.mid(), p.mid() - 1.5, 1.6 + k * 1.7, 0.55, br(on))
            else f.ring(p.mid(), p.mid() - 2, 4.0 + k * 3.5, 0.9, br(on))
        }
        if (p.isCompact) f.art(Art.PHONE_SMALL, p.mid().toInt(), p.mid().toInt() + 5)
        else f.art(Art.PHONE, p.mid().toInt(), p.mid().toInt() + 9)
        f
    }

    fun messagePop(p: DeviceProfile) = p.frames(48, 60) { i, t ->
        val f = Frame.blank(p)
        val s = smooth(t / 0.3)
        val w = (p.pick(14, 9) * s).roundToInt(); val h = (p.pick(9, 6) * s).roundToInt()
        val x0 = (p.mid() - w / 2.0).roundToInt(); val y0 = (p.mid() - h / 2.0).roundToInt() - 1
        for (x in 0..w) { f.put(x0 + x, y0, 255); f.put(x0 + x, y0 + h, 255) }
        for (y in 0..h) { f.put(x0, y0 + y, 255); f.put(x0 + w, y0 + y, 255) }
        if (s >= 1.0) {
            f.put(x0 + 2, y0 + h + 1, 255); f.put(x0 + 1, y0 + h + 2, 255)
            for (d in 0 until 3) f.put(x0 + p.pick(4, 2) + d * p.pick(3, 2), y0 + h / 2 - ((t * 9 + d * 0.5) % 1.5).let { if (it < 0.7) 1 else 0 }, 255)
        }
        f
    }

    fun envelope(p: DeviceProfile) = p.frames(36, 60) { _, t ->
        val f = Frame.blank(p)
        val open = smooth(t / 0.4) * (1 - smooth((t - 0.8) / 0.2))
        f.art(Art.ENVELOPE.drop(3), p.mid().toInt(), p.mid().toInt() + 3)
        if (open > 0.05) {
            f.line(p.mid() - 5, p.mid() + 1, p.mid(), p.mid() + 1 - 5 * open, 255); f.line(p.mid() + 5, p.mid() + 1, p.mid(), p.mid() + 1 - 5 * open, 255)
            f.dot(p.mid(), p.mid() + 1 - 7 * open * smooth((t - 0.3) / 0.4), 255, 0.6)
        } else f.line(p.mid() - 5, p.mid() + 1, p.mid(), p.mid() + 5, 255).also { f.line(p.mid() + 5, p.mid() + 1, p.mid(), p.mid() + 5, 255) }
        f
    }

    /** The bell's eight drawn frames (resources/library/bell.txt), upright first. */
    private val bellFrames by lazy {
        val text = OrigAlerts::class.java.getResourceAsStream("/library/bell.txt")?.bufferedReader()?.use { it.readText() }
            ?: error("missing library asset bell.txt")
        GlyphArt.parse(text).single()
    }

    /**
     * Bell swing hand-drawn for the 4a Pro's 13x13 grid: the same eight frames (upright, out to the left and back,
     * upright, out to the right and back), a domed bell with its knob, flared rim and clapper inside the round mask.
     */
    private val bellSmall: List<List<String>> by lazy {
        val up = listOf("......#......", "....#####....", "...#######...", "...#######...", "...#######...", "...#######...", "...#######...", "..#########..", ".###########.", ".ooooooooooo.", "......#......", ".....###.....", ".............")
        val left1 = listOf("......#......", "....#####....", "...#######...", "...#######...", "..#######....", "..#######....", "..#######....", ".#########...", "###########..", ".oooooooooo..", "....#........", "...###.......", ".............")
        val left2 = listOf("......#......", "....#####....", "...#######...", "..#######....", "..#######....", ".#######.....", ".#######.....", "#########....", "##########...", ".ooooooooo...", "...#.........", "..###........", ".............")
        fun mirror(rows: List<String>) = rows.map { it.reversed() }
        listOf(up, left1, left2, left1, up, mirror(left1), mirror(left2), mirror(left1))
    }

    private fun bellFrame(p: DeviceProfile, i: Int): Frame =
        if (p.isCompact) Frame.blank(p).also { it.art(bellSmall[i], p.mid().toInt(), p.mid().toInt()) } else GlyphArt.picture(p, bellFrames.frames[i])

    /** Bell swing: the drawn bell rocks out and back twice, then rests upright. */
    fun bell(p: DeviceProfile): Animation {
        val frames = bellFrames.frames.indices.map { bellFrame(p, it) }
        val swing = (frames + frames).map { AnimFrame(it, 120) }
        return Animation(p, swing + AnimFrame(frames[0], 900))
    }

    /** The upright bell: Bell swing's poster. */
    fun bellPoster(p: DeviceProfile): Frame = bellFrame(p, 0)

    fun siren(p: DeviceProfile) = p.frames(24, 90) { i, _ ->
        val left = (i / 3) % 2 == 0
        val flash = i % 6 == 0
        p.cells { x, y -> if (flash) 255 else if ((x < p.mid()) == left && hypot(x - p.mid(), y - p.mid()) < p.size / 2.0 - 1) 255 else 0 }
    }

    fun countdown(p: DeviceProfile) = p.frames(48, 80) { i, t ->
        val f = Frame.blank(p)
        val step = (t * 4).toInt()
        val local = t * 4 - step
        if (step < 3) f.digits("${3 - step}", p.size / 2 - 3, p.size / 2 - 5, 2, br(1 - local * 0.6))
        else f.ring(p.mid(), p.mid(), local * p.size / 2.0, 1.2, br(1 - local))
        f
    }

    fun chargingBolt(p: DeviceProfile) = p.frames(36, 60) { i, t ->
        val f = Frame.blank(p)
        val fill = (t * 1.2).coerceAtMost(1.0)
        val rows = if (p.isCompact) Art.BOLT_SMALL else Art.BOLT
        val cx = p.mid().toInt(); val cy = p.mid().toInt()
        val full = Frame.blank(p); full.art(rows, cx, cy, p.artScale())
        // rows of the picture lit so far, counted from its bottom
        val base = if (p.isCompact) cy + (rows.size + 1) / 2 else cy + rows.size
        for (cell in p.ledCells) {
            val v = full.pixels[cell]; if (v == 0) continue
            val y = cell / p.size
            val lvl = base - y
            val lit = if (p.isCompact) fill * rows.size + 1 else fill * rows.size * 2 + 1
            f.pixels[cell] = if (lvl <= lit) 255 else 50
        }
        f
    }

    fun lowBattery(p: DeviceProfile) = p.frames(24, 120) { i, _ ->
        val f = Frame.blank(p)
        f.art(Art.BATTERY, p.mid().toInt(), p.mid().toInt(), p.artScale())
        if ((i / 4) % 2 == 0) {
            if (p.isCompact) for (y in -1..1) f.put(p.mid().toInt() - 4, p.mid().toInt() + y, 255)
            else for (x in 0..1) for (y in -3..2) f.put(p.mid().toInt() - 9 + x + 1, p.mid().toInt() + y, 255)
        }
        f
    }

    fun truck(p: DeviceProfile) = p.frames(48, 55) { i, t ->
        val f = Frame.blank(p)
        val x = (-14 + t * (p.size + 28)).roundToInt()
        f.art(Art.TRUCK, x, p.mid().toInt() - (if (i % 4 < 2) 0 else 1))
        for (k in 0 until p.size step 4) f.put(((k - t * p.size * 2).roundToInt() + p.size * 2) % p.size, p.mid().toInt() + p.pick(6, 4), 70)
        f
    }

    fun missedCall(p: DeviceProfile) = p.frames(36, 70) { i, t ->
        val f = Frame.blank(p)
        val rise = (t * 2) % 1.0
        if (p.isCompact) {
            f.art(Art.PHONE_SMALL, p.mid().toInt() - 2, p.mid().toInt() + 2)
            val cx = p.mid() + 3; val cy = p.mid() - 3.5 + (1 - rise)
            f.line(cx - 1, cy - 1, cx + 1, cy + 1, br(0.4 + 0.6 * rise)); f.line(cx - 1, cy + 1, cx + 1, cy - 1, br(0.4 + 0.6 * rise))
            return@frames f
        }
        f.art(Art.PHONE, p.mid().toInt() - 2, p.mid().toInt() + 2)
        val cx = p.mid() + 6; val cy = p.mid() - 8 + (1 - rise) * 2
        f.line(cx - 2, cy - 2, cx + 2, cy + 2, br(0.4 + 0.6 * rise)); f.line(cx - 2, cy + 2, cx + 2, cy - 2, br(0.4 + 0.6 * rise))
        f
    }

    fun calendarTick(p: DeviceProfile) = p.frames(36, 65) { _, t ->
        val f = Frame.blank(p)
        val flip = smooth(t / 0.35)
        f.art(Art.CALENDAR, p.mid().toInt(), p.mid().toInt(), p.artScale())
        if (p.isCompact) {
            // the page below the rings turns down, then the day's dot blinks
            if (flip < 1.0) for (y in 0 until (5 * (1 - flip)).roundToInt()) for (x in -3..3) f.pixels[p.index(p.mid().toInt() + x, p.mid().toInt() - 1 + y)] = 0
            if (t > 0.5) f.put(p.mid().toInt() + 1, p.mid().toInt() + 2, br(0.5 + 0.5 * sin(TAU * t * 4)))
            return@frames f
        }
        if (flip < 1.0) for (y in 0 until (8 * (1 - flip)).roundToInt()) for (x in -7..7) f.put(p.mid().toInt() + x, p.mid().toInt() - 2 + y, 0)
        if (t > 0.5) f.disc(p.mid() + 3, p.mid() + 4, 1.4, br(0.5 + 0.5 * sin(TAU * t * 4)))
        f
    }

    fun rimBreathing(p: DeviceProfile) = p.frames(60, 50) { _, t ->
        val f = Frame.blank(p)
        val k = 0.15 + 0.85 * (0.5 - 0.5 * cos(TAU * t))
        for (c in p.ring) f.pixels[c] = br(k)
        f
    }

    fun morse(p: DeviceProfile): Animation {
        // SOS: ... --- ...  (dot = 2 frames, dash = 6, gap = 2)
        val on = ArrayList<Boolean>()
        for (sym in listOf(2, 2, 2, 6, 6, 6, 2, 2, 2)) { repeat(sym) { on += true }; repeat(2) { on += false } }
        repeat(6) { on += false }
        return p.frames(on.size, 80) { i, _ ->
            val f = Frame.blank(p)
            if (on[i]) f.disc(p.mid(), p.mid(), p.pick(3.0, 2.0), 255) else f.ring(p.mid(), p.mid(), p.pick(4.0, 2.8), 0.4, 40)
            f
        }
    }

    fun spotlight(p: DeviceProfile) = p.frames(72, 45) { _, t ->
        val reach = p.mid() - p.pick(5.0, 2.5)
        val x = p.mid() + reach * sin(TAU * t * 3); val y = p.mid() + reach * sin(TAU * t * 2 + 1)
        val r = p.pick(6.0, 3.3)
        p.field { u, v ->
            val d = hypot(u * p.mid() + p.mid() - x, v * p.mid() + p.mid() - y)
            (1 - d / r).coerceAtLeast(0.0).pow(0.8).coerceAtLeast(0.04)
        }
    }

    // ---- nature and weather ----

    fun sunPulse(p: DeviceProfile) = p.frames(48, 55) { _, t ->
        val f = Frame.blank(p)
        val pulse = 0.5 + 0.5 * sin(TAU * t)
        f.disc(p.mid(), p.mid(), p.pick(4.0, 2.2) + pulse * p.pick(0.8, 0.5), 255)
        for (k in 0 until 8) {
            val a = TAU * (k / 8.0 + t / 8)
            for (r in p.pick(7, 4)..(p.pick(9, 4) + (pulse * p.pick(2, 1)).roundToInt())) f.put((p.mid() + r * sin(a)).roundToInt(), (p.mid() - r * cos(a)).roundToInt(), br(0.6 + 0.4 * pulse))
        }
        f
    }

    fun sunrise(p: DeviceProfile) = p.frames(60, 60) { _, t ->
        val f = Frame.blank(p)
        val horizon = p.mid().toInt() + p.pick(5, 3)
        val cy = horizon + p.pick(5.0, 3.0) - p.pick(12.0, 6.5) * smooth(t / 0.8)
        f.disc(p.mid(), cy, p.pick(4.5, 2.6), 255)
        val rays = smooth((t - 0.4) / 0.5)
        val r0 = p.pick(7, 4)
        for (k in 0 until 7) { val a = PI * (k + 0.5) / 7 - PI; for (r in r0..(r0 + (rays * p.pick(3, 2)).roundToInt())) f.put((p.mid() + r * cos(a)).roundToInt(), (cy + r * sin(a)).roundToInt(), 200) }
        for (y in horizon until p.size) for (x in 0 until p.size) if (p.isActive(x, y)) f.pixels[p.index(x, y)] = if (y == horizon) 255 else 0
        f
    }

    fun twinklingStars(p: DeviceProfile): Animation {
        // on Phone (3) the modular spread scatters; on a 13-wide grid it lines up, so a compact grid hashes positions
        val stars = if (p.isCompact) List(24) { Triple((hash(it, 1, 7) * p.size).toInt(), (hash(it, 2, 7) * p.size).toInt(), it % 12) }
            else List(60) { Triple(it * 37 % p.size, it * 11 % p.size + (it * 7) % 3, it % 12) }
        return p.frames(48, 80) { i, t ->
            val f = Frame.blank(p)
            for ((x, y, ph) in stars) { val k = (0.5 + 0.5 * sin(TAU * (t * (1 + ph % 3) + ph / 12.0))).pow(3.0); f.put(x, y, br(k)) }
            f
        }
    }

    fun shootingStar(p: DeviceProfile) = p.frames(36, 45) { _, t ->
        val f = Frame.blank(p)
        val tail = p.pick(12, 7)
        for (c in 0 until tail) { val k = t * 1.5 - c * p.pick(0.025, 0.05) - 0.1; f.put((p.pick(2.0, 1.0) + k * p.pick(28.0, 14.0)).roundToInt(), (p.pick(2.0, 1.0) + k * p.pick(20.0, 10.0)).roundToInt(), br(1 - c / tail.toDouble())) }
        for (k in 0 until 14) f.put((k * 7 + 3) % p.size, (k * 5 + 1) % p.size, 40)
        f
    }

    fun windGust(p: DeviceProfile) = p.frames(48, 50) { i, t ->
        val f = Frame.blank(p)
        val streak = p.pick(7, 4)
        for (k in 0 until p.pick(6, 5)) {
            val y = if (p.isCompact) 2 + k * 2 else 4 + k * 3 + (k % 2); val x0 = ((t * (1 + k % 3) * 1.0 + k * 0.2) % 1.0) * (p.size + p.pick(12, 7)) - p.pick(8, 5)
            for (c in 0 until streak) f.put((x0 + c).roundToInt(), y + (sin(c * p.pick(0.8, 1.3) + t * TAU) * p.pick(1.2, 0.7)).roundToInt(), br(c / streak.toDouble()))
        }
        val a = TAU * t * 2
        f.dot(p.mid() + p.pick(7.0, 3.6) * cos(a) * 0.9, p.mid() + p.pick(3.0, 1.6) * sin(a * 2), 255, p.pick(0.7, 0.4))
        f
    }

    fun tornado(p: DeviceProfile) = p.frames(48, 50) { _, t ->
        val f = Frame.blank(p)
        val edge = p.pick(3, 1)
        for (y in edge until p.size - edge) {
            val k = (y - edge) / (p.size - 2.0 * edge)
            val w = if (p.isCompact) 0.8 + k * 4.2 else 2 + k * 8
            for (s in 0 until 2) f.dot(p.mid() + w * sin(TAU * (t * 2 + k * 1.5 + s * 0.5)) * (1 - 0.0), y.toDouble(), br(0.5 + 0.5 * cos(TAU * (t * 2 + k * 1.5 + s * 0.5))), 0.5)
        }
        f
    }

    fun rainbowArcs(p: DeviceProfile) = p.frames(48, 70) { _, t ->
        val f = Frame.blank(p)
        val shown = (t * 1.4 * 5).toInt().coerceAtMost(5)
        for (k in 0 until shown) {
            if (p.isCompact) f.ring(p.mid(), p.mid() + 4, 6.6 - k * 1.35, 0.35, br(0.5 + 0.1 * (k % 2) * 5 + 0.1))
            else f.ring(p.mid(), p.mid() + 7, 11.0 - k * 1.8, 0.7, br(0.5 + 0.1 * (k % 2) * 5 + 0.1))
        }
        f
    }

    fun fallingLeaves(p: DeviceProfile): Animation {
        val leaves = List(5) { doubleArrayOf(if (p.isCompact) 1.5 + it * 2.4 else (3 + it * 4.5), it * 0.2, 1.0 + it % 2) }
        return p.frames(60, 60) { i, t ->
            val f = Frame.blank(p)
            for ((x0, o, k) in leaves) {
                val y = ((t * k + o) % 1.0) * (p.size + 6) - 3
                val sway = p.pick(3.0, 1.5) * sin(TAU * (t * k + o) * 2)
                val a = (x0 + sway)
                f.put(a.roundToInt(), y.roundToInt(), 255); f.put(a.roundToInt() + 1, y.roundToInt(), 190); f.put(a.roundToInt(), y.roundToInt() + 1, 120)
            }
            f
        }
    }

    fun fogDrift(p: DeviceProfile) = p.frames(60, 80) { _, t ->
        p.field { u, v -> (0.18 + 0.35 * fbm(u * 1.6 + 7, v * 3.0 + 7, t, 71)).coerceIn(0.0, 0.6) }
    }

    fun bloomingFlower(p: DeviceProfile) = p.frames(60, 60) { _, t ->
        val f = Frame.blank(p)
        val grow = smooth(t / 0.4); val bloom = smooth((t - 0.4) / 0.4)
        val foot = p.size - p.pick(4, 2)
        val top = foot - grow * p.pick(12.0, 6.5)
        for (y in top.roundToInt()..foot) f.put(p.mid().toInt(), y, 150)
        val petal = p.pick(4.0, 2.2)
        if (grow > 0.9) {
            for (k in 0 until 6) { val a = TAU * k / 6; f.dot(p.mid() + bloom * petal * cos(a), top + bloom * petal * sin(a), 255, p.pick(1.0, 0.5)) }
            f.disc(p.mid(), top, p.pick(1.5, 0.8), 255)
        } else f.dot(p.mid(), top, 255, p.pick(0.7, 0.4))
        f
    }

    fun rainSplash(p: DeviceProfile): Animation {
        val drops = if (p.isCompact) List(6) { doubleArrayOf(1.5 + it * 2.0, it * 0.17) } else List(8) { doubleArrayOf(2.0 + it * 2.9, it * 0.13) }
        val splash = p.pick(2.0, 1.2); val hop = p.pick(6.0, 3.5)
        return p.frames(48, 55) { _, t ->
            val f = Frame.blank(p)
            val ground = p.size - p.pick(5, 3)
            for ((x, o) in drops) {
                val ph = (t * 2 + o) % 1.0
                if (ph < 0.8) { val y = ph / 0.8 * ground; f.put(x.roundToInt(), y.roundToInt(), 255); f.put(x.roundToInt(), y.roundToInt() - 1, 120) }
                else { val s = (ph - 0.8) / 0.2; f.put((x - 1 - s * splash).roundToInt(), ground - (s * (1 - s) * hop).roundToInt(), br(1 - s)); f.put((x + 1 + s * splash).roundToInt(), ground - (s * (1 - s) * hop).roundToInt(), br(1 - s)) }
            }
            for (x in p.pick(3, 1) until p.size - p.pick(3, 1)) f.put(x, ground + 1, 50)
            f
        }
    }

    fun waterSlosh(p: DeviceProfile) = p.frames(60, 50) { _, t ->
        val tilt = sin(TAU * t) * 0.35
        p.cells { x, y ->
            val surface = p.mid() + (x - p.mid()) * tilt + sin(TAU * (t * 3 + x / p.pick(12.0, 6.0))) * p.pick(0.6, 0.4)
            if (abs(y - surface) < 0.8) 255 else if (y > surface) 85 else 0
        }
    }
}
