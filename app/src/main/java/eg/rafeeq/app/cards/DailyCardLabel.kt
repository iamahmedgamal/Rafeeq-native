package eg.rafeeq.app.cards

/**
 * How a daily card names itself, by its real kind (Ahmed, 2026-12-14): the tile used
 * to print one yellow header over every card and «نصيحة من رفيق، مش حديث ولا آية» under
 * every card — including «دعاء الرضا», a dua from the Sunnah. The label and the
 * attribution now follow [DailyCard.kind]:
 *  - dua        → «دعاء من السنة», attributed to its book + number + grade;
 *  - devotional → «آية من القرآن», attributed to surah:ayah;
 *  - advice     → «نصيحة من رفيق», with the guard that it is neither hadith nor ayah.
 * An unknown kind falls back to the advice wording: never claim a text is a dua or an
 * ayah unless the deck says so.
 */
object DailyCardLabel {

    fun kindLabel(card: DailyCard): String = when (card.kind) {
        "dua" -> "دعاء من السنة"
        "devotional" -> "آية من القرآن"
        // A hadith is its own thing (main, 29 Dec 2026): not an ayah and not advice, so it gets its
        // own label instead of falling through to «نصيحة من رفيق».
        "hadith" -> "حديث"
        else -> "نصيحة من رفيق"
    }

    fun attribution(card: DailyCard): String = when (card.kind) {
        "dua" -> duaSource(card.source)
        "devotional" -> ayahSource(card.source)
        // The citation alone, short form: the hadith's own book and number, never a link on the tile.
        "hadith" -> duaSource(card.source)
        else -> "نصيحة من رفيق، مش حديث ولا آية"
    }

    /**
     * «سنن ابن ماجه 3846 — صحيح (دار السلام) — https://…» → «سنن ابن ماجه
     * 3846 — صحيح»: no link, and no grader parenthesis — the full form
     * wrapped in the tile footer and left «(السلام)» alone on its own line
     * (Ahmed's video). Book + number + grade is the attribution; the full
     * citation with grader and link stays in `source` for the Sources page.
     */
    private fun duaSource(source: String): String =
        source.replace(Regex("\\s*—?\\s*https?://\\S+"), "")
            .replace(Regex("\\s*\\([^)]*\\)"), "")
            .trim()
            .ifEmpty { "دعاء من السنة" }

    /** «https://quran.com/2/152» → «القرآن الكريم · 2:152» (Western digits, per the digits rule). */
    private fun ayahSource(source: String): String {
        val match = Regex("quran\\.com/(\\d+)/(\\d+)").find(source)
        return if (match != null) {
            "القرآن الكريم · ${match.groupValues[1]}:${match.groupValues[2]}"
        } else {
            "القرآن الكريم"
        }
    }
}
