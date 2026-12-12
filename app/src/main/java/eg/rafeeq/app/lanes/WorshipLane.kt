package eg.rafeeq.app.lanes

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import eg.rafeeq.app.worship.qibla.QiblaScreen
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.worship.WorshipStore
import eg.rafeeq.app.worship.ui.WorshipScreen

/** Lane A. Owned by that lane only. Replace the body of Content; keep the object name and tabId. */
object WorshipLane : LaneEntry {
    override val tabId = "worship"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        if (route == "qibla") {
            var fix by remember { mutableStateOf<eg.rafeeq.app.core.GeoFix?>(null) }
            LaunchedEffect(Unit) {
                if (services.location.permitted) fix = services.location.current()
            }
            Column {
                TextButton(onClick = { nav.back() }) { Text("رجوع") }
                QiblaScreen(fix?.lat, fix?.lng, null)
            }
        } else {
            // «اتجاه القبلة» moved into the worship strip inside WorshipScreen: from here it drew above that screen's
            // own header, which read as a word floating on the page with nothing around it.
            WorshipScreen(services, nav)
        }
    }
}

/**
 * Bridges the shared store to the worship logic. The legacy keys are the same strings the
 * old WebView wrote, so an imported store resumes where the old app left off.
 */
class KvWorship(private val kv: KeyValueStore) : WorshipStore, KeyValueStore {
    override fun get(key: String): String? = kv.get(key)
    override fun set(key: String, value: String) { kv.set(key, value) }
    override fun remove(key: String) { kv.remove(key) }
    override fun keys(): Set<String> = kv.keys()
}
