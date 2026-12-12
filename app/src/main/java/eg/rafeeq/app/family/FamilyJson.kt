package eg.rafeeq.app.family

import eg.rafeeq.app.expenses.Json

/** The stored JSON shapes for members and medications, kept free of the store so they can be tested alone. */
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

    fun readMeds(text: String?): List<FamilyMed> =
        Json.asArray(Json.parse(text)).orEmpty().mapNotNull { row ->
            val obj = Json.asObject(row) ?: return@mapNotNull null
            val id = Json.string(obj["id"]) ?: return@mapNotNull null
            val memberId = Json.string(obj["memberId"]) ?: return@mapNotNull null
            FamilyMed(
                id = id,
                memberId = memberId,
                name = Json.string(obj["name"]) ?: "",
                dose = Json.string(obj["dose"]) ?: "",
                hrs = Json.number(obj["hrs"])?.toInt() ?: 0,
                days = Json.number(obj["days"])?.toInt() ?: 0,
                total = Json.number(obj["total"])?.toInt() ?: 0,
                taken = Json.number(obj["taken"])?.toInt() ?: 0,
                startAt = Json.string(obj["startAt"]),
                ongoing = Json.bool(obj["ongoing"]) ?: false,
                stopped = Json.bool(obj["stopped"]) ?: false,
                doctor = Json.string(obj["doctor"]) ?: "",
                diag = Json.string(obj["diag"]) ?: "",
                doseHistory = Json.asArray(obj["doseHistory"]).orEmpty().mapNotNull { Json.string(it) }
            )
        }

    fun writeMeds(meds: List<FamilyMed>): String = Json.write(meds.map { med ->
        Json.obj(
            "id" to med.id, "memberId" to med.memberId, "name" to med.name, "dose" to med.dose,
            "hrs" to med.hrs, "days" to med.days, "total" to med.total, "taken" to med.taken, "startAt" to med.startAt,
            "ongoing" to med.ongoing, "stopped" to med.stopped, "doctor" to med.doctor, "diag" to med.diag,
            "doseHistory" to med.doseHistory
        )
    })

    fun readFevers(text: String?): List<FeverEntry> =
        Json.asArray(Json.parse(text)).orEmpty().mapNotNull { row ->
            val obj = Json.asObject(row) ?: return@mapNotNull null
            val id = Json.string(obj["id"]) ?: return@mapNotNull null
            val memberId = Json.string(obj["memberId"]) ?: return@mapNotNull null
            FeverEntry(
                id = id,
                memberId = memberId,
                remindAt = Json.string(obj["remindAt"]),
                temp = Json.string(obj["temp"]) ?: "",
                note = Json.string(obj["note"]) ?: "",
                at = Json.string(obj["at"]) ?: ""
            )
        }

    fun writeFevers(fevers: List<FeverEntry>): String = Json.write(fevers.map { fever ->
        Json.obj(
            "id" to fever.id, "memberId" to fever.memberId, "temp" to fever.temp,
            "note" to fever.note, "at" to fever.at, "remindAt" to fever.remindAt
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

    fun readLabs(text: String?): List<LabEntry> =
        Json.asArray(Json.parse(text)).orEmpty().mapNotNull { row ->
            val obj = Json.asObject(row) ?: return@mapNotNull null
            val id = Json.string(obj["id"]) ?: return@mapNotNull null
            val memberId = Json.string(obj["memberId"]) ?: return@mapNotNull null
            LabEntry(
                id = id,
                memberId = memberId,
                name = Json.string(obj["name"]) ?: "",
                value = Json.string(obj["val"]) ?: "",
                min = Json.string(obj["min"]) ?: "",
                max = Json.string(obj["max"]) ?: "",
                date = Json.string(obj["date"]) ?: "",
                center = Json.string(obj["labCenter"]) ?: "",
                note = Json.string(obj["note"]) ?: "",
                photo = Json.string(obj["photo"]) ?: ""
            )
        }

    fun writeLabs(entries: List<LabEntry>): String = Json.write(entries.map { entry ->
        Json.obj(
            "id" to entry.id, "memberId" to entry.memberId, "name" to entry.name, "val" to entry.value,
            "min" to entry.min, "max" to entry.max, "date" to entry.date,
            "labCenter" to entry.center, "note" to entry.note, "photo" to entry.photo
        )
    })

    fun readIds(text: String?): List<String> =
        Json.asArray(Json.parse(text)).orEmpty().mapNotNull { Json.string(it) }

    fun writeIds(ids: List<String>): String = Json.write(ids)

    fun readBool(text: String?, fallback: Boolean): Boolean = Json.bool(Json.parse(text)) ?: fallback

    private fun vacMetaOf(value: Any?): Map<String, Map<String, String>> {
        val obj = Json.asObject(value) ?: return emptyMap()
        return obj.mapNotNull { (id, fields) ->
            val map = Json.asObject(fields) ?: return@mapNotNull null
            id to map.mapNotNull { (field, v) -> Json.string(v)?.let { field to it } }.toMap()
        }.toMap()
    }
}
