package eg.rafeeq.app.pro

import eg.rafeeq.app.storage.KeyValueStore
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

/**
 * Where the manual flow's prices and payment links come from.
 *
 * The owner changes them from the dashboard without a build, so they cannot live in code. The channel is the same
 * `settings/<kind>` document the live-control config already uses (`config/LiveConfig.kt` documents the shape), read
 * from Firestore: the SDK is already a dependency for the support tickets, so this adds no service, no endpoint and no
 * paid tier. The read is cached on the device for six hours, exactly like the legacy live-control read, so a phone with
 * no signal still shows the last links it was told about.
 */
interface ProConfigSource {
    suspend fun load(): ManualProConfig
}

/** No Firebase config in this build: the prices are still known, the links are not, and the screen says so. */
object DefaultProConfigSource : ProConfigSource {
    override suspend fun load(): ManualProConfig = ManualPro.defaults()
}

class FirestoreProConfigSource(
    private val firestore: com.google.firebase.firestore.FirebaseFirestore,
    private val store: KeyValueStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : ProConfigSource {

    override suspend fun load(): ManualProConfig {
        val cached = cachedConfig()
        if (cached != null && cachedAt() + TTL_MS > clock()) return cached
        return try {
            val snap = firestore.collection(COLLECTION).document(DOC).get().await()
            val raw = snap.data?.let { JSONObject(it) }
            val cfg = ManualPro.configFrom(raw)
            // Only a document that actually arrived is cached: a failed read must not overwrite the last good copy.
            if (raw != null) {
                store.set(KEY_JSON, raw.toString())
                store.set(KEY_AT, clock().toString())
            }
            cfg
        } catch (e: Exception) {
            cached ?: ManualPro.defaults()
        }
    }

    private fun cachedConfig(): ManualProConfig? {
        val text = store.get(KEY_JSON) ?: return null
        if (text.isBlank()) return null
        return try { ManualPro.configFrom(JSONObject(text)) } catch (e: Exception) { null }
    }

    private fun cachedAt(): Long = store.get(KEY_AT)?.toLongOrNull() ?: 0L

    companion object {
        const val COLLECTION = "settings"
        const val DOC = "pro"
        const val KEY_JSON = "rfq_pro_config"
        const val KEY_AT = "rfq_pro_config_at"
        const val TTL_MS = 6 * 60 * 60 * 1000L
    }
}
