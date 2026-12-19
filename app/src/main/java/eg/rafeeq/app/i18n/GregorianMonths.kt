package eg.rafeeq.app.i18n

/**
 * The twelve Gregorian month names, once.
 *
 * They were written by hand in six places — `ExpensesStore`, `ExpensesLog`, `BudgetScreen`,
 * `TransitLogic`, `WorshipDateFormat`, `ServiceSourceMap` — and one of those copies lost the `tr()` the
 * others had: transit dates printed «12 يناير 2026» in the English build while expenses printed
 * «12 January 2026». That is what a copied list does; it keeps the items and drops the behaviour around
 * them.
 *
 * The strings here are the untranslated Arabic names, because that is the key every dictionary in this app
 * is written against.
 *
 * **One dictionary for the months, on purpose.** [dateAr] translates through `ExpensesChrome` for every
 * caller — the expenses screens, the transit date, the services-sources date — so a month is spelled the
 * same way everywhere, and a change to "يناير" in `ExpensesChrome` moves the transit date with it. That is
 * intended, not an oversight: the alternative is the drift this file exists to end. A screen that needs a
 * different spelling of a month needs a different month list, not a second copy of this one.
 * `GregorianMonthsTest` checks that both dictionaries carry all twelve names.
 */
object GregorianMonths {

    /** January first, December last. Never reorder: the index is the month number. */
    val ARABIC: List<String> = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر",
    )

    /** The name for a 1-based month number, or null when the number is not a month. */
    fun of(month1: Int): String? = ARABIC.getOrNull(month1 - 1)

    /**
     * «12 يناير 2026», translated — the one place that formats a day in words.
     *
     * Both callers that used to build this string by hand (the transit date and the services sources date)
     * now come through here, so a screen cannot print an Arabic month in the English build by forgetting
     * `tr()`: the call is inside this function. Null when [month1] is not a month, so the caller keeps its
     * own "print it as it is" rule.
     */
    fun dateAr(day: Int, month1: Int, year: Int): String? {
        val name = of(month1) ?: return null
        return "$day ${ExpensesChrome.tr(name)} $year"
    }
}
