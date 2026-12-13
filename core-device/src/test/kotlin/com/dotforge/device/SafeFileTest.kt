package com.dotforge.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SafeFileTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun writesAndReplacesWithoutLeavingTheTempFile() {
        val f = File(tmp.root, "rules.json")
        SafeFile.write(f, "one")
        SafeFile.write(f, "two")
        assertEquals("two", f.readText())
        assertFalse(File(tmp.root, "rules.json.tmp").exists())
    }

    @Test fun createsMissingFolders() {
        val f = File(tmp.root, "a/b/calls.json")
        SafeFile.write(f, "{}")
        assertEquals("{}", f.readText())
    }

    @Test fun missingFileReadsAsNullAndKeepsNothing() {
        val f = File(tmp.root, "none.json")
        assertNull(SafeFile.read(f) { it })
        assertFalse(File(tmp.root, "none.json.corrupt").exists())
    }

    @Test fun damagedFileIsKeptAsideNotLost() {
        val f = File(tmp.root, "designs.json")
        f.writeText("[{\"name\":\"My des")   // cut off mid-write
        val parsed = SafeFile.read(f) { text -> if (!text.trim().endsWith("]")) error("bad") else text }
        assertNull(parsed)
        val kept = File(tmp.root, "designs.json.corrupt")
        assertTrue(kept.exists())
        assertEquals("[{\"name\":\"My des", kept.readText())
        // the store then saves its defaults; the damaged copy survives
        SafeFile.write(f, "[]")
        assertEquals("[{\"name\":\"My des", kept.readText())
    }

    @Test fun emptyFileCountsAsDamaged() {
        val f = File(tmp.root, "filters.json")
        f.writeText("")
        assertNull(SafeFile.read(f) { if (it.isBlank()) error("empty") else it })
        assertTrue(File(tmp.root, "filters.json.corrupt").exists())
    }

    @Test fun goodFileParses() {
        val f = File(tmp.root, "x.json")
        SafeFile.write(f, "42")
        assertEquals(42, SafeFile.read(f) { it.trim().toInt() })
    }
}
