package eg.rafeeq.app.i18n

/**
 * The Fajr alarm's own words, so the screen that has to be readable at 4am is not borrowing another screen's
 * dictionary. Same shape as every other `*Chrome`: Arabic key, English value, and [tr] falls back to the Arabic
 * rather than showing a blank when the language is English and the key is missing.
 */
object DawnChrome {

    private val en = mapOf(
        "الفجر" to "Fajr",
        "منبه الفجر" to "Fajr alarm",
        "شغّال" to "On",
        "متوقف" to "Off",
        "المنبه هيرن قريب من الفجر مش في وقته بالظبط. اسمح بالتنبيهات الدقيقة." to
            "The alarm will ring close to Fajr, not on it. Allow exact alarms.",
        "صوّر المكان" to "Photograph the place",
        "قرّب الموبايل من حاجة باينة" to "Bring the phone closer to something clear",
        "ده مش المكان المسجّل" to "This is not the registered place",
        "أول صباح: الصورة دي هتبقى مرجع المكان" to "First morning: this photo becomes the place's reference",
        "قفل المنبه من غير صورة" to "Stop the alarm without a photo",
        "اضغط وافضل ضاغط" to "Press and hold",
        "صباح الخير" to "Good morning",
        "اتقفل من غير صورة — اتسجّل" to "Stopped without a photo — recorded",
        "المنبه شغال لحد ما الصورة تتطابق" to "The alarm keeps ringing until the photo matches",
    )

    fun tr(ar: String, values: Map<String, Any?> = emptyMap()): String {
        var out = if (Strings.lang == "en") en[ar] ?: ar else ar
        for ((k, v) in values) out = out.replace("{$k}", v?.toString() ?: "")
        return out
    }
}
