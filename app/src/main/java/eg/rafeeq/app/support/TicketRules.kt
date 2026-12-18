package eg.rafeeq.app.support

import eg.rafeeq.app.i18n.HomeProfileChrome

/**
 * The server-free half of the support portal: legacy `utils/tickets.js` ported as it stands, plus the
 * validation and the field vocabulary the new-ticket form uses (App.jsx:837-852, :886).
 *
 * Nothing here talks to Firestore. The list, the thread and the write are the other half and need a backend;
 * these rules are what the UI can enforce and show without one, so they stay true whichever way the backend goes.
 */
enum class TicketTone { GOLD, EMERALD, NEUTRAL }

data class TicketStatusMeta(val key: String, val label: String, val tone: TicketTone)

object TicketRules {

    /** utils/tickets.js:1-5, byte for byte. */
    val STATUS: Map<String, TicketStatusMeta> = linkedMapOf(
        "open" to TicketStatusMeta("open", "قيد المراجعة", TicketTone.GOLD),
        "answered" to TicketStatusMeta("answered", "تم الرد", TicketTone.EMERALD),
        "closed" to TicketStatusMeta("closed", "مقفولة", TicketTone.NEUTRAL)
    )

    /** App.jsx:886. The select's own options, in its order. */
    val KINDS: List<String> = listOf("اقتراح خدمة", "مشكلة في التطبيق", "معلومة غلط", "استفسار", "أخرى")

    /** App.jsx:839, the one line the form shows when a field is missing or the email has no @. */
    const val FORM_ERROR = "اكتب الاسم والإيميل والرسالة عشان نقدر نرد عليك"

    /** App.jsx:837 - `f.kind` starts here, not on an empty value. */
    const val DEFAULT_KIND = "اقتراح خدمة"

    /** utils/tickets.js:11-13. An unknown or missing status reads as open, as legacy does. */
    fun statusMeta(status: String?): TicketStatusMeta = STATUS[status] ?: STATUS.getValue("open")

    /** App.jsx:873, legacy's own sentence when a closed ticket is opened. */
    const val CLOSED_NOTE = "تم إغلاق هذه التذكرة مع حفظ سجل المحادثة بالكامل."

    /** App.jsx:771, legacy's own confirmation when a ticket really was sent. */
    const val SENT_NOTE = "تم الإرسال، شكراً ليك. هتلاقي الرد في قسم تواصل معانا."

    /** The same confirmation for a build with no server behind it. Written to disappear when sending works. */
    const val LOCAL_NOTE = "اتحفظت على جهازك. الإرسال لفريق رفيق مش متوصل من النسخة دي لسه."

    /** App.jsx:841, legacy's own line when a signed-out person tries to open a ticket. */
    const val SIGNED_OUT = "سجّل دخولك بحساب Google الأول عشان تقدر تواصل مع فريق رفيق."

    /** utils/tickets.js:7-10. A closed ticket keeps its history but takes no reply. */
    fun canReply(status: String?): Boolean = status != "closed"

    /**
     * App.jsx:839. Legacy's rule is the whole validation: a name, an address with an @ in it, and a message.
     * Returns null when the form may be sent, otherwise the error line to show.
     */
    fun validate(name: String, email: String, text: String): String? =
        if (name.isBlank() || !email.contains("@") || text.isBlank()) FORM_ERROR else null

    /** App.jsx:850 sends `email.trim().toLowerCase()`, so two tickets from one address sort together. */
    fun normaliseEmail(email: String): String = email.trim().lowercase()

    /**
     * utils/tickets.js:15-22. The key that makes the read receipt fire once per owner/ticket/reply version:
     * null unless the ticket belongs to this owner and still has an unread reply waiting for them.
     *
     * `stamp` is the ticket's `updatedAt` (falling back to `ts`) already reduced to the string legacy puts in
     * the array: a Firestore timestamp becomes "seconds,nanoseconds", anything else its own string form.
     */
    fun receiptKey(
        ownerUid: String?,
        ticketId: String?,
        ticketUid: String?,
        unreadUser: Boolean,
        stamp: String?,
        revision: Int = 0
    ): String? {
        if (ownerUid.isNullOrBlank() || ticketId.isNullOrBlank()) return null
        if (ticketUid != ownerUid || !unreadUser) return null
        val version = stamp ?: ""
        return "[\"${escape(ownerUid)}\",\"${escape(ticketId)}\",\"${escape(version)}\",$revision]"
    }

    /** The ticket's heading: a report names its service, anything else its kind (App.jsx:863). */
    fun heading(serviceId: String?, serviceName: String?, kind: String?): String =
        if (serviceId != null && serviceId != "suggestion" && !serviceName.isNullOrBlank()) HomeProfileChrome.tr("بلاغ: {name}", mapOf("name" to serviceName))
        else kind?.takeIf { it.isNotBlank() } ?: "رسالة"

    private fun escape(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t")
}
