package eg.rafeeq.app.config

import android.content.Context
import eg.rafeeq.app.datapacks.DataPacks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * Observable holder for the installed `remote-config` pack.
 *
 * The pack arrives via the manifest cadence (app start, throttled 6h in
 * DataPackUpdater) — reads here are local disk only, never a server read on
 * screen open. [state] starts at bundled defaults (= current behaviour) and
 * updates when [refresh] finds a newer valid installed pack, so a dashboard
 * publish reaches open screens without a restart or a new build. Invalid or
 * corrupt packs never reach here: install rejects them whole and the
 * last-good version stays installed; this loader still falls back to
 * bundled on any doubt.
 */
object RemoteConfigStore {

    const val PACK_ID = "remote-config"

    private val _state = MutableStateFlow(RemoteConfig.BUNDLED)
    val state: StateFlow<RemoteConfig> = _state.asStateFlow()

    /** Current config without touching disk (bundled until first refresh). */
    fun current(): RemoteConfig = _state.value

    /** Re-read the installed pack from disk and publish it to observers. */
    fun refresh(context: Context): RemoteConfig {
        val loaded = load(context)
        _state.value = loaded
        return loaded
    }

    fun load(context: Context): RemoteConfig {
        val text = DataPacks.readInstalledText(context, PACK_ID) ?: return RemoteConfig.BUNDLED
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return RemoteConfig.BUNDLED
        return remoteConfig(json) ?: RemoteConfig.BUNDLED
    }
}
