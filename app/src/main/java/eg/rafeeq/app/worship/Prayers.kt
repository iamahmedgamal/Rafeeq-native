package eg.rafeeq.app.worship

/**
 * The five prayers, named once.
 *
 * They were written by hand in six places — `PrayerScheduler`, `NotifSheet`, `PrayerCalendar` (twice),
 * `NotifPrefs`, `NotifChannels`, `HighLatitude` — and a copy of a list loses something the original had.
 * The one that already lost something is in `TransitLogic`'s month list (an untranslated copy), so the
 * pattern is not theoretical.
 *
 * What is shared here is the *keys* and the untranslated Arabic names. What is deliberately not shared is
 * the translated label: each module translates through its own dictionary (`WorshipChrome` on the worship
 * screens, `HomeProfileChrome` in the notification sheet), and merging those would change which dictionary
 * a screen reads. The Arabic string is the key into either of them.
 */
object Prayers {

    /** The five fard prayers, in the order AlAdhan returns them. */
    val KEYS: List<String> = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")

    /** The same five with sunrise between Fajr and Dhuhr: the times card's six rows (Worship.jsx:800). */
    val KEYS_WITH_SUNRISE: List<String> = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")

    /** Untranslated Arabic name per key — the source string each dictionary is keyed by. */
    val ARABIC: Map<String, String> = linkedMapOf(
        "Fajr" to "الفجر",
        "Dhuhr" to "الظهر",
        "Asr" to "العصر",
        "Maghrib" to "المغرب",
        "Isha" to "العشاء",
    )

    /** Sunrise is not a prayer: it has a name and a row in the times card, and no adhan. */
    const val SUNRISE = "Sunrise"
    const val SUNRISE_AR = "الشروق"

    fun arabicOf(key: String): String = if (key == SUNRISE) SUNRISE_AR else ARABIC.getValue(key)
}
