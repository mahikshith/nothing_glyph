package com.dotforge.composition

import com.dotforge.device.DeviceProfile
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/** Phone (3) composition output is unchanged: [CompositionCatalog] hashed against `phone3-composition-golden.txt`. */
class Phone3CompositionGoldenTest {
    @Test fun phone3OutputIsUnchanged() {
        val actual = LinkedHashMap<String, String>()
        for (e in CompositionCatalog.entries(DeviceProfile.Phone3)) actual[e.name] = CompositionCatalog.hash(e.rows())
        File("build").mkdirs()
        File("build/phone3-composition-golden-actual.txt").writeText(actual.entries.joinToString("\n", postfix = "\n") { "${it.key} ${it.value}" })
        val stored = javaClass.getResourceAsStream("/phone3-composition-golden.txt")?.bufferedReader()?.use { it.readText() }
            ?: return fail("no phone3-composition-golden.txt resource; this run's hashes are in build/phone3-composition-golden-actual.txt")
        val golden = stored.lines().filter { it.isNotBlank() }.associate { it.substringBeforeLast(' ') to it.substringAfterLast(' ') }
        val changed = golden.filter { (k, v) -> actual[k] != null && actual[k] != v }.keys
        val missing = golden.keys - actual.keys
        if (changed.isNotEmpty() || missing.isNotEmpty()) fail("Phone (3) composition output changed: $changed; missing: $missing")
    }
}
