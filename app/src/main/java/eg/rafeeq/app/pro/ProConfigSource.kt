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
 * paid tier. The read is cached on the device for five minutes, so a phone with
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
        // A cache stamp from the future (clock moved back) is not fresh forever.
        val at = cachedAt()
        if (cached != null && at <= clock() + FUTURE_SKEW_MS && at + TTL_MS > clock()) return cached
        return try {
            val snap = firestore.collection(COLLECTION).document(DOC).get().await()
            val raw = snap.data?.let { JSONObject(it) }
            // The amounts live in settings/pricing, the document a receipt is checked against and the only one the
            // owner writes through the API. settings/pro keeps the links, the labels and the note.
            val pricing = try {
                firestore.collection(COLLECTION).document(PRICING_DOC).get().await().data?.let { JSONObject(it) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // The last pricing the device was told beats reverting to code
                // defaults just because this one read failed.
                cachedPricing()
            }
            // No verified amounts, no payment instructions (review, 22 Dec; Ahmed's own rule: a price he is not sure
            // of is worse than silence). The links live in settings/pro and arrive independently of the amounts in
            // settings/pricing, so a failed pricing read used to show fresh links beside the amounts compiled into
            // the app: the user transfers the old number and the receipt comes back rejected. Without amounts from
            // the document a receipt is checked against, there is nothing to ask anyone to pay.
            if (pricing == null) return (cached ?: ManualPro.defaults()).copy(routes = emptyList())
            val cfg = ManualPro.withPricingAmounts(ManualPro.configFrom(raw), pricing)
            // Only a document that actually arrived is cached: a failed read must not overwrite the last good copy.
            // A cache-write failure must not throw away the fresh config either.
            if (raw != null && pricing != null) {
                runCatching { store.set(KEY_JSON, raw.toString()) }
                runCatching { store.set(KEY_AT, clock().toString()) }
            }
            if (pricing != null) runCatching { store.set(KEY_PRICING_JSON, pricing.toString()) }
            cfg
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            cached ?: ManualPro.defaults()
        }
    }

    private fun cachedPricing(): JSONObject? = try {
        store.get(KEY_PRICING_JSON)?.takeIf { it.isNotBlank() }?.let { JSONObject(it) }
    } catch (e: Exception) { null }

    private fun cachedConfig(): ManualProConfig? {
        val text = store.get(KEY_JSON)
        val pricingText = store.get(KEY_PRICING_JSON)
        if (text.isNullOrBlank() && pricingText.isNullOrBlank()) return null
        val pro = try { text?.takeIf { it.isNotBlank() }?.let { JSONObject(it) } } catch (e: Exception) { null }
        val pricing = try { pricingText?.takeIf { it.isNotBlank() }?.let { JSONObject(it) } } catch (e: Exception) { null }
        // The same rule on the cached copy: a cached document with no cached pricing has no verified amounts either.
        val cfg = ManualPro.withPricingAmounts(ManualPro.configFrom(pro), pricing)
        return if (pricing == null) cfg.copy(routes = emptyList()) else cfg
    }

    private fun cachedAt(): Long = store.get(KEY_AT)?.toLongOrNull() ?: 0L

    companion object {
        const val COLLECTION = "settings"
        const val DOC = "pro"
        const val KEY_JSON = "rfq_pro_config"
        const val PRICING_DOC = "pricing"
        const val KEY_PRICING_JSON = "rfq_pro_pricing"
        const val KEY_AT = "rfq_pro_config_at"
        const val TTL_MS = 5 * 60 * 1000L
        const val FUTURE_SKEW_MS = 5 * 60 * 1000L
    }
}
