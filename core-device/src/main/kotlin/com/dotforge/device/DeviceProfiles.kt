package com.dotforge.device

/** Every Nothing phone with Glyph lights DotForge knows, and how to tell them apart. */
object DeviceProfiles {
    /** The Glyph Matrix phones: Phone (3) first, so a 625-cell frame is read as Phone (3)'s. */
    val matrices: List<DeviceProfile> = listOf(DeviceProfile.Phone3, DeviceProfile.Phone4aPro)

    /** The phones with Glyph lights and no matrix, newest first. They draw on Phone (3)'s canvas. */
    val zonePhones: List<DeviceProfile> = listOf(
        DeviceProfile.Phone4b, DeviceProfile.Phone4a, DeviceProfile.Phone3a,
        DeviceProfile.Phone2aPlus, DeviceProfile.Phone2a, DeviceProfile.Phone2, DeviceProfile.Phone1,
    )

    /** Every phone: the matrices first (lookups by frame size find those), then the zone phones. */
    val all: List<DeviceProfile> = matrices + zonePhones

    /** Profile with this [DeviceProfile.id], or null. */
    fun byId(id: String?): DeviceProfile? = all.firstOrNull { it.id == id }

    /**
     * Profile for a Build.MODEL value, or null when Nothing's SDK knows no Glyph for it. Matches the SDK's own
     * Common.isXXX checks: exact matches for "A069P" (4a Pro), "A069" (4a), "A063" (1), "A065"/"AIN065" (2), "A142"
     * (2a), "A142P" (2a Plus); contains-checks for "A024" (3), "A059" (3a and 3a Pro) and "A009P" (4b).
     */
    fun forModel(model: String?): DeviceProfile? {
        val m = model?.trim()?.uppercase() ?: return null
        return when {
            m == "A069P" -> DeviceProfile.Phone4aPro
            m.contains("A024") -> DeviceProfile.Phone3
            m == "A069" -> DeviceProfile.Phone4a
            m.contains("A009P") -> DeviceProfile.Phone4b
            m.contains("A059") -> DeviceProfile.Phone3a
            m == "A142P" -> DeviceProfile.Phone2aPlus
            m == "A142" -> DeviceProfile.Phone2a
            m == "A065" || m == "AIN065" -> DeviceProfile.Phone2
            m == "A063" -> DeviceProfile.Phone1
            else -> null
        }
    }

    /** Matrix profile whose full grid has [cellCount] cells (625 or 169), or null. */
    fun forCellCount(cellCount: Int): DeviceProfile? = matrices.firstOrNull { it.cellCount == cellCount }

    /** Matrix profile for an SDK matrix length (Common.getDeviceMatrixLength()), or null. */
    fun forMatrixLength(length: Int): DeviceProfile? = matrices.firstOrNull { it.size == length }

    /** The zone phone whose Glyph has [channels] lights (15, 33, 26, 36, 6, 4), or null. (2a) and (2a) Plus share 26. */
    fun forChannelCount(channels: Int): DeviceProfile? = zonePhones.firstOrNull { it.zones?.channelCount == channels }
}
