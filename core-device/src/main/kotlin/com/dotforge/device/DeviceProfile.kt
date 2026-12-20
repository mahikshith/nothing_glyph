package com.dotforge.device

import kotlin.math.atan2

/**
 * Geometry of a Glyph Matrix: a square grid in which only the cells inside a round mask have a
 * physical LED. A phone with Glyph lights instead of a matrix keeps Phone (3)'s grid as its canvas, with [zones]. Frames are row-major arrays of [cellCount] ints (0-255 brightness).
 */
class DeviceProfile(
    val name: String,
    val size: Int,
    /** Cell is active when (x-c)^2 + (y-c)^2 <= [radiusSquared], c = (size-1)/2. */
    val radiusSquared: Int,
    /** Stable id used in saved settings and designs ("phone3", "phone4apro"). */
    val id: String = name,
    /** Value of the SDK's Glyph.DEVICE_* constant passed to GlyphMatrixManager.register. */
    val sdkDevice: String = "",
    /** Build.MODEL codes this profile covers (the SDK's own Common.isXXX checks compare against these). */
    val modelCodes: List<String> = emptyList(),
    /** Phone has the Glyph Button / Glyph Touch (long press, carousel). */
    val hasGlyphTouch: Boolean = true,
    /** Glyph Toys can only be always-on (AOD) toys; no button carousel. */
    val aodToysOnly: Boolean = false,
    /**
     * The phone's Glyph lights when it has no matrix (Phone (1), (2), (2a), (3a), (4a), (4b)): the app still draws on
     * this [size] grid, and the lights show the frame through [ZoneLayout.project]. Null on matrix phones.
     */
    val zones: ZoneLayout? = null,
) {
    /** A phone with Glyph lights and no matrix ([zones]). */
    val isZone: Boolean get() = zones != null

    /** Nothing's Glyph Toys run on this phone (matrix phones only; the SDK has none for the others). */
    val hasToys: Boolean get() = zones == null

    val cellCount: Int = size * size

    /**
     * A small matrix (the 4a Pro's 13x13) on which layouts drawn for 25x25 don't fit: generators switch to smaller
     * fonts and size-relative geometry there. False for Phone (3), whose output never changes.
     */
    val isCompact: Boolean get() = size < COMPACT_BELOW

    /** Row-major mask: true when the cell has a real LED. */
    val mask: BooleanArray = BooleanArray(cellCount).also { m ->
        val c = (size - 1) / 2
        for (y in 0 until size) for (x in 0 until size) {
            val dx = x - c
            val dy = y - c
            m[y * size + x] = dx * dx + dy * dy <= radiusSquared
        }
    }

    /** Number of real LEDs. */
    val ledCount: Int = mask.count { it }

    /** Cell indices (row-major) of the real LEDs, in row-major order. LED i of a "real LED array" is cell [ledCells]\[i]. */
    val ledCells: IntArray = IntArray(ledCount).also { out ->
        var i = 0
        for (cell in 0 until cellCount) if (mask[cell]) out[i++] = cell
    }

    fun index(x: Int, y: Int): Int = y * size + x
    fun isActive(x: Int, y: Int): Boolean = x in 0 until size && y in 0 until size && mask[y * size + x]

    /**
     * Outer ring: active cells that have at least one 4-neighbour outside the mask, ordered
     * clockwise starting at 12 o'clock (the top-centre cell). Cell indices.
     */
    val ring: List<Int> by lazy {
        val c = (size - 1) / 2.0
        val edge = ledCells.filter { cell ->
            val x = cell % size
            val y = cell / size
            !isActive(x + 1, y) || !isActive(x - 1, y) || !isActive(x, y + 1) || !isActive(x, y - 1)
        }
        edge.sortedBy { cell ->
            val dx = cell % size - c
            val dy = cell / size - c
            // angle clockwise from straight up, in [0, 2pi)
            val a = atan2(dx, -dy)
            if (a < 0) a + 2 * Math.PI else a
        }
    }

    /** Full frame (cellCount) to real-LED array (ledCount). */
    fun toRealLeds(frame: IntArray): IntArray {
        require(frame.size == cellCount) { "frame must have $cellCount cells, got ${frame.size}" }
        return IntArray(ledCount) { frame[ledCells[it]] }
    }

    /** Real-LED array (ledCount) to full frame (cellCount); cells without an LED are 0. */
    fun fromRealLeds(values: IntArray): IntArray {
        require(values.size == ledCount) { "expected $ledCount LED values, got ${values.size}" }
        val frame = IntArray(cellCount)
        for (i in values.indices) frame[ledCells[i]] = values[i]
        return frame
    }

    override fun toString() = name

    companion object {
        /** Grids narrower than this are [isCompact]. */
        const val COMPACT_BELOW = 20

        /** Nothing Phone (3): 25x25 grid, Glyph.DEVICE_23112 ("A024"), 489 LEDs (radius^2 = 153). */
        val Phone3 = DeviceProfile(
            "Nothing Phone (3)", 25, 153,
            id = "phone3", sdkDevice = "A024", modelCodes = listOf("A024"),
        )

        /**
         * Nothing Phone (4a) Pro: 13x13 grid, Glyph.DEVICE_25111p ("A069P"), 137 LEDs (radius^2 = 41).
         * Size, identifier and the "no Glyph Touch, AOD toys only" limits come from Nothing's
         * GlyphMatrix-Developer-Kit README; the round mask matches its LED allocation drawing
         * (rows of 5, 9, 11, 11, 13 x5, 11, 11, 9, 5 lights).
         */
        val Phone4aPro = DeviceProfile(
            "Nothing Phone (4a) Pro", 13, 41,
            id = "phone4apro", sdkDevice = "A069P", modelCodes = listOf("A069P"),
            hasGlyphTouch = false, aodToysOnly = true,
        )

        /** A phone with Glyph lights: the Phone (3) canvas (25x25, 489 cells), shown through [layout]. */
        private fun zonePhone(name: String, id: String, sdk: String, codes: List<String>, layout: ZoneLayout) =
            DeviceProfile(name, 25, 153, id = id, sdkDevice = sdk, modelCodes = codes, hasGlyphTouch = false, zones = layout)

        /** Nothing Phone (1): Glyph.DEVICE_20111 ("A063"), 15 lights. */
        val Phone1 = zonePhone("Nothing Phone (1)", "phone1", "A063", listOf("A063"), ZoneLayout.Phone1)

        /** Nothing Phone (2): Glyph.DEVICE_22111 ("A065", India "AIN065"), 33 lights. */
        val Phone2 = zonePhone("Nothing Phone (2)", "phone2", "A065", listOf("A065", "AIN065"), ZoneLayout.Phone2)

        /** Nothing Phone (2a): Glyph.DEVICE_23111 ("A142"), 26 lights. */
        val Phone2a = zonePhone("Nothing Phone (2a)", "phone2a", "A142", listOf("A142"), ZoneLayout.Phone2a)

        /** Nothing Phone (2a) Plus: Glyph.DEVICE_23113 ("A142P"), the (2a)'s 26 lights. */
        val Phone2aPlus = zonePhone("Nothing Phone (2a) Plus", "phone2aplus", "A142P", listOf("A142P"), ZoneLayout.Phone2a)

        /** Nothing Phone (3a) and (3a) Pro: Glyph.DEVICE_24111 ("A059", the Pro "A059P"), 36 lights. */
        val Phone3a = zonePhone("Nothing Phone (3a)", "phone3a", "A059", listOf("A059", "A059P"), ZoneLayout.Phone3a)

        /** Nothing Phone (4a): Glyph.DEVICE_25111 ("A069"), the Glyph Bar's 6 squares. */
        val Phone4a = zonePhone("Nothing Phone (4a)", "phone4a", "A069", listOf("A069"), ZoneLayout.Phone4a)

        /** Nothing Phone (4b): Glyph.DEVICE_25131 ("A009P"), the Glyph Bar's 4 squares. */
        val Phone4b = zonePhone("Nothing Phone (4b)", "phone4b", "A009P", listOf("A009P"), ZoneLayout.Phone4b)
    }
}
