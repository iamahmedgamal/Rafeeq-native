package eg.rafeeq.app.transit

/**
 * Where each station sits on the Cairo metro drawing that ships with the app
 * (drawable-nodpi/cairo_metro_map_hires.png, 2676x4000 — byte-identical to the
 * web copy, sha256 f6f5171198afcc5cc4d06959b445af4d84d224ae7e68d4f07d0274f08411d4ca,
 * verified 2026-12-17). Transferred verbatim from the web source of truth,
 * web src/data/metroMapPixels.js: hand-placed pixel positions read off the
 * drawing's own markers, not a projection of latitude and longitude. The
 * drawing is user-supplied, not published by the metro operator. Line 4 is
 * not drawn on it at all, which is why it has no entries here: a station
 * with no entry must be reported as unmarked, never placed by guessing.
 *
 * Keyed by the station name as it is spelled in METRO_LINES. Interchange
 * stations appear once per line; السادات and الشهداء carry the same point
 * on both lines, while جمال عبد الناصر and العتبة are drawn at a different
 * point on line 3 than on lines 1/2. [stationPixel] keeps the web overlay's
 * last-wins lookup (line order below), so both surfaces mark the same spot.
 *
 * i18n-exempt: data — the station names here are lookup keys spelled exactly
 * as in METRO_LINES, not display copy. Never wrap them in tr() or count them
 * as untranslated strings: a translated key finds no pixel. Display names
 * are translated where they are shown, not here.
 * Guard: scripts/pre-push-check.py section 6.
 */
object MetroMapPixels {
    const val WIDTH = 2676
    const val HEIGHT = 4000

    data class Pixel(val x: Int, val y: Int)

    val byLine: Map<String, List<Pair<String, Pixel>>> = linkedMapOf(
        "line1" to listOf(
            "حلوان" to Pixel(1279, 3245),
            "عين حلوان" to Pixel(1279, 3160),
            "جامعة حلوان" to Pixel(1279, 3072),
            "وادي حوف" to Pixel(1279, 2993),
            "حدائق حلوان" to Pixel(1279, 2914),
            "المعصرة" to Pixel(1279, 2840),
            "طرة الأسمنت" to Pixel(1279, 2766),
            "كوتسيكا" to Pixel(1279, 2691),
            "طرة البلد" to Pixel(1279, 2616),
            "ثكنات المعادي" to Pixel(1251, 2535),
            "المعادي" to Pixel(1191, 2461),
            "حدائق المعادي" to Pixel(1129, 2387),
            "دار السلام" to Pixel(1070, 2315),
            "الزهراء" to Pixel(960, 2185),
            "مار جرجس" to Pixel(924, 2099),
            "الملك الصالح" to Pixel(924, 2016),
            "السيدة زينب" to Pixel(924, 1935),
            "سعد زغلول" to Pixel(924, 1856),
            "السادات" to Pixel(924, 1751),
            "جمال عبد الناصر" to Pixel(924, 1579),
            "أحمد عرابي" to Pixel(964, 1501),
            "الشهداء" to Pixel(1042, 1440),
            "غمرة" to Pixel(1127, 1377),
            "الدمرداش" to Pixel(1202, 1316),
            "منشية الصدر" to Pixel(1272, 1261),
            "كوبري القبة" to Pixel(1344, 1205),
            "حمامات القبة" to Pixel(1415, 1149),
            "سراي القبة" to Pixel(1487, 1094),
            "حدائق الزيتون" to Pixel(1555, 1006),
            "حلمية الزيتون" to Pixel(1555, 920),
            "المطرية" to Pixel(1555, 834),
            "عين شمس" to Pixel(1555, 751),
            "عزبة النخل" to Pixel(1555, 666),
            "المرج" to Pixel(1555, 585),
            "المرج الجديدة" to Pixel(1555, 485),
        ),
        "line2" to listOf(
            "المنيب" to Pixel(440, 2281),
            "ساقية مكي" to Pixel(440, 2143),
            "أم المصريين" to Pixel(440, 2067),
            "الجيزة" to Pixel(440, 1996),
            "فيصل" to Pixel(440, 1926),
            "جامعة القاهرة" to Pixel(440, 1852),
            "البحوث" to Pixel(518, 1751),
            "الدقي" to Pixel(608, 1751),
            "الأوبرا" to Pixel(731, 1751),
            "السادات" to Pixel(924, 1751),
            "محمد نجيب" to Pixel(1022, 1727),
            "العتبة" to Pixel(1042, 1582),
            "الشهداء" to Pixel(1042, 1440),
            "مسرة" to Pixel(1042, 1339),
            "روض الفرج" to Pixel(1042, 1261),
            "سانت تريزا" to Pixel(1042, 1184),
            "الخلفاوي" to Pixel(1042, 1106),
            "المظلات" to Pixel(1042, 1027),
            "كلية الزراعة" to Pixel(1042, 943),
            "شبرا الخيمة" to Pixel(1042, 828),
        ),
        "line3" to listOf(
            "عدلي منصور" to Pixel(191, 804),
            "الهايكستب" to Pixel(272, 901),
            "عمر بن الخطاب" to Pixel(343, 988),
            "قباء" to Pixel(409, 1068),
            "هشام بركات" to Pixel(472, 1144),
            "النزهة" to Pixel(544, 1229),
            "نادي الشمس" to Pixel(614, 1319),
            "ألف مسكن" to Pixel(748, 1478),
            "هليوبوليس" to Pixel(823, 1553),
            "هارون" to Pixel(924, 1579),
            "الأهرام" to Pixel(1042, 1582),
            "كلية البنات" to Pixel(1153, 1580),
            "الاستاد" to Pixel(1251, 1578),
            "أرض المعارض" to Pixel(1338, 1531),
            "العباسية" to Pixel(1429, 1457),
            "عبده باشا" to Pixel(1520, 1385),
            "الجيش" to Pixel(1594, 1324),
            "باب الشعرية" to Pixel(1665, 1267),
            "العتبة" to Pixel(1722, 1211),
            "جمال عبد الناصر" to Pixel(1730, 1126),
            "ماسبيرو" to Pixel(1730, 1023),
            "صفاء حجازي" to Pixel(1737, 915),
            "الكيت كات" to Pixel(1804, 847),
            "السودان" to Pixel(1884, 784),
            "إمبابة" to Pixel(1953, 730),
            "البوهي" to Pixel(2020, 677),
            "القومية العربية" to Pixel(2086, 624),
            "الطريق الدائري" to Pixel(2153, 572),
            "محور روض الفرج" to Pixel(2366, 313),
        ),
        "line3Branch" to listOf(
            "التوفيقية" to Pixel(462, 1452),
            "وادي النيل" to Pixel(440, 1523),
            "جامعة الدول العربية" to Pixel(439, 1599),
            "بولاق الدكرور" to Pixel(439, 1672),
        ),
    )

    private val byName: Map<String, Pixel> by lazy {
        val map = LinkedHashMap<String, Pixel>()
        for (list in byLine.values) for ((name, pixel) in list) map[name] = pixel
        map
    }

    /** The station's marker on the drawing, or null when the drawing does not mark it. */
    fun stationPixel(name: String): Pixel? = byName[name]

    /**
     * Pan offset that centres [name] in a view where the drawing is fitted
     * to [drawnWidth] x [drawnHeight] layout pixels and scaled by [zoom]
     * about its centre — the same maths as the web overlay's focusPan.
     * Null when the drawing does not mark the station.
     */
    fun focusOffset(name: String, drawnWidth: Float, drawnHeight: Float, zoom: Float): Pair<Float, Float>? {
        val pixel = stationPixel(name) ?: return null
        if (drawnWidth <= 0f || drawnHeight <= 0f || zoom <= 0f) return null
        val dx = (pixel.x.toFloat() / WIDTH - 0.5f) * drawnWidth * zoom
        val dy = (pixel.y.toFloat() / HEIGHT - 0.5f) * drawnHeight * zoom
        return -dx to -dy
    }
}
