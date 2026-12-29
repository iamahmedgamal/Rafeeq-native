package eg.rafeeq.app.support

/**
 * The Firestore document shapes, as legacy writes them (App.jsx:850 for the ticket, :857 for a thread message).
 *
 * Kept free of any Firebase type on purpose, and not because the SDK is missing: Firestore is in the build
 * (`app/build.gradle.kts` - `firebase-firestore-ktx` on the BOM) and [FirestoreTicketSource] writes tickets with it
 * today. The maps below stay plain so the document shape can be tested without an SDK, and the adapter between the
 * two is a translation of these maps into the SDK's own types. The field names are the ones the deployed rules
 * expect.
 */
object TicketDoc {

    const val COLLECTION = "tickets"
    const val THREAD = "thread"

    /** The new-ticket form's own kind of ticket: legacy sends `serviceId: 'suggestion'` (App.jsx:850). */
    const val SUGGESTION_SERVICE_ID = "suggestion"

    /**
     * One ticket document. `updatedAt` and `ts` are epoch millis here and become `FieldValue.serverTimestamp()` at
     * the SDK boundary - the only field pair the adapter has to translate rather than copy.
     */
    fun from(t: LocalTicket, uid: String, meta: DeviceMeta? = null): Map<String, Any?> {
        val m = mutableMapOf<String, Any?>(
            "text" to t.text,
            "kind" to t.kind,
            "serviceId" to SUGGESTION_SERVICE_ID,
            "serviceName" to t.kind,
            "uid" to uid,
            "name" to t.name,
            "email" to t.email,
            "status" to t.status,
            "lastBy" to t.lastBy,
            "updatedAt" to t.updatedMs,
            "ts" to t.tsMs
        )
        // A Pro request carries its own block: plan, amount, transfer date, screenshot and owner. Written as a nested
        // map because that is what the SDK stores, and kept out of the flat fields so a ticket list stays readable.
        paymentOf(t)?.let { m["payment"] = it }
        if (meta != null) {
            m["timezone"] = meta.timezone
            m["appType"] = meta.appType
            m["appVersion"] = meta.appVersion
            m["deviceModel"] = meta.deviceModel
            m["screenRes"] = meta.screenRes
            m["device"] = meta.device
            m["ip"] = meta.ip
            m["country"] = meta.country
            m["countryName"] = meta.countryName
            m["city"] = meta.city
        }
        return m
    }

    /** The payment block, or null when this is an ordinary ticket. */
    private fun paymentOf(t: LocalTicket): Map<String, Any?>? {
        if (t.paymentJson.isBlank()) return null
        return try { firestoreSafe(org.json.JSONObject(t.paymentJson)) as? Map<String, Any?> } catch (e: Exception) { null }
    }

    /** JSON in, plain maps and lists out: the SDK takes those, and never a JSONObject. */
    private fun firestoreSafe(v: Any?): Any? = when (v) {
        is org.json.JSONObject -> v.keys().asSequence().associateWith { k -> firestoreSafe(v.opt(k)) }
        is org.json.JSONArray -> (0 until v.length()).map { i -> firestoreSafe(v.opt(i)) }
        org.json.JSONObject.NULL -> null
        else -> v
    }

    /** A document back into the app's own type. Missing or unknown fields fall back exactly as the list does. */
    fun toTicket(id: String, m: Map<String, Any?>): LocalTicket = LocalTicket(
        id = id,
        kind = m["kind"] as? String ?: "",
        name = m["name"] as? String ?: "",
        email = m["email"] as? String ?: "",
        text = m["text"] as? String ?: "",
        status = (m["status"] as? String).orEmpty().ifBlank { "open" },
        lastBy = (m["lastBy"] as? String).orEmpty().ifBlank { "user" },
        lastReply = m["reply"] as? String,
        unreadUser = m["unreadUser"] as? Boolean ?: false,
        tsMs = (m["ts"] as? Number)?.toLong() ?: 0L,
        updatedMs = ((m["updatedAt"] ?: m["ts"]) as? Number)?.toLong() ?: 0L,
        localOnly = false,
        paymentJson = (m["payment"] as? Map<*, *>)?.let { block ->
            try { org.json.JSONObject(block as Map<*, *>).toString() } catch (e: Exception) { "" }
        }.orEmpty()
    )

    /** A message in `tickets/{id}/thread`: `{by, text, ts}` (App.jsx:857). */
    fun threadMessage(by: String, text: String, tsMs: Long): Map<String, Any?> =
        mapOf("by" to by, "text" to text, "ts" to tsMs)

    fun threadFrom(m: Map<String, Any?>): ThreadMessage = ThreadMessage(
        by = (m["by"] as? String).orEmpty().ifBlank { "user" },
        text = m["text"] as? String ?: "",
        tsMs = (m["ts"] as? Number)?.toLong() ?: 0L,
        localOnly = false
    )
}
