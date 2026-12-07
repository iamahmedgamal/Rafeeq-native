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
     * There is no bundled emergency contact list to read, so these are the two numbers the app's own first-aid copy
     * states (the ambulance in the family guide's banner, the poison centre in its poisoning entry). Nothing is added
     * that the app does not already say.
     */
    val EMERGENCY: List<Pair<String, String>> = listOf("الإسعاف" to "123", "مركز السموم" to "02-23647545")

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
