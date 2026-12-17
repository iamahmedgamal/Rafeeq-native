package eg.rafeeq.app.worship.ui

import eg.rafeeq.app.core.ArabicDigits
import eg.rafeeq.app.worship.MushafPage

/**
 * The two pure text helpers the mushaf reader's ayah sheet uses. They lived in the dead
 * worship.ui.MushafReaderScreen, which was deleted on 2026-12-15 (the live reader is
 * eg.rafeeq.app.mushaf.MushafReaderScreen); the tests and the ayah sheet still need them, so they
 * live here on their own.
 */
/**
 * The page's ayahs as one text run plus each ayah's character range in it, so a long press can be
 * mapped back to its ayah. Legacy gives every ayah its own span (Worship.jsx:1000-1015); this
 * Compose version has no inline content in a text run, so the port keeps one run - byte-identical
 * to the plain joined string - and maps offsets instead.
 */
internal fun ayahSheetText(page: MushafPage): Pair<String, List<IntRange>> {
    val sb = StringBuilder()
    val ranges = ArrayList<IntRange>(page.ayahs.size)
    page.ayahs.forEachIndexed { i, a ->
        if (i > 0) sb.append(' ')
        val start = sb.length
        // The ayah-end marker is part of the Quran text run, so its number keeps
        // Arabic-Indic digits (ArabicDigits.ayahMarker) — never Western.
        sb.append(a.text).append(" ﴿").append(ArabicDigits.ayahMarker(a.n)).append("﴾")
        ranges.add(start until sb.length)
    }
    return sb.toString() to ranges
}

/** The ayah whose range holds [offset], or null when the press lands between ayahs. */
internal fun ayahAt(ranges: List<IntRange>, offset: Int): Int? =
    ranges.indexOfFirst { offset in it }.takeIf { it >= 0 }
