package eg.rafeeq.app.schools

/**
 * The on-device directory cache, legacy key `rfq_schools_sync_cache_v1`
 * (schoolSourceRead.js cachedSchoolPayload / schoolBulkPayload, Schools.jsx:164).
 */
object SchoolsCache {

    /** A cache payload is usable only when items is an array of objects; anything else reads as empty. */
    fun decode(raw: String?): SchoolsLogic.Payload {
        val parsed = SchoolsJson.asObject(SchoolsJson.parse(raw)) ?: return SchoolsLogic.Payload(emptyList(), "")
        val items = SchoolsJson.asArray(parsed["items"]) ?: return SchoolsLogic.Payload(emptyList(), "")
        if (items.any { it !is Map<*, *> }) return SchoolsLogic.Payload(emptyList(), "")
        val rows = items.mapNotNull { item -> (item as? Map<*, *>)?.let { toSchool(it) } }
        val syncedAt = parsed["syncedAt"] as? String ?: ""
        return SchoolsLogic.Payload(rows, syncedAt)
    }

    fun encode(payload: SchoolsLogic.Payload): String = SchoolsJson.write(
        linkedMapOf(
            "items" to payload.items.map { toMap(it) },
            "syncedAt" to payload.syncedAt
        )
    )

    fun toMap(school: SchoolsLogic.School): Map<String, Any?> = linkedMapOf(
        "id" to school.id,
        "name" to school.name,
        "type" to school.type,
        "area" to school.area,
        "address" to school.address,
        "fees" to school.fees,
        "phone" to school.phone,
        "gov" to school.gov,
        "stages" to school.stages,
        "areaAliases" to school.areaAliases,
        "lat" to school.lat,
        "lng" to school.lng
    )

    fun toSchool(row: Map<*, *>): SchoolsLogic.School? {
        val id = row["id"] as? String ?: return null
        val name = row["name"] as? String ?: return null
        return SchoolsLogic.School(
            id = id,
            name = name,
            type = row["type"] as? String ?: "",
            area = row["area"] as? String ?: "",
            address = row["address"] as? String ?: "",
            fees = row["fees"] as? String ?: "",
            phone = row["phone"] as? String ?: "",
            // The directory contract carries either a list of stages and a governorate, or one stage and a
            // region. Reading only the list form silently dropped every row that used the single form.
            gov = (row["gov"] as? String) ?: (row["region"] as? String) ?: "",
            stages = (row["stages"] as? List<*>)?.filterIsInstance<String>()?.takeIf { it.isNotEmpty() }
                ?: listOfNotNull(row["stage"] as? String).filter { it.isNotBlank() },
            areaAliases = (row["areaAliases"] as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
            lat = (row["lat"] as? Number)?.toDouble(),
            lng = (row["lng"] as? Number)?.toDouble()
        )
    }
}
