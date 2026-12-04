package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.ui.kit.StubScreen
import eg.rafeeq.app.worship.WorshipStore

/** Lane A. Owned by that lane only. Replace the body of Content; keep the object name and tabId. */
object WorshipLane : LaneEntry {
    override val tabId = "worship"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        StubScreen(tabId, nav) // STUB: screens land next; the worship logic below is done and parity-tested
    }
    override fun hidesAskFab(route: String?) = true // legacy hides the Ask button here
}

/**
 * Bridges the shared store to the worship logic. The legacy keys are the same strings the
 * old WebView wrote, so an imported store resumes where the old app left off.
 */
class KvWorship(private val kv: KeyValueStore) : WorshipStore {
    override fun get(key: String): String? = kv.get(key)
    override fun set(key: String, value: String) { kv.set(key, value) }
    override fun remove(key: String) { kv.remove(key) }
}
