package eg.rafeeq.app.services

import android.content.Context
import org.json.JSONArray

/**
 * «تتعمل أونلاين» or «لازم زيارة», one row per live service (19 Dec).
 *
 * The catalogue's own `online` field is a sentence, not a classification, so reading a badge out of it would be
 * guessing. This asset is the answer instead: 103 live services, each with a status read from its published page, the
 * source, the date it was read and the reason. [Status.UNKNOWN] is a real answer and it draws nothing — a badge is a
 * claim, and a service nobody has read does not get one.
 *
 * [verifiedToday] is deliberately not used for anything the person sees: only 12 of the 103 were re-read on the day
 * the table was built, and the other 91 carry an older reading. Showing «متحقق النهاردة» on those would be a lie.
 */
object ServiceOnline {
    enum class Status { ONLINE, ONLINE_THEN_VISIT, VISIT, UNKNOWN }

    data class Row(val status: Status, val source: String, val readAt: String, val why: String, val verifiedToday: Boolean)

    @Volatile private var cached: Map<String, Row>? = null

    fun of(context: Context, serviceId: String): Row? = all(context)[serviceId]

    fun all(context: Context): Map<String, Row> {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: runCatching {
                val text = context.assets.open("data/services-online.json").bufferedReader().use { it.readText() }
                val array = JSONArray(text)
                buildMap {
                    for (i in 0 until array.length()) {
                        val o = array.optJSONObject(i) ?: continue
                        val id = o.optString("service_id").trim()
                        if (id.isEmpty()) continue
                        val why = o.optString("why")
                        val status = when (o.optString("status").trim().lowercase()) {
                            "online" -> Status.ONLINE
                            // A «زيارة» row whose own reason says the request starts online is not a red badge: the
                            // person can begin it from home and only turns up to sign. Seven rows read that way
                            // (notary, powers of attorney, the travel permit, the family travel declaration, the
                            // lost-licence replacement), and a red badge on them says «you must go there» about a
                            // service they can start on the sofa (main, 19 Dec).
                            "visit" -> if (why.contains("أونلاين") || why.contains("إلكتروني")) Status.ONLINE_THEN_VISIT else Status.VISIT
                            else -> Status.UNKNOWN
                        }
                        put(id, Row(status, o.optString("source"), o.optString("readAt"), why, o.optBoolean("verifiedToday")))
                    }
                }
            }.getOrDefault(emptyMap()).also { cached = it }
        }
    }
}
