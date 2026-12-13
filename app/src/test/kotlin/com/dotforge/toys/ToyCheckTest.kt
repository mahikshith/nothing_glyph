package com.dotforge.toys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ToyCheckTest {
    private val toy = ToyRepo("aero-md", "justadice", "Just a Dice", licence = "MIT")
    private val dice = ApkFacts("com.aero.justadice", setOf("ab".repeat(32)), glyphToy = true)

    @Test fun aGlyphToyFromAnUnpinnedRepoInstalls() = assertNull(ToyCheck.problem(dice, toy))

    @Test fun anUnreadableFileIsRefused() = assertNotNull(ToyCheck.problem(null, toy))

    @Test fun anAppThatIsNoGlyphToyIsRefused() = assertNotNull(ToyCheck.problem(dice.copy(glyphToy = false), toy))

    @Test fun aPinnedPackageMustMatch() {
        val pinned = toy.copy(packageName = "com.aero.justadice")
        assertNull(ToyCheck.problem(dice, pinned))
        assertNotNull(ToyCheck.problem(dice.copy(packageName = "com.evil.dice"), pinned))
    }

    @Test fun aPinnedCertificateMustMatchIgnoringColonsAndCase() {
        val pinned = toy.copy(certSha256 = "AB:".repeat(31) + "AB")
        assertNull(ToyCheck.problem(dice, pinned))
        assertNotNull(ToyCheck.problem(dice.copy(certSha256 = setOf("cd".repeat(32))), pinned))
    }

    @Test fun catalogPinsAreRead() {
        val list = ToyCatalog.parse(
            """{"toys":[{"owner":"a","repo":"b","name":"B","licence":"MIT","package":"com.a.b","cert_sha256":"00ff"}]}""",
        )!!
        assertEquals("com.a.b", list.single().packageName)
        assertEquals("00ff", list.single().certSha256)
    }
}
