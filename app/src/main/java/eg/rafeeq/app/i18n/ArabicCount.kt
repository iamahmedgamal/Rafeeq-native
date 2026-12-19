package eg.rafeeq.app.i18n

/**
 * The counted noun in Arabic, in one place.
 *
 * Arabic does not put a number beside a frozen noun: 1 takes the singular, 2 the dual, 3-10 the plural, and 11+
 * the singular again in the accusative («١٠ محطات» but «٢٢ قطارًا»). The app printed one form per noun and got
 * both cases wrong on screen — «١٠ محطة» and «٢٢ قطار في الجدول» (main, 19 Dec). Every counter that puts a
 * number next to a noun asks here, and the returned word goes through the caller's dictionary for English.
 *
 * Where the accusative is written without tanween in running UI text (محطة, دقيقة, رحلة) the last form is the
 * plain singular: «١١ محطة» reads right, «١١ محطةً» looks like a typo.
 */
object ArabicCount {

    fun of(n: Int, one: String, two: String, few: String, many: String): String = when {
        n == 1 -> one
        n == 2 -> two
        n in 3..10 -> few
        else -> many
    }

    /**
     * English has two forms, not four, and it says them here rather than through the dictionary: the caller asks for
     * the counted noun and then translates it, and the Arabic 11+ form is the SINGULAR («39 محطة»), which the
     * dictionary answers with «station» — the English station sheet read «39 station» (19 Dec screenshot). A word
     * that is already English comes back from the dictionary unchanged, so callers need no special case.
     */
    private fun en(n: Int, one: String, many: String): String = if (n == 1) one else many

    fun stations(n: Int): String = if (Strings.lang == "en") en(n, "station", "stations") else of(n, "محطة", "محطتين", "محطات", "محطة")
    fun trips(n: Int): String = if (Strings.lang == "en") en(n, "trip", "trips") else of(n, "رحلة", "رحلتين", "رحلات", "رحلة")
    fun trains(n: Int): String = if (Strings.lang == "en") en(n, "train", "trains") else of(n, "قطار", "قطارين", "قطارات", "قطارًا")
    fun minutes(n: Int): String = if (Strings.lang == "en") en(n, "minute", "minutes") else of(n, "دقيقة", "دقيقتين", "دقائق", "دقيقة")
    fun seats(n: Int): String = if (Strings.lang == "en") en(n, "seat", "seats") else of(n, "مقعد", "مقعدين", "مقاعد", "مقعدًا")
    fun results(n: Int): String = if (Strings.lang == "en") en(n, "result", "results") else of(n, "نتيجة", "نتيجتين", "نتائج", "نتيجة")
    fun stops(n: Int): String = if (Strings.lang == "en") en(n, "stop", "stops") else of(n, "موقف", "موقفين", "مواقف", "موقفًا")
}
