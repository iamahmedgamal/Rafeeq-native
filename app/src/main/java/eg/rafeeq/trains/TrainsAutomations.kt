package eg.rafeeq.trains

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import eg.rafeeq.app.core.AlarmPlan
import eg.rafeeq.app.core.ExactAlarms
import eg.rafeeq.app.storage.PrefsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Free automations for trains / transit (Ahmed, 2026-12-09 19:41 EET: any
 * automation is fine as long as it is free — nothing paid, nothing Play-blocking).
 *
 * Everything here runs on WorkManager + AlarmManager + local notifications: no paid service, no
 * subscription, no server of our own. All four automations are free and Play-safe.
 *
 * SOURCES RULE: a refresh worker records its "last update" stamp ONLY in the
 * Sources tab (via [TrainsRepository] read timestamps → [TrainsSourcesProvider]).
 * Trains screens never show an update date.
 *
 * ── What each automation is, and its honest limits ──────────────────────────
 *
 * 1. [TrainsRefreshWorker] — periodic re-read of ENR data + fare bands.
 *    Runs at most once a day, Wi-Fi only, battery-not-low. It refreshes ONLY the
 *    user's saved/favourite routes (never a blind sweep of all 1,482 pairs — that
 *    would be ~1,482 slow requests and is rude to a free public endpoint).
 *    BLOCKER (recorded, not assumed away): ENR publishes no push feed, webhook
 *    or GTFS-Realtime. Change detection is poll-and-diff only, so a price or
 *    timetable change is noticed up to ~24 h late, and only for saved routes.
 *
 * 2. [TripReminderWorker] + [TrainReminderReceiver] — one reminder before a saved trip.
 *    TWO triggers, ONE notification: the exact alarm ([AlarmTrainReminderScheduler],
 *    AlarmManager via the app's shared [eg.rafeeq.app.core.AlarmPlan]) fires on time
 *    where the platform allows it — SCHEDULE_EXACT_ALARM is in the manifest, and
 *    the scheduler checks [eg.rafeeq.app.core.ExactAlarms.granted] first, so a
 *    missing grant means no exact alarm is attempted at all — and the WorkManager
 *    one-time nudge stays scheduled as the reboot safety net (exact alarms do not
 *    survive a reboot; WorkManager one-time work does). Whichever fires first
 *    claims the trip in [TripReminderGuard]; the second one stays silent, so the
 *    user is never notified twice. The shared [fireTripReminder] re-reads the
 *    board in both paths: the reminder carries TODAY's departure time, not the
 *    one from when the trip was saved, and stays silent when the train is no
 *    longer listed. Exact alarms are re-armed after a reboot by
 *    [rearmExactReminderAfterBoot] (called from the app's BootReceiver); the
 *    followed trip itself is one-at-a-time, so one stored reminder identity is
 *    enough ([TripReminderStore]). Cancelling is [cancelTripReminder], called
 *    from [TrainsViewModel.unfollowTrip] — an unfollowed trip must not remind.
 *
 * 3. Price / line change alert — NOT a separate worker. It is a diff inside
 *    [TrainsRefreshWorker]: the worker compares the fresh board for each saved
 *    route with the cached board and notifies only on a real change (fare moved,
 *    a train disappeared/appeared, departure time moved). No notification when
 *    nothing changed — a daily "everything is fine" ping would train the user to
 *    ignore the channel. LIMIT: same poll delay as (1), and seat counts are NOT
 *    diffed (they change constantly; diffing them would spam).
 *
 * 4. [WeeklySummaryWorker] — weekly summary of the user's own trips + transport
 *    spending. Fully local: it reads the on-device trip log / expense log only.
 *    Needs NO network and NO external source, so it has no data blocker at all.
 *    Runs weekly on Wi-Fi-or-any-network (it uses none) while charging is NOT
 *    required; skips weeks with zero trips (no empty summary notification).
 *
 * 5. Approaching-station alert — NOT a worker. It lives in the foreground
 *    [TrainTrackingService] while the user is riding (see TripTracker.kt):
 *    GPS-based, immediate, no polling. Listed here so the set is complete.
 *
 * Play safety: WorkManager is a Jetpack library, no Play policy issue.
 * Notifications use the app's own channels; the user can silence each one.
 * The exact alarm is Play-allowed for user-set trip reminders (SCHEDULE_EXACT_ALARM,
 * declared in the manifest, user-facing reminder use); it is never requested by
 * default — the scheduler only USES the grant when the user already gave it, and
 * the WorkManager path is what works with no grant at all.
 */

object TrainsAutomations {
    const val UNIQUE_REFRESH = "trains-daily-refresh"
    const val UNIQUE_WEEKLY_SUMMARY = "trains-weekly-summary"
    const val KEY_ROUTE = "route_key"               // "$fromId|$toId"
    const val KEY_DATE = "date"                     // yyyy-MM-dd
    const val KEY_TRAIN_NUMBER = "train_number"
    const val KEY_MINUTES_BEFORE = "minutes_before" // default 60

    fun scheduleAll(context: Context) {
        val wm = WorkManager.getInstance(context)
        val wifi = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED) // Wi-Fi only: ENR answers are ~220 KB/day each
            .setRequiresBatteryNotLow(true)
            .build()
        wm.enqueueUniquePeriodicWork(
            UNIQUE_REFRESH,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<TrainsRefreshWorker>(1, TimeUnit.DAYS)
                .setConstraints(wifi)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build(),
        )
        wm.enqueueUniquePeriodicWork(
            UNIQUE_WEEKLY_SUMMARY,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WeeklySummaryWorker>(7, TimeUnit.DAYS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build(),
        )
    }

    /** One reminder for one saved trip. Call when the user saves / follows a trip. */
    fun scheduleTripReminder(
        context: Context,
        from: EnrStation,
        to: EnrStation,
        date: LocalDate,
        trainNumber: String,
        departEpochMs: Long,
        minutesBefore: Long = 60,
    ) {
        val delayMs = departEpochMs - minutesBefore * 60_000L - System.currentTimeMillis()
        if (delayMs <= 0) return // departure is already within the reminder window; do not fire late
        val request = OneTimeWorkRequestBuilder<TripReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    KEY_ROUTE to "${from.id}|${to.id}",
                    KEY_DATE to date.toString(),
                    KEY_TRAIN_NUMBER to trainNumber,
                    KEY_MINUTES_BEFORE to minutesBefore,
                ),
            )
            .addTag("trip-reminder:$trainNumber:$date")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "trip-reminder:$trainNumber:$date",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    /**
     * Cancel the reminder for the currently followed trip — exact alarm and
     * WorkManager nudge together. The identity of the scheduled reminder is
     * the one stored by [AlarmTrainReminderScheduler] (one followed trip at a
     * time, so one stored identity is enough). No stored reminder = nothing to
     * cancel. Never throws: an unfollow must never fail on a reminder.
     */
    fun cancelTripReminder(context: Context) {
        try {
            val stored = TripReminderStore.read(context) ?: return
            runCatching {
                WorkManager.getInstance(context)
                    .cancelUniqueWork("trip-reminder:${stored.trainNumber}:${stored.date}")
            }
            runCatching {
                AlarmTrainReminderScheduler(context).cancelExactReminder(stored.trainNumber, stored.date)
            }
            TripReminderStore.clear(context)
        } catch (e: Exception) {
        }
    }

    /**
     * Re-arm the exact trip reminder after a reboot / clock change (called
     * from the app's BootReceiver). Exact alarms do not survive a reboot; the
     * WorkManager nudge does, so a missed re-arm only costs exactness, never
     * the reminder itself. No stored reminder, a trigger time already past,
     * or no exact-alarm grant = nothing to do. Never throws.
     */
    fun rearmExactReminderAfterBoot(context: Context) {
        try {
            val stored = TripReminderStore.read(context) ?: return
            if (stored.triggerEpochMs <= System.currentTimeMillis()) return
            if (!ExactAlarms.granted(context)) return
            val pi = AlarmTrainReminderScheduler.pendingFor(context, stored)
                ?: return
            AlarmPlan.set(context, stored.triggerEpochMs, pi)
        } catch (e: Exception) {
        }
    }
}

/** Daily refresh of saved routes: re-read ENR boards + timetables + fare bands, diff, notify on change. */
// WorkManager builds a worker by reflection and looks for (Context, WorkerParameters). Kotlin emits that constructor
// only when every other parameter has a default AND the constructor is annotated @JvmOverloads - without it the job
// failed on every launch with NoSuchMethodException and the daily refresh never ran, silently.
class TrainsRefreshWorker @JvmOverloads constructor(
    context: Context,
    params: WorkerParameters,
    private val repository: TrainsRepository = defaultRepository(context),
    private val notifier: TrainsNotifier = defaultNotifier(context),
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val savedRoutes = repository.savedRoutes().firstOrNull().orEmpty()
        if (savedRoutes.isEmpty()) return Result.success() // nothing the user cares about; do no network at all
        val today = LocalDate.now(CAIRO_ZONE)
        var anyFailure = false
        for (route in savedRoutes) {
            // A sign-out or removal may happen while the worker runs. Recheck the actual persisted route list.
            if (route !in repository.savedRoutes().firstOrNull().orEmpty()) continue
            val fresh = repository.refreshDayBoard(route.from, route.to, today)
            when (fresh) {
                is TrainsUiState.Live -> {
                    // Diff against the board we had before the refresh (repository returns it).
                    val changes = repository.diffAgainstPrevious(route, fresh.board)
                    if (changes.isNotEmpty() && route in repository.savedRoutes().firstOrNull().orEmpty()) {
                        notifier.notifyRouteChanged(route, changes)
                    }
                }
                is TrainsUiState.Failed -> anyFailure = true // keep the cache; retry tomorrow, do not spam
                else -> Unit
            }
        }
        // Fare bands come from the dashboard / Remote Config — one cheap fetch, no ENR load.
        repository.refreshFareBands()
        return if (anyFailure) Result.retry() else Result.success()
    }
}

/** Reminder before a saved trip ("your train leaves in an hour — leave now"). The WorkManager half of the reminder: fires the shared [fireTripReminder], which the exact alarm also fires — the first one claims the trip, the second stays silent. */
// @JvmOverloads (21 Dec, Muse): WorkManager builds a worker by reflection and looks for (Context,
// WorkerParameters). Without the annotation Kotlin emits no such constructor, so the reminder job failed with
// NoSuchMethodException on every launch — the same bug TrainsRefreshWorker above already carries the fix for.
class TripReminderWorker @JvmOverloads constructor(
    context: Context,
    params: WorkerParameters,
    private val repository: TrainsRepository = defaultRepository(context),
    private val notifier: TrainsNotifier = defaultNotifier(context),
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val trainNumber = inputData.getString(TrainsAutomations.KEY_TRAIN_NUMBER) ?: return Result.success()
        val date = inputData.getString(TrainsAutomations.KEY_DATE)?.let(LocalDate::parse) ?: return Result.success()
        val routeKey = inputData.getString(TrainsAutomations.KEY_ROUTE) ?: return Result.success()
        val minutesBefore = inputData.getLong(TrainsAutomations.KEY_MINUTES_BEFORE, 60)
        fireTripReminder(applicationContext, repository, notifier, routeKey, date, trainNumber, minutesBefore)
        return Result.success()
    }
}

/**
 * The one reminder, fired by whichever trigger gets there first (exact alarm
 * or WorkManager). Re-reads the board: the reminder must carry TODAY's
 * departure time, not the one from when it was saved. Returns false when
 * there was nothing to fire (already fired, or the train is no longer listed
 * today — stay silent, do not guess).
 */
internal suspend fun fireTripReminder(
    context: Context,
    repository: TrainsRepository,
    notifier: TrainsNotifier,
    routeKey: String,
    date: LocalDate,
    trainNumber: String,
    minutesBefore: Long,
): Boolean {
    // The claim moved below the board read (build review, 25 Dec): it used to be the first thing this function did,
    // so a network failure consumed the claim and the reminder for that trip could never fire again - the guard
    // remembered a notification that was never sent. It still runs before the notify and still commits
    // synchronously, so two triggers racing in the same second resolve to exactly one notification.
    val (fromId, toId) = routeKey.split("|").takeIf { it.size == 2 } ?: return false
    val board = runCatching { repository.dayBoardByIds(fromId, toId, date) }.getOrNull()
        ?: return false
    val train = (board as? TrainsUiState.Live)?.board?.onSale?.firstOrNull { it.number == trainNumber }
        ?: (board as? TrainsUiState.Live)?.board?.timetableOnly?.firstOrNull { it.number == trainNumber }
        ?: return false // train no longer listed today: stay silent, do not guess
    if (!TripReminderGuard.claim(context, trainNumber, date)) return false
    notifier.notifyTripReminder(train, minutesBefore)
    return true
}

/**
 * First-to-fire wins, so the exact alarm and the WorkManager nudge can both be
 * scheduled for the same trip without ever notifying twice. The claim is a
 * synchronous commit, so two triggers racing in the same second still resolve
 * to one notification. Keys carry the date and are pruned (older than 7 days)
 * on every claim, so the file never grows.
 */
internal object TripReminderGuard {
    private const val PREFS = "rafeeq_trip_reminders_fired"

    fun claim(context: Context, trainNumber: String, date: LocalDate): Boolean {
        val prefs = eg.rafeeq.app.storage.SealedPrefs.of(context, PREFS)
        val key = "fired:$trainNumber:$date"
        synchronized(this) {
            if (prefs.contains(key)) return false
            // Prune stale claims (older than a week) while we are here.
            val today = LocalDate.now(CAIRO_ZONE)
            val stale = prefs.keys().filter { k ->
                k.removePrefix("fired:").substringAfterLast(":").let { d ->
                    runCatching { LocalDate.parse(d) }.getOrNull()?.isBefore(today.minusDays(7)) ?: false
                }
            }
            stale.forEach { prefs.remove(it) }
            // commit(), not apply(): the claim has to be visible before the
            // notification is posted, or the other trigger fires as well.
            return prefs.putLong(key, System.currentTimeMillis(), commit = true)
        }
    }
}

/** The one stored exact-reminder identity (one followed trip at a time). */
internal data class StoredTripReminder(
    val fromId: String,
    val toId: String,
    val date: LocalDate,
    val trainNumber: String,
    val minutesBefore: Long,
    val triggerEpochMs: Long,
)

/** Persists the scheduled exact reminder in the app's key/value store, so it can be cancelled and re-armed after a reboot. */
internal object TripReminderStore {
    private const val KEY = "rfq_trip_reminder"

    fun save(context: Context, reminder: StoredTripReminder) {
        runCatching {
            PrefsStore(context.applicationContext).set(KEY, JSONObject().apply {
                put("fromId", reminder.fromId)
                put("toId", reminder.toId)
                put("date", reminder.date.toString())
                put("trainNumber", reminder.trainNumber)
                put("minutesBefore", reminder.minutesBefore)
                put("triggerEpochMs", reminder.triggerEpochMs)
            }.toString())
        }
    }

    fun read(context: Context): StoredTripReminder? {
        val raw = PrefsStore(context.applicationContext).get(KEY) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            StoredTripReminder(
                fromId = o.getString("fromId"),
                toId = o.getString("toId"),
                date = LocalDate.parse(o.getString("date")),
                trainNumber = o.getString("trainNumber"),
                minutesBefore = o.optLong("minutesBefore", 60),
                triggerEpochMs = o.getLong("triggerEpochMs"),
            )
        }.getOrNull()
    }

    fun clear(context: Context) {
        runCatching { PrefsStore(context.applicationContext).remove(KEY) }
    }
}

/**
 * The exact-alarm half of the trip reminder. The receiver re-reads the board
 * through the same [fireTripReminder] the worker uses, so an exact reminder
 * and a WorkManager nudge are the same notification from two triggers, not
 * two different reminders. Manifest entry (added alongside the tracking
 * service): `<receiver android:name="eg.rafeeq.trains.TrainReminderReceiver"
 * android:exported="false"/>`. No intent filter — the PendingIntent is
 * explicit, so nothing outside the app can fire it.
 */
class TrainReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val trainNumber = intent.getStringExtra(TrainsAutomations.KEY_TRAIN_NUMBER) ?: return
        val date = intent.getStringExtra(TrainsAutomations.KEY_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
        val routeKey = intent.getStringExtra(TrainsAutomations.KEY_ROUTE) ?: return
        val minutesBefore = intent.getLongExtra(TrainsAutomations.KEY_MINUTES_BEFORE, 60)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                fireTripReminder(
                    context.applicationContext, defaultRepository(context.applicationContext),
                    defaultNotifier(context.applicationContext), routeKey, date, trainNumber, minutesBefore,
                )
            } catch (e: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * Exact-time trip reminders over AlarmManager, through the app's shared
 * [AlarmPlan] (exact when the grant exists, inexact otherwise — but this
 * scheduler never asks AlarmPlan to set an inexact alarm: without the grant
 * the WorkManager nudge IS the reminder, and an inexact alarm on top of it
 * would only add a second, also-late trigger).
 *
 * Returns true only when an exact alarm was actually set. False means "no
 * exact alarm": trigger already past, no grant, or any failure — the caller
 * ([TrainsViewModel.followTrip]) then relies on the WorkManager nudge. Never
 * throws: a reminder that cannot be set exactly must degrade, never crash.
 */
class AlarmTrainReminderScheduler(private val context: Context) : TrainReminderScheduler {

    override fun scheduleExactReminder(train: Train, minutesBefore: Long): Boolean {
        return try {
            val departMs = runCatching {
                java.time.OffsetDateTime.parse(train.departIso).toInstant().toEpochMilli()
            }.getOrNull() ?: runCatching {
                java.time.Instant.parse(train.departIso).toEpochMilli()
            }.getOrNull() ?: return false
            val triggerMs = departMs - minutesBefore * 60_000L
            if (triggerMs <= System.currentTimeMillis()) return false // already inside the window: do not fire late
            if (!ExactAlarms.granted(context)) return false // no grant → WorkManager is the reminder
            val stored = StoredTripReminder(
                fromId = train.from.id, toId = train.to.id, date = train.date,
                trainNumber = train.number, minutesBefore = minutesBefore, triggerEpochMs = triggerMs,
            )
            val pi = pendingFor(context, stored) ?: return false
            if (!AlarmPlan.set(context, triggerMs, pi)) return false
            TripReminderStore.save(context, stored)
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun cancelExactReminder(train: Train) {
        cancelExactReminder(train.number, train.date)
    }

    fun cancelExactReminder(trainNumber: String, date: LocalDate) {
        try {
            val stored = TripReminderStore.read(context)
            // Only the stored reminder can be cancelled by identity: the app
            // follows one trip at a time, so a mismatched identity means this
            // is not the reminder that is armed — leave it alone.
            if (stored == null || stored.trainNumber != trainNumber || stored.date != date) return
            val pi = pendingFor(context, stored) ?: return
            (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.cancel(pi)
            pi.cancel()
        } catch (e: Exception) {
        }
    }

    companion object {
        /** One request code per trip (number + date); the PendingIntent identity is (receiver, action, code, extras). */
        fun requestCode(trainNumber: String, date: LocalDate): Int =
            "trip-reminder:$trainNumber:$date".hashCode()

        internal fun pendingFor(context: Context, stored: StoredTripReminder): PendingIntent? {
            return try {
                val intent = Intent(context, TrainReminderReceiver::class.java).apply {
                    putExtra(TrainsAutomations.KEY_ROUTE, "${stored.fromId}|${stored.toId}")
                    putExtra(TrainsAutomations.KEY_DATE, stored.date.toString())
                    putExtra(TrainsAutomations.KEY_TRAIN_NUMBER, stored.trainNumber)
                    putExtra(TrainsAutomations.KEY_MINUTES_BEFORE, stored.minutesBefore)
                }
                PendingIntent.getBroadcast(
                    context, requestCode(stored.trainNumber, stored.date), intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

/** Weekly summary from the on-device trip + expense log. No network, no external source. */
class WeeklySummaryWorker @JvmOverloads constructor(
    context: Context,
    params: WorkerParameters,
    private val repository: TrainsRepository = defaultRepository(context),
    private val notifier: TrainsNotifier = defaultNotifier(context),
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val week = repository.lastWeekTripSummary()
        if (week.tripCount == 0 && week.totalSpentEgp == 0.0) {
            return Result.success() // no trips, no summary — never send an empty notification
        }
        notifier.notifyWeeklySummary(week)
        return Result.success()
    }
}

// ── Seams the coordinator wires to the real app ──────────────────────────────

/** One detected change on a saved route, for the change alert. Seat counts are never diffed. */
data class RouteChange(
    val kind: Kind,
    val trainNumber: String,
    val detailAr: String, // e.g. "أصبح 150 ج بدل 120 ج" / "تغيّر ميعاد القيام إلى 08:15"
) {
    enum class Kind { FARE_CHANGED, TRAIN_ADDED, TRAIN_REMOVED, TIME_CHANGED }
}

data class WeekTripSummary(
    val tripCount: Int,
    val totalSpentEgp: Double,
    val mostUsedRouteAr: String?,
)

interface TrainsNotifier {
    fun notifyRouteChanged(route: SavedRoute, changes: List<RouteChange>)
    fun notifyTripReminder(train: Train, minutesBefore: Long)
    fun notifyWeeklySummary(summary: WeekTripSummary)
    fun notifyApproaching(stationNameAr: String, distanceMetres: Int, etaMin: Int?)
    fun notifyArrived(stationNameAr: String)

    /** The tracked trip reached its alighting station: «وصلت {destination} — انتهت الرحلة». */
    fun notifyTripEnded(destinationAr: String)
}

/**
 * Exact-timing reminder, implemented by [AlarmTrainReminderScheduler]:
 * AlarmManager through the app's shared [AlarmPlan], exact only when the
 * SCHEDULE_EXACT_ALARM grant exists (the manifest declares it; the user grants
 * it from system settings — the app never demands it). Without the grant the
 * WorkManager nudge ([TrainsAutomations.scheduleTripReminder]) IS the reminder,
 * and [scheduleExactReminder] returns false so the caller knows. The exact
 * alarm is the on-time trigger; WorkManager stays scheduled alongside it as
 * the reboot safety net, and [TripReminderGuard] keeps the two from ever
 * notifying twice. [cancelExactReminder] has a default no-op so a scheduler
 * that only ever sets WorkManager work stays compilable.
 */
interface TrainReminderScheduler {
    /** Sets the exact alarm. Returns true only when an exact alarm was actually set. Never throws. */
    fun scheduleExactReminder(train: Train, minutesBefore: Long): Boolean

    /** Cancels the exact alarm for this trip, if one was set. Never throws. */
    fun cancelExactReminder(train: Train) {}
}

// Wired by TrainsWiring.kt (TrainsGraph): the process-wide Room
// repository and the NotificationManager notifier. These used to throw;
// the workers and the tracking service call them as defaults.
internal fun defaultRepository(context: Context): TrainsRepository =
    TrainsGraph.repository(context)

internal fun defaultNotifier(context: Context): TrainsNotifier =
    TrainsGraph.notifier(context)
