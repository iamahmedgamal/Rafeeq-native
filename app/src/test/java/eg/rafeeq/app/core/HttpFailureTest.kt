package eg.rafeeq.app.core

import eg.rafeeq.app.pro.ui.HttpRewardsApi
import eg.rafeeq.app.pro.ui.RewardsResult
import eg.rafeeq.app.worship.DeviceCity
import eg.rafeeq.app.worship.ui.HttpPrayerTimesSource
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * The live Http throws on a network failure, so every caller has to survive one. This pins the three that are not
 * behind a screen's own try/catch: rewards (its own offline result), prayer times (a missing month) and the device
 * city (its fallback label). Each has to come back as the screen's normal empty or error state, never as an exception.
 */
class HttpFailureTest {

    /** What a device with no signal looks like to the seam. */
    private class ThrowingHttp : Http {
        override suspend fun getJson(path: String, headers: Map<String, String>): JSONObject? = throw IOException("offline")
        override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject? = throw IOException("offline")
    }

    @Test fun rewardsOfflineIsItsOwnErrorNotAnException() = runBlocking {
        val r = HttpRewardsApi(ThrowingHttp()) { "t" }.store()
        assertTrue("rewards must land on its offline result", r is RewardsResult.Err)
        assertEquals(HttpRewardsApi.OFFLINE, (r as RewardsResult.Err).message)
    }

    @Test fun prayerTimesOfflineIsAMissingMonth() = runBlocking {
        val days = HttpPrayerTimesSource(ThrowingHttp(), byGps = true, lat = 30.04, lng = 31.23).month(null, 2026, 11)
        assertNull("a month that could not be fetched is null, which the screen already shows as failed", days)
    }

    @Test fun deviceCityOfflineIsTheFallbackLabel() = runBlocking {
        assertEquals(DeviceCity.FALLBACK, DeviceCity.resolve(ThrowingHttp(), 30.04, 31.23))
    }
}
