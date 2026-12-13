package com.dotforge.automation

import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.Parcel
import android.os.Parcelable
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Bundles from other apps, and the plugin key's storage. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AutomationHardeningTest {
    private val key = ByteArray(32) { it.toByte() }

    /** Not a class DotForge knows: must never be unparcelled or kept. */
    class Stranger(val x: Int) : Parcelable {
        override fun describeContents() = 0
        override fun writeToParcel(dest: Parcel, flags: Int) = dest.writeInt(x)
    }

    private fun bundleOf(values: Map<String, Any?>) = Bundle().apply {
        values.forEach { (k, v) ->
            when (v) {
                is String -> putString(k, v)
                is Boolean -> putBoolean(k, v)
                is Int -> putInt(k, v)
                is Long -> putLong(k, v)
            }
        }
    }

    @Test fun aSignedBundleStillRunsAfterTheSaferRead() {
        val signed = PluginBundle.of(Command.SetRule("Work", true), key)
        val read = bundleOf(signed).toMap()
        val parsed = PluginBundle.read(read, key)
        assertTrue(parsed is Parsed.Ok)
        assertEquals(Command.SetRule("Work", true), (parsed as Parsed.Ok).command)
    }

    @Test fun unknownValuesAreNotReadButStillBreakTheSignature() {
        val b = bundleOf(PluginBundle.of(Command.Visualiser(true), key))
        b.putParcelable("evil", Stranger(7))
        val map = b.toMap()
        assertEquals(UNREAD, map["evil"])
        assertTrue(PluginBundle.read(map, key) is Parsed.Rejected)
    }

    @Test fun aKnownKeyHoldingAnObjectReadsAsNothing() {
        val b = Bundle().apply { putParcelable(Automation.EXTRA_RULE, Stranger(1)) }
        assertNull(b.toMap()[Automation.EXTRA_RULE])
    }

    @Test fun thePluginKeyMovesOutOfTheBackedUpSettings() {
        val ctx = RuntimeEnvironment.getApplication()
        val backedUp = ctx.getSharedPreferences("automation-test", Context.MODE_PRIVATE)
        val secret = ctx.getSharedPreferences("automation-secret-test", Context.MODE_PRIVATE)
        backedUp.edit().putString("plugin_key", "00".repeat(31) + "2a").commit()
        val s = AutomationSettings(backedUp, secret)
        // moved at once (before any backup can copy it), and the same key, so saved Tasker actions keep working
        assertFalse(backedUp.contains("plugin_key"))
        assertEquals(42, s.pluginKey.last().toInt())
        assertEquals(32, s.pluginKey.size)
        // an old backup restored later doesn't replace this phone's key
        backedUp.edit().putString("plugin_key", "ff".repeat(32)).commit()
        assertEquals(42, s.pluginKey.last().toInt())
        assertFalse(backedUp.contains("plugin_key"))
    }

    @Test fun aNewKeyIsMadeOnlyInTheSecretStore() {
        val ctx = RuntimeEnvironment.getApplication()
        val backedUp = ctx.getSharedPreferences("automation-test-2", Context.MODE_PRIVATE)
        val secret = ctx.getSharedPreferences("automation-secret-test-2", Context.MODE_PRIVATE)
        val k = AutomationSettings(backedUp, secret).pluginKey
        assertEquals(32, k.size)
        assertFalse(backedUp.contains("plugin_key"))
        assertTrue(secret.contains("plugin_key"))
    }
}
