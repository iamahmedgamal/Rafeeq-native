package eg.rafeeq.app.notif

/** A schedulable advice template (utils/notificationPrefs.js DEFAULT_SMART_TEMPLATES, HEALTH_FEATURES off). */
data class SmartTemplate(
    val id: String, val cat: String, val weekday: Int, val hour: Int, val minute: Int, val enabled: Boolean,
    val title: String, val body: String, val targetTab: String,
)

object SmartTemplates {
    // ISO weekdays, the one numbering the app uses (main, 25 Dec): 1 = Monday ... 7 = Sunday, 0 = every day.
    // fasting_mon is 7 (Sunday evening, for Monday's fast) and fasting_thu is 3 (Wednesday evening, for Thursday's).
    val DEFAULT = listOf(
    SmartTemplate("adhkar_morning", "smartAdhkar", 0, 7, 30, true, "أذكار الصباح", "ابدأ يومك بذكر الله.", "worship"),
    SmartTemplate("adhkar_evening", "smartAdhkar", 0, 16, 30, true, "أذكار المساء", "اختم نهارك بذكر الله.", "worship"),
    SmartTemplate("adhkar_sleep", "smartAdhkar", 0, 22, 30, false, "أذكار قبل النوم", "اقرأ أذكار النوم، وتوضأ قبل ما تنام.", "worship"),
    // Sent the evening before (Sunday 20:30), not on Monday: at Monday evening «غدًا» would mean Tuesday.
    SmartTemplate("fasting_mon", "smartFasting", 7, 20, 30, true, "تذكير بصيام غدًا الاثنين", "غدًا الاثنين يوم تُعرض فيه الأعمال على الله.", "worship"),
    // Wednesday 20:30, the evening before Thursday, for the same reason.
    SmartTemplate("fasting_thu", "smartFasting", 3, 20, 30, true, "تذكير بصيام غدًا الخميس", "جهّز نية الصيام والسحور.", "worship"),
    SmartTemplate("friday_kahf", "smartAdhkar", 5, 9, 30, true, "جمعة مباركة · سورة الكهف", "من قرأ سورة الكهف يوم الجمعة أضاء له من النور ما بين الجمعتين.", "worship"),
    SmartTemplate("friday_salawat", "smartGeneral", 5, 15, 30, true, "الصلاة على النبي ﷺ يوم الجمعة", "أكثِر من الصلاة على النبي ﷺ والدعاء.", "worship"),
    SmartTemplate("services_tip", "smartServices", 0, 18, 0, true, "ورقك وفواتيرك", "لو عندك مشوار مصلحة حكومية، راجع أوراقه وخطواته من رفيق.", "services"),
    )
}
