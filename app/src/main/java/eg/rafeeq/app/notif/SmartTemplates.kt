package eg.rafeeq.app.notif

/** A schedulable advice template (utils/notificationPrefs.js DEFAULT_SMART_TEMPLATES, HEALTH_FEATURES off). */
data class SmartTemplate(
    val id: String, val cat: String, val weekday: Int, val hour: Int, val minute: Int, val enabled: Boolean,
    val title: String, val body: String, val targetTab: String,
)

object SmartTemplates {
    val DEFAULT = listOf(
    SmartTemplate("adhkar_morning", "smartAdhkar", 0, 7, 30, true, "🌅 أذكار الصباح — نور وبركة ليومك", "ابدأ يومك بذكر الله وطمأنينة القلب (اضغط لفتح أذكار الصباح مباشرة).", "worship"),
    SmartTemplate("adhkar_evening", "smartAdhkar", 0, 16, 30, true, "🌇 أذكار المساء — حصنك في مسائك", "ختام النهار بذكر الله راحة وسكينة (اضغط لفتح أذكار المساء).", "worship"),
    SmartTemplate("adhkar_sleep", "smartAdhkar", 0, 22, 30, false, "🌙 أذكار قبل النوم والملك", "اختم يومك بأذكار النوم والوضوء قبل المنام.", "worship"),
    SmartTemplate("fasting_mon", "smartFasting", 1, 20, 30, true, "🌿 تذكير بصيام غدٍ الاثنين", "غداً الاثنين يوم تُعرض فيه الأعمال على الله، هنيئاً للصائمين.", "worship"),
    SmartTemplate("fasting_thu", "smartFasting", 4, 20, 30, true, "🌿 تذكير بصيام غدٍ الخميس", "غداً الخميس سنة نبوية مباركة في الصيام، نذكّرك بنيّة الصيام والسحور.", "worship"),
    SmartTemplate("friday_kahf", "smartAdhkar", 6, 9, 30, true, "📖 جمعة مباركة — نور سورة الكهف", "من قرأ سورة الكهف يوم الجمعة أضاء له من النور ما بين الجمعتين (اضغط لفتح ص 293).", "worship"),
    SmartTemplate("friday_salawat", "smartGeneral", 6, 15, 30, true, "✨ ساعة استجابة يوم الجمعة", "أكثروا من الصلاة على النبي ﷺ والدعاء في آخر ساعة من عصر الجمعة.", "worship"),
    SmartTemplate("services_tip", "smartServices", 0, 18, 0, true, "📋 خدماتك وفواتيرك بدون طوابير", "راجع خطوات وأوراق المصالح الحكومية أو احسب فاتورة الكهرباء والمياه من رفيق.", "services"),
    )
}
