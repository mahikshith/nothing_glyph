package com.dotforge.composition

import com.dotforge.device.DeviceProfile
import com.dotforge.device.DeviceProfiles

/** Writes and recognises Nothing glyph ringtones (Ogg with the light track in the AUTHOR comment). */
object GlyphRingtone {
    /** What Phone (3) Glyph Composer writes; the OS looks for "Glyph Composer" in it. */
    const val COMPOSER = "v1-Metroid Glyph Composer"
    const val ALBUM = "DotForge"

    /** Phone (3) matrix: 25x25 row-major columns. */
    const val PHONE3_COLUMNS = 625

    /** Phone (4a) Pro matrix: 13x13 row-major columns. */
    const val PHONE4A_PRO_COLUMNS = 169

    private val OURS = setOf("COMPOSER", "AUTHOR", "CUSTOM1", "CUSTOM2", "TITLE", "ALBUM")

    /**
     * The COMPOSER tag Nothing OS expects from each phone's Glyph Composer; a ringtone whose tag doesn't match the
     * phone (or whose CUSTOM2 doesn't match the tag) isn't taken. Null for a phone whose tag isn't known (Phone (4b)).
     * Strings as documented by custom-nothing-glyph-tools (SebiAi), "Technical Details".
     */
    fun composerFor(p: DeviceProfile): String? = when (p.id) {
        DeviceProfile.Phone3.id -> COMPOSER
        DeviceProfile.Phone4aPro.id -> "v1-FroggerPro Glyph Composer"
        DeviceProfile.Phone1.id -> "v1-Spacewar Glyph Composer"
        DeviceProfile.Phone2.id -> "v1-Pong Glyph Composer"
        DeviceProfile.Phone2a.id -> "v1-Pacman Glyph Composer"
        DeviceProfile.Phone2aPlus.id -> "v1-PacmanPro Glyph Composer"
        DeviceProfile.Phone3a.id -> "v1-Asteroids Glyph Composer"
        DeviceProfile.Phone4a.id -> "v1-Frogger Glyph Composer"
        else -> null
    }

    /** The COMPOSER tag for rows of [columns] values when the phone isn't named. */
    private fun composerFor(columns: Int): String = when (columns) {
        PHONE4A_PRO_COLUMNS -> composerFor(DeviceProfile.Phone4aPro)!!
        15 -> composerFor(DeviceProfile.Phone1)!!
        33 -> composerFor(DeviceProfile.Phone2)!!
        26 -> composerFor(DeviceProfile.Phone2a)!!
        36 -> composerFor(DeviceProfile.Phone3a)!!
        6 -> composerFor(DeviceProfile.Phone4a)!!
        else -> COMPOSER
    }

    /** CUSTOM2: the column count, except that Phone (1)'s 15-light ringtones still say "5cols" (or the OS won't take them). */
    private fun colsTag(columns: Int): String = if (columns == 15) "5cols" else "${columns}cols"

    /**
     * The comments of a glyph ringtone. [rows] are one value 0-4095 per matrix cell (625 for Phone (3), 169 for
     * Phone (4a) Pro) or per light (Phone (1) 15, (2) 33, (2a) 26, (3a) 36, (4a) 6) per 60 fps frame. [phone] names
     * the phone when the column count alone can't ((2a) and (2a) Plus share 26 lights).
     */
    fun comments(title: String, rows: List<IntArray>, custom1: String = GlyphAuthor.EMPTY_ZLIB, phone: DeviceProfile? = null): List<Pair<String, String>> {
        val cols = rows.firstOrNull()?.size ?: PHONE3_COLUMNS
        val composer = phone?.let(::composerFor)?.takeIf { phone.zones?.channelCount == cols || phone.cellCount == cols } ?: composerFor(cols)
        return listOf(
            "TITLE" to title,
            "ALBUM" to ALBUM,
            "COMPOSER" to composer,
            "CUSTOM1" to custom1,
            "CUSTOM2" to colsTag(cols),
            "AUTHOR" to GlyphAuthor.encodeComposer(rows),
        )
    }

    /**
     * [rows] (0-4095 per canvas cell) as the phone itself plays them: unchanged on a matrix phone and on a phone whose
     * Composer tag isn't known, one value per light on the other phones with Glyph lights.
     */
    fun forPhone(rows: List<IntArray>, phone: DeviceProfile): List<IntArray> {
        val zones = phone.zones ?: return rows
        if (composerFor(phone) == null) return rows
        return rows.map { row ->
            if (row.size != phone.cellCount) return@map row
            val lights = zones.project(IntArray(row.size) { GlyphAuthor.toLevel(row[it]) }, phone)
            IntArray(lights.size) { GlyphAuthor.fromLevel(lights[it]) }
        }
    }

    /**
     * [ogg] (Opus or Vorbis) with our glyph comments in place of any old ones. Other comments (artist, ...) and
     * the vendor string are kept; the audio pages are copied unchanged. [custom1] defaults to an empty zlib
     * stream; the timeline editor stores its [Timeline] there ([TimelineCodec]).
     */
    fun write(ogg: ByteArray, title: String, rows: List<IntArray>, custom1: String = GlyphAuthor.EMPTY_ZLIB, phone: DeviceProfile? = null): ByteArray =
        OggRepager.retag(ogg) { old ->
            OggTags(old.vendor.ifEmpty { "DotForge" }, old.comments.filterNot { it.first in OURS } + comments(title, rows, custom1, phone))
        }

    /** Which phone a column count was made for, for the import screen. */
    fun phoneFor(columns: Int): String? = when (columns) {
        5 -> "Phone (1) or (2)"
        15 -> "Phone (1)"
        33 -> "Phone (2)"
        26 -> "Phone (2a)"
        36 -> "Phone (3a)"
        6 -> "Phone (4a)"
        PHONE3_COLUMNS -> "Phone (3)"
        PHONE4A_PRO_COLUMNS -> "Phone (4a) Pro"
        else -> null
    }

    /** The matrix a row of [columns] values was made for (one value per cell), or null when it holds zones. */
    fun matrixFor(columns: Int): DeviceProfile? = DeviceProfiles.matrices.firstOrNull { it.cellCount == columns }
}

/** What an imported file holds. */
sealed interface ImportKind {
    /**
     * Lights for a matrix (one value per cell): kept as they are on the same matrix and fitted to another one
     * ([RingtoneConverter.keep]). Despite the name this also holds Phone (4a) Pro rows.
     */
    data class Phone3(val rows: List<IntArray>) : ImportKind

    /** Lights for another phone: [columns] zones, converted to the matrix. */
    data class OtherPhone(val rows: List<IntArray>, val columns: Int) : ImportKind

    /** No usable light track: lights are composed from the audio. */
    data object AudioOnly : ImportKind

    companion object {
        /** [info] is null for files that are not Ogg. A decodable AUTHOR with at least one column counts as lights. */
        fun of(info: ComposerInfo?): ImportKind {
            val rows = info?.rows?.filter { it.isNotEmpty() }
            if (rows.isNullOrEmpty()) return AudioOnly
            val cols = rows.first().size
            val even = rows.map { r -> if (r.size == cols) r else IntArray(cols) { r.getOrElse(it) { 0 } } }
            return if (GlyphRingtone.matrixFor(cols) != null) Phone3(even) else OtherPhone(even, cols)
        }
    }
}
