package eg.rafeeq.app.assistant

import org.json.JSONArray
import org.json.JSONObject

/**
 * Fills the offline guide from what the app already ships: the services and schools assets and the bundled transit
 * data. HomeRoute handed the Ask sheet an all-empty AssistantData, so every directory answer - a service, a metro
 * station, a bus route, a school, the emergency numbers - searched nothing and told the person the thing was not in a
 * directory it never read.
 */
object AssistantDataLoader {
    fun services(json: String?): List<ServiceBrief> = try {
        val arr = JSONObject(json ?: "{}").optJSONArray("BUILTIN") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").trim()
            val name = o.optString("name").trim()
            if (id.isEmpty() || name.isEmpty()) return@mapNotNull null
            val missing = o.optJSONArray("unresolvedFields")
            ServiceBrief(
                id = id,
                name = name,
                checkedAt = o.optString("checkedAt").trim().ifEmpty { null },
                unresolvedFields = (0 until (missing?.length() ?: 0)).mapNotNull { missing?.optString(it)?.takeIf { f -> f.isNotEmpty() } },
                link = o.optString("link").trim().ifEmpty { null }
            )
        }
    } catch (e: Exception) { emptyList() }

    fun schoolNames(json: String?): List<String> = names(json, "rows", "name")

    fun metroNames(transitJson: String?): List<String> = names(transitJson, "METRO_STATIONS", "name")

    /**
     * The labels a person would type: a public bus's own number and an intercity company's name. The guide matches by
     * "the question contains this label", so the long route descriptions are deliberately not used.
     */
    fun busRoutes(transitJson: String?): List<String> =
        (names(transitJson, "PUBLIC_BUSES", "no") + names(transitJson, "INTERCITY_BUSES", "company")).distinct()

    private fun names(json: String?, key: String, field: String): List<String> = try {
        val arr = JSONObject(json ?: "{}").optJSONArray(key) ?: JSONArray()
        (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.optString(field)?.trim()?.takeIf { it.isNotEmpty() }
        }
    } catch (e: Exception) { emptyList() }

    /**
     * The same sourced list the web emergency screen publishes (services.js EMERGENCY,
     * each row carrying its authority's page, checked 2026-12-08). The assistant used to
     * answer with two numbers only, so «أرقام الطوارئ» in native missed police and fire.
     */
    val EMERGENCY: List<Pair<String, String>> = listOf(
        "النجدة" to "122", "الإسعاف" to "123", "المطافئ" to "180",
        "طوارئ الصحة والسموم" to "137", "طوارئ الغاز" to "129",
        "طوارئ الكهرباء" to "121", "طوارئ المياه" to "125",
        "نجدة الطفل" to "16000", "المجلس القومي للمرأة" to "15115",
        "مكافحة الإدمان" to "16023", "إغاثة الطرق" to "01221110000",
        "شرطة السياحة" to "126", "حماية المستهلك" to "19588",
        "التأمينات الاجتماعية" to "16217", "الشكاوى الحكومية الموحدة" to "16528",
        "شكاوى العمل" to "19468",
    )

    fun build(
        servicesJson: String?, schoolsJson: String?, transitJson: String?,
        emergency: List<Pair<String, String>> = EMERGENCY
    ): AssistantData = AssistantData(
        emergency = emergency,
        services = services(servicesJson),
        metroNames = metroNames(transitJson),
        busRoutes = busRoutes(transitJson),
        schoolNames = schoolNames(schoolsJson)
    )
}
