package eg.rafeeq.app.i18n

/**
 * The twelve Hijri month names, once.
 *
 * They were written by hand twice — `DateText` (the home date) and `WorshipDateFormat` (the worship screens) —
 * with the same twelve strings. Both translate them, each through its own dictionary, so unlike the Gregorian
 * months there is no single dictionary to point at here: the list is shared, the dictionary stays the
 * caller's. The strings are the untranslated Arabic because that is the key each dictionary is written
 * against.
 */
object HijriMonths {

    /** Muharram first, Dhu al-Hijjah last. Never reorder: the index is the month number. */
    val ARABIC: List<String> = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )

    /** The name for a 1-based month number, or null when the number is not a month. */
    fun of(month1: Int): String? = ARABIC.getOrNull(month1 - 1)
}
