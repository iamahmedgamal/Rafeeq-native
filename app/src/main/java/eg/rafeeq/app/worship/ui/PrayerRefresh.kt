package eg.rafeeq.app.worship.ui

import android.content.Context
import eg.rafeeq.app.core.AndroidHttp
import eg.rafeeq.app.core.AndroidLocationProvider
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.widget.PrayerWidgetPush
import eg.rafeeq.app.worship.AsrSchool
import eg.rafeeq.app.worship.HighLatitudeRule
import eg.rafeeq.app.worship.PrayerDay
import eg.rafeeq.app.worship.PrayerMonthWindow
import eg.rafeeq.app.worship.PrayerPicker
import eg.rafeeq.app.worship.WorshipData
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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
    fun coversToday(calendar: List<PrayerDay>, todayKey: String): Boolean = calendar.any { it.dateKey >= todayKey }

    suspend fun ensure(ctx: Context, store: KeyValueStore, now: Instant = Instant.now()): List<PrayerDay> {
        val cached = WorshipCache.calendar(store).ifEmpty { listOfNotNull(WorshipCache.snapshot(store)) }
        // The day is the PRAYER PLACE's day, not the phone's (main, 24 Dec): for someone in a zone behind Cairo the
        // device date is still yesterday while the times on screen are already today's, so «النهاردة» decided the
        // refresh against the wrong day and the calendar could be a day short. The cached day carries the place's
        // own zone; with nothing cached there is no place yet, and the device zone is all there is.
        val placeZone = cached.firstOrNull()?.let { eg.rafeeq.app.worship.WorshipHelpers.zoneFor(it) }
            ?: ZoneId.systemDefault()
        val todayKey = now.atZone(placeZone).toLocalDate().toString()
        if (coversToday(cached, todayKey)) return cached
        val countryKey = store.get(PrayerPicker.COUNTRY_KEY).orEmpty()
        val countryCity = store.get(PrayerPicker.COUNTRY_CITY_KEY).orEmpty()
        val cityKey = if (WorshipCache.cityPreference(store).isNotEmpty()) store.get(WorshipCache.CITY_KEY).orEmpty() else ""
        // Only explicit «حسب موقعي» needs a fix. A fresh install (no mode saved) is the Cairo
        // default: treating it as GPS made this return the empty cache forever when permission
        // was never granted, so boot/worker never fetched the default place at all.
        val needsFix = countryKey.isEmpty() && cityKey.isBlank() &&
            store.get(WorshipCache.CITY_MODE_KEY) == "auto"
        val fix = if (needsFix) try { AndroidLocationProvider(ctx) { false }.current() } catch (e: Exception) { null } else null
        if (needsFix && fix == null) return cached
        val place = PrayerPicker.resolve(countryKey, countryCity, cityKey, fix)
        val source = HttpPrayerTimesSource(AndroidHttp(), place.byCoords, place.latitude, place.longitude, place.method, AsrSchool.read(store), HighLatitudeRule.read(store))
        val window = PrayerMonthWindow.start(LocalDate.parse(todayKey))
        val days = try { source.month(place.city, window.year, window.monthValue) } catch (e: Exception) { null }
        if (days.isNullOrEmpty()) return cached
        // Name the place on the snapshot: a blank gov reached the widget as "" and it
        // defaulted to «القاهرة» on the Cairo zone whatever place these days are for.
        val placeLabel = PrayerPicker.placeLabel(countryKey, countryCity, cityKey, fromDevice = fix != null)
        val snapshot = (days.firstOrNull { it.dateKey == todayKey } ?: days.firstOrNull())?.copy(gov = placeLabel)
        WorshipCache.saveDays(store, days, snapshot) { fresh, snap ->
            PrayerWidgetPush.save(ctx, fresh, snap?.gov?.takeIf { it.isNotBlank() } ?: placeLabel, snap?.methodName.orEmpty(), WorshipData.ADHKAR.map { it.text })
        }
        return days
    }
}
