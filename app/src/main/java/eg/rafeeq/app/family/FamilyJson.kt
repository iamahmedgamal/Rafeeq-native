package eg.rafeeq.app.family

import eg.rafeeq.app.expenses.Json

/** The stored JSON shapes for members and growth records, kept free of the store so they can be tested alone. */
object FamilyJson {

    fun readMembers(text: String?): List<FamilyMember> =
        Json.asArray(Json.parse(text)).orEmpty().mapNotNull { row ->
            val obj = Json.asObject(row) ?: return@mapNotNull null
            val id = Json.string(obj["id"]) ?: return@mapNotNull null
            FamilyMember(
                id = id,
                name = Json.string(obj["name"]) ?: "",
                relation = Json.string(obj["relation"]) ?: "",
                role = Json.string(obj["role"]),
                birthDate = Json.string(obj["birthDate"]) ?: "",
                vaccines = Json.asArray(obj["vaccines"]).orEmpty().mapNotNull { Json.string(it) },
                vacMeta = vacMetaOf(obj["vacMeta"]),
                medicalCard = Json.asObject(obj["medicalCard"])?.mapNotNull { (key, value) ->
                    Json.string(value)?.let { key to it }
                }?.toMap().orEmpty()
            )
        }

    fun writeMembers(members: List<FamilyMember>): String = Json.write(members.map { member ->
        Json.obj(
            "id" to member.id, "name" to member.name, "relation" to member.relation, "role" to member.role,
            "birthDate" to member.birthDate, "vaccines" to member.vaccines,
            "vacMeta" to member.vacMeta.mapValues { (_, fields) -> fields },
            "medicalCard" to member.medicalCard
        )
    })

    fun readGrowth(text: String?): List<GrowthEntry> =
        Json.asArray(Json.parse(text)).orEmpty().mapNotNull { row ->
            val obj = Json.asObject(row) ?: return@mapNotNull null
            val id = Json.string(obj["id"]) ?: return@mapNotNull null
            val memberId = Json.string(obj["memberId"]) ?: return@mapNotNull null
            GrowthEntry(
                id = id,
                memberId = memberId,
                date = Json.string(obj["date"]) ?: "",
                w = Json.number(obj["w"]) ?: 0.0,
                h = Json.number(obj["h"]) ?: 0.0,
                head = Json.number(obj["head"]) ?: 0.0
            )
        }

    fun writeGrowth(entries: List<GrowthEntry>): String = Json.write(entries.map { entry ->
        Json.obj(
            "id" to entry.id, "memberId" to entry.memberId, "date" to entry.date,
            "w" to entry.w, "h" to entry.h, "head" to entry.head
        )
    })

    fun readIds(text: String?): List<String> =
        Json.asArray(Json.parse(text)).orEmpty().mapNotNull { Json.string(it) }

    fun writeIds(ids: List<String>): String = Json.write(ids)

    fun readBool(text: String?, fallback: Boolean): Boolean = Json.bool(Json.parse(text)) ?: fallback

    /** The per-vaccine dates a stored member still carries. Read and written unchanged; no screen shows them. */
    private fun vacMetaOf(value: Any?): Map<String, Map<String, String>> {
        val obj = Json.asObject(value) ?: return emptyMap()
        return obj.mapNotNull { (id, fields) ->
            val map = Json.asObject(fields) ?: return@mapNotNull null
            id to map.mapNotNull { (field, v) -> Json.string(v)?.let { field to it } }.toMap()
        }.toMap()
    }
}
