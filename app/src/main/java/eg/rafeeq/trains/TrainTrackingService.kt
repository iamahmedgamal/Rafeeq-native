package eg.rafeeq.trains

import eg.rafeeq.app.i18n.NotificationsChrome

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.pm.PackageManager
import android.Manifest
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import eg.rafeeq.app.R
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.Instant

/**
 * Foreground trip-tracking service, modelled on the Egypt Transport reference
 * app's LocationTrackingService ("You are approaching station: %1$s",
 * "You have arrived").
 *
 * Behaviour:
 * - Started by the user from a train card ("تتبّع رحلتي") and stopped by the
 *   user, or automatically when the trip ends (alighting station reached, or
 *   five minutes without a usable fix, or the 24-hour hard session cap). It NEVER runs in the
 *   background uninvited and never tracks when no trip is being followed.
 * - Location updates: balanced power, 30 s interval, 10 s fastest — a train
 *   moves ~1–2 km in 30 s, which is fine for a 2 km approaching radius and
 *   keeps battery use modest. No continuous high-accuracy polling.
 * - Every fix goes through [TripTracker.evaluate] (pure logic, unit-tested);
 *   this service only owns location, notifications and lifecycle.
 * - The persistent notification shows the next station + ETA and a Stop action.
 *   Approaching/arrived alerts are separate notifications on the trip channel.
 *
 * Manifest + permissions (coordinator: add to AndroidManifest.xml):
 *   <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
 *   <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
 *   <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
 *   <uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />
 *   <uses-permission android:name="android.permission.POST_NOTIFICATIONS" /> (Android 13+)
 *   <service android:name="eg.rafeeq.trains.TrainTrackingService"
 *       android:foregroundServiceType="location" android:exported="false" />
 * These declarations are intentionally absent in the current Play/website candidate. No tracking
 * UI starts this service today. The service must NOT be re-enabled without separate explicit opt-in,
 * a Play foreground-service declaration review and accurate-copy/stop UX. It must not be started
 * without the user granting fine location first;
 * the UI asks (with the "why" in words) and offers the trip's schedule view
 * instead when denied — tracking is an enhancement, never a gate.
 * Android 14+: foregroundServiceType="location" is mandatory for this use.
 */
class TrainTrackingService : Service() {

    companion object {
        const val CHANNEL_TRIP = "trains-trip-tracking"
        const val NOTIFICATION_ID = 4201
        const val EXTRA_TRAIN_NUMBER = "train_number"
        const val EXTRA_DATE = "date" // yyyy-MM-dd
        private const val EXTRA_FROM = "from"
        private const val EXTRA_TO = "to"
        private const val EXTRA_DEPART = "depart"
        const val ACTION_STOP = "eg.rafeeq.trains.ACTION_STOP_TRACKING"

        /** Old follow/reminder call sites intentionally cannot start GPS. A future tracking
         * screen may pass true only after an explicit per-trip user decision. */
        fun start(context: Context, train: Train, explicitPersonalTrackingConsent: Boolean = false) {
            if (!explicitPersonalTrackingConsent) return
            if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
            val intent = Intent(context, TrainTrackingService::class.java).apply {
                putExtra(EXTRA_TRAIN_NUMBER, train.number)
                putExtra(EXTRA_DATE, train.date.toString())
                putExtra(EXTRA_FROM, train.from.id)
                putExtra(EXTRA_TO, train.to.id)
                putExtra(EXTRA_DEPART, train.departIso)
            }
            // This candidate parks the service (no declaration). Never crash or silently
            // start tracking because another screen accidentally invokes the dormant method.
            try {
                context.packageManager.getServiceInfo(intent.component!!, 0)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: PackageManager.NameNotFoundException) {
                return
            } catch (_: SecurityException) {
                return
            } catch (_: IllegalStateException) {
                return // Android prohibits an FGS start from many background states.
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TrainTrackingService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var fused: FusedLocationProviderClient
    private lateinit var notifier: TrainsNotifier
    private lateinit var repository: TrainsRepository

    private val _position = MutableStateFlow<LivePosition?>(null)
    val position: StateFlow<LivePosition?> = _position.asStateFlow()

    private var train: Train? = null
    private var stops: List<TrainStop> = emptyList()
    private val trackerState = TrackerState()
    private var startedElapsedMs: Long? = null
    private var lastUsableFixElapsedMs: Long? = null
    private var routeIds: Pair<String, String>? = null
    private var ending = false

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location: Location = result.lastLocation ?: return
            onFix(location)
        }
    }

    override fun onCreate() {
        super.onCreate()
        fused = LocationServices.getFusedLocationProviderClient(this)
        // Wired by the coordinator (DI graph); see TrainsAutomations.kt placeholders.
        repository = defaultRepository(this)
        notifier = defaultNotifier(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ending = true
            stopSelf()
            return START_NOT_STICKY
        }
        // A restart with a null intent (the system re-delivering START_STICKY) has nothing to track: stop the
        // service instead of leaving it running without a foreground notification (Gemini review, 23 Dec).
        val number = intent?.getStringExtra(EXTRA_TRAIN_NUMBER) ?: run { stopSelf(); return START_NOT_STICKY }
        if (startedElapsedMs != null) return START_NOT_STICKY // explicit stop before another session
        val fromId = intent.getStringExtra(EXTRA_FROM) ?: run { stopSelf(); return START_NOT_STICKY }
        val toId = intent.getStringExtra(EXTRA_TO) ?: run { stopSelf(); return START_NOT_STICKY }
        val departure = TripTracker.parseInstantOrNull(intent.getStringExtra(EXTRA_DEPART))
            ?: run { stopSelf(); return START_NOT_STICKY }
        val date = intent.getStringExtra(EXTRA_DATE)?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
            ?: run { stopSelf(); return START_NOT_STICKY }
        if (!finePermission() || fromId == toId || departure.isAfter(Instant.now().plusSeconds(15 * 60))) {
            stopSelf()
            return START_NOT_STICKY
        }
        routeIds = fromId to toId
        if (!isCurrentRoute()) { stopSelf(); return START_NOT_STICKY }
        startedElapsedMs = SystemClock.elapsedRealtime()
        val ongoing = ongoingNotification(NotificationsChrome.trIn(this, "جارٍ تتبّع القطار {number}…", mapOf("number" to number)))
        // The three-argument startForeground arrived in API 29; minSdk is 24, so Android 7-9 would throw
        // NoSuchMethodError here. ListenPlaybackService already guards the same call the same way.
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, ongoing, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIFICATION_ID, ongoing)
            }
        } catch (_: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        } catch (_: IllegalStateException) {
            stopSelf()
            return START_NOT_STICKY
        } catch (_: IllegalArgumentException) {
            stopSelf() // A mismatched or missing location service type is not consent.
            return START_NOT_STICKY
        }
        // Watchdog never depends on another location callback. A permission revoke, unfollow,
        // sign-out route clear or lost GPS stops resources even if the provider goes silent.
        scope.launch {
            while (isActive) {
                delay(15_000L)
                val started = startedElapsedMs ?: break
                if (!finePermission() || !isCurrentRoute() ||
                    TripTracker.sessionExpired(started, lastUsableFixElapsedMs, SystemClock.elapsedRealtime())) {
                    ending = true
                    stopSelf()
                    break
                }
            }
        }
        scope.launch {
            // Reconcile number, route, date AND departure: a train number alone is not
            // a journey identity, and silently substituting another departure is incorrect.
            val state = runCatching { repository.dayBoardByIds(fromId, toId, date) }.getOrNull()
            val board = (state as? TrainsUiState.Live)?.board
            val found = board?.let { (it.onSale + it.timetableOnly) }?.singleOrNull {
                it.number == number && it.date == date &&
                    it.from.id == fromId && it.to.id == toId &&
                    TripTracker.parseInstantOrNull(it.departIso) == departure
            }
            if (!isActive || ending || found == null || !isCurrentRoute() || !finePermission()) {
                stopSelf()
                return@launch
            }
            train = found
            stops = runCatching { repository.trainStops(found) }.getOrNull() ?: found.stops
            val now = Instant.now()
            val scheduledArrival = TripTracker.parseInstantOrNull(found.arriveIso)
            if (!isActive || ending || stops.isEmpty() || scheduledArrival == null ||
                scheduledArrival.plusSeconds(6 * 60 * 60).isBefore(now) || !isCurrentRoute()) {
                stopSelf()
                return@launch
            }
            startLocationUpdates()
        }
        return START_NOT_STICKY
    }

    private fun finePermission(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun isCurrentRoute(): Boolean = repository.followedTrip()?.let { route ->
        routeIds == (route.from.id to route.to.id)
    } == true

    private fun onFix(location: Location) {
        val current = train ?: return
        if (ending || !finePermission() || !isCurrentRoute()) {
            stopSelf()
            return
        }
        val elapsedMs = SystemClock.elapsedRealtime()
        val started = startedElapsedMs ?: return
        if (TripTracker.sessionExpired(started, lastUsableFixElapsedMs, elapsedMs)) {
            stopSelf()
            return
        }
        val now = Instant.now()
        // Android's monotonic timestamp describes WHEN the provider measured this fix.
        // Receiving an old cached location now does not make that measurement current.
        val measuredElapsedMs = location.elapsedRealtimeNanos / 1_000_000L
        val ageNanos = SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos
        // No cached measurement from before consent; repeating one provider fix must
        // not extend a session or bring back a stale alert.
        if (measuredElapsedMs < started ||
            measuredElapsedMs <= (lastUsableFixElapsedMs ?: Long.MIN_VALUE) ||
            ageNanos < 0L || ageNanos / 1_000_000L > TripTracker.MAX_FIX_AGE_MS) return
        val fix = GpsFix(location.latitude, location.longitude, now.minusNanos(ageNanos),
            location.accuracy.takeIf { location.hasAccuracy() })
        if (!TripTracker.usableFix(fix, now)) return
        lastUsableFixElapsedMs = measuredElapsedMs
        val eval = TripTracker.evaluate(current, stops, fix, trackerState, now)
        _position.value = eval.position
        for (event in eval.events) {
            when (event) {
                is TripUpdate.Approaching -> notifier.notifyApproaching(
                    event.station.station?.displayAr() ?: "",
                    event.distanceMetres, null, // schedule time is not a GPS ETA
                )
                is TripUpdate.Arrived -> {
                    notifier.notifyArrived(event.station.station?.displayAr() ?: NotificationsChrome.trIn(this, "المحطة"))
                    if (event.station.stationId == current.to.id) {
                        notifier.notifyTripEnded(current.to.displayAr())
                        // The followed-trip entry already exists. Stop immediately rather
                        // than letting an uncancellable completion write run after account
                        // sign-out or a newly selected route. No raw location is persisted.
                        ending = true
                        stopSelf()
                        return
                    }
                }
                is TripUpdate.Delayed -> Unit // shown on the tracking card only; no push spam for delays
                is TripUpdate.Departed -> Unit
                is TripUpdate.TripEnded -> { ending = true; stopSelf(); return }
            }
        }
        updateOngoingNotification(eval.position)
    }

    private fun startLocationUpdates() {
        val request = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 30_000L)
            .setMinUpdateIntervalMillis(10_000L)
            .build()
        try {
            fused.requestLocationUpdates(request, locationCallback, mainLooper)
                .addOnFailureListener { stopSelf() }
        } catch (e: SecurityException) {
            stopSelf() // permission revoked mid-trip: stop cleanly, never crash
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_TRIP, NotificationsChrome.trIn(this, "تتبّع الرحلات"), NotificationManager.IMPORTANCE_LOW).apply {
                description = NotificationsChrome.trIn(this@TrainTrackingService, "تنبيهات اقتراب المحطات أثناء رحلة قطار تتتبعها")
            },
        )
    }

    private fun ongoingNotification(text: String): Notification {
        val stopIntent = PendingIntent.getService(
            this, 0,
            Intent(this, TrainTrackingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_TRIP)
            .setContentTitle(NotificationsChrome.trIn(this, "تتبّع رحلة القطار"))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_stat_rafeeq)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, NotificationsChrome.trIn(this, "إيقاف التتبّع"), stopIntent)
            .build()
    }

    private fun updateOngoingNotification(position: LivePosition) {
        val next = position.nextStop?.station?.displayAr()
        val text = when {
            next == null || position.kind == LivePosition.Kind.SCHEDULE_ESTIMATE -> NotificationsChrome.trIn(this, "الرحلة شغالة — بانتظار المحطة التالية")
            position.distanceToNextStopMetres != null -> NotificationsChrome.trIn(
                this, "المحطة التالية: {station} — {distance} م",
                mapOf("station" to next, "distance" to position.distanceToNextStopMetres),
            )
            else -> NotificationsChrome.trIn(this, "المحطة التالية: {station}", mapOf("station" to next))
        }
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(NOTIFICATION_ID, ongoingNotification(text))
    }

    override fun onDestroy() {
        try { fused.removeLocationUpdates(locationCallback) } catch (_: Exception) { }
        scope.cancel()
        _position.value = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
