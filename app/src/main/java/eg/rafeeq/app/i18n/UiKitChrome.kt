package eg.rafeeq.app.i18n

/**
 * The confirm modal's two defaults (Muse, 17 Dec 2026 — the English build must carry no Arabic interface text).
 * The rest of the kit was already translated on main; this object holds only what was still missing, so it does not
 * duplicate an entry that exists elsewhere.
 */
object UiKitChrome {
    val en: Map<String, String> = mapOf(
        "تأكيد" to "Confirm",
        "تأكيد الإجراء" to "Confirm the action",
    )
    fun tr(ar: String): String = en[ar] ?: ar
}
