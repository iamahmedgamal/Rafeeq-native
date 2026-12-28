package eg.rafeeq.app.suggestions

import java.util.Locale

/**
 * The suggestion queue's rules, ported from the live web implementation
 * (`iamahmedgamal/Rafeeq`, `src/utils/suggestions.js`, live since 16 Dec 2026).
 *
 * One queue for what people suggest or report about Rafeeq's data: a missing
 * product, a correction to something that exists (a line, a service), a wrong
 * piece of information, and a general idea. The reviewer needs the target to
 * judge a row, so a correction that does not name what it corrects is refused
 * here rather than arriving as a message nobody can act on.
 *
 * Nothing in this file touches Android, Firestore or the network: the same
 * functions decide what the sheet may send, what document id the row lands on,
 * and what the reviewer's list prints. [SuggestionQueueTest] runs the cases in
 * `suggestions_cases.json`, which node produced from the legacy module itself,
 * so the port is proven against the JavaScript rather than against a reading
 * of it.
 *
 * The web module is shared by the app, the API (`server/_suggestions.js`) and
 * the dashboard. The dashboard half (review, reject reasons, the points policy)
 * is server-side and already live; the constants are kept here so a native
 * screen can label a status the same way the dashboard stores it.
 */
object SuggestionQueue {

    // ---- The vocabulary, verbatim from the legacy module ----

    /** key -> the label the person and the reviewer see. Order is the chip order (two lines of two). */
    val TYPES: Map<String, String> = linkedMapOf(
        "product" to "منتج ناقص",
        "edit" to "تعديل على بيانات موجودة",
        "error" to "معلومة غلط",
        "general" to "اقتراح عام",
    )

    val TYPE_KEYS: List<String> = TYPES.keys.toList()

    val TARGET_KINDS: List<String> = listOf("product", "route", "service", "school", "app")

    val TARGET_KIND_LABELS: Map<String, String> = mapOf(
        "product" to "منتج",
        "route" to "خط مواصلات",
        "service" to "خدمة",
        "school" to "مدرسة",
        "app" to "التطبيق",
    )

    val STATUSES: Map<String, String> = mapOf(
        "pending" to "مستني المراجعة",
        "accepted" to "مقبول",
        "rejected" to "مرفوض",
        "discarded" to "مشطوب",
    )

    val REJECT_REASONS: Map<String, String> = mapOf(
        "duplicate" to "مكرر",
        "no_source" to "مفيش مصدر",
        "wrong" to "غير صحيح",
        "out_of_scope" to "خارج نطاق رفيق",
        "other" to "سبب تاني",
    )

    object Limits {
        const val TEXT_MIN = 5
        const val TEXT_MAX = 1000
        const val NAME_MAX = 80
        const val TARGET_ID_MAX = 120
        const val TARGET_LABEL_MAX = 120
        const val SOURCE_MIN = 10
        const val SOURCE_MAX = 300
        const val NOTE_MAX = 300
        const val PAYLOAD_VALUE_MAX = 120
    }

    /** What one accepted suggestion is worth when settings/app does not name a value (the reviewer sees it first). */
    const val DEFAULT_POINTS = 20
    const val MAX_POINTS = 100

    // ---- The subject and the document id ----

    /**
     * JavaScript's `\s`, exactly: the legacy collapse treats a non-breaking space as whitespace and Java's
     * `\s` does not, so a copied Arabic sentence would otherwise keep a gap the legacy had closed.
     */
    private val JS_WHITESPACE = Regex(
        "[\\t\\n\\u000B\\u000C\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+",
    )

    /** The one normalisation every written word gets: runs of whitespace become one space, then trim. */
    fun collapse(text: String?): String = (text ?: "").replace(JS_WHITESPACE, " ").trim()

    /**
     * FNV-1a, 32 bits, as six base36 characters. Short, stable and synchronous: the same suggestion sent twice
     * on the same day has to land on the same document, so the hash cannot wait on a message digest.
     */
    fun shortHash(text: String?): String {
        var hash = 0x811c9dc5.toInt()
        val value = text ?: ""
        for (i in value.indices) {
            hash = hash xor value[i].code
            hash *= 0x01000193
        }
        val unsigned = hash.toLong() and 0xFFFFFFFFL
        return java.lang.Long.toString(unsigned, 36).padStart(6, '0').takeLast(6)
    }

    /** The UTC day, the same unit the tickets collection uses for its one-report-a-day id. */
    fun day(nowMs: Long): Long = nowMs / 86_400_000L

    /** A path segment: only the characters a Firestore id may carry, capped. */
    private fun segment(value: String?, max: Int): String =
        (value ?: "").replace(Regex("[^A-Za-z0-9_-]"), "").take(max)

    /**
     * The subject of a suggestion, normalised: the barcode when there is one, then the product name, then the row
     * the suggestion is about. The words a person typed are not part of it — a retry with one word changed is the
     * same request, and the reviewer should not get two rows for it.
     *
     * `payload` is the row's own bounded map, so a barcode typed in either field groups the same way.
     */
    fun subject(target: Target, payload: Map<String, String>? = null): String {
        val code = (payload?.get("gtin") ?: "").filter(Char::isDigit)
        if (code.isNotEmpty()) return "g" + code
        // Locale.ROOT, not the device locale: JavaScript's toLowerCase does not depend on where the phone is,
        // and a Turkish device would otherwise fold "I" to a dotless letter and split one subject into two.
        val name = (payload?.get("name") ?: "").lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}]+"), "")
        if (name.isNotEmpty()) return "n" + name.take(40)
        val id = target.id.trim()
        if (id.isNotEmpty()) return "t" + segment(id, 40)
        return ""
    }

    /**
     * The document id for one suggestion: who sent it, what it is about, on one UTC day. Nothing that changes
     * between two attempts goes in — a double tap, a retry, or the same product suggested twice in a day lands on
     * the row already there. Only a suggestion with no subject at all (a general idea about the app) falls back to
     * its words, because otherwise every general idea that day would collide with the first one.
     */
    fun docId(
        uid: String?,
        type: String?,
        target: Target = Target(),
        payload: Map<String, String>? = null,
        text: String? = "",
        nowMs: Long,
    ): String {
        val parts = listOf(
            segment(uid, 40),
            day(nowMs).toString(),
            segment(type, 12),
            segment(target.kind, 10),
            subject(target, payload).ifEmpty { shortHash(text) },
        ).filter { it.isNotEmpty() }
        return parts.joinToString("_").take(128)
    }

    // A support report may refer to a record the user cannot open. The
    // manual_ prefix means a human review reference, not a canonical record ID.
    fun manualTarget(kind: String, label: String): Target {
        val clean = collapse(label).take(Limits.TARGET_LABEL_MAX)
        val key = kind.takeIf { it in TARGET_KINDS } ?: "app"
        return Target(key, if (clean.length >= 2) "manual_" + shortHash("$key|" + clean.lowercase(Locale.ROOT)) else "", clean)
    }

    fun correctionText(description: String, evidence: String): String =
        collapse(description) + collapse(evidence).takeIf { it.isNotEmpty() }?.let { " — مصدر أو تفاصيل التحقق: $it" }.orEmpty()

    // ---- What the app may send ----

    /** The subject of a suggestion: what it is about, and the reference a reviewer can open. */
    data class Target(val kind: String = "", val id: String = "", val label: String = "")

    /**
     * One draft as the sheet holds it. `payload` is a bounded string map, which is why the legacy check for a
     * payload that is not an object has no branch here: a Map cannot be an array.
     */
    data class Draft(
        val type: String,
        val text: String,
        val target: Target = Target(),
        val name: String = "",
        val payload: Map<String, String>? = null,
    )

    /**
     * The draft's own problem line, or null when it may be sent. The same bounds firestore.rules enforces, so a
     * client that skipped this function still cannot widen the document, and the person hears the problem here
     * instead of after a round trip.
     */
    /** Stable lookup key for the length message; the caller passes the limit as {max}. */
    const val TOO_LONG = "الاقتراح أطول من {max} حرف"

    fun problem(draft: Draft): String? {
        if (TYPES[draft.type] == null) return "اختار نوع الاقتراح الأول"
        val text = collapse(draft.text)
        if (text.length < Limits.TEXT_MIN) return "اكتب الاقتراح في سطر واضح"
        // A template, not an interpolated sentence (28 Dec): the composed string was the lookup key, so the length
        // message could never be translated. The screen fills {max}; the Arabic a person reads is unchanged.
        if (text.length > Limits.TEXT_MAX) return TOO_LONG
        if (draft.target.kind !in TARGET_KINDS) return "حدّد الاقتراح عن إيه"
        val id = draft.target.id.trim()
        if ((draft.type == "edit" || draft.type == "error") && id.isEmpty()) {
            return "اختار الحاجة اللي عايز تعدّلها"
        }
        if (id.length > Limits.TARGET_ID_MAX) return "مرجع الحاجة اللي بتتكلم عنها طويل"
        if (draft.target.label.length > Limits.TARGET_LABEL_MAX) return "اسم الحاجة اللي بتتكلم عنها طويل"
        if (draft.name.length > Limits.NAME_MAX) return "الاسم أطول من الحد"
        val payload = draft.payload
        if (payload != null && payload.values.any { it.length > Limits.PAYLOAD_VALUE_MAX }) {
            return "فيه قيمة في الاقتراح طويلة عن الحد"
        }
        return null
    }

    /**
     * The draft the sheet actually sends (legacy `submit()`). A product suggestion is about the product even when
     * it was started from the general card: the target carries the barcode and the name the person typed, so the
     * row groups with every other request for the same product instead of arriving as a nameless idea about the
     * app. Every other kind keeps the target the screen gave it and carries no payload.
     */
    fun draft(
        type: String,
        text: String,
        target: Target = Target(),
        productName: String = "",
        gtin: String = "",
    ): Draft {
        if (type != "product") return Draft(type, text, target, payload = null)
        val payload = linkedMapOf<String, String>()
        productName.trim().takeIf { it.isNotEmpty() }?.let { payload["name"] = it.take(Limits.PAYLOAD_VALUE_MAX) }
        gtin.trim().takeIf { it.isNotEmpty() }?.let { payload["gtin"] = it.take(14) }
        return Draft(
            type = type,
            text = text,
            target = Target("product", gtin.trim(), productName.trim()),
            payload = payload.ifEmpty { null },
        )
    }

    // ---- What a row prints ----

    /** «اتبلّغ عنه ٧ مرات» — a count of one reads as a statement, not a tally. */
    fun barcodeReportCountLabel(count: Int): String = when {
        count <= 0 -> ""
        count == 1 -> "بلاغ واحد"
        count == 2 -> "بلاغين"
        else -> "$count بلاغات"
    }

    /** The reviewer's line for a row: the type, then what it is about. */
    fun heading(type: String?, target: Target? = null): String {
        val label = TYPES[type] ?: "اقتراح"
        val subject = target?.label?.trim().orEmpty()
        return if (subject.isNotEmpty()) "$label · $subject" else label
    }

    /** A stored status in words; an unknown one reads as waiting, never as a decision. */
    fun statusLabel(status: String?): String = STATUSES[status] ?: STATUSES.getValue("pending")
}
