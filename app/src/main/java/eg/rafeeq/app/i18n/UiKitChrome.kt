package eg.rafeeq.app.i18n

/**
 * App-wide kit chrome: the confirm modal, the offline notice and the "not built yet" placeholders (Muse, 17 Dec
 * 2026 — the English build must carry no Arabic interface text). Keyed by the Arabic source string, the same shape
 * as the other chrome objects; an untranslated string stays visibly Arabic and fails the coverage test.
 */
object UiKitChrome {
    val en: Map<String, String> = mapOf(
        "تأكيد" to "Confirm",
        "تأكيد الإجراء" to "Confirm the action",
    )
    fun tr(ar: String): String = en[ar] ?: ar
}
