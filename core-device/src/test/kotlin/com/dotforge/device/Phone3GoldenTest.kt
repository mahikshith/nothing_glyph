package com.dotforge.device

import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Phone (3) output must not change while other matrices are added: every generator in [ContentCatalog] is rendered
 * on the 25x25 grid and hashed against `phone3-golden.txt`, recorded from the code before the 4a Pro work. The
 * hashes of this run are always written to `build/phone3-golden-actual.txt` (copy it over the resource only when a
 * Phone (3) change is intended).
 */
class Phone3GoldenTest {
    @Test fun phone3OutputIsUnchanged() {
        val actual = LinkedHashMap<String, String>()
        for (e in ContentCatalog.entries(DeviceProfile.Phone3)) {
            require(e.name !in actual) { "duplicate catalog name ${e.name}" }
            actual[e.name] = ContentCatalog.hash(e.render())
        }
        val text = actual.entries.joinToString("\n", postfix = "\n") { "${it.key} ${it.value}" }
        File("build").mkdirs()
        File("build/phone3-golden-actual.txt").writeText(text)

        val stored = javaClass.getResourceAsStream("/phone3-golden.txt")?.bufferedReader()?.use { it.readText() }
            ?: return fail("no phone3-golden.txt resource; this run's hashes are in build/phone3-golden-actual.txt")
        val golden = stored.lines().filter { it.isNotBlank() }.associate { it.substringBeforeLast(' ') to it.substringAfterLast(' ') }
        val changed = golden.filter { (k, v) -> actual[k] != null && actual[k] != v }.keys
        val missing = golden.keys - actual.keys
        val added = actual.keys - golden.keys
        if (changed.isNotEmpty() || missing.isNotEmpty()) {
            fail(
                "Phone (3) output changed for ${changed.size} entries: ${changed.take(40)}" +
                    (if (missing.isNotEmpty()) "\nno longer rendered: ${missing.take(40)}" else "") +
                    (if (added.isNotEmpty()) "\nnew (not in the snapshot): ${added.take(20)}" else ""),
            )
        }
    }
}
