package com.dotforge.composition

import com.dotforge.device.DeviceProfile
import java.security.MessageDigest
import kotlin.math.sin

/**
 * The composition module's frame makers with fixed inputs, by a stable name: hashed at Phone (3) by
 * [Phone3CompositionGoldenTest] and rendered at Phone (4a) Pro by [Phone4aProCompositionTest].
 */
internal object CompositionCatalog {
    class Entry(val name: String, val rows: () -> List<IntArray>)

    /** A made-up song: a kick every 15 frames, moving mids, treble hits every 7 frames. */
    fun analysis(frames: Int = 90): AudioAnalysis {
        val bands = Array(frames) { i -> FloatArray(AudioAnalyzer.BANDS) { b -> (0.5f + 0.5f * sin(i * 0.3f + b)).coerceIn(0f, 1f) * if (b < 2 && i % 15 < 3) 1f else 0.6f } }
        val onset = FloatArray(frames) { if (it % 15 == 0) 0.9f else 0f }
        val bass = FloatArray(frames) { if (it % 15 == 0) 1f else 0f }
        val high = FloatArray(frames) { if (it % 7 == 0) 0.7f else 0f }
        return AudioAnalysis(frames, GlyphAuthor.FPS, bands, onset, bass, high)
    }

    /** [n] rows of [cols] zones: each zone a different slow wave, 0-4095. */
    fun zoneRows(cols: Int, n: Int = 40): List<IntArray> =
        List(n) { i -> IntArray(cols) { c -> ((0.5 + 0.5 * sin(i * 0.25 + c * 0.8)) * GlyphAuthor.MAX).toInt() } }

    fun entries(p: DeviceProfile): List<Entry> {
        val out = ArrayList<Entry>()
        fun add(name: String, r: () -> List<IntArray>) { out += Entry(name, r) }
        for (style in VisualStyle.entries) {
            add("vis:demo:${style.name}") { VisualiserRenderer.demo(style, p).frames.map { it.frame.pixels } }
            add("vis:frame:${style.name}") { listOf(VisualiserRenderer.frame(FloatArray(SpectrumBands.BANDS) { (it + 1) / 13f }, style, p)) }
        }
        add("vis:idle") { listOf(VisualiserRenderer.frame(FloatArray(SpectrumBands.BANDS), VisualStyle.BARS, p)) }
        val song = analysis()
        for (style in ComposeStyle.entries) {
            add("compose:${style.name}") { AutoComposer.compose(song, style, p) }
            add("compose:${style.name}:fast") { AutoComposer.compose(song, style, p, intensity = 1.5f, speed = 2f, seed = 3) }
        }
        for (cols in listOf(5, 15, 26, 33, 36)) for (layout in ConvertLayout.entries) {
            add("convert:$cols:${layout.name}") { RingtoneConverter.convert(zoneRows(cols), layout, p) }
            if (layout != ConvertLayout.BURST) add("zones:$cols:${layout.name}") { RingtoneConverter.zoneMap(cols, layout, p).map { z -> z.copyOf() } }
        }
        add("keep") { RingtoneConverter.keep(zoneRows(p.cellCount, 10), p, 0.8f) }
        for (region in Region.entries) for (part in 0 until region.parts) add("cells:${region.name}:$part") { listOf(TimelineRenderer.cells(region, part, p)) }
        add("timeline") {
            val keys = listOf(Key(0, 0, 100, Shape.FADE), Key(1, 30, 20, Shape.PULSE), Key(2, 50, 80, Shape.HOLD))
            val lanes = Region.entries.filter { it != Region.IMPORTED }.flatMap { r -> (0 until r.parts).map { part -> r to part } }
                .mapIndexed { i, (r, part) -> Lane(i, r, part, keys.map { it.copy(frame = it.frame + i * 3) }) } +
                Lane(99, Region.IMPORTED, trimStart = 5, trimEnd = 50, scale = 0.7f)
            TimelineRenderer.render(Timeline(70, lanes), zoneRows(p.cellCount, 60), p)
        }
        add("ringtone:comments") {
            listOf(GlyphRingtone.comments("Test", AutoComposer.compose(analysis(20), ComposeStyle.PULSE, p)).joinToString("\n") { "${it.first}=${it.second}" }.toByteArray().map { it.toInt() }.toIntArray())
        }
        return out
    }

    fun hash(rows: List<IntArray>): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = java.nio.ByteBuffer.allocate(4)
        fun put(v: Int) { buf.clear(); buf.putInt(v); md.update(buf.array(), 0, 4) }
        put(rows.size)
        for (r in rows) { put(r.size); for (v in r) put(v) }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
