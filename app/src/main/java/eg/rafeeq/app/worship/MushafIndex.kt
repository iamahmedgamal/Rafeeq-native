package eg.rafeeq.app.worship

import java.util.Locale

/**
 * Port of the pure parts of src/utils/mushafCache.js: the page tables (imported from the
 * legacy data by the parity generator), the page/surah/juz lookups, the SVG checks and the
 * crop that keeps the Madinah Mushaf margins centred.
 */
object MushafIndex {
    const val MUSHAF_CACHE_NAME = "rafeeq-mushaf-v12_1"
    const val MUSHAF_CDN_REF = "ae5786ab08597f8123575dec4e774f1eca195e0f"
    const val MUSHAF_FOLDER = "SVG%20V1.01"
    const val MIN_SVG_BYTES = 400
    const val TOTAL_PAGES = 604

    val MUSHAF_CDN_BASE =
        "https://cdn.jsdelivr.net/gh/iamahmedgamal/MushafDatabase-Ligature-Based-SVG@$MUSHAF_CDN_REF/$MUSHAF_FOLDER"
    val MUSHAF_RAW_BASE =
        "https://raw.githubusercontent.com/iamahmedgamal/MushafDatabase-Ligature-Based-SVG/$MUSHAF_CDN_REF/$MUSHAF_FOLDER"

    val JUZ_START_PAGES: List<Int> get() = MushafTables.JUZ_START_PAGES
    val SURAH_START_PAGES: List<Int> get() = MushafTables.SURAH_START_PAGES

    fun pad3(page: Int): String = page.toString().padStart(3, '0')
    fun mushafSvgUrl(page: Int): String = "$MUSHAF_CDN_BASE/${pad3(page)}.svg"
    fun mushafSvgFallbackUrl(page: Int): String = "$MUSHAF_RAW_BASE/${pad3(page)}.svg"
    fun mushafPngUrl(page: Int): String = "https://cdn.islamic.network/quran/images/high-resolution/page${pad3(page)}.png"
    fun mushafCacheKeyUrl(page: Int): String = "$MUSHAF_CDN_BASE/${pad3(page)}.svg?v=170"

    fun surahForPage(page: Int): Int {
        var n = 1
        SURAH_START_PAGES.forEachIndexed { index, start -> if (start <= page) n = index + 1 }
        return n
    }

    fun juzForPage(page: Int): Int {
        var j = 1
        JUZ_START_PAGES.forEachIndexed { index, start -> if (start <= page) j = index + 1 }
        return j
    }

    /** The SVG words carry data-surah; the first one is the surah at the top of the page. */
    fun firstSurahInSvg(text: String?): Int {
        val match = Regex("data-surah=\"(\\d+)\"").find(text ?: "") ?: return 0
        val n = match.groupValues[1].toIntOrNull() ?: return 0
        return if (n in 1..114) n else 0
    }

    private val VIEW_BOX = Regex("viewBox=\"([\\d.\\-]+)[\\s,]+([\\d.\\-]+)[\\s,]+([\\d.\\-]+)[\\s,]+([\\d.\\-]+)\"")

    fun cropMushafSvg(svgText: String?): String? {
        if (svgText == null || !svgText.contains("viewBox")) return svgText
        val match = VIEW_BOX.find(svgText) ?: return svgText
        val x = match.groupValues[1].toDoubleOrNull()
        val y = match.groupValues[2].toDoubleOrNull()
        val w = match.groupValues[3].toDoubleOrNull()
        val h = match.groupValues[4].toDoubleOrNull()
        if (x == null || y == null || w == null || h == null || w <= 0 || h <= 0) return svgText
        val padX = w * 0.018
        val padY = h * 0.015
        fun one(v: Double): String = String.format(Locale.ROOT, "%.1f", v)
        val replacement = "viewBox=\"${one(x - padX)} ${one(y - padY)} ${one(w + padX * 2)} ${one(h + padY * 2)}\" preserveAspectRatio=\"xMidYMid meet\""
        return svgText.substring(0, match.range.first) + replacement + svgText.substring(match.range.last + 1)
    }

    fun isValidMushafSvg(text: String?): Boolean {
        if (text == null) return false
        val trimmed = text.trim()
        return trimmed.length >= MIN_SVG_BYTES && trimmed.contains("<svg") && trimmed.contains("</svg>")
    }
}
