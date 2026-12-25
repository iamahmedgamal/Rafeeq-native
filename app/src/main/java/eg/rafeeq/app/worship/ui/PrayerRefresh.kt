package eg.rafeeq.app.worship.ui

import android.content.Context
import eg.rafeeq.app.core.AndroidHttp
import eg.rafeeq.app.core.AndroidLocationProvider
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.widget.PrayerWidgetPush
import eg.rafeeq.app.worship.AsrSchool
import eg.rafeeq.app.worship.HighLatitudeRule
import eg.rafeeq.app.worship.PrayerDay
import eg.rafeeq.app.worship.PrayerCalendarCoverage
import eg.rafeeq.app.worship.PrayerMonthWindow
import eg.rafeeq.app.worship.PrayerPicker
import eg.rafeeq.app.worship.WorshipData
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException

/**
 * Fresh times for a caller with no screen: boot, and the six-hourly worker.
 *
 * The cache only refreshes when the app is opened, so after a week away every cached day is in the past, plan() filters
 * them all out, and a reboot schedules nothing at all. This is the missing half: when the cache no longer covers today,
 * fetch the month for the place the app is set to and store it through the one writer.
 *
 * A device-place user gets a fix only if the permission is already there - a background job never prompts, and a
 * Cairo fallback for someone in Riyadh would be a wrong-place lie rather than a stale time.
 */
object PrayerRefresh {
    fun coversToday(calendar: List<PrayerDay>, todayKey: String): Boolean = PrayerCalendarCoverage.coversToday(calendar, todayKey)

    suspend fun ensure(ctx: Context, store: KeyValueStore, now: Instant = Instant.now()): List<PrayerDay> {
        val cached = WorshipCache.calendar(store).ifEmpty { listOfNotNull(WorshipCache.snapshot(store)) }
        val countryKey = store.get(PrayerPicker.COUNTRY_KEY).orEmpty()
        val countryCity = store.get(PrayerPicker.COUNTRY_CITY_KEY).orEmpty()
        val cityKey = if (WorshipCache.cityPreference(store).isNotEmpty()) store.get(WorshipCache.CITY_KEY).orEmpty() else ""
        // Only explicit «حسب موقعي» needs a fix; the fresh-install default is Cairo.
        val egyptPick = countryKey.isEmpty() || countryKey == "EG"
        val needsFix = egyptPick && cityKey.isBlank() && store.get(WorshipCache.CITY_MODE_KEY) == "auto"
        // The selected Egyptian governorate/default has a known zone even without a cache.
        // For a foreign country or a GPS fix, the provider's cached zone is best until it answers.
        val placeZone = if (egyptPick && !needsFix) eg.rafeeq.app.worship.PrayerCalendar.EGYPT
            else cached.firstOrNull()?.let { eg.rafeeq.app.worship.WorshipHelpers.zoneFor(it) } ?: ZoneId.systemDefault()
        val todayKey = now.atZone(placeZone).toLocalDate().toString()
        if (coversToday(cached, todayKey)) return cached
        val fix = if (needsFix) try {
            AndroidLocationProvider(ctx) { false }.current()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } else null
        if (needsFix && fix == null) return cached
        val place = PrayerPicker.resolve(countryKey, countryCity, cityKey, fix)
        val source = HttpPrayerTimesSource(AndroidHttp(), place.byCoords, place.latitude, place.longitude, place.method, AsrSchool.read(store), HighLatitudeRule.read(store))
        val window = PrayerMonthWindow.start(LocalDate.parse(todayKey))
        val days = try {
            source.month(place.city, window.year, window.monthValue)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (days.isNullOrEmpty()) return cached
        // A future-only or incomplete answer must not replace today's existing snapshot.
        val currentDay = PrayerCalendarCoverage.currentDay(days, now) ?: return cached
        // Name the place on the snapshot: a blank gov reached the widget as "" and it
        // defaulted to «القاهرة» on the Cairo zone whatever place these days are for.
        val placeLabel = PrayerPicker.placeLabel(countryKey, countryCity, cityKey, fromDevice = fix != null)
        val snapshot = currentDay.copy(gov = placeLabel)
        WorshipCache.saveDays(store, days, snapshot) { fresh, snap ->
            PrayerWidgetPush.save(ctx, fresh, snap?.gov?.takeIf { it.isNotBlank() } ?: placeLabel, snap?.methodName.orEmpty(), WorshipData.ADHKAR.map { it.text })
        }
        return days
    }
}
