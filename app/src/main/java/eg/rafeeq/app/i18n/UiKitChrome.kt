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
        "مفيش نت دلوقتي. الأساسيات شغالة من المحفوظ على موبايلك." to "No internet right now. The basics keep working from what is saved on your phone.",
        "إيه اللي شغال أوفلاين؟" to "What works offline?",
        "شغال دلوقتي" to "Working right now",
        "بيستنى رجوع النت" to "Waiting for the internet",
        "مواقيت الصلاة من آخر جدول محفوظ" to "Prayer times from the last saved table",
        "صفحات المصحف اللي نزّلتها قبل كده" to "The Mushaf pages you downloaded before",
        "الأذكار والمسبحة" to "Dhikr and the counter",
        "المواصلات: مترو وقطارات ومواقف وخطوط" to "Transit: metro, trains, stations and lines",
        "أدلة المصالح الحكومية والرسوم" to "Government service guides and fees",
        "حاسبة الفواتير" to "Bills calculator",
        "أسعار العملات والدهب الحية" to "Live currency and gold prices",
        "تحديث المواقيت والطقس والبيانات الجديدة" to "Prayer times, weather and new data updates",
        "بياناتك على الموبايل: مصروفاتك والخزنة" to "Your data on the phone: expenses and the vault",
        "جاري التحميل..." to "Loading...",
        "قسم لسه ما اتبنيش" to "A section that has not been built yet",
        "قيد البناء" to "Being built",
        "هذه الشاشة لم تُبنَ بعد" to "This screen has not been built yet"
    )
    fun tr(ar: String): String = en[ar] ?: ar
}
