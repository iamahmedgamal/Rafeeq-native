package eg.rafeeq.app.worship

import eg.rafeeq.app.core.Http
import java.net.URLEncoder

/**
 * The device city legacy resolves for GPS mode (freeApis.js:36 resolveDeviceCity): a Nominatim reverse
 * lookup, the first of city / town / village / state, else «حسب موقع الجهاز». That string is what the
 * prayer card shows above the timezone line and inside the travel note.
 */
object DeviceCity {
    const val FALLBACK = "حسب موقع الجهاز"

    fun url(lat: Double, lng: Double): String =
        "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$lat&lon=$lng&accept-language=" +
            URLEncoder.encode("ar", "UTF-8")

    /** Nominatim's usage policy: an identifying User-Agent, at most one request a second, results cached. */
    const val USER_AGENT = "Rafeeq/2.11 (Android; eg.rafeeq.app)"

    suspend fun resolve(http: Http, lat: Double, lng: Double): String {
        // Offline or refused: the card says «حسب موقع الجهاز» rather than failing to draw.
        val json = try {
            http.getJson(url(lat, lng), mapOf("Accept-Language" to "ar", "User-Agent" to USER_AGENT))
        } catch (e: Exception) { null } ?: return FALLBACK
        val address = json.optJSONObject("address") ?: return FALLBACK
        for (key in listOf("city", "town", "village", "state")) {
            val v = address.optString(key)
            if (v.isNotBlank()) return v
        }
        return FALLBACK
    }
}
