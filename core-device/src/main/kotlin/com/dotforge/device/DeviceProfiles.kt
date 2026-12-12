package com.dotforge.device

/** Every Glyph Matrix phone DotForge knows, and how to tell them apart. */
object DeviceProfiles {
    val all: List<DeviceProfile> = listOf(DeviceProfile.Phone3, DeviceProfile.Phone4aPro)

    /** Profile with this [DeviceProfile.id], or null. */
    fun byId(id: String?): DeviceProfile? = all.firstOrNull { it.id == id }

    /**
     * Profile for a Build.MODEL value, or null when it is not a matrix phone. Matches the SDK:
     * Common.is25111p() is an exact match on "A069P"; Common.is23112() is a contains-check on "A024".
     * The plain Phone (4a) is "A069" (a Glyph Bar, no matrix), so it must not match the 4a Pro.
     */
    fun forModel(model: String?): DeviceProfile? {
        val m = model?.trim()?.uppercase() ?: return null
        if (m == "A069P") return DeviceProfile.Phone4aPro
        if (m.contains("A024")) return DeviceProfile.Phone3
        return null
    }

    /** Profile whose full grid has [cellCount] cells (625 or 169), or null. */
    fun forCellCount(cellCount: Int): DeviceProfile? = all.firstOrNull { it.cellCount == cellCount }

    /** Profile for an SDK matrix length (Common.getDeviceMatrixLength()), or null. */
    fun forMatrixLength(length: Int): DeviceProfile? = all.firstOrNull { it.size == length }
}
