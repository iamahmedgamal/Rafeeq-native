package eg.rafeeq.app.weather

/**
 * English display for weather place/condition names (Instinct, 2026-12-18):
 * the source stores Arabic, and the old chain — governorate table, then
 * dictionary, then «as it arrived» — meant any place outside the table
 * printed Arabic in the English build. That last step is gone: in English
 * a name resolves dictionary -> known English name -> deterministic Latin
 * transliteration, never Arabic. Arabic mode is untouched.
 */
object WeatherLatin {

    /** Known English names: the 27 governorates plus the cities a weather
     *  resolver actually returns. Keys are matched after [normalize]. */
    private val known: Map<String, String> = mapOf(
        "القاهرة" to "Cairo", "الجيزة" to "Giza", "الإسكندرية" to "Alexandria",
        "القليوبية" to "Qalyubia", "المنوفية" to "Monufia", "الغربية" to "Gharbia",
        "الدقهلية" to "Dakahlia", "الشرقية" to "Sharqia", "البحيرة" to "Beheira",
        "كفر الشيخ" to "Kafr El Sheikh", "دمياط" to "Damietta",
        "بورسعيد" to "Port Said", "الإسماعيلية" to "Ismailia", "السويس" to "Suez",
        "شمال سيناء" to "North Sinai", "جنوب سيناء" to "South Sinai",
        "البحر الأحمر" to "Red Sea", "مطروح" to "Matrouh",
        "الوادي الجديد" to "New Valley", "الفيوم" to "Fayoum",
        "بني سويف" to "Beni Suef", "المنيا" to "Minya", "أسيوط" to "Assiut",
        "سوهاج" to "Sohag", "قنا" to "Qena", "الأقصر" to "Luxor",
        "أسوان" to "Aswan",
        "بنها" to "Banha", "طنطا" to "Tanta", "المنصورة" to "Mansoura",
        "الزقازيق" to "Zagazig", "دمنهور" to "Damanhour",
        "شبين الكوم" to "Shebin El Kom", "المحلة الكبرى" to "Mahalla",
        "العريش" to "Arish", "الطور" to "El Tor",
        "شرم الشيخ" to "Sharm El Sheikh", "الغردقة" to "Hurghada",
        "حلوان" to "Helwan", "عين حلوان" to "Ain Helwan",
        "مدينة نصر" to "Nasr City", "مصر الجديدة" to "Heliopolis",
        "المعادي" to "Maadi", "شبرا الخيمة" to "Shubra El Kheima",
        "العاشر من رمضان" to "10th of Ramadan",
        "السادس من أكتوبر" to "6th of October",
        "العاصمة الإدارية" to "New Administrative Capital",
        "العلمين" to "El Alamein", "مرسى مطروح" to "Marsa Matrouh",
        "دهب" to "Dahab", "نويبع" to "Nuweiba", "طابا" to "Taba",
        "سفاجا" to "Safaga", "إدفو" to "Edfu", "كوم أمبو" to "Kom Ombo",
        "العبور" to "Obour", "الشيخ زايد" to "Sheikh Zayed",
        "التجمع الخامس" to "Fifth Settlement", "الزمالك" to "Zamalek",
        "الدقي" to "Dokki", "المهندسين" to "Mohandessin",
        "العجوزة" to "Agouza", "عين شمس" to "Ain Shams",
        "إمبابة" to "Imbaba", "الهرم" to "Haram", "فيصل" to "Faisal",
        "موقعك الحالي" to "Your current location", "مصر" to "Egypt",
    ).mapKeys { normalize(it.key) }

    /** WMO condition labels, mirroring Weather.wmoToArabic one to one. */
    private val conditions: Map<String, String> = mapOf(
        "سماء صافية" to "Clear", "غائم جزئياً" to "Partly cloudy",
        "شبورة / ضباب" to "Fog", "أمطار خفيفة" to "Light rain",
        "ثلج" to "Snow", "زخات مطر" to "Rain showers",
        "زخات ثلج" to "Snow showers", "عواصف رعدية" to "Thunderstorms",
        "تقلبات جوية" to "Changeable weather",
    ).mapKeys { normalize(it.key) }

    private fun normalize(s: String): String = s.trim()
        .replace(Regex("[ً-ٰٟ]"), "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ة', 'ه').replace('ى', 'ي')
        .replace(Regex("\\s+"), " ")

    /**
     * Display [arabic] for the weather strip. In Arabic it is returned
     * unchanged. In English: [dictionary] first (the chrome dictionary
     * stays authoritative), then the known-name/condition tables, then
     * [transliterate] — so no Arabic can reach the English strip.
     */
    fun display(arabic: String, english: Boolean, dictionary: (String) -> String = { it }): String {
        if (!english) return arabic
        // Already English: the label can arrive translated (the condition is a dictionary key, so in the English
        // build it is «Clear» before it reaches here). Transliterating Latin inserted a vowel after the leading
        // consonant and «Clear» printed as «Calear» on the English home strip (19 Dec screenshot). Nothing to do
        // to a string that carries no Arabic.
        if (arabic.none { it.code in 0x0600..0x06FF }) return arabic
        val fromDict = dictionary(arabic)
        // A dictionary value that still carries Arabic is not an English
        // display string; fall through to the tables/transliteration.
        if (fromDict != arabic && fromDict.none { it.code in 0x0600..0x06FF }) return fromDict
        val key = normalize(arabic.removePrefix("محافظة ").trim())
        known[key]?.let { return it }
        conditions[key]?.let { return it }
        return transliterate(arabic)
    }

    private val letters = mapOf(
        'ا' to "a", 'ب' to "b", 'ت' to "t", 'ث' to "th", 'ج' to "g",
        'ح' to "h", 'خ' to "kh", 'د' to "d", 'ذ' to "z", 'ر' to "r",
        'ز' to "z", 'س' to "s", 'ش' to "sh", 'ص' to "s", 'ض' to "d",
        'ط' to "t", 'ظ' to "z", 'ع' to "'", 'غ' to "gh", 'ف' to "f",
        'ق' to "q", 'ك' to "k", 'ل' to "l", 'م' to "m", 'ن' to "n",
        'ه' to "h", 'و' to "w", 'ي' to "y", 'ة' to "a", 'ى' to "a",
        'ؤ' to "w", 'ئ' to "y", 'ء' to "'", 'أ' to "a", 'إ' to "i",
        'آ' to "a", 'ٱ' to "a", 'پ' to "p", 'ڤ' to "v", 'چ' to "ch", 'گ' to "g",
        '٠' to "0", '١' to "1", '٢' to "2", '٣' to "3", '٤' to "4",
        '٥' to "5", '٦' to "6", '٧' to "7", '٨' to "8", '٩' to "9",
    )

    /**
     * Deterministic letter-by-letter Latin fallback for a name nobody has
     * tabled yet. Not a pronunciation claim — a guarantee that the English
     * strip shows Latin, recognisably derived from the Arabic, instead of
     * leaking the Arabic itself. A word with no vowel letter gets one
     * after its first consonant so it stays readable («كفر» -> Kafr is
     * already fine; «بطيخ» -> Btykh would not be).
     */
    fun transliterate(arabic: String): String =
        arabic.split(Regex("[\\s·/]+")).filter { it.isNotBlank() }.joinToString(" ") { word ->
            val clean = word.replace(Regex("[ً-ٰٟ]"), "")
            val body = if (clean.startsWith("ال") && clean.length > 3) clean.drop(2) else clean
            var out = buildString {
                for ((i, ch) in body.withIndex()) {
                    // ي between consonants is the vowel i («بطيخ» -> Batikh),
                    // before a vowel letter it stays the consonant y («قرية»).
                    val next = body.getOrNull(i + 1)
                    append(
                        if (ch == 'ي' && i > 0 && next != null && next !in "اةى") "i"
                        else letters[ch] ?: if (ch.code < 128) ch.toString() else ""
                    )
                }
            }.trim('\'')
            // Arabic script omits short vowels, so a word opening on two
            // consonants gets the missing a («بطيخ» -> Batikh, «قرية» ->
            // Qarya); a digraph (sh/kh/gh/th) counts as one consonant.
            val first = if (out.length > 1 && out[1] == 'h') 2 else 1
            if (out.length > first && out[first] !in "aeiou") {
                out = out.substring(0, first) + "a" + out.substring(first)
            }
            out.replaceFirstChar { it.uppercase() }
        }.ifBlank { "Your location" }
}
