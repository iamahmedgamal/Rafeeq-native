package eg.rafeeq.trains

import android.content.Context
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
import kotlinx.coroutines.flow.firstOrNull
import java.time.Duration
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Free automations for trains / transit (Ahmed, 2026-12-09 19:41 EET: any
 * automation is fine as long as it is free — nothing paid, nothing Play-blocking).
 *
 * Everything here runs on WorkManager + local notifications: no paid service, no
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
 * 2. [TripReminderWorker] — one-time reminder before a saved trip.
 *    WorkManager one-time work with an initial delay. It is NOT exact: the OS may
 *    deliver it minutes late under Doze. For a train that leaves in 30 minutes
 *    that is acceptable for a "leave now" nudge, NOT for a "train in 5 minutes"
 *    alarm. Exact timing needs AlarmManager + SCHEDULE_EXACT_ALARM (see
 *    [TrainReminderScheduler] note); that permission is Play-allowed for
 *    user-facing reminders, but the user must grant it — the WorkManager path is
 *    the default that works with no permission at all.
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
 * No exact-alarm permission is requested by default (see (2)).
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
}

/** Daily refresh of saved routes: re-read ENR boards + timetables + fare bands, diff, notify on change. */
class TrainsRefreshWorker(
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
            val fresh = repository.refreshDayBoard(route.from, route.to, today)
            when (fresh) {
                is TrainsUiState.Live -> {
                    // Diff against the board we had before the refresh (repository returns it).
                    val changes = repository.diffAgainstPrevious(route, fresh.board)
                    if (changes.isNotEmpty()) notifier.notifyRouteChanged(route, changes)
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

/** Reminder before a saved trip ("your train leaves in an hour — leave now"). */
class TripReminderWorker(
    context: Context,
    params: WorkerParameters,
    private val repository: TrainsRepository = defaultRepository(context),
    private val notifier: TrainsNotifier = defaultNotifier(context),
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val trainNumber = inputData.getString(TrainsAutomations.KEY_TRAIN_NUMBER) ?: return Result.success()
        val date = inputData.getString(TrainsAutomations.KEY_DATE)?.let(LocalDate::parse) ?: return Result.success()
        val routeKey = inputData.getString(TrainsAutomations.KEY_ROUTE) ?: return Result.success()
        val (fromId, toId) = routeKey.split("|").takeIf { it.size == 2 } ?: return Result.success()
        val minutesBefore = inputData.getLong(TrainsAutomations.KEY_MINUTES_BEFORE, 60)
        // Re-read the board: the reminder must carry TODAY's departure time, not the one from when it was saved.
        val board = repository.dayBoardByIds(fromId, toId, date)
        val train = (board as? TrainsUiState.Live)?.board?.onSale?.firstOrNull { it.number == trainNumber }
            ?: (board as? TrainsUiState.Live)?.board?.timetableOnly?.firstOrNull { it.number == trainNumber }
        if (train == null) return Result.success() // train no longer listed today: stay silent, do not guess
        notifier.notifyTripReminder(train, minutesBefore)
        return Result.success()
    }
}

/** Weekly summary from the on-device trip + expense log. No network, no external source. */
class WeeklySummaryWorker(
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
}

/**
 * Exact-timing reminder (optional upgrade, NOT the default).
 * If the app ever needs "train in 10 minutes" precision, use AlarmManager with
 * SCHEDULE_EXACT_ALARM: declare it, explain it in the Play Data Safety /
 * permissions rationale as a user-set trip reminder, and fall back to
 * [TrainsAutomations.scheduleTripReminder] when the user denies it. Do NOT
 * request exact alarms by default — WorkManager covers the 60-minute nudge.
 */
interface TrainReminderScheduler {
    fun scheduleExactReminder(train: Train, minutesBefore: Long): Boolean
}

// Placeholders the coordinator replaces with the app's real graph (DI / manual wiring).
internal fun defaultRepository(context: Context): TrainsRepository =
    throw IllegalStateException("Wire TrainsRepository in the app's DI graph; see TRAINS_PLAN.md §6")

internal fun defaultNotifier(context: Context): TrainsNotifier =
    throw IllegalStateException("Wire TrainsNotifier (NotificationManager channels) in the app's DI graph")
