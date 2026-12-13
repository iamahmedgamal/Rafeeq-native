package eg.rafeeq.app.worship

import eg.rafeeq.app.core.FakeHttp
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** freeApis.js:36-52: the first of city / town / village / state, else «حسب موقع الجهاز». */
class DeviceCityTest {
    private val lat = 30.0131
    private val lng = 31.2089

    @Test fun cityWins() = runBlocking {
        val http = FakeHttp(mapOf(DeviceCity.url(lat, lng) to JSONObject("""{"address":{"city":"الجيزة","state":"الجيزة"}}""")))
        assertEquals("الجيزة", DeviceCity.resolve(http, lat, lng))
    }

    @Test fun townWhenNoCity() = runBlocking {
        val http = FakeHttp(mapOf(DeviceCity.url(lat, lng) to JSONObject("""{"address":{"town":"البدرشين"}}""")))
        assertEquals("البدرشين", DeviceCity.resolve(http, lat, lng))
    }

    @Test fun stateWhenNothingElse() = runBlocking {
        val http = FakeHttp(mapOf(DeviceCity.url(lat, lng) to JSONObject("""{"address":{"state":"القاهرة"}}""")))
        assertEquals("القاهرة", DeviceCity.resolve(http, lat, lng))
    }

    @Test fun noAddressFallsBack() = runBlocking {
        val http = FakeHttp(mapOf(DeviceCity.url(lat, lng) to JSONObject("""{"error":"x"}""")))
        assertEquals(DeviceCity.FALLBACK, DeviceCity.resolve(http, lat, lng))
    }

    @Test fun offlineFallsBack() = runBlocking {
        assertEquals(DeviceCity.FALLBACK, DeviceCity.resolve(FakeHttp(), lat, lng))
    }
}
