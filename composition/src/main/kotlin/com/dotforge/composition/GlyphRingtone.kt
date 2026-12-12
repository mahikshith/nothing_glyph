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
     * The comments of a matrix glyph ringtone. [rows] are one value 0-4095 per matrix cell (625 for Phone (3),
     * 169 for Phone (4a) Pro) per 60 fps frame.
     */
    fun comments(title: String, rows: List<IntArray>, custom1: String = GlyphAuthor.EMPTY_ZLIB): List<Pair<String, String>> {
        val cols = rows.firstOrNull()?.size ?: PHONE3_COLUMNS
        return listOf(
            "TITLE" to title,
            "ALBUM" to ALBUM,
            "COMPOSER" to COMPOSER,
            "CUSTOM1" to custom1,
            "CUSTOM2" to "${cols}cols",
            "AUTHOR" to GlyphAuthor.encodeComposer(rows),
        )
    }

    /**
     * [ogg] (Opus or Vorbis) with our glyph comments in place of any old ones. Other comments (artist, ...) and
     * the vendor string are kept; the audio pages are copied unchanged. [custom1] defaults to an empty zlib
     * stream; the timeline editor stores its [Timeline] there ([TimelineCodec]).
     */
    fun write(ogg: ByteArray, title: String, rows: List<IntArray>, custom1: String = GlyphAuthor.EMPTY_ZLIB): ByteArray =
        OggRepager.retag(ogg) { old ->
            OggTags(old.vendor.ifEmpty { "DotForge" }, old.comments.filterNot { it.first in OURS } + comments(title, rows, custom1))
        }

    /** Which phone a column count was made for, for the import screen. */
    fun phoneFor(columns: Int): String? = when (columns) {
        5 -> "Phone (1) or (2)"
        15 -> "Phone (1)"
        33 -> "Phone (2)"
        26 -> "Phone (2a)"
        36 -> "Phone (3a)"
        PHONE3_COLUMNS -> "Phone (3)"
        PHONE4A_PRO_COLUMNS -> "Phone (4a) Pro"
        else -> null
    }

    /** The matrix a row of [columns] values was made for (one value per cell), or null when it holds zones. */
    fun matrixFor(columns: Int): DeviceProfile? = DeviceProfiles.all.firstOrNull { it.cellCount == columns }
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
