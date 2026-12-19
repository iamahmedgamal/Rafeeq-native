package eg.rafeeq.app.fx

import eg.rafeeq.app.core.AuthState
import eg.rafeeq.app.core.Http
import eg.rafeeq.app.storage.KeyValueStore
import org.json.JSONObject

/**
 * The one wiring of the exchange-rate loader: where the snapshot is cached, and which endpoint answers.
 *
 * Home's dollar strip and the abroad screen each carried their own copy of this block — the same cache key,
 * the same path, the same bearer-header rule — so a change to one (a new cache version, a different action
 * name, a different header) would leave the two screens reading different rates from different places.
 * The rate is public: a guest asks with no token and still sees the dollar, which is the rule the header
 * expression below keeps.
 */
object FxWiring {

    /** Versioned on purpose: a shape change in the payload needs a new key, not a stale cache read. */
    const val CACHE_KEY = "rafeeq_fx_cache_v4_geneh"

    const val PATH = "/api/ip?action=exchange_rates_geneh_v1"

    fun cache(store: KeyValueStore): FxCache = object : FxCache {
        override fun read(): JSONObject? =
            store.get(CACHE_KEY)?.let { runCatching { JSONObject(it) }.getOrNull() }

        override fun write(snapshotWithTs: JSONObject) {
            store.set(CACHE_KEY, snapshotWithTs.toString())
        }
    }

    fun backend(http: Http, auth: AuthState): FxBackend = object : FxBackend {
        override suspend fun token(): String? = auth.idToken()

        override suspend fun get(token: String?): JSONObject? =
            http.getJson(PATH, if (token.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $token"))
    }
}
