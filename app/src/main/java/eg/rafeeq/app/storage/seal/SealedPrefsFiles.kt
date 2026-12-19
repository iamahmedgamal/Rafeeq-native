package eg.rafeeq.app.storage.seal

/**
 * The one list of preferences files the seal covers.
 *
 * Two things read it and they must never disagree:
 *  - [SealMigration] sweeps each file once, sealing the values written before the seal existed;
 *  - [SealPresence] looks for the seal's marks in the same files to decide that a device without a key
 *    is locked out rather than new.
 *
 * A file in one list and not the other is a real failure in both directions: its old values are never
 * sealed, or a device holding only that file is treated as a fresh install and the first save writes over
 * data that was only unreadable. They were two lists for one day and they drifted, so now there is one.
 *
 * Adding a preferences file to the app means adding its name here. `scripts/seal-list-guard.py` fails the
 * push when this list and the code disagree — in either direction, including a name that is spelled
 * differently from the constant the store actually uses (`transportPrices`, not `transport_prices`).
 */
object SealedPrefsFiles {

    val ALL: List<String> = listOf(
        // The app's own store: expenses, goals, chats, worship log, trips, settings, vault lock.
        "rafeeq_local",
        // A report is the person's own words.
        "rafeeq_products",
        // The prayer snapshot (place, times) and the card choice.
        "rafeeq_widget",
        // The armed daily (khatma) reminders.
        "rafeeq_daily_notifs",
        // The radio widget's state and its failure line.
        "rafeeq_widget_radio",
        // Public content, sealed so no file is a special case: the Dar al-Ifta month table,
        // the data-pack and Mushaf version counters, the trip-reminder fire-once claims,
        // and the transport price refresh stamp.
        "hijri_months",
        "datapacks",
        "mushaf_pack",
        "rafeeq_trip_reminders_fired",
        "transportPrices",
    )
}
