package eg.rafeeq.app.core

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/** One position fix. Screens never touch Android location APIs; they ask a LocationProvider. */
data class GeoFix(val lat: Double, val lng: Double, val accuracyM: Float? = null, val timeMs: Long = 0L)

/** Location seam (prayer GPS mode, nearest-station, weather). `permitted` is false until the user grants location; no fix is ever invented. */
interface LocationProvider {
    val permitted: Boolean
    /** GRANTED / DENIED / UNKNOWN. Defaults to a plain reading of [permitted] so existing sources keep working. */
    val state: PermState get() = if (permitted) PermState.GRANTED else PermState.UNKNOWN
    suspend fun current(): GeoFix?
    /** Ask the user for location permission (system dialog). Call only from a user action that needs the place (GPS prayer mode, nearest office/school). Returns whether it is now granted. */
    suspend fun requestPermission(): Boolean = permitted
}

/** Default: no location. Tests use FixedLocation. */
object NoLocation : LocationProvider {
    override val permitted = false
    override suspend fun requestPermission() = false
    override suspend fun current(): GeoFix? = null
}

class FixedLocation(
    private val fix: GeoFix?,
    override val permitted: Boolean = fix != null,
    override val state: PermState = if (permitted) PermState.GRANTED else PermState.UNKNOWN
) : LocationProvider {
    override suspend fun current(): GeoFix? = if (permitted) fix else null
}

/**
 * Platform implementation on android.location only (no Play services, no keys). It needs the location permission in the manifest,
 * which is NOT added here: see the report. Without the permission `permitted` is false and current() returns null.
 */
class AndroidLocationProvider(private val context: Context, private val askUser: (suspend () -> Boolean)? = null) : LocationProvider {
    /** True once an ask came back refused in this session; Android cannot tell "never asked" from "refused"
     *  without an Activity, so that is the honest answer the card acts on. */
    private var refused = false
    override val state: PermState get() = when { granted -> PermState.GRANTED; refused -> PermState.DENIED; else -> PermState.UNKNOWN }
    override suspend fun requestPermission(): Boolean {
        if (granted) return true
        val ok = askUser?.invoke() ?: false
        if (!ok) refused = true
        return ok
    }
    private val granted get() =
        context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
        context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
    override val permitted get() = granted

    @SuppressLint("MissingPermission")
    override suspend fun current(): GeoFix? {
        if (!granted) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = lm.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
        val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 10 * 60_000L) return last.toFix()
        if (Build.VERSION.SDK_INT >= 30 && providers.isNotEmpty()) {
            val fresh = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val signal = CancellationSignal()
                    val executor = Executors.newSingleThreadExecutor()
                    cont.invokeOnCancellation {
                        signal.cancel()
                        executor.shutdownNow()
                    }
                    try {
                        lm.getCurrentLocation(providers.first(), signal, executor) { loc ->
                            executor.shutdown()
                            if (cont.isActive) cont.resume(loc)
                        }
                    } catch (e: Exception) {
                        executor.shutdown()
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
            if (fresh != null) return fresh.toFix()
        }
        // A last-known fix of any age can be another city from days ago; prayer times for it
        // would be a wrong-place lie. Two hours is the oldest fix still called "current".
        return last?.takeIf { System.currentTimeMillis() - it.time < 2 * 60 * 60_000L }?.toFix()
    }
    private fun Location.toFix() = GeoFix(latitude, longitude, if (hasAccuracy()) accuracy else null, time)
}
