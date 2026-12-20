package com.dotforge.device.library

import com.dotforge.device.AnimFrame
import com.dotforge.device.Animation
import com.dotforge.device.DeviceProfile
import com.dotforge.device.Frame
import com.dotforge.device.ZoneLayout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Light patterns for the phones with Glyph lights instead of a matrix (Phone (1), (2), (2a), (3a), (4a), (4b)):
 * Nothing-style moves written for lights, not pictures. Each is drawn for the phone's own layout: along its progress
 * strip, top to bottom, round the camera or across every light. They are the presets on those phones (the matrix
 * presets are pictures and are left out there) and are listed nowhere else; on a matrix phone they draw on the outer
 * ring in 24 parts, so they still load anywhere.
 */
internal object LightPresets {
    val items: List<LibraryItem> by lazy {
        listOf(
            item("breathe", "Breathe", "calm glow breathe slow ambient", ::breathe),
            item("sweep", "Sweep", "progress fill sweep strip", ::sweep),
            item("chase", "Chase", "comet run chase strip motion", ::chase),
            item("heartbeat", "Heartbeat", "heart pulse love beat", ::heartbeat),
            item("orbit", "Orbit", "round spin orbit circle", ::orbit),
            item("wave", "Wave", "wave fall top bottom rain", ::wave),
            item("sparkle", "Sparkle", "twinkle stars random party", ::sparkle),
            item("pulse", "Double pulse", "alert flash notify blink", ::doublePulse),
            item("countdown", "Countdown", "timer drain countdown time", ::countdown),
            item("siren", "Siren", "alarm alert urgent flash", ::siren),
        )
    }

    /** Home's eight on a phone with Glyph lights. */
    val homePicks = listOf("light-breathe", "light-sweep", "light-chase", "light-heartbeat", "light-orbit", "light-wave", "light-sparkle", "light-pulse")

    private fun item(id: String, name: String, tags: String, make: (Lights) -> List<Pair<IntArray, Int>>) =
        LibraryItem(
            "light-$id", name, Categories.Lights, listOf("preset", "lights") + tags.split(' '), native = true, perLayout = true,
            shownOn = { it.isZone },
        ) { p ->
            val lights = Lights.of(p)
            Animation(p, make(lights).map { (values, ms) -> AnimFrame(Frame(p, lights.frame(values)), ms) })
        }

    /**
     * The lights a pattern plays on: [count] of them, with the orders patterns move in. On a matrix phone: the outer ring
     * cut into 24 parts.
     */
    class Lights(
        val count: Int,
        /** The progress strip, in fill order. */
        val strip: List<Int>,
        /** Every light, top of the phone to bottom. */
        val down: List<Int>,
        /** Every light, clockwise from 12 o'clock round the middle of the layout. */
        val round: List<Int>,
        val frame: (IntArray) -> IntArray,
    ) {
        companion object {
            fun of(p: DeviceProfile): Lights = p.zones?.let { zoned(it, p) } ?: ring(p)

            private fun zoned(z: ZoneLayout, p: DeviceProfile): Lights {
                val centres = z.zones.map { zone ->
                    val pts = zone.strokes.flatMap { it.points(z.strokeWidth) }
                    pts.sumOf { it.x.toDouble() } / pts.size to pts.sumOf { it.y.toDouble() } / pts.size
                }
                val angle = { ch: Int ->
                    val (x, y) = centres[ch]
                    var a = atan2(x - z.width / 2.0, -(y - z.height / 2.0))
                    if (a < 0) a += 2 * PI
                    a
                }
                val all = (0 until z.channelCount).toList()
                return Lights(z.channelCount, z.progress, all.sortedBy { centres[it].second }, all.sortedBy(angle)) { v -> z.frameOf(v, p) }
            }

            private fun ring(p: DeviceProfile): Lights {
                val n = 24
                val ring = p.ring
                val parts = List(n) { k -> ring.filterIndexed { i, _ -> i * n / ring.size == k } }
                val all = (0 until n).toList()
                val meanY = { k: Int -> parts[k].map { it / p.size }.average() }
                return Lights(n, all, all.sortedBy(meanY), all) { v ->
                    val f = IntArray(p.cellCount)
                    for (k in 0 until n) for (c in parts[k]) f[c] = v[k].coerceIn(0, 255)
                    f
                }
            }
        }
    }

    private fun lvl(x: Double) = (x.coerceIn(0.0, 1.0) * 255).roundToInt()
    private fun smooth(t: Double) = t * t * (3 - 2 * t)

    /** Every light slowly rising and falling together, never quite dark. */
    private fun breathe(l: Lights) = List(40) { i ->
        val t = i / 40.0
        IntArray(l.count) { lvl(0.12 + 0.88 * (0.5 - 0.5 * cos(2 * PI * t))) } to 60
    }

    /** The progress strip fills light by light, holds, then empties from the start. */
    private fun sweep(l: Lights): List<Pair<IntArray, Int>> {
        val n = l.strip.size
        val fill = List(n) { k0 -> val k = k0 + 1; IntArray(l.count).also { v -> for (i in 0 until k) v[l.strip[i]] = if (i == k - 1) 160 else 255 } to 45 }
        val hold = listOf(IntArray(l.count).also { v -> l.strip.forEach { v[it] = 255 } } to 400)
        val empty = List(n) { k -> IntArray(l.count).also { v -> for (i in k + 1 until n) v[l.strip[i]] = 255 } to 30 }
        return fill + hold + empty + listOf(IntArray(l.count) to 300)
    }

    /** A bright head with a fading tail running along the strip; the other lights glow faintly. */
    private fun chase(l: Lights): List<Pair<IntArray, Int>> {
        val n = l.strip.size
        val onStrip = l.strip.toSet()
        val frames = maxOf(n, 12)
        return List(frames) { f ->
            val head = f * n / frames.toDouble()
            IntArray(l.count) { ch ->
                if (ch !in onStrip) 28 else {
                    val back = (head - l.strip.indexOf(ch) + n) % n
                    lvl(exp(-back / (n / 6.0).coerceAtLeast(0.7)))
                }
            } to (1500 / frames).coerceAtLeast(40)
        }
    }

    /** Lub-dub: two beats, the second softer, then a rest. */
    private fun heartbeat(l: Lights): List<Pair<IntArray, Int>> {
        fun all(x: Double) = IntArray(l.count) { lvl(x) }
        return listOf(all(1.0) to 90, all(0.35) to 90, all(0.75) to 90, all(0.25) to 110, all(0.1) to 120, all(0.0) to 600)
    }

    /** A light running clockwise round the phone, with a short tail. */
    private fun orbit(l: Lights): List<Pair<IntArray, Int>> {
        val n = l.round.size
        val frames = maxOf(n, 16)
        return List(frames) { f ->
            val head = f * n / frames.toDouble()
            IntArray(l.count).also { v ->
                l.round.forEachIndexed { i, ch -> val back = (head - i + n) % n; v[ch] = lvl(exp(-back / (n / 8.0).coerceAtLeast(0.6))) }
            } to (1600 / frames).coerceAtLeast(40)
        }
    }

    /** A soft band of light falling from the top of the phone to the bottom. */
    private fun wave(l: Lights): List<Pair<IntArray, Int>> {
        val n = l.down.size
        return List(24) { f ->
            val pos = f / 24.0 * (n + 3) - 1.5
            IntArray(l.count).also { v -> l.down.forEachIndexed { i, ch -> v[ch] = lvl(1 - smooth((abs(i - pos) / 2.0).coerceIn(0.0, 1.0))) } } to 60
        }
    }

    /** Lights flick on at random and fade; the same pattern every time it plays. */
    private fun sparkle(l: Lights): List<Pair<IntArray, Int>> {
        val rnd = Random(7 + l.count)
        val v = DoubleArray(l.count)
        return List(36) {
            for (i in v.indices) v[i] *= 0.62
            repeat(maxOf(1, l.count / 8)) { v[rnd.nextInt(l.count)] = 1.0 }
            IntArray(l.count) { lvl(v[it]) } to 70
        }
    }

    /** Two quick flashes of every light, then a pause: a notification. */
    private fun doublePulse(l: Lights): List<Pair<IntArray, Int>> {
        val on = IntArray(l.count) { 255 }
        val off = IntArray(l.count)
        return listOf(on to 110, off to 120, on to 110, off to 900)
    }

    /** The whole strip lit, going out one light at a time over five seconds, then a flash. */
    private fun countdown(l: Lights): List<Pair<IntArray, Int>> {
        val n = l.strip.size
        val step = 5000 / n
        val drain = List(n) { k -> IntArray(l.count).also { v -> for (i in 0 until n - k) v[l.strip[i]] = 255 } to step }
        val flash = IntArray(l.count) { 255 }
        return drain + listOf(IntArray(l.count) to 150, flash to 150, IntArray(l.count) to 150, flash to 150, IntArray(l.count) to 500)
    }

    /** Two halves of the phone taking turns, fast. */
    private fun siren(l: Lights): List<Pair<IntArray, Int>> {
        val half = l.round.size / 2
        val a = IntArray(l.count).also { v -> l.round.take(maxOf(1, half)).forEach { v[it] = 255 } }
        val b = IntArray(l.count).also { v -> l.round.drop(maxOf(1, half)).forEach { v[it] = 255 } }
        return listOf(a to 160, IntArray(l.count) to 60, b to 160, IntArray(l.count) to 60)
    }
}
