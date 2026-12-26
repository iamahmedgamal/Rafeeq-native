package eg.rafeeq.app.config

import android.content.Context
import eg.rafeeq.app.core.AndroidHttp
import eg.rafeeq.app.core.Http
import eg.rafeeq.app.datapacks.DataPacks
import eg.rafeeq.app.storage.SealedPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import org.json.JSONObject

/**
 * Observable cached dashboard settings. The public live-control endpoint is the existing dashboard's
 * real home card/order/banner/state source; the separate remote-config pack remains the optional
 * catalog/points floor. Startup and resume only, no screen reads from network or direct Firestore.
 */
object RemoteConfigStore {
    const val PACK_ID = "remote-config"
    private const val PREFS = "dashboard_live_control"
    private const val KEY_PAYLOAD = "validated_config"
    private const val KEY_SUCCESS = "last_success"
    private const val KEY_ATTEMPT = "last_attempt"
    private val gate = Mutex()

    private val _state = MutableStateFlow(RemoteConfig.BUNDLED)
    val state: StateFlow<RemoteConfig> = _state.asStateFlow()
    fun current(): RemoteConfig = _state.value

    fun refresh(context: Context): RemoteConfig {
        val loaded = load(context)
        _state.value = loaded
        return loaded
    }

    fun load(context: Context): RemoteConfig {
        val base = runCatching {
            remoteConfig(DataPacks.readInstalledText(context, PACK_ID)?.let(::JSONObject))
        }.getOrNull() ?: RemoteConfig.BUNDLED
        val live = runCatching {
            SealedPrefs.of(context, PREFS).getStringOrNull(KEY_PAYLOAD)?.let(::JSONObject)
                ?.let(LiveControlBridge::parse)
        }.getOrNull()
        return if (live == null) base else LiveControlBridge.merge(base, live)
    }

    fun checkLiveAsync(context: Context) {
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch { syncLive(app, AndroidHttp()) }
    }

    suspend fun syncLive(context: Context, http: Http, now: Long = System.currentTimeMillis()): Boolean {
        if (!gate.tryLock()) return false
        try {
            val prefs = SealedPrefs.of(context, PREFS)
            if (!LiveControlBridge.shouldFetch(now, prefs.getLong(KEY_SUCCESS, 0L), prefs.getLong(KEY_ATTEMPT, 0L))) return false
            prefs.putLong(KEY_ATTEMPT, now)
            val response = http.getJson(LiveControlBridge.PATH) ?: return false
            val live = LiveControlBridge.parse(response) ?: return false
            if (!prefs.putString(KEY_PAYLOAD, LiveControlBridge.cachePayload(live), commit = true)) return false
            prefs.putLong(KEY_SUCCESS, now)
            refresh(context)
            return true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Last-known-good on disk/StateFlow stays in force; the attempt stamp bounds retries.
            return false
        } finally {
            gate.unlock()
        }
    }
}
