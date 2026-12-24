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
import android.location.Location
import android.os.Build
import android.os.IBinder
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
import java.time.Instant

/**
 * Foreground trip-tracking service, modelled on the Egypt Transport reference
 * app's LocationTrackingService ("You are approaching station: %1$s",
 * "You have arrived").
 *
 * Behaviour:
 * - Started by the user from a train card ("تتبّع رحلتي") and stopped by the
 *   user, or automatically when the trip ends (alighting station reached, or
 *   scheduled arrival + 30 min with no GPS movement). It NEVER runs in the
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
 *   <service android:name=".trains.TrainTrackingService"
 *       android:foregroundServiceType="location" android:exported="false" />
 * The service must NOT be started without the user granting fine location first;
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
        const val ACTION_STOP = "eg.rafeeq.trains.ACTION_STOP_TRACKING"

        fun start(context: Context, train: Train) {
            val intent = Intent(context, TrainTrackingService::class.java).apply {
                putExtra(EXTRA_TRAIN_NUMBER, train.number)
                putExtra(EXTRA_DATE, train.date.toString())
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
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
    private var lastFixAt: Instant? = null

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
            stopSelf()
            return START_NOT_STICKY
        }
        // A restart with a null intent (the system re-delivering START_STICKY) has nothing to track: stop the
        // service instead of leaving it running without a foreground notification (Gemini review, 23 Dec).
        val number = intent?.getStringExtra(EXTRA_TRAIN_NUMBER) ?: run { stopSelf(); return START_NOT_STICKY }
        val ongoing = ongoingNotification(NotificationsChrome.trIn(this, "جارٍ تتبّع القطار {number}…", mapOf("number" to number)))
        // The three-argument startForeground arrived in API 29; minSdk is 24, so Android 7-9 would throw
        // NoSuchMethodError here. ListenPlaybackService already guards the same call the same way.
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, ongoing, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, ongoing)
        }
        scope.launch {
            // Resolve the train from the repository (today's board) — the service
            // never trusts extras beyond number + date.
            val today = java.time.LocalDate.now(CAIRO_ZONE)
            // A malformed extra must not take the app down on the main dispatcher.
            val date = intent.getStringExtra(EXTRA_DATE)
                ?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
                ?: today
            val board = repository.dayBoardByIds(
                // from/to are resolved from the saved trip, not from the intent:
                // the coordinator passes them via the repository's "followed trip" store.
                repository.followedTrip()?.from?.id ?: return@launch stopSelf(),
                repository.followedTrip()?.to?.id ?: return@launch stopSelf(),
                date,
            )
            val found = (board as? TrainsUiState.Live)?.board?.onSale?.firstOrNull { it.number == number }
                ?: (board as? TrainsUiState.Live)?.board?.timetableOnly?.firstOrNull { it.number == number }
            if (found == null) {
                stopSelf() // train not running today: stay silent, do not track a ghost
                return@launch
            }
            train = found
            stops = repository.trainStops(found) ?: found.stops
            startLocationUpdates()
        }
        return START_STICKY
    }

    private fun onFix(location: Location) {
        val current = train ?: return
        // lastFixAt was written and never read (main, 24 Dec): a session that lost the train an hour ago kept
        // running - a foreground notification, GPS and a wake lock for a trip nobody is on. A gap of an hour
        // between fixes ends the session instead.
        val previous = lastFixAt
        val now = Instant.now()
        if (previous != null && java.time.Duration.between(previous, now).toMinutes() >= 60) {
            stopSelf()
            return
        }
        lastFixAt = now
        val fix = GpsFix(location.latitude, location.longitude, Instant.now(), location.accuracy)
        val eval = TripTracker.evaluate(current, stops, fix, trackerState)
        _position.value = eval.position
        for (event in eval.events) {
            when (event) {
                is TripUpdate.Approaching -> notifier.notifyApproaching(
                    event.station.station?.displayAr() ?: "",
                    event.distanceMetres, event.etaMin,
                )
                is TripUpdate.Arrived -> {
                    notifier.notifyArrived(event.station.station?.displayAr() ?: NotificationsChrome.trIn(this, "المحطة"))
                    if (event.station.stationId == current.to.id) {
                        notifier.notifyTripEnded(current.to.displayAr())
                        // Trip over, for real this time: the GPS says the rider is
                        // at the alighting station. Upsert the trip-log entry the
                        // follow already wrote (same label: route + number + date),
                        // moving its timestamp to the completion time — never a
                        // second entry for the same trip. NonCancellable: stopSelf()
                        // below destroys this service and cancels its scope, and
                        // the log write must still land. A failure to log must
                        // never stop the service from stopping.
                        scope.launch(kotlinx.coroutines.NonCancellable) { runCatching { repository.logTrip(current) } }
                        stopSelf() // alighting station reached: trip over, stop tracking
                    }
                }
                is TripUpdate.Delayed -> Unit // shown on the tracking card only; no push spam for delays
                is TripUpdate.Departed -> Unit
                is TripUpdate.TripEnded -> stopSelf()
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
            next == null -> NotificationsChrome.trIn(this, "الرحلة شغالة — بانتظار المحطة التالية")
            position.distanceToNextStopMetres != null -> NotificationsChrome.trIn(
                this, "المحطة التالية: {station} — {distance} م",
                mapOf("station" to next, "distance" to position.distanceToNextStopMetres),
            )
            position.etaToNextStopMin != null -> NotificationsChrome.trIn(
                this, "المحطة التالية: {station} — بعد {eta} دقيقة",
                mapOf("station" to next, "eta" to position.etaToNextStopMin),
            )
            else -> NotificationsChrome.trIn(this, "المحطة التالية: {station}", mapOf("station" to next))
        }
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(NOTIFICATION_ID, ongoingNotification(text))
    }

    override fun onDestroy() {
        try { fused.removeLocationUpdates(locationCallback) } catch (_: Exception) { }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
