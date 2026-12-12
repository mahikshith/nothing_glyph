package com.dotforge.device

import com.dotforge.device.library.AnimationLibrary
import com.dotforge.device.library.GlyphArt
import com.dotforge.device.library.ItemForm
import com.dotforge.live.Centre
import com.dotforge.live.LiveRing
import java.security.MessageDigest
import kotlin.random.Random

/**
 * Every public generator of core-device called with fixed inputs, by a stable name. [Phone3GoldenTest] hashes the
 * Phone (3) output against a stored snapshot; [Phone4aProContentTest] renders the same list on the 13x13 grid.
 */
internal object ContentCatalog {
    /** One rendered frame: its full-grid pixels and how long it shows (0 for a still). */
    class Shot(val pixels: IntArray, val ms: Int)

    class Entry(val name: String, val render: () -> List<Shot>)

    private fun a(x: Animation) = x.frames.map { Shot(it.frame.pixels, it.durationMs) }
    private fun f(x: Frame) = listOf(Shot(x.pixels, 0))
    private fun cells(x: IntArray) = listOf(Shot(x, 0))

    /** The library items whose picture changes with today's date (the New Year year), left out of snapshots. */
    private fun dated(id: String): Boolean =
        "newyear" in id || GlyphArt.entry(id)?.motion?.any { "newyear" in it } == true

    fun entries(p: DeviceProfile, library: Boolean = true): List<Entry> {
        val out = ArrayList<Entry>()
        fun add(name: String, r: () -> List<Shot>) { out += Entry(name, r) }
        val blank = Animation.single(Frame.blank(p), 1000)

        // ---- library
        if (library) {
            for (item in AnimationLibrary.all) {
                if (dated(item.id)) continue
                add("lib:${item.id}:load") { a(item.load(p)) }
                add("lib:${item.id}:thumb") { f(AnimationLibrary.thumbnail(item, p)) }
                if (item.form == ItemForm.LAYERED) add("lib:${item.id}:layers") { a(Compositor.render(p, item.layers(p)!!, blank)) }
            }
        }

        // ---- glyph library icons
        for (g in GlyphLibrary.all) {
            add("glyph:${g.id}:anim") { a(g.animation(p)) }
            add("glyph:${g.id}:still") { f(g.still(p)) }
        }
        for (id in listOf("bell", "chat", "spinner", "ripple", "3")) add("glyph:alert:$id") { a(GlyphLibrary.alert(p, id)) }

        // ---- effects
        add("fx:centredDigits") { f(Effects.centredDigits(p, listOf("12", "34"))) }
        add("fx:centredDigits1") { f(Effects.centredDigits(p, listOf("88"), scale = 1)) }
        add("fx:clock:0941") { f(Effects.clock(p, 9, 41)) }
        add("fx:clock:2359") { f(Effects.clock(p, 23, 59)) }
        add("fx:ring") { f(Effects.ring(p, 0.37f)) }
        add("fx:ringFull") { f(Effects.ring(p, 1f, on = 200, off = 10)) }
        add("fx:comet") { f(Effects.comet(p, 5)) }
        add("fx:checker0") { f(Effects.checkerboard(p, 0)) }
        add("fx:checker1") { f(Effects.checkerboard(p, 1, 120)) }
        add("fx:letterA") { f(Effects.letter(p, 'A')) }
        add("fx:letterw") { f(Effects.letter(p, 'w')) }
        add("fx:pulse") { a(Effects.pulse(p)) }
        add("fx:ringChase") { a(Effects.ringChase(p)) }
        add("fx:ringChase3") { a(Effects.ringChase(p, tail = 5, heads = 3)) }
        add("fx:chase") { a(Effects.chase(p)) }
        add("fx:cometLaps") { a(Effects.cometLaps(p)) }
        add("fx:flash") { a(Effects.flash(p)) }
        add("fx:blinkLetter") { a(Effects.blinkLetter(p, 'K')) }
        add("fx:marquee") { a(Effects.marquee(p, "Hello 42")) }
        add("fx:progress42") { a(Effects.progress(p, 0.42f)) }
        add("fx:progress100") { a(Effects.progress(p, 1f)) }
        for (d in 1..6) add("fx:dice$d") { f(Effects.dice(p, d)) }
        add("fx:callBlocked") { a(Effects.callBlocked(p)) }
        add("fx:callSilenced") { a(Effects.callSilenced(p)) }
        add("fx:spam") { a(Effects.spam(p)) }
        add("fx:missedCall") { a(Effects.missedCall(p)) }
        add("fx:sparkle") { a(Effects.sparkle(p, random = Random(3))) }

        // ---- alert effects
        add("alert:reminder") { a(AlertEffects.reminder(p)) }
        add("alert:approach40") { a(AlertEffects.approaching(p, AlertEffects.Approach(0.4f, false))) }
        add("alert:approach90") { a(AlertEffects.approaching(p, AlertEffects.Approach(0.9f, true))) }
        add("alert:name") { a(AlertEffects.name(p, "Alex")) }
        add("alert:namePrefix") { a(AlertEffects.name(p, "Mum calling", Effects.chase(p), speed = 2f, brightness = 50)) }

        // ---- toy faces
        for (style in ClockStyle.entries) {
            add("toy:clock:${style.name}:0905") { f(ToyFaces.clock(p, style, 9, 5)) }
            add("toy:clock:${style.name}:2147h12") { f(ToyFaces.clock(p, style, 21, 47, use24h = false)) }
        }
        add("toy:analog") { f(ToyFaces.analog(p, 4, 20)) }
        add("toy:binary") { f(ToyFaces.binary(p, 12, 34)) }
        for (age in listOf(0.1, 0.3, 0.5, 0.8)) add("toy:moon:$age") { f(ToyFaces.moon(p, age)) }
        for (az in listOf(0.0, 135.0)) add("toy:compass:$az") { f(ToyFaces.compass(p, az)) }
        for ((pi, ro) in listOf(0.0 to 0.0, 10.0 to -20.0, 60.0 to 60.0)) add("toy:level:$pi:$ro") { f(ToyFaces.level(p, pi, ro)) }
        for ((fr, s) in listOf(0.3f to 45L, 0.6f to 150L, 0.9f to 7200L)) add("toy:timer:$s") { f(ToyFaces.timer(p, fr, s)) }
        add("toy:nowPlaying:play") { f(ToyFaces.nowPlaying(p, true, 0.3f)) }
        add("toy:nowPlaying:pause") { f(ToyFaces.nowPlaying(p, false, null)) }
        for (b in listOf(0L, 850_000L, 12_000_000L)) add("toy:speed:$b") { f(ToyFaces.speed(p, b)) }
        for (t in listOf(0.0, 1.0, 5.0, 9.0, 13.0)) add("toy:breath:$t") { f(ToyFaces.breath(p, t)) }
        add("toy:snake") {
            val g = SnakeGame(p, seed = 1)
            val shots = ArrayList<Shot>()
            shots += f(g.frame())
            repeat(3) { g.step(); shots += f(g.frame()) }
            g.turnLeft(); repeat(2) { g.step(); shots += f(g.frame()) }
            shots
        }

        // ---- parity toys
        for (sky in Sky.entries) {
            add("weather:${sky.name}:23C") { f(WeatherFace.frame(p, WeatherNow(23.4, sky, 10), false)) }
            add("weather:${sky.name}:-5F") { f(WeatherFace.frame(p, WeatherNow(-5.0, sky, null), true)) }
        }
        add("weather:rain") { f(WeatherFace.rain(p, 70)) }
        add("weather:waiting") { f(WeatherFace.waiting(p)) }
        for ((m, g) in listOf(0 to 240, 120 to 240, 600 to 240)) add("daydots:$m") { f(DayDots.frame(p, m, g)) }
        for (level in TiltMaze.Level.entries) add("maze:${level.name}") {
            val m = TiltMaze(level)
            val shots = ArrayList<Shot>()
            shots += f(m.frame(p, true))
            for ((tx, ty) in listOf(3f to 0f, 3f to 0f, 0f to 3f, 0f to 3f, -3f to 0f)) { m.step(tx, ty); shots += f(m.frame(p, false)) }
            shots
        }

        // ---- timer faces
        for (style in TimerStyle.entries) {
            for (left in listOf(125_000L, 45_000L, 7_000L)) add("timer:${style.name}:$left") { f(TimerFaces.countdown(p, style, left, 300_000, 0.5f)) }
            add("timer:${style.name}:second") { a(TimerFaces.second(p, style, 95_000, 300_000)) }
            add("timer:${style.name}:preview") { a(TimerFaces.preview(p, style)) }
        }
        for (style in StopwatchStyle.entries) {
            for (e in listOf(75_300L, 3_725_000L)) add("watch:${style.name}:$e") { f(TimerFaces.stopwatch(p, style, e, 0.25f)) }
            add("watch:${style.name}:second") { a(TimerFaces.stopwatchSecond(p, style, 75_000)) }
            add("watch:${style.name}:preview") { a(TimerFaces.preview(p, style)) }
        }
        add("timer:small") { f(TimerFaces.small(p, "4:12")) }
        add("timer:digits") { f(TimerFaces.digits(p, "42")) }
        add("timer:digits3") { f(TimerFaces.digits(p, "123")) }
        for (s in listOf(5L, 75L, 3700L)) add("timer:bigDigits:$s") { f(TimerFaces.bigDigits(p, s)) }
        add("timer:headed") { f(TimerFaces.headed(p, 0.4f)) }
        add("timer:drain") { f(TimerFaces.drain(p, 0.7f, 0.5f)) }
        add("timer:secondsRing") { f(TimerFaces.secondsRing(p, 37, 0.5f)) }
        add("timer:orbit") { f(TimerFaces.orbit(p, 0.3f)) }
        add("timer:pie") { f(TimerFaces.pie(p, 0.65f)) }
        add("timer:dots") { f(TimerFaces.dots(p, 0.4f, true, 0.5f)) }
        add("timer:hourglass") { f(TimerFaces.hourglass(p, 0.4f, 0.5f)) }
        add("timer:lastSeconds") { a(TimerFaces.lastSeconds(p, 7_500)) }
        add("timer:finished") { a(TimerFaces.finished(p)) }
        add("timer:pauseBars") { f(TimerFaces.pauseBars(p)) }
        add("timer:paused") { a(TimerFaces.paused(p, TimerFaces.countdown(p, TimerStyle.RING_DRAIN, 125_000, 300_000))) }

        // ---- posters
        add("poster:chase") { f(Posters.of(Effects.chase(p))) }
        add("poster:reminder") { f(Posters.of(AlertEffects.reminder(p))) }
        add("poster:textHi") { f(Posters.text(p, "Hi")) }
        add("poster:textLong") { f(Posters.text(p, "Hello world")) }
        add("poster:overlay") { f(Posters.overlay(Effects.ringChase(p))) }
        add("poster:centred") { f(Posters.centred(Effects.dice(p, 3))) }
        add("poster:normalised") { f(Posters.normalised(Effects.dice(p, 5).scaled(0.4f))) }

        // ---- pictures
        val pic = PhotoDots.samplePicture()
        for (mode in DotArtMode.entries) for (inv in listOf(false, true)) add("dotart:${mode.name}:$inv") { f(DotArt.frame(p, pic.width, pic.height, pic.argb, mode, inv)) }
        for (style in PhotoStyle.entries) {
            add("photo:${style.name}") { f(PhotoDots.frame(p, pic, PhotoSettings(style = style))) }
            add("photo:${style.name}:face") { f(PhotoDots.frame(p, pic, PhotoSettings(style = style, face = true, background = PhotoBackground.DARKEN, invert = true, crop = PhotoCrop(zoom = 1.5f, cx = 0.45f, turns = 1)))) }
        }
        for (bg in PhotoBackground.entries) add("photo:bg:${bg.name}") { f(PhotoDots.frame(p, pic, PhotoSettings(background = bg, crop = PhotoCrop(fit = true)))) }
        for (m in PhotoMotion.entries) add("photo:motion:${m.name}") { a(PhotoDots.motion(p, pic, PhotoSettings(), m, count = 8)) }

        // ---- text
        val texts = listOf("HI", "Hello world 2027")
        for (style in TextStyle.entries) for ((i, t) in texts.withIndex()) {
            val spec = TextSpec(text = t, style = style)
            add("text:${style.name}:$i") { a(TextRender.render(p, spec)) }
            add("text:${style.name}:$i:poster") { f(TextRender.poster(p, spec)) }
        }
        add("text:countdown5") { a(TextRender.render(p, TextSpec(text = "5", style = TextStyle.COUNTDOWN))) }
        for (dir in TextDirection.entries) add("text:dir:${dir.name}") { a(TextRender.render(p, TextSpec(text = "GO HOME", direction = dir))) }
        for (band in TextBand.entries) for (style in listOf(TextStyle.SCROLL, TextStyle.FIT, TextStyle.WORDS, TextStyle.ZOOM)) {
            val spec = TextSpec(text = "SEE YOU", style = style, band = band)
            add("text:band:${band.name}:${style.name}") { a(TextRender.render(p, spec)) }
            add("text:band:${band.name}:${style.name}:poster") { f(TextRender.poster(p, spec)) }
        }
        for (font in DotFont.entries) {
            add("text:font:${font.name}") { a(TextRender.render(p, TextSpec(text = "Ok 9", font = font, style = TextStyle.FIT))) }
            add("text:font:${font.name}:letters") { a(TextRender.render(p, TextSpec(text = "AB", font = font, style = TextStyle.LETTERS))) }
        }
        add("text:look") { a(TextRender.render(p, TextSpec(text = "WOW", style = TextStyle.FIT, outline = true, border = true))) }
        add("text:invert") { a(TextRender.render(p, TextSpec(text = "NO", style = TextStyle.FIT, invert = true))) }
        add("dottext:centered") { cells(DotText.centered(p.size, "AB")) }
        add("dottext:scroll") { cells(DotText.scrollFrame(p.size, "HELLO", 9, scale = 2)) }
        add("bigdigits") { f(Frame.blank(p).also { BigDigits.draw(it, "1h08%", 1, 2, 1) }) }

        // ---- live ring
        val bell = GlyphLibrary.get("bell")!!.still(p)
        val centres = listOf("min" to Centre.Minutes(12), "pct" to Centre.Percent(73), "icon" to Centre.Icon(bell), "none" to Centre.None)
        for ((n, c) in centres) {
            add("ring:frame:$n") { f(LiveRing.frame(p, 0.4f, c)) }
            add("ring:anim:$n") { a(LiveRing.animation(p, 0.95f, c, arriving = true)) }
        }
        add("ring:anim:calm") { a(LiveRing.animation(p, 0.5f, Centre.Minutes(3), arriving = false)) }
        add("ring:done") { a(LiveRing.done(p, null)) }
        add("ring:doneIcon") { a(LiveRing.done(p, bell)) }
        for (id in LiveRing.drawn.sorted()) add("ring:icon:$id") { f(LiveRing.icon(p, id) ?: Frame.blank(p)) }
        add("ring:tick") { f(LiveRing.tick(p)) }
        add("ring:shrink") { f(LiveRing.shrink(p, bell)) }
        add("ring:fit") { f(LiveRing.fit(p, Effects.dice(p, 1))) }
        add("ring:approaching1") { a(LiveRing.approaching(p, 0.8f, 1, bell)) }
        add("ring:approaching9") { a(LiveRing.approaching(p, 0.5f, 9, null)) }

        // ---- motion presets and effects
        val base = Effects.letter(p, 'D')
        for (preset in AnimatePreset.entries) add("preset:${preset.name}") { a(preset.apply(base, Random(7))) }
        for (m in MoveEffect.entries) add("move:${m.name}") { a(m.make(base, 0.7f, 1.2f)) }
        for (e in DesignEffect.entries) add("design:${e.name}") { a(e.apply(Animation.single(base, 800))) }

        // ---- layers
        val glyphJson = Animation.single(bell, 1000).toMuseumJson()
        for (behind in BehindText.entries) for (effect in listOf(BackgroundEffect.STILL, BackgroundEffect.BREATHE, BackgroundEffect.PAN)) {
            val layers = Layers(BackgroundLayer(glyphJson, "Bell", effect), TextLayer(TextSpec(text = "RING", band = TextBand.BOTTOM, style = TextStyle.FIT)), behind = behind)
            add("layers:${behind.name}:${effect.name}") { a(Compositor.render(p, layers, blank)) }
        }
        add("layers:frameAt") {
            val layers = Layers(BackgroundLayer(glyphJson, "Bell"), TextLayer(TextSpec(text = "HI THERE", band = TextBand.MIDDLE, style = TextStyle.SCROLL)))
            cells(Compositor.frameAt(p, layers, blank, 700))
        }
        return out
    }

    /** Hex SHA-256 of [shots]: every pixel and duration, in order. */
    fun hash(shots: List<Shot>): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = java.nio.ByteBuffer.allocate(8)
        fun put(v: Int) { buf.clear(); buf.putInt(v); md.update(buf.array(), 0, 4) }
        put(shots.size)
        for (s in shots) { put(s.pixels.size); put(s.ms); for (v in s.pixels) put(v) }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
