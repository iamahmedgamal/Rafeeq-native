package eg.rafeeq.app.config

import android.content.Context
import eg.rafeeq.app.datapacks.DataPacks
import org.json.JSONObject

/**
 * Loads the installed `remote-config` data pack, if any. The pack arrives via
 * the manifest cadence (app start, throttled) — this read is local disk only,
 * never a server read on screen open. No pack, corrupt pack, or invalid pack
 * all land on [RemoteConfig.BUNDLED], which is current behaviour; the last
 * good installed version is the cache, so a bad publish cannot blank the app.
 */
object RemoteConfigStore {

    const val PACK_ID = "remote-config"

    fun load(context: Context): RemoteConfig {
        val text = DataPacks.readInstalledText(context, PACK_ID) ?: return RemoteConfig.BUNDLED
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return RemoteConfig.BUNDLED
        return remoteConfig(json) ?: RemoteConfig.BUNDLED
    }
}
