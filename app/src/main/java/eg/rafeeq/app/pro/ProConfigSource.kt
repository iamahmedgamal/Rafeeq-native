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
    suspend fun refreshPrices(config: ManualProConfig): ManualProConfig = config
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

    override suspend fun refreshPrices(config: ManualProConfig): ManualProConfig {
        val snap = firestore.collection(COLLECTION).document(PRICING_DOC)
            .get(com.google.firebase.firestore.Source.SERVER).await()
        val pricing = JSONObject(requireNotNull(snap.data))
        val refreshed = ManualPro.withPricingAmounts(config, pricing)
        runCatching { store.set(KEY_PRICING_JSON, pricing.toString()) }
        return refreshed
    }

    override suspend fun load(): ManualProConfig {
        val cached = cachedConfig()
        // A cache stamp from the future (clock moved back) is not fresh forever.
        val at = cachedAt()
        if (cached != null && at <= clock() + FUTURE_SKEW_MS && at + TTL_MS > clock()) {
            // Cache the links, but never rely on a six-hour-old quote when opening checkout.
            return try { refreshPrices(cached) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { cached }
        }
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
            val cfg = ManualPro.withPricingAmounts(ManualPro.configFrom(raw), pricing)
            // Only a document that actually arrived is cached: a failed read must not overwrite the last good copy.
            // A cache-write failure must not throw away the fresh config either.
            if (raw != null) {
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
        return ManualPro.withPricingAmounts(ManualPro.configFrom(pro), pricing)
    }

    private fun cachedAt(): Long = store.get(KEY_AT)?.toLongOrNull() ?: 0L

    companion object {
        const val COLLECTION = "settings"
        const val DOC = "pro"
        const val KEY_JSON = "rfq_pro_config"
        const val PRICING_DOC = "pricing"
        const val KEY_PRICING_JSON = "rfq_pro_pricing"
        const val KEY_AT = "rfq_pro_config_at"
        const val TTL_MS = 6 * 60 * 60 * 1000L
        const val FUTURE_SKEW_MS = 5 * 60 * 1000L
    }
}
