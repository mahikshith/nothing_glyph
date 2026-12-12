package com.dotforge.device.library

import com.dotforge.device.AnimFrame
import com.dotforge.device.Animation
import com.dotforge.device.DeviceProfile
import com.dotforge.device.Frame
import com.dotforge.device.library.PresetGallery.c
import com.dotforge.device.library.PresetGallery.dot
import com.dotforge.device.library.PresetGallery.frame
import com.dotforge.device.library.PresetGallery.loop
import com.dotforge.device.library.PresetGallery.smooth
import com.dotforge.device.library.PresetGallery.wave
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The second set of presets, after the kinds of Glyph Matrix designs people share and keep: calm ripples, digital
 * rain, music bars, small games, dice, a spirit level, fire and night skies. Each is drawn for its grid, like the
 * first set ([PresetGallery]): finer detail on 25x25, fewer and bolder dots on 13x13.
 */
internal object PresetGalleryMore {
    /** A canvas of brightness 0..255 that keeps the brightest value written to a cell. */
    private class Canvas(val p: DeviceProfile) {
        val v = DoubleArray(p.cellCount)
        fun put(x: Int, y: Int, value: Double) {
            if (!p.isActive(x, y)) return
            val i = y * p.size + x
            if (value > v[i]) v[i] = value
        }
        /** A soft point at a fractional position, spread over the nearest cells. */
        fun soft(fx: Double, fy: Double, value: Double, radius: Double = 0.75) {
            val x0 = floor(fx - radius - 1).toInt()
            val y0 = floor(fy - radius - 1).toInt()
            for (y in y0..y0 + (radius * 2 + 3).toInt()) for (x in x0..x0 + (radius * 2 + 3).toInt()) {
                put(x, y, value * dot(x, y, fx, fy, radius))
            }
        }
        /** A line from (x0, y0) to (x1, y1), sampled finely so diagonals stay smooth. */
        fun line(x0: Double, y0: Double, x1: Double, y1: Double, value: Double, radius: Double = 0.55) {
            val n = max(2, (hypot(x1 - x0, y1 - y0) * 3).roundToInt())
            for (i in 0..n) soft(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n, value, radius)
        }
        fun toFrame(): Frame = frame(p) { x, y -> v[y * p.size + x] }
    }

    private fun paint(p: DeviceProfile, draw: Canvas.() -> Unit) = Canvas(p).apply(draw).toFrame()

    // ---------------------------------------------------------------- 1. digital rain

    /** Streams of light falling down every column, bright at the head, fading up the tail. */
    fun digitalRain(p: DeviceProfile): Animation {
        val small = p.isCompact
        val rnd = Random(21)
        val streams = (0 until p.size).map { x -> Triple(x, rnd.nextDouble(), if (small) 3 + rnd.nextInt(3) else 5 + rnd.nextInt(6)) } +
            if (small) emptyList() else (0 until p.size step 3).map { x -> Triple(x, rnd.nextDouble(), 4 + rnd.nextInt(4)) }
        val speeds = streams.map { 1 + rnd.nextInt(2) }
        return loop(p, 48, 55) { t ->
            paint(p) {
                streams.forEachIndexed { i, (x, offset, length) ->
                    val travel = p.size + length + 2
                    val head = ((t * speeds[i] + offset) % 1.0) * travel - 1
                    for (k in 0..length) {
                        val y = (head - k).roundToInt()
                        val value = if (k == 0) 255.0 else 190.0 * (1 - k / (length + 1.0)) + 25
                        put(x, y, value)
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- 2. fireside

    /** A flame that licks upward over two crossed logs. */
    fun fireside(p: DeviceProfile): Animation {
        val small = p.isCompact
        val s = p.size
        val base = if (small) s - 3 else s - 5
        val height = if (small) 8.5 else 16.5
        val half = if (small) 3.6 else 6.8
        return loop(p, 40, 70) { t ->
            val cx = c(p)
            frame(p) { x, y ->
                val logs = if (small) {
                    if (y == base + 1 && x in 3..9) 110.0 else 0.0
                } else {
                    val a = abs((y - (base + 2)) - (x - cx) * 0.28)
                    val b = abs((y - (base + 2)) + (x - cx) * 0.28)
                    if ((a < 0.6 || b < 0.6) && abs(x - cx) < 8) 110.0 else 0.0
                }
                if (y > base) return@frame logs
                val h = (base - y) / height
                val sway = 0.9 * sin(2 * PI * (2 * t) + y * 0.45) * h
                val width = half * (1 - h).coerceAtLeast(0.0).pow(0.7)
                val u = abs(x - cx - sway) / (width + 0.01)
                val flicker = 0.78 + 0.22 * sin(2 * PI * 3 * t + y * 0.9 + x * 0.6) * cos(2 * PI * 2 * t - y * 0.7 + x * 1.3)
                val flame = ((1 - u) * (1.15 - h)).coerceAtLeast(0.0) * flicker
                max(logs, (flame * 300).coerceAtMost(255.0) * if (flame > 0.08) 1.0 else 0.0)
            }
        }
    }

    // ---------------------------------------------------------------- 3. pulsar (Conway's Life)

    private val PULSAR = run {
        val q = listOf(1 to 0, 2 to 0, 3 to 0, 0 to 1, 0 to 2, 0 to 3, 5 to 1, 5 to 2, 5 to 3, 1 to 5, 2 to 5, 3 to 5)
        // one quarter's cells mirrored into all four quarters around the centre (offsets from -6 to 6)
        q.flatMap { (a, b) -> listOf(1 + a to 1 + b, -(1 + a) to 1 + b, 1 + a to -(1 + b), -(1 + a) to -(1 + b)) }.toSet()
    }

    /** Kok's galaxy for 13x13: a period-8 oscillator that spins out to fill the whole round grid and back. */
    private val SMALL_LIFE = listOf(
        "##.######", "##.######", "##.......", "##.....##", "##.....##",
        "##.....##", ".......##", "######.##", "######.##",
    ).flatMapIndexed { y, row -> row.mapIndexedNotNull { x, ch -> if (ch == '#') (x - 4) to (y - 4) else null } }.toSet()

    /** Conway's Game of Life running a pattern that repeats forever, with soft fades between generations. */
    fun pulsar(p: DeviceProfile): Animation {
        val ci = (p.size - 1) / 2
        val seed = if (p.isCompact) SMALL_LIFE else PULSAR
        var state = BooleanArray(p.cellCount).also { a -> for ((dx, dy) in seed) if (p.isActive(ci + dx, ci + dy)) a[(ci + dy) * p.size + ci + dx] = true }
        val seen = ArrayList<BooleanArray>()
        while (seen.none { it.contentEquals(state) } && seen.size < 120) { seen += state; state = lifeStep(p, state) }
        val cycle = seen.subList(seen.indexOfFirst { it.contentEquals(state) }, seen.size)
        val frames = ArrayList<AnimFrame>()
        for (g in cycle.indices) {
            val a = cycle[g]
            val b = cycle[(g + 1) % cycle.size]
            frames += AnimFrame(Frame(p, IntArray(p.cellCount) { if (a[it]) 255 else 0 }), 320)
            frames += AnimFrame(Frame(p, IntArray(p.cellCount) { if (a[it] && b[it]) 255 else if (a[it] || b[it]) 110 else 0 }), 90)
        }
        return Animation(p, frames)
    }

    private fun lifeStep(p: DeviceProfile, a: BooleanArray): BooleanArray = BooleanArray(p.cellCount) { i ->
        val x = i % p.size
        val y = i / p.size
        if (!p.mask[i]) return@BooleanArray false
        var n = 0
        for (dy in -1..1) for (dx in -1..1) if ((dx != 0 || dy != 0) && p.isActive(x + dx, y + dy) && a[(y + dy) * p.size + x + dx]) n++
        n == 3 || (a[i] && n == 2)
    }

    // ---------------------------------------------------------------- 4. serpent

    /** A snake winds a figure of eight, snapping up the dots that appear ahead of it. */
    fun serpent(p: DeviceProfile): Animation {
        val small = p.isCompact
        val a = if (small) 5.4 else 10.6
        val path = ArrayList<Pair<Int, Int>>()
        for (i in 0 until 2000) {
            val th = 2 * PI * i / 2000
            val d = 1 + sin(th) * sin(th)
            val x = (c(p) + a * cos(th) / d).roundToInt()
            val y = (c(p) + a * 1.7 * sin(th) * cos(th) / d).roundToInt()
            if (path.isEmpty() || path.last() != (x to y)) path += x to y
        }
        if (path.first() == path.last()) path.removeAt(path.lastIndex)
        val n = path.size
        val length = if (small) 7 else 14
        val food = listOf(n / 5, n / 2, 4 * n / 5)
        return Animation(p, List(n) { head ->
            AnimFrame(paint(p) {
                for (k in 0 until length) {
                    val (x, y) = path[((head - k) % n + n) % n]
                    put(x, y, if (k == 0) 255.0 else 200.0 - 120.0 * k / length)
                }
                for ((j, f) in food.withIndex()) {
                    val ahead = ((f - head) % n + n) % n
                    if (ahead in 1 until n / 2) {
                        val (x, y) = path[f]
                        put(x, y, if ((head + j) % 6 < 3) 255.0 else 120.0)
                    }
                }
            }, if (small) 90 else 60)
        })
    }

    // ---------------------------------------------------------------- 5. paddle rally

    private fun tri(t: Double) = 1 - abs((t % 1.0 + 1.0) % 1.0 * 2 - 1)

    /** A ball rallies between two paddles that follow it, over a dotted net. */
    fun paddleRally(p: DeviceProfile): Animation {
        val small = p.isCompact
        val s = p.size
        val left = if (small) 1 else 2
        val right = s - 1 - left
        val reach = if (small) 1 else 2
        val (yTop, yBottom) = if (small) 3.0 to 9.0 else 4.0 to 20.0
        val n = 96
        return loop(p, n, 45) { t ->
            fun ballAt(tt: Double) = Pair(left + 1 + tri(tt * 3) * (right - left - 2), yTop + tri(tt * 2 + 0.15) * (yBottom - yTop))
            val (bx, by) = ballAt(t)
            paint(p) {
                for (y in 0 until s step 2) put(c(p).toInt(), y, 30.0)
                val lag = ballAt(t - 0.02).second
                val lp = if (bx < s / 2.0) by else lag * 0.6 + c(p) * 0.4
                val rp = if (bx >= s / 2.0) by else lag * 0.6 + c(p) * 0.4
                for (dy in -reach..reach) {
                    put(left, (lp + dy).roundToInt().coerceIn(yTop.toInt(), yBottom.toInt()), 200.0)
                    put(right, (rp + dy).roundToInt().coerceIn(yTop.toInt(), yBottom.toInt()), 200.0)
                }
                val (tx, ty) = ballAt(t - 1.0 / n)
                put(tx.roundToInt(), ty.roundToInt(), 70.0)
                put(bx.roundToInt(), by.roundToInt(), 255.0)
            }
        }
    }

    // ---------------------------------------------------------------- 6. galaxy swirl

    /** A two-armed spiral galaxy turns around its bright core. */
    fun galaxySwirl(p: DeviceProfile): Animation {
        val small = p.isCompact
        val twist = if (small) 1.5 else 2.3
        val reach = if (small) 6.2 else 12.2
        val rnd = Random(5)
        val stars = List(if (small) 3 else 7) { rnd.nextInt(p.cellCount) }.filter { p.mask[it] }
        return loop(p, 60, 70) { t ->
            frame(p) { x, y ->
                val dx = x - c(p)
                val dy = y - c(p)
                val r = hypot(dx, dy)
                val phi = atan2(dy, dx) - 2 * PI * t / 2 - twist * ln(r + 1)
                val arm = cos(phi).pow(2).pow(if (small) 3.0 else 5.0)
                val fall = (1 - r / reach).coerceAtLeast(0.0)
                val core = exp(-r * r / (if (small) 1.6 else 4.5))
                val star = if (y * p.size + x in stars) 40 + 120 * wave(t * 2 + x * 0.1) else 0.0
                max(star, 255 * (core + arm * fall * 0.9).coerceAtMost(1.0))
            }
        }
    }

    // ---------------------------------------------------------------- 7. heart monitor

    private fun ecg(u: Double): Double {
        fun bump(at: Double, w: Double, h: Double) = h * exp(-((u - at) / w).pow(2))
        return bump(0.18, 0.04, 0.15) - bump(0.33, 0.012, 0.15) + bump(0.37, 0.016, 1.0) - bump(0.41, 0.014, 0.3) + bump(0.62, 0.06, 0.28)
    }

    /** A heartbeat trace sweeps across like a monitor, the old line fading behind the new. */
    fun heartMonitor(p: DeviceProfile): Animation {
        val s = p.size
        val amp = if (p.isCompact) 5.0 else 10.0
        val base = c(p) + if (p.isCompact) 1.5 else 3.0
        // 13 samples would step over the narrow spike, so the small trace is placed by hand
        val ys = if (p.isCompact) listOf(7, 6, 7, 7, 8, 2, 9, 7, 7, 6, 6, 7, 7).map { it.toDouble() }
        else List(s) { x -> base - amp * ecg(x / (s - 1.0)) }
        return Animation(p, List(s) { head ->
            AnimFrame(paint(p) {
                for (x in 0 until s) {
                    val age = ((head - x) % s + s) % s
                    val v = 255 * (1 - age / s.toDouble()).pow(1.6)
                    if (v < 12) continue
                    val y0 = ys[x]
                    val y1 = if (x + 1 < s && x + 1 != (head + 1) % s) ys[x + 1] else y0
                    val lo = min(y0, y1).roundToInt()
                    val hi = max(y0, y1).roundToInt()
                    for (y in lo..max(lo, hi - 1).coerceAtLeast(lo)) put(x, y, v)
                    put(x, y0.roundToInt(), v)
                }
            }, if (p.isCompact) 65 else 36)
        })
    }

    // ---------------------------------------------------------------- 8. starbursts

    /** Rockets climb and burst into falling sparks, three at a time. */
    fun starbursts(p: DeviceProfile): Animation {
        val small = p.isCompact
        val bursts = if (small) listOf(Triple(4.0, 4.0, 0.0), Triple(8.5, 5.0, 0.36), Triple(6.0, 3.0, 0.7))
        else listOf(Triple(8.0, 8.0, 0.0), Triple(16.5, 10.0, 0.34), Triple(12.0, 6.0, 0.68))
        val sparks = if (small) 8 else 14
        val rise = 0.14
        val burst = 0.3
        val reach = if (small) 3.6 else 7.0
        return loop(p, 72, 50) { t ->
            paint(p) {
                for ((bx, by, start) in bursts) {
                    val age = ((t - start) % 1.0 + 1.0) % 1.0
                    if (age < rise) {
                        val k = age / rise
                        val y = p.size - 1 - (p.size - 1 - by) * k
                        soft(bx, y, 220.0, 0.45)
                        soft(bx, y + 1.2, 80.0, 0.45)
                    } else if (age < rise + burst) {
                        val k = (age - rise) / burst
                        val r = reach * (1 - (1 - k).pow(2.5))
                        val drop = k * k * (if (small) 1.5 else 3.0)
                        val v = 255 * (1 - k).pow(1.3)
                        for (i in 0 until sparks) {
                            val a = 2 * PI * i / sparks
                            soft(bx + r * cos(a), by + r * sin(a) + drop, v, 0.5)
                        }
                        if (k < 0.2) soft(bx, by, 255.0, 1.0)
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- 9. tunnel

    /** Square rings rush toward you down a gently swaying corridor. */
    fun tunnel(p: DeviceProfile): Animation {
        val small = p.isCompact
        val k = if (small) 6.0 else 13.0
        return loop(p, 40, 50) { t ->
            val ox = c(p) + (if (small) 0.8 else 1.6) * sin(2 * PI * t)
            val oy = c(p) + (if (small) 0.6 else 1.2) * sin(4 * PI * t)
            frame(p) { x, y ->
                val d = max(abs(x - ox), abs(y - oy)) + 0.35
                val depth = k / d
                val stripe = ((depth + 2 * t * 2) % 1.0 + 1.0) % 1.0
                val ring = if (stripe < (if (small) 0.32 else 0.28)) 1.0 else 0.0
                val near = smooth(0.8, if (small) 4.0 else 8.0, d)
                ring * (40 + 215 * near)
            }
        }
    }

    // ---------------------------------------------------------------- 10. lava lamp

    /** Warm blobs rise, merge and sink, like wax in a lamp. */
    fun lavaLamp(p: DeviceProfile): Animation {
        val small = p.isCompact
        val s = p.size
        val blobs = if (small) listOf(Triple(4.5, 1, 0.0), Triple(8.0, 1, 0.45), Triple(6.0, 2, 0.2))
        else listOf(Triple(8.0, 1, 0.0), Triple(16.0, 1, 0.5), Triple(12.0, 2, 0.25), Triple(10.0, 1, 0.75))
        val r = if (small) 1.9 else 3.6
        return loop(p, 80, 60) { t ->
            val centres = blobs.mapIndexed { i, (x, speed, off) ->
                val y = c(p) + (s * 0.36) * sin(2 * PI * (t * speed + off))
                Pair(x + (if (small) 0.6 else 1.2) * sin(2 * PI * (t + i * 0.3)), y)
            }
            frame(p) { x, y ->
                val field = centres.sumOf { (bx, by) -> r * r / ((x - bx).pow(2) + (y - by).pow(2) + 0.6) }
                val edge = smooth(0.85, 1.25, field)
                edge * (120 + 135 * smooth(1.2, 3.0, field))
            }
        }
    }

    // ---------------------------------------------------------------- 11. double helix

    /** Two strands twist around each other, the near one bright, joined by rungs. */
    fun doubleHelix(p: DeviceProfile): Animation {
        val small = p.isCompact
        val amp = if (small) 3.6 else 7.2
        val turns = if (small) 1.0 else 1.4
        val rungEvery = if (small) 2 else 3
        return loop(p, 48, 60) { t ->
            paint(p) {
                for (y in 0 until p.size) {
                    val ph = 2 * PI * (turns * y / p.size + t)
                    val x1 = c(p) + amp * sin(ph)
                    val x2 = c(p) - amp * sin(ph)
                    val near1 = cos(ph) > 0
                    if (y % rungEvery == 0) for (x in min(x1, x2).roundToInt()..max(x1, x2).roundToInt()) put(x, y, 55.0)
                    soft(x1, y.toDouble(), if (near1) 255.0 else 95.0, 0.55)
                    soft(x2, y.toDouble(), if (near1) 95.0 else 255.0, 0.55)
                }
            }
        }
    }

    // ---------------------------------------------------------------- 12. eclipse

    /** The moon slides over the sun; at totality the corona flares, with a diamond ring either side. */
    fun eclipse(p: DeviceProfile): Animation {
        val small = p.isCompact
        val r = if (small) 3.3 else 6.4
        val cx = c(p)
        val n = 72
        return Animation(p, List(n) { i ->
            val t = i / n.toDouble()
            val mx = cx + (t - 0.5) * (p.size + 2 * r) * 1.1
            val cover = (1 - abs(mx - cx) / (2 * r)).coerceIn(0.0, 1.0)
            val total = smooth(0.9, 1.0, cover)
            val ring = smooth(0.78, 0.9, cover) * (1 - total)
            AnimFrame(frame(p) { x, y ->
                val ds = hypot(x - cx, y - cx)
                val dm = hypot(x - mx, y - cx)
                val sun = dot(x, y, cx, cx, r) * (1 - dot(x, y, mx, cx, r + 0.15)) * 255
                val a = atan2(y - cx, x - cx)
                val rays = 0.6 + 0.4 * abs(sin(a * (if (small) 4 else 6)))
                val corona = (1 - abs(ds - r - (if (small) 1.0 else 1.8)) / (if (small) 1.2 else 2.0)).coerceAtLeast(0.0) * (35 + 190 * total) * rays
                val side = if (mx < cx) 1 else -1
                val diamond = ring * 255 * dot(x, y, cx + side * (r - 0.3), cx, 0.8)
                if (dm < r - 0.4 && ds < r + 0.6) diamond else max(max(sun, corona), diamond)
            }, if (i == n / 2) 900 else 70)
        })
    }

    // ---------------------------------------------------------------- 13. radial beat

    /** Spokes jump out from a ring to the beat, like a round equaliser. */
    fun radialBeat(p: DeviceProfile): Animation {
        val small = p.isCompact
        val spokes = if (small) 8 else 16
        val inner = if (small) 1.6 else 3.2
        val most = if (small) 4.2 else 8.6
        return loop(p, 64, 55) { t ->
            val kick = exp(-((t * 4) % 1.0) * 6)
            paint(p) {
                for (i in 0 until spokes) {
                    val a = 2 * PI * i / spokes - PI / 2
                    val level = (0.35 + 0.3 * sin(2 * PI * (2 * t + i * 0.23)) + 0.2 * sin(2 * PI * (3 * t + i * 0.61)) + 0.25 * kick).coerceIn(0.1, 1.0)
                    val len = level * most
                    var r = inner + 0.6
                    while (r <= inner + len) {
                        soft(c(p) + r * cos(a), c(p) + r * sin(a), 120 + 135 * (r - inner) / most, 0.5)
                        r += 0.5
                    }
                }
                for (k in 0 until 24) {
                    val a = 2 * PI * k / 24
                    soft(c(p) + inner * cos(a), c(p) + inner * sin(a), 60.0, 0.5)
                }
                soft(c(p), c(p), 120 + 135 * kick, if (small) 0.6 else 1.3)
            }
        }
    }

    // ---------------------------------------------------------------- 14. spinning cube

    /** A wireframe cube turns in space, its far edges dimmer than the near ones. */
    fun spinningCube(p: DeviceProfile): Animation {
        val small = p.isCompact
        val size = if (small) 3.4 else 7.0
        val corners = listOf(-1.0, 1.0).flatMap { x -> listOf(-1.0, 1.0).flatMap { y -> listOf(-1.0, 1.0).map { z -> Triple(x, y, z) } } }
        val edges = corners.indices.flatMap { i -> corners.indices.filter { j -> j > i && (0..2).count { listOf(corners[i].first, corners[i].second, corners[i].third)[it] != listOf(corners[j].first, corners[j].second, corners[j].third)[it] } == 1 }.map { i to it } }
        return loop(p, 72, 50) { t ->
            val ay = 2 * PI * t
            val ax = 0.55 + 0.25 * sin(2 * PI * t)
            val pts = corners.map { (x, y, z) ->
                val x1 = x * cos(ay) + z * sin(ay)
                val z1 = -x * sin(ay) + z * cos(ay)
                val y2 = y * cos(ax) - z1 * sin(ax)
                val z2 = y * sin(ax) + z1 * cos(ax)
                val k = 4.0 / (4.0 + z2)
                Triple(c(p) + x1 * size * k, c(p) + y2 * size * k, z2)
            }
            paint(p) {
                for ((i, j) in edges) {
                    val depth = (pts[i].third + pts[j].third) / 2
                    val v = 255 - 150 * (depth + 1.5) / 3
                    line(pts[i].first, pts[i].second, pts[j].first, pts[j].second, v, if (small) 0.45 else 0.5)
                }
            }
        }
    }

    // ---------------------------------------------------------------- 15. prism

    /** A kaleidoscope: one moving pattern mirrored into six slices (four on 13x13). */
    fun prism(p: DeviceProfile): Animation {
        val small = p.isCompact
        val folds = if (small) 4 else 6
        val wedge = PI / folds
        return loop(p, 60, 70) { t ->
            frame(p) { x, y ->
                val dx = x - c(p)
                val dy = y - c(p)
                val r = hypot(dx, dy) / (if (small) 1.0 else 1.9)
                var a = (atan2(dy, dx) + 2 * PI) % (2 * wedge)
                if (a > wedge) a = 2 * wedge - a
                val v = sin(r * 1.5 - 2 * PI * t * 2 + 2.2 * sin(a * 3 + 2 * PI * t)) * cos(a * 4 - r * 0.6 + 2 * PI * t)
                val edge = smooth(0.25, 0.6, v)
                edge * (110 + 145 * smooth(0.0, 6.0, hypot(dx, dy)))
            }
        }
    }

    // ---------------------------------------------------------------- 16. lucky dice

    private fun pips(n: Int): List<Pair<Int, Int>> = when (n) {
        1 -> listOf(0 to 0)
        2 -> listOf(-1 to -1, 1 to 1)
        3 -> listOf(-1 to -1, 0 to 0, 1 to 1)
        4 -> listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)
        5 -> listOf(-1 to -1, 1 to -1, 0 to 0, -1 to 1, 1 to 1)
        else -> listOf(-1 to -1, 1 to -1, -1 to 0, 1 to 0, -1 to 1, 1 to 1)
    }

    private fun die(p: DeviceProfile, value: Int, shiftX: Int = 0, shiftY: Int = 0): Frame = paint(p) {
        val ci = (p.size - 1) / 2 + shiftX
        val cj = (p.size - 1) / 2 + shiftY
        val half = if (p.isCompact) 4 else 7
        for (k in -half + 1 until half) {
            put(ci + k, cj - half, 140.0); put(ci + k, cj + half, 140.0)
            put(ci - half, cj + k, 140.0); put(ci + half, cj + k, 140.0)
        }
        val gap = if (p.isCompact) 2 else 4
        for ((a, b) in pips(value)) {
            if (p.isCompact) put(ci + a * gap, cj + b * gap, 255.0)
            else soft((ci + a * gap).toDouble(), (cj + b * gap).toDouble(), 255.0, 1.1)
        }
    }

    /** A die tumbles and lands on a number, again and again. */
    fun luckyDice(p: DeviceProfile): Animation {
        val landings = listOf(6, 3, 5, 1, 4, 2)
        val rnd = Random(3)
        val out = ArrayList<AnimFrame>()
        for (land in landings) {
            for (k in 0 until 5) {
                val face = 1 + rnd.nextInt(6)
                out += AnimFrame(die(p, face, rnd.nextInt(3) - 1, rnd.nextInt(3) - 1), 70 + k * 25)
            }
            out += AnimFrame(die(p, land), 1400)
        }
        return Animation(p, out)
    }

    // ---------------------------------------------------------------- 17. bubble level

    /** A spirit level's bubble swings out, wobbles and settles between the marks. */
    fun bubbleLevel(p: DeviceProfile): Animation {
        val small = p.isCompact
        val (top, bottom) = if (small) 5 to 7 else 10 to 14
        val (x0, x1) = if (small) 1 to 11 else 3 to 21
        val reach = if (small) 3.0 else 6.5
        return loop(p, 80, 50) { t ->
            val swing = sin(2 * PI * t).pow(3) + 0.12 * sin(2 * PI * 7 * t) * abs(sin(2 * PI * t))
            val bx = c(p) + reach * swing
            val by = (top + bottom) / 2.0
            paint(p) {
                for (x in x0..x1) { put(x, top, 70.0); put(x, bottom, 70.0) }
                for (y in top..bottom) { put(x0, y, 70.0); put(x1, y, 70.0) }
                val mark = if (small) 2 else 3
                for (m in listOf(-mark, mark)) { put(c(p).toInt() + m, top - 1, 140.0); put(c(p).toInt() + m, bottom + 1, 140.0) }
                if (small) { soft(bx, by, 255.0, 0.9) } else {
                    for (dx in -2..2) for (dy in -1..1) if (abs(dx) + abs(dy) < 3) soft(bx + dx, by + dy, 255.0, 0.55)
                }
            }
        }
    }

    // ---------------------------------------------------------------- 18. raindrops

    /** Drops land here and there and spread rings across a still pond. */
    fun raindrops(p: DeviceProfile): Animation {
        val small = p.isCompact
        val drops = if (small) listOf(Triple(4.0, 5.0, 0.0), Triple(8.0, 8.0, 0.27), Triple(7.0, 3.5, 0.52), Triple(3.5, 8.5, 0.76))
        else listOf(Triple(8.0, 9.0, 0.0), Triple(16.0, 15.0, 0.17), Triple(14.0, 7.0, 0.35), Triple(7.0, 16.0, 0.5), Triple(17.0, 10.0, 0.68), Triple(11.0, 13.0, 0.84))
        val life = 0.42
        val reach = if (small) 5.5 else 10.0
        return loop(p, 72, 55) { t ->
            frame(p) { x, y ->
                var v = 0.0
                for ((dx, dy, start) in drops) {
                    val age = ((t - start) % 1.0 + 1.0) % 1.0
                    if (age > life) continue
                    val k = age / life
                    val d = hypot(x - dx, y - dy)
                    val r = reach * k.pow(0.7)
                    val fade = (1 - k).pow(1.4)
                    v = max(v, 255 * fade * (1 - abs(d - r) / 0.8).coerceAtLeast(0.0))
                    v = max(v, 120 * fade * (1 - abs(d - r * 0.55) / 0.7).coerceAtLeast(0.0) * smooth(0.05, 0.25, k))
                    if (k < 0.06) v = max(v, 255 * dot(x, y, dx, dy, 0.7))
                }
                v
            }
        }
    }

    // ---------------------------------------------------------------- 19. snowfall

    /** Flakes drift down and sway, the near ones brighter and quicker, over soft drifts. */
    fun snowfall(p: DeviceProfile): Animation {
        val small = p.isCompact
        val rnd = Random(9)
        val flakes = List(if (small) 11 else 24) { Triple(rnd.nextDouble() * p.size, rnd.nextDouble(), if (rnd.nextInt(3) == 0) 2 else 1) }
        return loop(p, 72, 70) { t ->
            paint(p) {
                for (x in 0 until p.size) {
                    val drift = (if (small) 1.2 else 2.4) * (0.6 + 0.4 * sin(x * 0.5 + 1.0))
                    for (k in 0 until drift.roundToInt()) put(x, p.size - 1 - k - (if (small) 1 else 2), 60.0)
                }
                for ((fx, off, speed) in flakes) {
                    val y = ((t * speed + off) % 1.0) * (p.size + 2) - 1
                    val x = fx + (if (small) 0.6 else 1.1) * sin(2 * PI * (t * 3 + off * 5))
                    soft(x, y, if (speed == 2) 255.0 else 130.0, 0.5)
                }
            }
        }
    }

    // ---------------------------------------------------------------- 20. cradle

    /** A cradle of hanging balls: the end ones swing out in turn and knock the row. */
    fun cradle(p: DeviceProfile): Animation {
        val small = p.isCompact
        val count = if (small) 3 else 5
        val gap = if (small) 2.0 else 3.0
        val pivotY = if (small) 2.0 else 6.0
        val length = if (small) 5.0 else 10.0
        val ballR = if (small) 0.5 else 1.35
        val swing = if (small) 0.55 else 0.42
        return loop(p, 56, 45) { t ->
            val s = sin(2 * PI * t)
            val leftA = if (s < 0) -swing * (-s).pow(0.8) else 0.0
            val rightA = if (s > 0) swing * s.pow(0.8) else 0.0
            paint(p) {
                val first = c(p) - gap * (count - 1) / 2
                line(first - (if (small) 1 else 3), pivotY, first + gap * (count - 1) + (if (small) 1 else 3), pivotY, 90.0, 0.45)
                for (i in 0 until count) {
                    val px = first + gap * i
                    val a = when (i) { 0 -> leftA; count - 1 -> rightA; else -> 0.0 }
                    val bx = px + length * sin(a)
                    val by = pivotY + length * cos(a)
                    line(px, pivotY, bx, by, 45.0, 0.4)
                    soft(bx, by, 255.0, ballR)
                }
            }
        }
    }
}
