package com.dotforge.device.library

import com.dotforge.device.AnimFrame
import com.dotforge.device.Animation
import com.dotforge.device.DeviceProfile
import com.dotforge.device.Frame
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Simulation and particle effects: fixed seeds, the same frames on every run. */
internal object GenSim {
    private fun List<Frame>.anim(p: DeviceProfile, ms: Int) = Animation(p, map { AnimFrame(it, ms) })

    fun fire(p: DeviceProfile): Animation {
        val n = p.size
        val rnd = Random(3)
        var heat = Array(n) { DoubleArray(n) }
        val out = ArrayList<Frame>()
        for (step in 0 until 40 + 48) {
            val next = Array(n) { DoubleArray(n) }
            for (y in 0 until n - 1) for (x in 0 until n) {
                val below = heat[y + 1][x] * 2 + heat[y + 1][(x + 1) % n] + heat[y + 1][(x + n - 1) % n] + (if (y + 2 < n) heat[y + 2][x] else 0.0)
                next[y][x] = (below / 5.0 - p.pick(0.028, 0.06)).coerceAtLeast(0.0)
            }
            for (x in 0 until n) next[n - 1][x] = if (rnd.nextDouble() < 0.8) 0.7 + rnd.nextDouble() * 0.3 else rnd.nextDouble() * 0.4
            heat = next
            if (step >= 40) out += p.cells { x, y -> br(heat[y][x].pow(0.8) * 1.15) }
        }
        return out.anim(p, 55)
    }

    fun matrixRain(p: DeviceProfile): Animation {
        val n = p.size
        val rnd = Random(8)
        val cols = List(n) { doubleArrayOf(rnd.nextDouble() * 2 * n, 0.5 + rnd.nextInt(3) * 0.5, if (p.isCompact) 2.0 + rnd.nextInt(4) else 4.0 + rnd.nextInt(8)) }
        return p.frames(60, 55) { i, _ ->
            p.cells { x, y ->
                val (start, speed, len) = cols[x]
                val head = (start + i * speed) % (2.0 * n) - 4
                val d = head - y
                if (d < 0 || d > len) 0 else if (d < 1) 255 else (190 * (1 - d / len)).toInt()
            }
        }
    }

    fun life(p: DeviceProfile): Animation {
        val n = p.size
        val rnd = Random(12)
        fun seed() = Array(n) { y -> BooleanArray(n) { x -> p.isActive(x, y) && rnd.nextDouble() < 0.33 } }
        var g = seed()
        var prev: Array<BooleanArray>? = null
        var prev2: Array<BooleanArray>? = null
        val age = Array(n) { IntArray(n) }
        val out = ArrayList<Frame>()
        repeat(96) {
            out += p.cells { x, y -> if (g[y][x]) (150 + min(age[y][x], 5) * 21) else 0 }
            val next = Array(n) { y -> BooleanArray(n) { x ->
                var c = 0
                for (dy in -1..1) for (dx in -1..1) if ((dx != 0 || dy != 0) && g[(y + dy + n) % n][(x + dx + n) % n]) c++
                if (g[y][x]) c == 2 || c == 3 else c == 3
            } }
            for (y in 0 until n) for (x in 0 until n) age[y][x] = if (next[y][x] && g[y][x]) age[y][x] + 1 else 0
            val stagnant = next.contentDeepEquals(g) || next.contentDeepEquals(prev) || next.contentDeepEquals(prev2)
            prev2 = prev; prev = g
            g = if (stagnant) seed() else next
            if (stagnant) for (row in age) row.fill(0)
        }
        return out.anim(p, 120)
    }

    fun sand(p: DeviceProfile): Animation {
        val n = p.size
        val grid = Array(n) { y -> BooleanArray(n) { x -> !p.isActive(x, y) } } // true = blocked
        val sand = Array(n) { BooleanArray(n) }
        val rnd = Random(14)
        val out = ArrayList<Frame>()
        // a compact grid holds a quarter of the grains: it drops one every third frame, from nearer the top
        val top = p.pick(3, 1)
        repeat(100) { i ->
            val sx = (p.mid() + p.pick(3.0, 1.5) * sin(i * 0.31)).roundToInt()
            if ((!p.isCompact || i % 3 == 0) && !grid[top][sx]) { sand[top][sx] = true; grid[top][sx] = true }
            for (y in n - 2 downTo 0) for (x in 0 until n) if (sand[y][x]) {
                val dir = if (rnd.nextBoolean()) 1 else -1
                val moves = listOf(0 to 1, dir to 1, -dir to 1)
                for ((dx, dy) in moves) {
                    val nx = x + dx; val ny = y + dy
                    if (nx in 0 until n && ny in 0 until n && !grid[ny][nx]) {
                        sand[y][x] = false; grid[y][x] = false; sand[ny][nx] = true; grid[ny][nx] = true; break
                    }
                }
            }
            out += p.cells { x, y -> if (sand[y][x]) 210 else 0 }
        }
        return out.anim(p, 60)
    }

    fun boids(p: DeviceProfile): Animation {
        val rnd = Random(2)
        val m = p.mid()
        val n = p.pick(14, 8); val spread = p.pick(4.0, 2.5)
        val near = p.pick(9.0, 5.0); val apart = p.pick(1.8, 1.2); val fence = p.pick(9.0, 4.2); val speed = p.pick(0.9, 0.55)
        val px = DoubleArray(n) { m + rnd.nextDouble(-spread, spread) }; val py = DoubleArray(n) { m + rnd.nextDouble(-spread, spread) }
        val vx = DoubleArray(n) { rnd.nextDouble(-1.0, 1.0) }; val vy = DoubleArray(n) { rnd.nextDouble(-1.0, 1.0) }
        val out = ArrayList<Frame>()
        repeat(96) {
            for (b in px.indices) {
                var ax = 0.0; var ay = 0.0; var cx = 0.0; var cy = 0.0; var cnt = 0
                for (o in px.indices) if (o != b) {
                    val dx = px[o] - px[b]; val dy = py[o] - py[b]; val d = hypot(dx, dy)
                    if (d < near) { ax += vx[o]; ay += vy[o]; cx += dx; cy += dy; cnt++ }
                    if (d < apart && d > 0) { vx[b] -= dx / d * 0.08; vy[b] -= dy / d * 0.08 }
                }
                if (cnt > 0) { vx[b] += (ax / cnt - vx[b]) * 0.08 + cx / cnt * 0.01; vy[b] += (ay / cnt - vy[b]) * 0.08 + cy / cnt * 0.01 }
                val dm = hypot(px[b] - m, py[b] - m)
                if (dm > fence) { vx[b] -= (px[b] - m) / dm * 0.12; vy[b] -= (py[b] - m) / dm * 0.12 }
                val sp = hypot(vx[b], vy[b]).coerceAtLeast(0.01)
                val k = speed / sp
                vx[b] *= k; vy[b] *= k
            }
            for (b in px.indices) { px[b] += vx[b]; py[b] += vy[b] }
            val f = Frame.blank(p)
            for (b in px.indices) { f.dot(px[b], py[b], 255, p.pick(0.5, 0.3)); f.dot(px[b] - vx[b], py[b] - vy[b], 110, 0.3) }
            out += f
        }
        return out.anim(p, 70)
    }

    fun ant(p: DeviceProfile): Animation {
        val n = p.size
        val cell = Array(n) { BooleanArray(n) }
        var x = n / 2; var y = n / 2; var dir = 0
        val dx = intArrayOf(0, 1, 0, -1); val dy = intArrayOf(-1, 0, 1, 0)
        val out = ArrayList<Frame>()
        repeat(100) {
            repeat(5) {
                dir = if (cell[y][x]) (dir + 3) % 4 else (dir + 1) % 4
                cell[y][x] = !cell[y][x]
                x = (x + dx[dir] + n) % n; y = (y + dy[dir] + n) % n
            }
            val f = p.cells { cx, cy -> if (cell[cy][cx]) 120 else 0 }
            f.put(x, y, 255)
            out += f
        }
        return out.anim(p, 70)
    }

    fun reaction(p: DeviceProfile): Animation {
        val n = p.size
        var u = Array(n) { DoubleArray(n) { 1.0 } }
        var v = Array(n) { DoubleArray(n) }
        val rnd = Random(30)
        repeat(6) { val cx = rnd.nextInt(3, n - 3); val cy = rnd.nextInt(3, n - 3)
            for (dy in -1..1) for (dx in -1..1) { u[cy + dy][cx + dx] = 0.5; v[cy + dy][cx + dx] = 0.25 } }
        fun step() {
            val nu = Array(n) { DoubleArray(n) }; val nv = Array(n) { DoubleArray(n) }
            for (y in 0 until n) for (x in 0 until n) {
                var lu = -u[y][x]; var lv = -v[y][x]
                for ((ox, oy, w) in LAP) {
                    val xx = (x + ox + n) % n; val yy = (y + oy + n) % n
                    lu += u[yy][xx] * w; lv += v[yy][xx] * w
                }
                val uvv = u[y][x] * v[y][x] * v[y][x]
                nu[y][x] = (u[y][x] + 0.2097 * lu - uvv + 0.037 * (1 - u[y][x])).coerceIn(0.0, 1.0)
                nv[y][x] = (v[y][x] + 0.105 * lv + uvv - (0.06 + 0.037) * v[y][x]).coerceIn(0.0, 1.0)
            }
            u = nu; v = nv
        }
        repeat(300) { step() }
        val out = ArrayList<Frame>()
        repeat(60) { repeat(6) { step() }; out += p.cells { x, y -> br(v[y][x] * 3.2) } }
        return out.anim(p, 70)
    }

    private val LAP = listOf(Triple(-1, 0, 0.2), Triple(1, 0, 0.2), Triple(0, -1, 0.2), Triple(0, 1, 0.2),
        Triple(-1, -1, 0.05), Triple(1, -1, 0.05), Triple(-1, 1, 0.05), Triple(1, 1, 0.05))

    fun flowField(p: DeviceProfile): Animation {
        val rnd = Random(6)
        val m = p.mid()
        val spread = p.pick(8.0, 4.0)
        val px = DoubleArray(p.pick(34, 12)) { m + rnd.nextDouble(-spread, spread) }; val py = DoubleArray(px.size) { m + rnd.nextDouble(-spread, spread) }
        val buf = DoubleArray(p.cellCount)
        val out = ArrayList<Frame>()
        repeat(96) { i ->
            for (c in buf.indices) buf[c] *= p.pick(0.86, 0.75)
            for (b in px.indices) {
                val z = p.pick(0.17, 0.3)
                val a = noise(px[b] * z, py[b] * z + i * 0.012, 5) * TAU * 2
                px[b] += cos(a) * p.pick(0.7, 0.5); py[b] += sin(a) * p.pick(0.7, 0.5)
                if (hypot(px[b] - m, py[b] - m) > p.size / 2.0 - 0.5) { px[b] = m + rnd.nextDouble(-spread, spread); py[b] = m + rnd.nextDouble(-spread, spread) }
                val xi = px[b].roundToInt(); val yi = py[b].roundToInt()
                if (p.isActive(xi, yi)) buf[p.index(xi, yi)] = 1.0
            }
            out += p.cells { x, y -> br(buf[p.index(x, y)]) }
        }
        return out.anim(p, 55)
    }

    fun maze(p: DeviceProfile): Animation {
        val n = p.size
        // a compact grid carves on rows and columns 1-11, so no corridor runs along the clipped top and bottom rows
        val o = p.pick(0, 1)
        val cellsN = if (p.isCompact) (n - 1) / 2 else n / 2 + 1
        val rnd = Random(40)
        val carved = Array(n) { BooleanArray(n) }
        val order = ArrayList<IntArray>()
        val seen = Array(cellsN) { BooleanArray(cellsN) }
        val stack = ArrayDeque<IntArray>()
        stack.add(intArrayOf(cellsN / 2, cellsN / 2)); seen[cellsN / 2][cellsN / 2] = true
        order += intArrayOf(cellsN / 2 * 2 + o, cellsN / 2 * 2 + o)
        while (stack.isNotEmpty()) {
            val (cx, cy) = stack.last()
            val opts = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0).filter { (dx, dy) -> cx + dx in 0 until cellsN && cy + dy in 0 until cellsN && !seen[cy + dy][cx + dx] }
            if (opts.isEmpty()) { stack.removeLast(); continue }
            val (dx, dy) = opts[rnd.nextInt(opts.size)]
            seen[cy + dy][cx + dx] = true
            order += intArrayOf(cx * 2 + dx + o, cy * 2 + dy + o); order += intArrayOf((cx + dx) * 2 + o, (cy + dy) * 2 + o)
            stack.add(intArrayOf(cx + dx, cy + dy))
        }
        val per = (order.size + 79) / 80
        val out = ArrayList<Frame>()
        for (i in 0 until 90) {
            val upto = min(order.size, (i + 1) * per)
            for (k in max(0, i * per) until upto) carved[order[k][1]][order[k][0]] = true
            val f = p.cells { x, y -> if (carved[y][x]) 150 else 0 }
            if (upto < order.size) f.put(order[upto - 1][0], order[upto - 1][1], 255)
            out += f
        }
        return out.anim(p, 60)
    }

    fun balls(p: DeviceProfile): Animation {
        val m = p.mid(); val r = p.size / 2.0 - p.pick(2.2, 1.3)
        val bx = if (p.isCompact) doubleArrayOf(m - 2, m + 1.5, m, m + 2.5) else doubleArrayOf(m - 4, m + 3, m, m + 5)
        val by = if (p.isCompact) doubleArrayOf(m, m - 2, m + 2, m + 0.5) else doubleArrayOf(m, m - 4, m + 4, m + 1)
        val sp = p.pick(1.0, 0.6)
        val vx = doubleArrayOf(0.9 * sp, -0.7 * sp, 0.5 * sp, -0.8 * sp); val vy = doubleArrayOf(0.4 * sp, 0.8 * sp, -0.9 * sp, -0.5 * sp)
        return p.frames(90, 45) { _, _ ->
            val f = Frame.blank(p)
            for (b in bx.indices) {
                bx[b] += vx[b]; by[b] += vy[b]
                val dx = bx[b] - m; val dy = by[b] - m; val d = hypot(dx, dy)
                if (d > r) {
                    val nx = dx / d; val ny = dy / d; val dot = vx[b] * nx + vy[b] * ny
                    vx[b] -= 2 * dot * nx; vy[b] -= 2 * dot * ny; bx[b] = m + nx * r; by[b] = m + ny * r
                }
                f.disc(bx[b], by[b], p.pick(1.4, 0.75), if (b % 2 == 0) 255 else 170)
            }
            f
        }
    }

    fun helix(p: DeviceProfile) = p.frames(48, 55) { _, t ->
        val f = Frame.blank(p)
        val m = p.mid(); val amp = m - p.pick(5.0, 2.5)
        for (y in 1 until p.size - 1) {
            val a = (y / p.pick(4.0, 3.0)) * PI - TAU * t
            val x1 = m + amp * sin(a); val x2 = m - amp * sin(a)
            val z1 = cos(a)
            f.dot(x1, y.toDouble(), if (z1 > 0) 255 else 120, 0.5); f.dot(x2, y.toDouble(), if (z1 > 0) 120 else 255, 0.5)
            if (y % 3 == 0) f.line(x1, y.toDouble(), x2, y.toDouble(), 70)
        }
        f
    }

    fun snow(p: DeviceProfile): Animation {
        val rnd = Random(17)
        val n = p.size
        val flakes = List(p.pick(30, 14)) { doubleArrayOf(rnd.nextDouble() * n, rnd.nextDouble() * (n + 3), 1.0 + rnd.nextInt(2), rnd.nextDouble() * TAU) }
        return p.frames(60, 70) { _, t ->
            val f = Frame.blank(p)
            for ((x, y0, k, ph) in flakes) {
                val y = (y0 + t * (n + 3) * k) % (n + 3) - 1
                f.put((x + p.pick(1.2, 0.8) * sin(TAU * t * k + ph)).roundToInt(), y.roundToInt(), if (k > 1) 255 else 150)
            }
            f
        }
    }

    fun windowRain(p: DeviceProfile): Animation {
        val rnd = Random(19)
        val n = p.size
        val drops = List(p.pick(9, 5)) { doubleArrayOf(rnd.nextInt(1, n - 1).toDouble(), rnd.nextDouble() * n, 1.0 + rnd.nextInt(2)) }
        val still = List(p.pick(18, 8)) { (rnd.nextInt(n)) to (rnd.nextInt(n)) }
        val trail = p.pick(4, 2)
        return p.frames(60, 60) { _, t ->
            val f = Frame.blank(p)
            for ((x, y) in still) f.put(x, y, 45)
            for ((x, y0, k) in drops) {
                val y = (y0 + t * n * k) % n
                f.put(x.toInt(), y.roundToInt(), 255); f.put(x.toInt(), y.roundToInt() - 1, 160)
                for (c in 2..trail) f.put(x.toInt(), y.roundToInt() - c, (110 - c * 22).coerceAtLeast(0))
            }
            f
        }
    }

    fun lightning(p: DeviceProfile): Animation {
        val rnd = Random(23)
        val bolt = ArrayList<Pair<Int, Int>>()
        var x = p.size / 2
        val branch = ArrayList<Pair<Int, Int>>()
        val edge = p.pick(5, 3); val fork = p.pick(12, 6)
        for (y in p.pick(6, 3) until p.size - p.pick(2, 1)) {
            x = (x + rnd.nextInt(-1, 2)).coerceIn(edge, p.size - edge - 1)
            bolt += x to y
            if (y == fork) { var bx = x; for (k in 1..p.pick(6, 3)) { bx += 1; branch += bx to (y + k) } }
        }
        return p.frames(48, 60) { i, _ ->
            val flash = when (i) { in 14..15 -> 1.0; 16 -> 0.7; in 17..20 -> 0.35; 21, 22 -> 0.15; in 30..31 -> 0.5; else -> 0.0 }
            val f = p.field { u, v -> if (v < -0.35 && hypot(u * 0.8, (v + 0.7) * 1.4) < 0.75) 0.35 + flash * 0.3 else flash * 0.12 }
            if (i in 14..19 || i in 30..31) for ((bx, by) in bolt) { f.put(bx, by, if (i in 14..16 || i == 30) 255 else 140) }
            if (i in 14..18) for ((bx, by) in branch) f.put(bx, by, 200)
            f
        }
    }

    fun meteors(p: DeviceProfile): Animation {
        val n = p.size
        val rnd = Random(29)
        val ms = List(5) { doubleArrayOf(rnd.nextDouble() * 2 * n, rnd.nextInt(1, 3).toDouble()) }
        return p.frames(60, 45) { _, t ->
            val f = Frame.blank(p)
            for ((s, k) in ms) {
                val head = (s + t * 2 * n * k) % (2.0 * n)
                val tail = p.pick(9, 5)
                val off = (s.toInt() % tail) - tail / 2
                for (c in 0 until tail) f.put((head - c - n / 2).roundToInt(), (head - c - n / 2).roundToInt() + off, br(1 - c / tail.toDouble()))
            }
            f
        }
    }

    fun candle(p: DeviceProfile) = p.frames(48, 55) { i, t ->
        val f = Frame.blank(p)
        val m = p.mid()
        val sway = 0.7 * noise(i * 0.35, 3.0, 2) - 0.35 + 0.4 * sin(TAU * t * 3)
        // a compact grid gets a flame of rows 1-7 over a wax body of rows 8-11
        val top = p.pick(4, 1); val bottom = p.pick(14, 7)
        for (y in top..bottom) {
            val k = (y - top) / (bottom - top).toDouble()
            val w = if (p.isCompact) sin(k * PI).pow(0.7) * (2.0 - k * 0.6) else sin(k * PI).pow(0.8) * (2.4 - k * 0.4)
            for (x in floor(m - 4).toInt()..floor(m + 4).toInt()) {
                val cx = m + sway * (1 - k)
                val d = abs(x - cx) / w.coerceAtLeast(0.2)
                if (d <= 1) f.put(x, y, br(1 - d * 0.5 - (1 - k) * 0.1 * 0))
            }
        }
        val wax = p.pick(2.0, 1.0)
        for (y in bottom + 1..p.pick(22, 11)) for (x in (m - wax).toInt()..(m + wax).toInt()) f.put(x, y, if (x == m.toInt() && y == bottom + 1) 255 else 120)
        f
    }

    fun magma(p: DeviceProfile) = p.frames(60, 60) { _, t ->
        p.field { u, v -> smooth((noiseLoop(u * 1.8 + 3, v * 1.8 + 3, t, 1.4, 50) - 0.42) * 5) * (0.6 + 0.4 * (v + 1) / 2) }
    }

    fun cloudDrift(p: DeviceProfile): Animation {
        val clouds = listOf(doubleArrayOf(0.0, -0.25, 1.0), doubleArrayOf(0.55, 0.35, 0.7), doubleArrayOf(1.1, -0.65, 0.5))
        return p.frames(60, 70) { _, t ->
            val f = Frame.blank(p)
            val m = p.mid()
            for ((o, yy, s0) in clouds) {
                val s = s0 * p.pick(1.0, 0.55)
                val cx = ((o + t * 1.0) % 1.6 - 0.8) * 2.0 * (m + p.pick(7.0, 3.5)) / 1.0 * 1.0
                val cy = m + yy * m
                f.disc(m + cx, cy, 3.3 * s, 235); f.disc(m + cx - 3.8 * s, cy + 1.0 * s, 2.4 * s, 200); f.disc(m + cx + 3.8 * s, cy + 1.2 * s, 2.5 * s, 200)
                f.disc(m + cx + 0.5 * s, cy - 2.0 * s, 2.2 * s, 255)
            }
            f
        }
    }

    fun waves(p: DeviceProfile) = p.frames(48, 55) { _, t ->
        p.cells { x, y ->
            val a = p.mid() + p.pick(3.0, 1.8) * sin(TAU * (x / p.size.toDouble() * 1.2 - t))
            val b = p.mid() + p.pick(1.0, 0.5) + p.pick(2.0, 1.2) * sin(TAU * (x / p.size.toDouble() * 2.0 + t) + 1)
            val w = p.pick(1.4, 1.0)
            val crest = max(1 - abs(y - a) / w, 1 - abs(y - b) / w).coerceAtLeast(0.0)
            max(br(crest), if (y > a) 35 else 0)
        }
    }

    fun aurora(p: DeviceProfile) = p.frames(60, 60) { _, t ->
        p.field { u, v ->
            val sway = sin(u * 3 + TAU * t) * 0.25 + sin(u * 7 - 2 * TAU * t) * 0.08
            val band = (1 - abs(v + 0.15 + sway) * 2.4).coerceAtLeast(0.0)
            val curtain = 0.55 + 0.45 * sin(u * p.pick(11.0, 6.0) + TAU * t * 2 + sin(v * 4) * 2)
            band * curtain * (if (v > -0.15 + sway) 0.6 else 1.0)
        }
    }

    fun fireflies(p: DeviceProfile): Animation {
        val rnd = Random(9)
        val ff = List(p.pick(9, 6)) { doubleArrayOf(rnd.nextDouble(-0.7, 0.7), rnd.nextDouble(-0.7, 0.7), rnd.nextInt(1, 3).toDouble(), rnd.nextDouble() * TAU, rnd.nextInt(1, 4).toDouble()) }
        return p.frames(72, 70) { _, t ->
            val f = Frame.blank(p)
            val m = p.mid()
            for ((cx, cy, k, ph, b) in ff) {
                val x = m + (cx + 0.2 * sin(TAU * t * k + ph)) * m; val y = m + (cy + 0.2 * cos(TAU * t * k + ph * 2)) * m
                val glow = (0.5 + 0.5 * sin(TAU * t * b + ph)).pow(3.0)
                f.dot(x, y, br(0.15 + 0.85 * glow), p.pick(0.8, 0.4))
            }
            f
        }
    }

    fun bubbles(p: DeviceProfile): Animation {
        val rnd = Random(33)
        val bs = List(p.pick(8, 5)) { doubleArrayOf(rnd.nextDouble(-0.7, 0.7), rnd.nextDouble(), 1.0 + rnd.nextInt(2), if (p.isCompact) 0.7 + rnd.nextDouble() * 0.8 else 0.8 + rnd.nextDouble() * 1.8) }
        return p.frames(60, 60) { _, t ->
            val f = Frame.blank(p)
            val m = p.mid()
            for ((x0, y0, k, r) in bs) {
                val rise = (y0 + t * k) % 1.0
                f.ring(m + x0 * m + sin(TAU * t * k * 2 + y0 * 9) * p.pick(1.2, 0.7), m + m * 1.1 - rise * (m * 2.4), r, p.pick(0.5, 0.35), 230)
            }
            f
        }
    }

    fun confetti(p: DeviceProfile): Animation {
        val rnd = Random(37)
        val n = p.size
        val bits = List(p.pick(36, 16)) { doubleArrayOf(rnd.nextDouble() * n, rnd.nextDouble() * (n + 4), 1.0 + rnd.nextInt(2), rnd.nextDouble() * 6, 120.0 + rnd.nextInt(136)) }
        return p.frames(60, 55) { i, t ->
            val f = Frame.blank(p)
            for ((x, y0, k, ph, v) in bits) {
                val y = (y0 + t * (n + 4) * k) % (n + 4) - 2
                if ((i / 2 + ph.toInt()) % 3 != 0) f.put((x + sin(TAU * t * k + ph) * p.pick(1.5, 0.9)).roundToInt(), y.roundToInt(), v.toInt())
            }
            f
        }
    }

    fun floaters(p: DeviceProfile): Animation {
        val rnd = Random(41)
        val bl = List(6) { doubleArrayOf(rnd.nextDouble(-0.6, 0.6), rnd.nextDouble(-0.6, 0.6), rnd.nextInt(1, 3).toDouble(), rnd.nextDouble() * TAU, 0.2 + rnd.nextDouble() * 0.15) }
        return p.frames(60, 60) { _, t ->
            p.field { u, v ->
                bl.sumOf { (cx, cy, k, ph, r) ->
                    val x = cx + 0.3 * sin(TAU * t * k + ph); val y = cy + 0.3 * cos(TAU * t * k + ph)
                    (1 - hypot(u - x, v - y) / (r * 2.2)).coerceAtLeast(0.0).pow(1.5)
                }
            }
        }
    }

    fun equalizer(p: DeviceProfile) = p.frames(60, 55) { i, t ->
        val f = Frame.blank(p)
        // a compact grid gets four bars two dots wide (six on Phone (3) would be one dot wide with no gap)
        val bars = p.pick(6, 4)
        val w = if (p.isCompact) 3 else (p.size - 2) / bars
        val floor = 3
        for (b in 0 until bars) {
            val h = (0.15 + 0.85 * (0.5 * noiseLoop(b * 1.3 + 2, 1.0, t, 1.0, 60) + 0.5 * abs(sin(TAU * (t * (2 + b % 3) + b * 0.17))))) * (p.size - p.pick(6, 5))
            val x0 = if (p.isCompact) 1 + b * w else 1 + b * w + (p.size - 2 - bars * w) / 2
            for (x in x0 until x0 + w - 1) for (y in 0 until h.roundToInt()) f.put(x, p.size - floor - y, if (y >= h.roundToInt() - 1) 255 else 170)
            val peak = (h + p.pick(2, 1)).roundToInt()
            for (x in x0 until x0 + w - 1) f.put(x, p.size - floor - peak, 255)
        }
        f
    }

    fun scope(p: DeviceProfile) = p.frames(48, 45) { _, t ->
        val f = Frame.blank(p)
        var prevY = 0.0
        for (x in 0 until p.size) {
            val u = x / (p.size - 1.0)
            val amp = 0.5 + 0.5 * sin(TAU * (u - t)) * 0.6
            val y = p.mid() + (sin(TAU * (u * 2 - t)) * 0.6 + sin(TAU * (u * 5 + t * 2)) * 0.3) * amp * (p.mid() - p.pick(3.0, 1.0))
            if (x > 0) f.line(x - 1.0, prevY, x.toDouble(), y, 255) else f.put(x, y.roundToInt(), 255)
            prevY = y
        }
        for (x in 0 until p.size step 2) f.put(x, p.mid().toInt(), 30)
        f
    }

    fun spinner(p: DeviceProfile) = p.frames(36, 40) { i, t ->
        val f = Frame.blank(p)
        val r = p.mid() - p.pick(3.0, 1.2)
        val tail = p.pick(6, 4)
        for (d in 0 until 3) for (k in 0 until tail) {
            val a = TAU * (t * (d + 1) - k * p.pick(0.03, 0.045) * (d + 1)) + d * 2.1
            f.dot(p.mid() + r * cos(a) * (1 - 0.0), p.mid() + r * sin(a), br(1 - k / tail.toDouble()), p.pick(0.9, 0.4))
        }
        f
    }

    // ---- simple pattern effects (small-grid LED matrix libraries scaled up) ----

    fun checkerboard(p: DeviceProfile) = p.frames(24, 90) { i, _ -> val sq = p.pick(3, 2); p.cells { x, y -> if ((x / sq + y / sq + i / 6) % 2 == 0) 255 else 0 } }

    fun centreExpand(p: DeviceProfile) = p.frames(36, 40) { i, t ->
        val r = t * 2 * (p.size / 2.0)
        p.cells { x, y -> val d = hypot(x - p.mid(), y - p.mid()); if (t < 0.5) (if (d <= r) 255 else 0) else (if (d > r - p.size / 2.0) 255 else 0) }
    }

    fun implode(p: DeviceProfile) = p.frames(30, 45) { _, t ->
        val f = Frame.blank(p)
        for (k in 0 until 3) { val r = (1 - ((t + k / 3.0) % 1.0)) * (p.size / 2.0); f.ring(p.mid(), p.mid(), r, 0.7, br(0.3 + 0.7 * (1 - r / (p.size / 2.0)))) }
        f
    }

    fun fan(p: DeviceProfile) = p.frames(36, 40) { _, t ->
        p.cells { x, y ->
            val a = (p.angleOf(x.toDouble(), y.toDouble()) / TAU - t + 1) % 1.0
            val sector = (a * 3) % 1.0
            if (hypot(x - p.mid(), y - p.mid()) < 1.5 || sector < 0.28) br(1 - sector * 1.2) else 0
        }
    }

    fun waterfall(p: DeviceProfile): Animation {
        val n = p.size
        return p.frames(48, 55) { i, t ->
            p.cells { x, y ->
                val speed = 1 + (x * 7 % 3)
                val len = p.pick(7.0, 4.0)
                val head = ((hash(x, 1, 5) + t * speed) % 1.0) * (n + len + 1)
                val d = head - y
                if (d in 0.0..len) br(1 - d / len) else 0
            }
        }
    }

    fun outerRing(p: DeviceProfile) = p.frames(60, 35) { i, _ ->
        val f = Frame.blank(p)
        val ring = p.ring
        for ((k, cell) in ring.withIndex()) {
            val d = ((i * ring.size / 60 - k) % ring.size + ring.size) % ring.size
            f.pixels[cell] = if (d < ring.size / 4) br(1 - d / (ring.size / 4.0)) else 25
        }
        f
    }

    fun crossBlink(p: DeviceProfile) = p.frames(24, 120) { i, _ ->
        val plus = (i / 6) % 2 == 0
        p.cells { x, y -> val dx = x - p.mid(); val dy = y - p.mid()
            val onPlus = abs(dx) < 1.5 || abs(dy) < 1.5; val onX = abs(abs(dx) - abs(dy)) < 1.5
            if ((plus && onPlus) || (!plus && onX)) 255 else 0 }
    }

    fun loadingBar(p: DeviceProfile) = p.frames(48, 50) { i, t ->
        val f = Frame.blank(p)
        val left = p.pick(4, 2)
        val w = p.size - 2 * left
        val fill = if (t < 0.85) t / 0.85 else 1.0
        for (x in 0 until w) for (y in -1..1) f.put(left + x, p.mid().toInt() + y, if (x < fill * w) 255 else 40)
        if (t >= 0.85 && i % 2 == 0) for (x in 0 until w) for (y in -1..1) f.put(left + x, p.mid().toInt() + y, 120)
        f
    }

    fun target(p: DeviceProfile) = p.frames(32, 50) { i, t ->
        val f = Frame.blank(p)
        for (k in 1..3) f.ring(p.mid(), p.mid(), k * (p.size / 7.0), 0.6, if (((t * 3).toInt() + 1) == k) 255 else 90)
        f.disc(p.mid(), p.mid(), 1.3, if (i % 8 < 4) 255 else 120)
        f
    }
}
