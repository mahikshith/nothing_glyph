package com.dotforge.backup

import android.content.Context
import com.dotforge.phone.PhoneSettings
import com.dotforge.screens.ScreenshotApp
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Which phone this is stays on the phone: never in a backup, and a restore from another phone leaves it alone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ScreenshotApp::class)
class BackupSettingsTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private fun prefs() = ctx.getSharedPreferences(PhoneSettings.PREFS, Context.MODE_PRIVATE)

    @Test fun phoneSettingsAreLeftOutOfABackup() {
        prefs().edit().putString(PhoneSettings.KEY_PICKED, "phone4apro").putBoolean(PhoneSettings.KEY_CONFIRMED, true)
            .putString(PhoneSettings.KEY_PREVIEW, "phone3").putInt("brightness", 120).commit()
        val dotforge = BackupStore.settings(ctx)[PhoneSettings.PREFS] as JsonObject
        assertFalse(PhoneSettings.KEY_PICKED in dotforge)
        assertFalse(PhoneSettings.KEY_CONFIRMED in dotforge)
        assertFalse(PhoneSettings.KEY_PREVIEW in dotforge)
        assertTrue("brightness" in dotforge)
    }

    @Test fun replacingEverythingKeepsThisPhonesOwnSettings() {
        prefs().edit().clear().putString(PhoneSettings.KEY_PICKED, "phone4apro").putBoolean(PhoneSettings.KEY_CONFIRMED, true)
            .putInt("brightness", 120).commit()
        // a backup from a Phone (3), even one that (from an older version) still carries a phone pick
        val settings = buildJsonObject {
            put(PhoneSettings.PREFS, buildJsonObject {
                put(PhoneSettings.KEY_PICKED, "phone3")
                put("brightness", buildJsonObject { put("i", 40) })
            })
        }
        BackupStore.restoreSettings(ctx, settings, replace = true)
        assertEquals("phone4apro", prefs().getString(PhoneSettings.KEY_PICKED, null))
        assertTrue(prefs().getBoolean(PhoneSettings.KEY_CONFIRMED, false))
        assertEquals(40, prefs().getInt("brightness", 0))
        assertEquals(JsonPrimitive("phone3"), (settings[PhoneSettings.PREFS] as JsonObject)[PhoneSettings.KEY_PICKED])
    }
}
