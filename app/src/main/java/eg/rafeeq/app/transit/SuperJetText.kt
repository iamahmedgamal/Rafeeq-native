package eg.rafeeq.app.transit

import eg.rafeeq.app.i18n.TransitServicesChrome

val ROUTE_AR = mapOf("Alexandria" to "الإسكندرية", "Sohag" to "سوهاج", "Minya" to "المنيا", "Port Said" to "بورسعيد", "Asyut" to "أسيوط", "Hurghada" to "الغردقة", "Sharm El-Sheikh" to "شرم الشيخ")
fun egp(lo: Any?, hi: Any?) = if (T.str(lo) == T.str(hi)) T.str(lo) + " " + TransitServicesChrome.tr("ج.م") else T.str(lo) + " " + TransitServicesChrome.tr("إلى") + " " + T.str(hi) + " " + TransitServicesChrome.tr("ج.م")

/** Pure text of the per-line SuperJet note (legacy SUPERJET_APP_NOTES rendering). Null when no note exists for this line. */
fun superJetNoteText(n: JMap?, meta: JMap): String? {
    n ?: return null
    val d = DateFormat::dmy
    val travel = d(T.strOr(meta["travelDate"]))
    return when (n["k"]) {
        "quote" -> TransitServicesChrome.tr("في موقع الحجز الرسمي يوم {travel}: {price} لراكب واحد ({rides} رحلة في النتيجة). قراءة يوم واحد، مش سعر ثابت ولا تأكيد إن فيه مقاعد.", mapOf("travel" to travel, "price" to egp(n["lo"], n["hi"]), "rides" to T.str(n["rides"])))
        "multi" -> {
            val parts = T.jrows(n["parts"]).joinToString(" · ") { p ->
                val to = T.str(p.getOrNull(0)); when (p.getOrNull(1)) { "quote" -> TransitServicesChrome.tr("{to}: {price} ج.م لراكب واحد، قيام {dep}", mapOf("to" to to, "price" to T.str(p.getOrNull(2)), "dep" to T.str(p.getOrNull(3)))); "catalog" -> TransitServicesChrome.tr("{to}: مش مسجلة كمدينة في الموقع", mapOf("to" to to)); else -> TransitServicesChrome.tr("{to}: نتيجة فاضية", mapOf("to" to to)) } }
            TransitServicesChrome.tr("بحث موقع الحجز الرسمي ليوم {travel} لكل وجهة لوحدها من نقطة القيام المعروفة: {parts}. النتيجة الفاضية مش دليل إن الخط موقوف، والسعر من قراءة يوم واحد.", mapOf("travel" to travel, "parts" to parts))
        }
        "empty" -> TransitServicesChrome.tr("بحث موقع الحجز الرسمي ليوم {travel} رجّع نتيجة فاضية للخط ده. ده مش دليل إن الخط موقوف، راجع الموقع لتاريخ رحلتك.", mapOf("travel" to travel))
        "catalog" -> TransitServicesChrome.tr("المدينة دي مش مسجلة كمدينة رئيسية في موقع الحجز الرسمي، فمفيش سعر مؤكد من هناك.")
        // when used as an expression needs to be exhaustive; an unknown kind prints nothing rather than
        // borrowing another kind's sentence. Ahmed's rule (19 Dec): صفر أحسن من معلومة غلط — a new kind
        // that needs a sentence is added to this `when` explicitly, never given the catalog line by default.
        else -> null
    }
}

