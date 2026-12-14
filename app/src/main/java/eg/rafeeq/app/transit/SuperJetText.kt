package eg.rafeeq.app.transit

val ROUTE_AR = mapOf("Alexandria" to "الإسكندرية", "Sohag" to "سوهاج", "Minya" to "المنيا", "Port Said" to "بورسعيد", "Asyut" to "أسيوط", "Hurghada" to "الغردقة", "Sharm El-Sheikh" to "شرم الشيخ")
fun egp(lo: Any?, hi: Any?) = if (T.str(lo) == T.str(hi)) "${T.str(lo)} ج.م" else "${T.str(lo)} إلى ${T.str(hi)} ج.م"

/** Pure text of the per-line SuperJet note (legacy SUPERJET_APP_NOTES rendering). Null when no note exists for this line. */
fun superJetNoteText(n: JMap?, meta: JMap): String? {
    n ?: return null
    val d = DateFormat::dmy
    val travel = d(T.strOr(meta["travelDate"]))
    return when (n["k"]) {
        "quote" -> "في موقع الحجز الرسمي يوم $travel: ${egp(n["lo"], n["hi"])} لراكب واحد (${T.str(n["rides"])} رحلة في النتيجة). عينة يوم واحد، مش سعر ثابت ولا تأكيد إن فيه مقاعد."
        "multi" -> {
            val parts = T.jrows(n["parts"]).joinToString(" · ") { p ->
                val to = T.str(p.getOrNull(0)); when (p.getOrNull(1)) { "quote" -> "$to: ${T.str(p.getOrNull(2))} ج.م لراكب واحد، قيام ${T.str(p.getOrNull(3))}"; "catalog" -> "$to: مش مسجلة كمدينة في الموقع"; else -> "$to: نتيجة فاضية" } }
            "بحث موقع الحجز الرسمي ليوم $travel لكل وجهة لوحدها من نقطة القيام المعروفة: $parts. النتيجة الفاضية مش دليل إن الخط موقوف، والسعر عينة يوم واحد."
        }
        "empty" -> "بحث موقع الحجز الرسمي ليوم $travel رجّع نتيجة فاضية للخط ده. ده مش دليل إن الخط موقوف، راجع الموقع لتاريخ رحلتك."
        else -> "المدينة دي مش مسجلة كمدينة رئيسية في موقع الحجز الرسمي، فمفيش سعر مؤكد من هناك."
    }
}

