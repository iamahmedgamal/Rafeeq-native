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
        "اسمح" to "Allow",
        "المنبه هيرن قريب من الفجر مش في وقته بالظبط. اسمح بالتنبيهات الدقيقة." to
            "The alarm will ring close to Fajr, not on it. Allow exact alarms.",
        // The card's one line. It said «المنبه شغال لحد ما الصورة تتطابق» while the check was a stored reference
        // photo; the ladder replaced that (Ahmed, 28 Dec 2026), so the line says what actually happens now.
        "المنبه مايقفش غير لما تصوّر سجادة الصلاة أو الحوض" to
            "The alarm does not stop until you photograph the prayer rug or the washbasin",
        "صوّر سجادة الصلاة أو الحوض" to "Photograph the prayer rug or the washbasin",
        "صوّر" to "Take the photo",
        "ولّع النور" to "Turn a light on",
        "قرّب الموبايل من السجادة أو الحوض" to "Bring the phone closer to the rug or the washbasin",
        "محاولة {used} من {total}" to "Attempt {used} of {total}",
        "خمس محاولات خلصت — حل المسألة" to "Five attempts used — solve the sum",
        "صح — كمان {n}" to "Correct — {n} more",
        "غلط — فاضل {n}" to "Wrong — {n} left",
        "فاضل {m}:{s} · {w} غلط مسموح" to "{m}:{s} left · {w} mistakes allowed",
        "مسح" to "Clear",
        "تأكيد" to "Enter",
        "الفلاش شغال" to "Flash on",
        "الفلاش مقفول" to "Flash off",
        "الكاميرا مش متاحة — المنبه لسه رنّان" to "The camera is not available — the alarm is still ringing",
        "صباح الخير" to "Good morning",
        "مش متحقق" to "Not verified",
    )

    fun tr(ar: String, values: Map<String, Any?> = emptyMap()): String {
        var out = if (Strings.lang == "en") en[ar] ?: ar else ar
        for ((k, v) in values) out = out.replace("{$k}", v?.toString() ?: "")
        return out
    }
}
