package eg.rafeeq.app.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** App.jsx:842-850, the shaping legacy does on the user agent, done here on the platform's own fields. */
class DeviceMetaTest {

    @Test fun androidLabelIsLegacyShaped() {
        val m = DeviceMeta.from("14", "Pixel 5", "Africa/Cairo", 1080, 2340, "3.0.0-native-dev", "1")
        assertEquals("تطبيق أندرويد (APK)", m.appType)
        assertEquals("Android 14 · Pixel 5", m.deviceModel)
        assertEquals("v3.0.0-native-dev (Build 1)", m.appVersion)
        assertEquals("Africa/Cairo", m.timezone)
        assertEquals("1080x2340", m.screenRes)
    }

    @Test fun missingPartsDoNotLeaveDanglingSeparators() {
        assertEquals("Android 14", DeviceMeta.from("14", "  ", "UTC", 1, 1, "1", "1").deviceModel)
        assertEquals("Android · Pixel 5", DeviceMeta.from("", "Pixel 5", "UTC", 1, 1, "1", "1").deviceModel)
        assertEquals("جهاز أندرويد", DeviceMeta.from("", "", "UTC", 1, 1, "1", "1").deviceModel)
        // A screen size of zero is not a resolution, so it is left out rather than written as 0x0.
        assertEquals("", DeviceMeta.from("14", "Pixel 5", "UTC", 0, 0, "1", "1").screenRes)
    }

    @Test fun ipAndGeoAreEmptyUntilSomethingCanFillThem() {
        val m = DeviceMeta.from("14", "Pixel 5", "Africa/Cairo", 1080, 2340, "3.0.0", "7")
        assertEquals("", m.ip)
        assertEquals("", m.country)
        assertEquals("", m.city)
    }

    @Test fun userAgentIsCutAtTheSameLength() {
        val m = DeviceMeta.from("14", "Pixel 5", "UTC", 1, 1, "1", "1", "x".repeat(400))
        assertEquals(160, m.device.length)
        assertTrue(m.toJson().has("deviceModel"))
    }
}
