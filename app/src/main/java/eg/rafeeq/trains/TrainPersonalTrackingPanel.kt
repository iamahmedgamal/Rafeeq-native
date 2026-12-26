package eg.rafeeq.trains

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import kotlinx.coroutines.delay
import java.time.Instant

/** Personal (not public train) GPS, only while this card is visible, after a per-trip tap.
 *  No service, notification, Firebase, network, persistence or raw-location output. */
@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
@Composable
internal fun TrainPersonalTrackingPanel(train: Train, stops: List<TrainStop>?) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val ride = remember(train) { CrowdRide.from(train) }
    val route = remember(train, stops) {
        val ordered = stops.orEmpty().sortedBy { it.orderIndex }
        val from = ordered.singleOrNull { it.stationId == train.from.id }
        val to = ordered.singleOrNull { it.stationId == train.to.id }
        if (from != null && to != null && from.orderIndex < to.orderIndex &&
            ordered.map { it.orderIndex }.distinct().size == ordered.size)
            ordered.filter { it.orderIndex in from.orderIndex..to.orderIndex } else emptyList()
    }
    var now by remember(train) { mutableStateOf(Instant.now()) }
    var active by remember(train, route) { mutableStateOf(false) }
    var pending by remember(train, route) { mutableStateOf(false) }
    var position by remember(train, route) { mutableStateOf<LivePosition?>(null) }
    var message by remember(train, route) { mutableStateOf<String?>(null) }
    val canTrack = ride?.activeAt(now) == true && route.count { it.station?.hasVerifiedCoordinates == true } >= 2
    fun fine() = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun stop(reason: String? = null) {
        active = false
        pending = false
        position = null
        message = reason
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (pending && fine() && canTrack && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            active = true
            message = null
        } else if (pending) {
            stop("الموقع الدقيق مطلوب للمتابعة على جهازك.")
        }
        pending = false
    }
    DisposableEffect(lifecycle, train, route) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) stop()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(active, route, train) {
        if (!active) return@DisposableEffect onDispose {}
        val manager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as? LocationManager
        val state = TrackerState()
        val started = SystemClock.elapsedRealtime()
        var lastFix: Long? = null
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (!active || !fine() || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    stop()
                    return
                }
                val measured = location.elapsedRealtimeNanos / 1_000_000L
                val ageNanos = SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos
                val mock = if (Build.VERSION.SDK_INT >= 31) location.isMock else location.isFromMockProvider
                if (mock || measured < started || measured <= (lastFix ?: Long.MIN_VALUE) ||
                    ageNanos < 0L || ageNanos / 1_000_000L > TripTracker.MAX_FIX_AGE_MS) return
                val wall = Instant.now()
                now = wall
                val fix = GpsFix(location.latitude, location.longitude, wall.minusNanos(ageNanos),
                    location.accuracy.takeIf { location.hasAccuracy() })
                if (!TripTracker.usableFix(fix, wall)) return
                lastFix = measured
                position = TripTracker.evaluate(train, route, fix, state, wall).position
            }
            override fun onProviderDisabled(provider: String) { stop("الموقع مش متاح دلوقتي.") }
            override fun onProviderEnabled(provider: String) {}
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        // Remove synchronously on backgrounding; a stopped Activity may not recompose.
        val stopObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                runCatching { manager?.removeUpdates(listener) }
                stop()
            }
        }
        lifecycle.addObserver(stopObserver)
        try {
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) ||
                manager == null || !fine() || !manager.isProviderEnabled(LocationManager.GPS_PROVIDER))
                stop("الموقع مش متاح دلوقتي.")
            else manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 10_000L, 0f, listener, Looper.getMainLooper())
        } catch (_: SecurityException) { stop("الموقع الدقيق مطلوب للمتابعة على جهازك.") }
          catch (_: IllegalArgumentException) { stop("الموقع مش متاح دلوقتي.") }
        onDispose {
            lifecycle.removeObserver(stopObserver)
            runCatching { manager?.removeUpdates(listener) }
        }
    }
    LaunchedEffect(active, train, route) {
        val start = SystemClock.elapsedRealtime()
        while (true) {
            now = Instant.now()
            if (active) {
                val last = position?.updatedAt
                if (ride?.activeAt(now) != true || !fine() ||
                    SystemClock.elapsedRealtime() - start >= TripTracker.MAX_SESSION_MS ||
                    (last == null && SystemClock.elapsedRealtime() - start >= TripTracker.NO_VALID_FIX_TIMEOUT_MS) ||
                    (last != null && java.time.Duration.between(last, now).toMillis() >= TripTracker.NO_VALID_FIX_TIMEOUT_MS)) {
                    stop("المتابعة وقفت لعدم توفر موقع حديث أو انتهاء الرحلة.")
                }
            }
            delay(15_000)
        }
    }
    val gps = position?.takeIf { it.kind == LivePosition.Kind.GPS &&
        java.time.Duration.between(it.updatedAt, now).toMillis() in 0L..TripTracker.MAX_FIX_AGE_MS }
    RfCard(modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(TransitServicesChrome.tr("متابعة رحلتي على الموبايل"))
            MutedText(TransitServicesChrome.tr("المتابعة بتستخدم موقع موبايلك هنا بس، مش موقع القطار الرسمي. موقعك مش بيتشارك وبتقف المتابعة لما تخرج من الشاشة."))
            if (active) {
                val station = gps?.nextStop?.station
                if (station != null) {
                    Text(TransitServicesChrome.tr("موقعك قريب من {station}", mapOf("station" to station.displayName())))
                } else MutedText(TransitServicesChrome.tr("لسه مفيش موقع حديث قريب من محطة مؤكدة."))
                RfButtonSecondary(TransitServicesChrome.tr("إيقاف المتابعة"), { stop() }, Modifier.fillMaxWidth())
            } else if (canTrack) {
                RfButtonSecondary(TransitServicesChrome.tr("ابدأ المتابعة"), {
                    if (fine()) { active=true; message=null }
                    else { pending=true; permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
                }, Modifier.fillMaxWidth())
            } else MutedText(TransitServicesChrome.tr("المتابعة متاحة وقت الرحلة لما يكون فيه محطات كفاية بإحداثيات مؤكدة."))
            message?.let { MutedText(TransitServicesChrome.tr(it)) }
        }
    }
}
