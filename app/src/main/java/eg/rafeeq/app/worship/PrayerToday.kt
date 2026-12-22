package eg.rafeeq.app.worship

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The date the screen calls today, which decides both the month it asks the provider for and the day it shows.
 *
 * It used to be Egypt's date always (`LocalDate.ofInstant(now, PrayerCalendar.EGYPT)`). That is right for an Egyptian
 * governorate, and wrong for a picked country and for a device fix made abroad: at 23:30 on 31 December in London the
 * app asked for January and showed 1 January's times while the user was still in December, and an Egyptian in New York
 * at 17:00 was shown tomorrow's times because Cairo had already crossed midnight.
 *
 * A place's date comes from the timezone the provider itself returned for that place - the day it sends back carries
 * `meta.timezone` - so nothing is invented here. Until a place has been fetched once there is no such zone, and the
 * fallback is the device's own zone, which is the clock the web app reads.
 */
object PrayerToday {
    private val EGYPT: ZoneId = ZoneId.of("Africa/Cairo")

    /** A provider timezone string, or null when it is missing or not a zone id. */
    fun zoneOf(timezone: String?): ZoneId? =
        timezone?.trim()?.takeIf { it.isNotEmpty() }?.let { runCatching { ZoneId.of(it) }.getOrNull() }

    /** The zone whose date the screen should use for this place. */
    fun zone(place: PrayerPlace, storedPlaceTimezone: String?, deviceZone: ZoneId = ZoneId.systemDefault()): ZoneId = when {
        // A device fix is wherever the person is standing, which is not Egypt: an Egyptian in New York at 17:00 local
        // was shown tomorrow's times because Cairo had already crossed midnight. The zone the provider returned for
        // the fix is the answer; until that fetch has landed, the phone's own zone is the clock in front of them.
        place.city == null -> zoneOf(storedPlaceTimezone) ?: deviceZone
        // A picked country carries its own coordinates, so it takes its own date.
        place.byCoords -> zoneOf(storedPlaceTimezone) ?: deviceZone
        // An Egyptian governorate.
        else -> EGYPT
    }

    fun today(
        instant: Instant,
        place: PrayerPlace,
        storedPlaceTimezone: String?,
        deviceZone: ZoneId = ZoneId.systemDefault(),
    ): LocalDate = LocalDate.ofInstant(instant, zone(place, storedPlaceTimezone, deviceZone))
}
