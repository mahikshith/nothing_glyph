package com.dotforge.driver

import android.os.Build
import com.dotforge.device.DeviceProfile
import com.dotforge.device.DeviceProfiles
import com.dotforge.phone.PhoneDetection
import com.nothing.ketchum.Common
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphFrame
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/**
 * DotForge's phone table checked against Nothing's own SDK (the AAR the app ships with): the SDK's model checks, its
 * device ids, how many lights its frames hold for each phone and the index of every named light. These calls are pure
 * Java in the SDK; only drawing on the Glyph needs a real phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NothingSdkTest {
    private val realModel = Build.MODEL

    @After fun restore() = ReflectionHelpers.setStaticField(Build::class.java, "MODEL", realModel)

    private fun model(m: String) = ReflectionHelpers.setStaticField(Build::class.java, "MODEL", m)

    /** The SDK's own device id for each phone, by the constant DotForge registers with. */
    private val sdkIds = mapOf(
        DeviceProfile.Phone1 to Glyph.DEVICE_20111, DeviceProfile.Phone2 to Glyph.DEVICE_22111, DeviceProfile.Phone2a to Glyph.DEVICE_23111,
        DeviceProfile.Phone2aPlus to Glyph.DEVICE_23113, DeviceProfile.Phone3a to Glyph.DEVICE_24111, DeviceProfile.Phone4a to Glyph.DEVICE_25111,
        DeviceProfile.Phone4b to Glyph.DEVICE_25131, DeviceProfile.Phone3 to Glyph.DEVICE_23112, DeviceProfile.Phone4aPro to Glyph.DEVICE_25111p,
    )

    /** The SDK class that names each light of a phone (Glyph.Code_xxxxx). */
    private val codeClasses = mapOf(
        DeviceProfile.Phone1 to "20111", DeviceProfile.Phone2 to "22111", DeviceProfile.Phone2a to "23111", DeviceProfile.Phone2aPlus to "23111",
        DeviceProfile.Phone3a to "24111", DeviceProfile.Phone4a to "25111", DeviceProfile.Phone4b to "25131",
    )

    @Test fun ourDeviceIdsAreTheSdks() {
        for ((p, id) in sdkIds) assertEquals(p.id, id, p.sdkDevice)
    }

    @Test fun theSdksModelChecksNameTheSamePhoneAsOurs() {
        for (p in DeviceProfiles.all) for (code in p.modelCodes) {
            model(code)
            assertSame("SDK on $code", p, PhoneDetection.sdk())
            assertSame("model table on $code", p, DeviceProfiles.forModel(code))
        }
        model("A001") // (3a) Lite: no Glyph in the SDK
        assertNull(PhoneDetection.sdk())
        model("A024")
        assertEquals(25, Common.getDeviceMatrixLength())
        model("A069P")
        assertEquals(13, Common.getDeviceMatrixLength())
    }

    @Test fun theSdksFramesHoldOneValuePerLightWeDrive() {
        for (p in DeviceProfiles.zonePhones) {
            val n = p.zones!!.channelCount
            val frame = GlyphFrame.Builder(sdkIds.getValue(p)).buildChannel(n - 1, 4095).buildChannel(0, 1).build().channel
            assertEquals(p.id, n, frame.size)
            assertEquals(p.id, 4095, frame[n - 1])
            val size = ReflectionHelpers.callStaticMethod<Int>(
                Common::class.java, "getTargetDeviceGlyphChannelSize", ReflectionHelpers.ClassParameter.from(String::class.java, sdkIds.getValue(p)),
            )
            assertEquals(p.id, n, size)
        }
    }

    @Test fun everyLightSitsAtTheSdksIndexForItsName() {
        for ((p, code) in codeClasses) {
            val cls = Class.forName("com.nothing.ketchum.Glyph\$Code_$code")
            val zones = p.zones!!.zones
            for ((i, z) in zones.withIndex()) assertEquals("${p.id} ${z.name}", i, cls.getField(z.name).getInt(null))
            assertEquals(p.id, zones.size, cls.fields.count { it.type == Int::class.javaPrimitiveType })
        }
    }
}
