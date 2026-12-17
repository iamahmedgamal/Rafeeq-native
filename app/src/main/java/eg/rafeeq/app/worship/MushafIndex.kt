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

    const val MUSHAF_FRAME_MARK = "data-mushaf-frame"
    private const val MUSHAF_TEXT_GROUP = "md-page-inner"
    private val MUSHAF_ORNAMENT_GROUPS = listOf(
        "md-non-quranic-header-surah-name",
        "md-non-quranic-header-juz-name",
        "md-non-quranic-page-number"
    )

    // internal for the parity harness: the fixture compares the ink box and the union box directly.
    internal data class MushafBox(val x: Double, val y: Double, val w: Double, val h: Double)

    private val VIEW_BOX = Regex("viewBox=\"([\\d.\\-]+)[\\s,]+([\\d.\\-]+)[\\s,]+([\\d.\\-]+)[\\s,]+([\\d.\\-]+)\"")
    private val PATH_TAG = Regex("<path\\b[^>]*\\sd=\"[^\"]*\"")
    private val PATH_DATA = Regex("\\sd=\"([^\"]*)\"")
    private val PATH_TOKEN = Regex("[A-Za-z]|-?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?")
    private val SVG_TAG = Regex("<svg\\b")

    // Mirror of web mushafInkBox: union of move/line points and cubic control points.
    // Unsupported commands return null so the page keeps plain symmetric padding.
    internal fun mushafInkBox(svgText: String): MushafBox? {
        val tags = PATH_TAG.findAll(svgText).map { it.value }.toList()
        if (tags.isEmpty()) return null
        var minX = Double.POSITIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        fun point(x: Double, y: Double): Boolean {
            if (!x.isFinite() || !y.isFinite()) return false
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
            return true
        }
        for (tag in tags) {
            val d = PATH_DATA.find(tag)?.groupValues?.get(1) ?: continue
            val tokens = PATH_TOKEN.findAll(d).map { it.value }.toList()
            if (tokens.isEmpty()) continue
            var i = 0
            var cx = 0.0
            var cy = 0.0
            var cmd = ""
            fun num(offset: Int): Double = tokens.getOrNull(i + offset)?.toDoubleOrNull() ?: Double.NaN
            while (i < tokens.size) {
                val token = tokens[i]
                if (token.length == 1 && token[0].isLetter()) {
                    cmd = token
                    i++
                    continue
                }
                when (cmd) {
                    "M", "L" -> {
                        val x = num(0); val y = num(1)
                        if (!point(x, y)) return null
                        cx = x; cy = y; i += 2; cmd = "L"
                    }
                    "m", "l" -> {
                        val x = cx + num(0); val y = cy + num(1)
                        if (!point(x, y)) return null
                        cx = x; cy = y; i += 2; cmd = "l"
                    }
                    "c", "C" -> {
                        val bx = if (cmd == "c") cx else 0.0
                        val by = if (cmd == "c") cy else 0.0
                        val x1 = bx + num(0); val y1 = by + num(1)
                        val x2 = bx + num(2); val y2 = by + num(3)
                        val x3 = bx + num(4); val y3 = by + num(5)
                        if (!point(x1, y1) || !point(x2, y2) || !point(x3, y3)) return null
                        cx = x3; cy = y3; i += 6
                    }
                    "z", "Z" -> { cmd = ""; i++ }
                    else -> return null
                }
            }
        }
        if (!(maxX >= minX) || !(maxY >= minY)) return null
        return MushafBox(minX, minY, maxX - minX, maxY - minY)
    }

    private fun mushafTextColumnBox(svgText: String): MushafBox? {
        val at = svgText.indexOf("id=\"$MUSHAF_TEXT_GROUP\"")
        if (at < 0) return null
        return mushafInkBox(svgText.substring(at))
    }

    private fun mushafGroupBox(svgText: String, id: String): MushafBox? {
        val at = svgText.indexOf("id=\"$id\"")
        if (at < 0) return null
        val start = svgText.lastIndexOf("<g", at)
        if (start < 0) return null
        var i = start
        var depth = 0
        while (i < svgText.length) {
            val open = svgText.indexOf("<g", i)
            val close = svgText.indexOf("</g>", i)
            if (close < 0) return null
            if (open >= 0 && open < close) {
                depth++; i = open + 2
            } else {
                depth--; i = close + 4
                if (depth == 0) return mushafInkBox(svgText.substring(start, i))
            }
        }
        return null
    }

    internal fun mushafUnionBox(a: MushafBox?, b: MushafBox?): MushafBox? {
        if (a == null) return b?.copy()
        if (b == null) return a.copy()
        val x = minOf(a.x, b.x)
        val y = minOf(a.y, b.y)
        val x2 = maxOf(a.x + a.w, b.x + b.w)
        val y2 = maxOf(a.y + a.h, b.y + b.h)
        return MushafBox(x, y, x2 - x, y2 - y)
    }

    private fun mushafOrnamentBox(svgText: String): MushafBox? {
        var box: MushafBox? = null
        for (id in MUSHAF_ORNAMENT_GROUPS) {
            val part = mushafGroupBox(svgText, id) ?: continue
            box = mushafUnionBox(box, part)
        }
        return box
    }

    /**
     * Mirror of web cropMushafSvg. [MUSHAF_FRAME_MARK] is not a CSS/render hook:
     * it is an idempotence marker so a cached page is never framed twice.
     * Only the viewBox value is rewritten; preserveAspectRatio is never added,
     * because real pages already carry it and a duplicate attribute invalidates SVG.
     */
    fun cropMushafSvg(svgText: String?): String? {
        if (svgText == null || !svgText.contains("viewBox")) return svgText
        if (svgText.contains(MUSHAF_FRAME_MARK)) return svgText
        val match = VIEW_BOX.find(svgText) ?: return svgText
        val x = match.groupValues[1].toDoubleOrNull()
        val y = match.groupValues[2].toDoubleOrNull()
        val w = match.groupValues[3].toDoubleOrNull()
        val h = match.groupValues[4].toDoubleOrNull()
        if (x == null || y == null || w == null || h == null || !w.isFinite() || !h.isFinite() || w <= 0 || h <= 0) {
            return svgText
        }
        fun one(v: Double): String = String.format(Locale.ROOT, "%.1f", v)
        val column = mushafTextColumnBox(svgText)
        val ink = if (column != null) mushafUnionBox(column, mushafOrnamentBox(svgText)) else mushafInkBox(svgText)
        val replacement = if (ink != null && ink.w > w * 0.1 && ink.h > h * 0.1) {
            val padX = ink.w * 0.004
            val padY = ink.h * 0.004
            "viewBox=\"${one(ink.x - padX)} ${one(ink.y - padY)} ${one(ink.w + padX * 2)} ${one(ink.h + padY * 2)}\""
        } else {
            val padX = w * 0.018
            val padY = h * 0.015
            "viewBox=\"${one(x - padX)} ${one(y - padY)} ${one(w + padX * 2)} ${one(h + padY * 2)}\""
        }
        val framed = svgText.substring(0, match.range.first) + replacement + svgText.substring(match.range.last + 1)
        if (framed == svgText) return svgText
        return SVG_TAG.replaceFirst(framed, "<svg $MUSHAF_FRAME_MARK=\"1\"")
    }

    fun isValidMushafSvg(text: String?): Boolean {
        if (text == null) return false
        val trimmed = text.trim()
        return trimmed.length >= MIN_SVG_BYTES && trimmed.contains("<svg") && trimmed.contains("</svg>")
    }
}
