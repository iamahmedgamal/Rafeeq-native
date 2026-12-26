package eg.rafeeq.app.mushaf

import eg.rafeeq.app.i18n.WorshipChrome

/**
 * Text shared/copied for a selection: the ayah text(s), each followed by
 * its surah + ayah number (the per-ayah surahNameAr comes from the page
 * meta, so a range spanning two surahs still cites each ayah right).
 * A range joins its ayahs with newlines. No link is appended — the
 * Quran app's "share link" needs a quran.com-style URL the native app
 * does not have, and inventing one would be worse than omitting it.
 */
internal fun selectionShareText(
    ayahs: List<MushafAyahinfo.PageAyah>,
    range: IntRange
): String {
    return range
        .filter { it in ayahs.indices }
        .joinToString("\n") { i ->
            val ayah = ayahs[i]
            val surah = ayah.surahNameAr.removePrefix("سورة ").trim()
            val citation = WorshipChrome.tr(
                "(سورة {surah}، آية {n})",
                mapOf("surah" to surah, "n" to ayah.numberInSurah),
            )
            "${ayah.text}\n$citation"
        }
}
