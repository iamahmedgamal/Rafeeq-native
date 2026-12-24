package eg.rafeeq.app.i18n

/**
 * Shared UI-kit chrome English dictionary (Ahmed, 17 Dec 2026): the labels the kit's own components
 * carry as defaults, so a dialog opened from any screen speaks the interface language. Keyed by the
 * Arabic source string; anything missing stays visibly Arabic.
 */
object UiKitChrome {
    val en: Map<String, String> = mapOf(
        "إلغاء" to "Cancel",
        "تأكيد" to "Confirm",
        "تأكيد الإجراء" to "Confirm the action",
        "جارٍ التنفيذ…" to "Working…",
        "المصادر" to "Sources",
        "إغلاق" to "Close",
        "الرابط ما فتحش على الجهاز ده." to "The link could not open on this device.",
    )

    fun tr(source: String): String = if (Strings.lang == "en") en[source] ?: source else source
}
