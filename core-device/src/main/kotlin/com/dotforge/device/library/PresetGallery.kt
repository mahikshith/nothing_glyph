package com.dotforge.device.library

import com.dotforge.device.AnimFrame
import com.dotforge.device.Animation
import com.dotforge.device.DeviceProfile
import com.dotforge.device.Frame
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Presets: a few finished, looping designs to put on the Glyph Matrix in one tap and open in the editor to change.
 * Quality over quantity. Each one is drawn for its grid: a Phone (3)'s 25x25 gets fine gradients and more detail, a
 * Phone (4a) Pro's 13x13 gets fewer, bolder dots and, where shapes need it, its own hand-placed pixels. Nothing here
 * is a 25x25 picture shrunk down.
 */
internal object PresetGallery {
    val items: List<LibraryItem> by lazy {
        listOf(
            item("orb", "Breathing orb", "calm glow breathe ambient", ::orb),
            item("bloom", "Bloom", "flower petals open nature", ::bloom),
            item("night", "Night sky", "moon stars night sleep", ::nightSky),
            item("sunrise", "Daybreak", "sunrise sun morning horizon dawn", ::sunrise),
            item("orbit", "Orbit", "planet space orbit motion", ::orbit),
            item("bars", "Sound bars", "music equaliser beat bars", ::soundBars),
            item("warp", "Hyperspace", "stars space warp speed", ::hyperspace),
            item("smile", "Blinking smile", "face smile happy blink", ::smile),
            item("rain", "Digital rain", "code rain matrix falling", PresetGalleryMore::digitalRain),
            item("ripples", "Raindrops", "rain pond ripples calm", PresetGalleryMore::raindrops),
            item("fire", "Fireside", "fire flame campfire warm cosy", PresetGalleryMore::fireside),
            item("beat", "Radial beat", "music equaliser beat round", PresetGalleryMore::radialBeat),
            item("cube", "Spinning cube", "3d cube wireframe geometry", PresetGalleryMore::spinningCube),
            item("galaxy", "Galaxy swirl", "space galaxy spiral stars", PresetGalleryMore::galaxySwirl),
            item("serpent", "Serpent", "snake game figure eight", PresetGalleryMore::serpent),
            item("rally", "Paddle rally", "game ball paddles retro", PresetGalleryMore::paddleRally),
            item("pulse", "Heart monitor", "heartbeat pulse health line", PresetGalleryMore::heartMonitor),
            item("bursts", "Starbursts", "fireworks celebrate party", PresetGalleryMore::starbursts),
            item("eclipse", "Eclipse", "sun moon corona space", PresetGalleryMore::eclipse),
            item("lava", "Lava lamp", "blobs retro calm lamp", PresetGalleryMore::lavaLamp),
            item("helix", "Double helix", "dna science twist", PresetGalleryMore::doubleHelix),
            item("tunnel", "Tunnel", "corridor depth hypnotic", PresetGalleryMore::tunnel),
            item("prism", "Prism", "kaleidoscope mirror pattern", PresetGalleryMore::prism),
            item("life", "Pulsar", "game of life cells oscillator", PresetGalleryMore::pulsar),
            item("dice", "Lucky dice", "dice roll luck game", PresetGalleryMore::luckyDice),
            item("level", "Bubble level", "spirit level bubble tool", PresetGalleryMore::bubbleLevel),
            item("snow", "Snowfall", "snow winter flakes cold", PresetGalleryMore::snowfall),
            item("cradle", "Cradle", "pendulum balls swing physics", PresetGalleryMore::cradle),
        )
    }

    /** The eight Home shows first: a mix of calm, playful and bold. The rest are a tap away under See all. */
    val homePicks = listOf("set-orb", "set-rain", "set-bloom", "set-fire", "set-night", "set-beat", "set-cube", "set-smile")

    private fun item(id: String, name: String, tags: String, make: (DeviceProfile) -> Animation) =
        LibraryItem("set-$id", name, Categories.Presets, listOf("preset") + tags.split(' '), native = true, maker = make)

    // ---------------------------------------------------------------- drawing helpers

    internal fun c(p: DeviceProfile) = (p.size - 1) / 2.0

    internal fun frame(p: DeviceProfile, value: (x: Int, y: Int) -> Double): Frame {
        val out = IntArray(p.cellCount)
        for (cell in p.ledCells) out[cell] = value(cell % p.size, cell / p.size).roundToInt().coerceIn(0, 255)
        return Frame(p, out)
    }

    internal fun loop(p: DeviceProfile, n: Int, ms: Int, draw: (t: Double) -> Frame) =
        Animation(p, List(n) { AnimFrame(draw(it.toDouble() / n), ms) })

    internal fun smooth(e0: Double, e1: Double, v: Double): Double {
        val t = ((v - e0) / (e1 - e0)).coerceIn(0.0, 1.0)
        return t * t * (3 - 2 * t)
    }

    /** A soft dot of [radius] at (cx, cy): full in its core, fading over one cell. */
    internal fun dot(x: Int, y: Int, cx: Double, cy: Double, radius: Double): Double =
        1 - smooth(radius - 0.5, radius + 0.5, hypot(x - cx, y - cy))

    internal fun wave(t: Double) = 0.5 - 0.5 * cos(2 * PI * t)

    // ---------------------------------------------------------------- the presets

    /** A soft sphere that slowly breathes in and out, with a faint halo on the big grid. */
    fun orb(p: DeviceProfile) = loop(p, 48, 60) { t ->
        val small = p.isCompact
        val base = if (small) 4.3 else 8.6
        val r = base * (0.82 + 0.18 * wave(t))
        val glow = 0.55 + 0.45 * wave(t)
        frame(p) { x, y ->
            val d = hypot(x - c(p), y - c(p))
            val body = (1 - d / (r + 0.6)).coerceAtLeast(0.0).pow(if (small) 0.55 else 0.75) * 255 * glow
            val halo = if (small) 0.0 else 34 * (1 - abs(d - (r + 2.6)) / 0.9).coerceAtLeast(0.0) * glow
            max(body, halo)
        }
    }

    /** Petals open from the centre, turn slowly while open, then fold back. Six on 25x25, four on 13x13. */
    fun bloom(p: DeviceProfile): Animation {
        val small = p.isCompact
        val n = if (small) 2 else 3
        val full = if (small) 5.9 else 11.4
        val open = 24
        val hold = 36
        val total = open * 2 + hold
        return Animation(p, List(total) { i ->
            val grow = when {
                i < open -> smooth(0.0, 1.0, i / (open - 1.0))
                i < open + hold -> 1.0
                else -> smooth(0.0, 1.0, (total - 1 - i) / (open - 1.0))
            }
            val turn = 2 * PI * i / total / (2 * n)
            val r = 1.2 + (full - 1.2) * grow
            AnimFrame(frame(p) { x, y ->
                val dx = x - c(p)
                val dy = y - c(p)
                val d = hypot(dx, dy)
                val a = atan2(dy, dx) + turn
                val edge = r * abs(cos(n * a)).pow(0.6)
                val petal = 1 - smooth(edge - 0.6, edge + 0.4, d)
                val shade = 90 + 165 * (d / full).coerceIn(0.0, 1.0)
                val heart = dot(x, y, c(p), c(p), if (small) 0.6 else 1.4)
                max(petal * shade, heart * 255)
            }, if (i == open || i == open + hold) 120 else 45)
        })
    }

    /** A crescent moon with stars twinkling around it. */
    fun nightSky(p: DeviceProfile): Animation {
        val small = p.isCompact
        val (mx, my, mr) = if (small) Triple(5.0, 6.4, 3.4) else Triple(10.0, 12.6, 6.6)
        val (sx, sy, sr) = if (small) Triple(6.9, 5.2, 3.0) else Triple(13.4, 10.4, 5.9)
        val stars = if (small) listOf(9 to 3, 10 to 8, 4 to 1, 8 to 11)
        else listOf(17 to 4, 20 to 9, 15 to 18, 21 to 15, 7 to 3, 11 to 21, 4 to 17, 18 to 21, 12 to 2)
        return loop(p, 60, 80) { t ->
            frame(p) { x, y ->
                val moonIn = dot(x, y, mx, my, mr)
                val cut = dot(x, y, sx, sy, sr)
                val rim = 150 + 105 * (hypot(x - sx, y - sy) / (sr + mr)).coerceIn(0.0, 1.0)
                val moon = (moonIn - cut).coerceAtLeast(0.0) * rim
                var star = 0.0
                stars.forEachIndexed { k, (px, py) ->
                    if (x == px && y == py) {
                        val phase = (t * (1 + k % 2) + k * 0.37) % 1.0
                        star = 35 + 220 * sin(PI * phase).pow(4)
                    }
                }
                max(moon, star)
            }
        }
    }

    /** The sun climbs over the horizon, its rays turn, and it sets again, mirrored in the water below. */
    fun sunrise(p: DeviceProfile): Animation {
        val small = p.isCompact
        val horizon = if (small) 8 else 16
        val sunR = if (small) 2.1 else 4.3
        val top = if (small) 4.6 else 9.2
        val low = horizon + sunR + 1
        val rise = 30
        val shine = 40
        val total = rise * 2 + shine
        val rays = 8
        val (rayIn, rayOut) = if (small) 3.2 to 4.4 else 6.0 to 8.4
        return Animation(p, List(total) { i ->
            val up = when {
                i < rise -> smooth(0.0, 1.0, i / (rise - 1.0))
                i < rise + shine -> 1.0
                else -> smooth(0.0, 1.0, (total - 1 - i) / (rise - 1.0))
            }
            val sy = low + (top - low) * up
            val turn = 2 * PI * i / total / rays * 2
            AnimFrame(frame(p) { x, y ->
                val cx = c(p)
                if (y > horizon) {
                    // the reflection: broken lines under the sun that shimmer
                    val under = 1 - smooth(sunR - 0.5, sunR + 1.5, abs(x - cx))
                    val ripple = if ((x + y + i / 3) % 3 == 0) 0.0 else 1.0
                    return@frame under * ripple * (110 * up) * (1 - (y - horizon) / (p.size - horizon.toDouble()))
                }
                if (y == horizon) return@frame 120.0
                val d = hypot(x - cx, y - sy)
                val sun = dot(x, y, cx, sy, sunR) * 255
                val a = atan2(y - sy, x - cx) + turn
                val onRay = abs(sin(a * rays / 2)) > (if (small) 0.86 else 0.9)
                val ray = if (onRay && d in rayIn..rayOut) 200 * smooth(0.55, 1.0, up) else 0.0
                max(sun, ray)
            }, if (i == rise || i == rise + shine) 150 else 60)
        })
    }

    /** Two moons circle a glowing core on faint tracks; one on 13x13, where two would crowd. */
    fun orbit(p: DeviceProfile): Animation {
        val small = p.isCompact
        val n = 80
        val orbits = if (small) listOf(Triple(4.4, 1, 0.0)) else listOf(Triple(5.2, 2, 0.0), Triple(10.0, 1, 0.5))
        return loop(p, n, 40) { t ->
            val heads = orbits.map { (r, speed, offset) -> Triple(r, 2 * PI * (t * speed + offset), speed) }
            frame(p) { x, y ->
                val cx = c(p)
                val d = hypot(x - cx, y - cx)
                val core = dot(x, y, cx, cx, if (small) 1.0 else 1.9) * (190 + 65 * wave(t * 2))
                var v = core
                for ((r, head, speed) in heads) {
                    v = max(v, 22 * (1 - abs(d - r) / 0.7).coerceAtLeast(0.0))
                    for (k in 0 until 7) {
                        val a = head - k * 0.16 * speed / (r / 5)
                        val fade = 1 - k / 7.0
                        v = max(v, 255 * fade * fade * dot(x, y, cx + r * sin(a), cx - r * cos(a), if (small) 0.6 else 0.9))
                    }
                }
                v
            }
        }
    }

    /** Equaliser bars mirrored about the middle row, brighter at their tips. */
    fun soundBars(p: DeviceProfile): Animation {
        val small = p.isCompact
        val starts = if (small) listOf(1, 3, 5, 7, 9, 11) else listOf(1, 4, 7, 10, 13, 16, 19, 22)
        val width = if (small) 1 else 2
        val maxHalf = if (small) 5.5 else 11.0
        val n = 64
        return loop(p, n, 50) { t ->
            val heights = starts.indices.map { b ->
                val s = 0.45 + 0.3 * sin(2 * PI * (t * 2 + b * 0.19)) + 0.25 * sin(2 * PI * (t * 3 + b * 0.53))
                (s * (1 - 0.35 * abs(b - (starts.size - 1) / 2.0) / starts.size)).coerceIn(0.08, 1.0) * maxHalf
            }
            frame(p) { x, y ->
                val b = starts.indexOfFirst { x in it until it + width }
                if (b < 0) return@frame 0.0
                val off = abs(y - c(p))
                val h = heights[b]
                if (off > h + 0.25) 0.0 else 90 + 165 * smooth(0.0, h + 0.25, off)
            }
        }
    }

    /** Stars rush out from the centre and stretch into streaks as they speed up. */
    fun hyperspace(p: DeviceProfile): Animation {
        val small = p.isCompact
        val rnd = Random(11)
        val count = if (small) 15 else 28
        val stars = List(count) { Triple(rnd.nextDouble(2 * PI), rnd.nextDouble(), 1 + rnd.nextInt(2)) }
        val reach = p.size * 0.62
        return loop(p, 48, 40) { t ->
            val f = DoubleArray(p.cellCount)
            for ((angle, offset, speed) in stars) {
                val phase = (t * speed + offset) % 1.0
                val r = 0.8 + phase * phase * reach
                val streak = 0.4 + phase * phase * (if (small) 2.2 else 4.5)
                var s = 0.0
                while (s <= streak) {
                    val rr = r - s
                    val x = (c(p) + rr * cos(angle)).roundToInt()
                    val y = (c(p) + rr * sin(angle)).roundToInt()
                    if (p.isActive(x, y)) {
                        val v = (60 + 195 * phase) * (1 - s / (streak + 0.6))
                        f[y * p.size + x] = max(f[y * p.size + x], v)
                    }
                    s += 0.5
                }
            }
            frame(p) { x, y -> f[y * p.size + x] }
        }
    }

    /** A smile that blinks now and then, twice in a row on every other blink. Hand-placed on 13x13. */
    fun smile(p: DeviceProfile): Animation {
        val open = face(p, Eyes.OPEN)
        val half = face(p, Eyes.HALF)
        val shut = face(p, Eyes.SHUT)
        val blink = listOf(AnimFrame(half, 60), AnimFrame(shut, 90), AnimFrame(half, 60))
        return Animation(p, listOf(AnimFrame(open, 2400)) + blink + AnimFrame(open, 1500) + blink + AnimFrame(open, 220) + blink)
    }

    private enum class Eyes { OPEN, HALF, SHUT }

    private val SMALL_MOUTH = listOf(3 to 7, 9 to 7, 4 to 8, 8 to 8, 5 to 9, 6 to 9, 7 to 9)

    private fun face(p: DeviceProfile, eyes: Eyes): Frame {
        val f = Frame.blank(p)
        if (p.isCompact) {
            for ((x, y) in SMALL_MOUTH) f[x, y] = 255
            for (ex in listOf(4, 8)) when (eyes) {
                Eyes.OPEN -> { f[ex, 4] = 255; f[ex, 5] = 255 }
                Eyes.HALF -> f[ex, 5] = 255
                Eyes.SHUT -> for (dx in -1..1) f[ex + dx, 5] = if (dx == 0) 255 else 170
            }
            return f
        }
        val cx = c(p)
        // the mouth: a soft arc below the centre
        for (cell in p.ledCells) {
            val x = cell % p.size
            val y = cell / p.size
            val dx = x - cx
            val dy = y - 10.5
            val a = atan2(dy, dx)
            if (a in 0.45..(PI - 0.45)) {
                val v = 1 - abs(hypot(dx, dy) - 7.4) / 0.85
                if (v > 0) f[x, y] = (255 * v.coerceAtMost(1.0) + 0.5).toInt().coerceAtLeast(f.pixels[cell])
            }
        }
        for (ex in listOf(8, 15)) when (eyes) {
            Eyes.OPEN -> for (y in 7..10) for (dx in 0..1) f[ex + dx, y] = if (y == 7 || y == 10) 200 else 255
            Eyes.HALF -> for (y in 9..10) for (dx in 0..1) f[ex + dx, y] = 255
            Eyes.SHUT -> for (dx in -1..2) f[ex + dx, 10] = if (dx in 0..1) 255 else 170
        }
        return f
    }
}
