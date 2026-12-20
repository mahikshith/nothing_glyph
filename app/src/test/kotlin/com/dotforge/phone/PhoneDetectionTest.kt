package com.dotforge.phone

import com.dotforge.device.DeviceProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which matrix the app draws for: the SDK, then Build.MODEL, then a hand pick, then Phone (3). */
class PhoneDetectionTest {
    private val phone3 = DeviceProfile.Phone3
    private val pro = DeviceProfile.Phone4aPro

    @Test fun theSdkWinsOverEverything() {
        assertEquals(Resolution(pro, PhoneSource.SDK), PhoneDetection.resolve(pro, "A024", "phone3"))
        assertEquals(Resolution(phone3, PhoneSource.SDK), PhoneDetection.resolve(phone3, null, "phone4apro"))
    }

    @Test fun theModelIsTheBackupWhenTheSdkCantTell() {
        assertEquals(Resolution(pro, PhoneSource.MODEL), PhoneDetection.resolve(null, "A069P", null))
        assertEquals(Resolution(phone3, PhoneSource.MODEL), PhoneDetection.resolve(null, "A024", null))
        // a detected phone ignores a wrong pick: the SDK only registers for the real matrix
        assertEquals(Resolution(pro, PhoneSource.MODEL), PhoneDetection.resolve(null, "A069P", "phone3"))
        assertEquals(Resolution(phone3, PhoneSource.MODEL), PhoneDetection.resolve(null, "A024", "phone4apro"))
    }

    @Test fun theStoredPickCountsOnlyOnAPhoneNothingCanName() {
        assertEquals(Resolution(pro, PhoneSource.PICKED), PhoneDetection.resolve(null, "Pixel 9", "phone4apro"))
        assertEquals(Resolution(phone3, PhoneSource.PICKED), PhoneDetection.resolve(null, "sdk_gphone64_x86_64", "phone3"))
        // the plain Phone (4a) is named by its model now (its Glyph Bar), so a 4a Pro pick never wins there
        assertEquals(Resolution(DeviceProfile.Phone4a, PhoneSource.MODEL), PhoneDetection.resolve(null, "A069", "phone4apro"))
    }

    @Test fun nothingKnownIsPhone3AsBefore() {
        assertEquals(Resolution(phone3, PhoneSource.DEFAULT), PhoneDetection.resolve(null, null, null))
        assertEquals(Resolution(phone3, PhoneSource.DEFAULT), PhoneDetection.resolve(null, "A001", null))
        assertEquals(Resolution(phone3, PhoneSource.DEFAULT), PhoneDetection.resolve(null, "Pixel 9", "a-phone-from-the-future"))
    }

    @Test fun onlyTheSdkAndTheModelCountAsDetected() {
        assertTrue(Resolution(pro, PhoneSource.SDK).detected)
        assertTrue(Resolution(pro, PhoneSource.MODEL).detected)
        assertFalse(Resolution(pro, PhoneSource.PICKED).detected)
        assertFalse(Resolution(phone3, PhoneSource.DEFAULT).detected)
    }

    @Test fun describesThePhoneForSettings() {
        assertEquals("Nothing Phone (4a) Pro · 13×13 matrix", PhoneDetection.describe(pro))
        assertEquals("Nothing Phone (3) · 25×25 matrix", PhoneDetection.describe(phone3))
        assertEquals("13×13 matrix", PhoneDetection.matrix(pro))
        assertEquals("Nothing Phone (2a) · 26 lights", PhoneDetection.describe(DeviceProfile.Phone2a))
        assertEquals("6 lights", PhoneDetection.matrix(DeviceProfile.Phone4a))
    }

    @Test fun everyGlyphPhoneIsNamedByItsModel() {
        val byModel = mapOf(
            "A063" to DeviceProfile.Phone1, "A065" to DeviceProfile.Phone2, "AIN065" to DeviceProfile.Phone2,
            "A142" to DeviceProfile.Phone2a, "A142P" to DeviceProfile.Phone2aPlus, "A059" to DeviceProfile.Phone3a,
            "A059P" to DeviceProfile.Phone3a, "A069" to DeviceProfile.Phone4a, "A009P" to DeviceProfile.Phone4b,
        )
        for ((model, p) in byModel) assertEquals(model, Resolution(p, PhoneSource.MODEL), PhoneDetection.resolve(null, model, "phone3"))
    }

    @Test fun phoneSettingsStayOutOfBackups() {
        for (k in listOf(PhoneSettings.KEY_PICKED, PhoneSettings.KEY_CONFIRMED, PhoneSettings.KEY_PREVIEW)) {
            assertTrue(k, PhoneSettings.deviceOnly("dotforge", k))
        }
        assertFalse(PhoneSettings.deviceOnly("dotforge", "brightness"))
        assertFalse(PhoneSettings.deviceOnly("toys", PhoneSettings.KEY_PICKED))
    }

    @Test fun onlyADetectedMatrixPhoneDrivesTheGlyph() {
        assertTrue(com.dotforge.engine.MatrixDevices.usesHardware(true, PhoneDetection.resolve(null, "A069P", null)))
        assertTrue(com.dotforge.engine.MatrixDevices.usesHardware(true, PhoneDetection.resolve(null, "A024", null)))
        // a phone with Glyph lights drives them once it is named; one Nothing can't name never registers
        assertTrue(com.dotforge.engine.MatrixDevices.usesHardware(true, PhoneDetection.resolve(null, "A069", "phone4apro")))
        assertTrue(com.dotforge.engine.MatrixDevices.usesHardware(true, PhoneDetection.resolve(null, "A142", null)))
        assertFalse(com.dotforge.engine.MatrixDevices.usesHardware(true, PhoneDetection.resolve(null, "A001", "phone4apro")))
        // other makers only preview
        assertFalse(com.dotforge.engine.MatrixDevices.usesHardware(false, PhoneDetection.resolve(null, "A024", null)))
    }
}
