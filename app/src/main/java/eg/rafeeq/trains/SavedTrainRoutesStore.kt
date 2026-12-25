package eg.rafeeq.trains

import eg.rafeeq.app.storage.KeyValueStore

/**
 * Session-local saved routes and the followed route, backed by the shared sealed PrefsStore in production.
 * Route IDs are exact strings, never numbers. Unknown stations (e.g. a retired catalogue entry) are ignored.
 * Both keys are ordinary account-session keys, so SessionWipe removes them on logout.
 */
class SavedTrainRoutesStore(private val store: KeyValueStore) {
    private fun encode(route: SavedRoute): String? {
        val from = EnrStations.findById(route.from.id) ?: return null
        val to = EnrStations.findById(route.to.id) ?: return null
        if (from.id == to.id) return null
        return "${from.id}|${to.id}"
    }

    private fun decode(raw: String): SavedRoute? {
        val parts = raw.split('|')
        if (parts.size != 2 || parts[0] == parts[1]) return null
        val from = EnrStations.findById(parts[0]) ?: return null
        val to = EnrStations.findById(parts[1]) ?: return null
        return SavedRoute(from, to)
    }

    @Synchronized
    fun readSaved(): List<SavedRoute> =
        store.get(SAVED_KEY).orEmpty().lineSequence().mapNotNull(::decode)
            .distinctBy { it.from.id to it.to.id }.toList()

    @Synchronized
    fun add(route: SavedRoute): List<SavedRoute> {
        val valid = encode(route)?.let(::decode) ?: return readSaved()
        return writeSaved((readSaved() + valid).distinctBy { it.from.id to it.to.id })
    }

    @Synchronized
    fun remove(route: SavedRoute): List<SavedRoute> =
        writeSaved(readSaved().filterNot { it.from.id == route.from.id && it.to.id == route.to.id })

    private fun writeSaved(routes: List<SavedRoute>): List<SavedRoute> {
        if (routes.isEmpty()) store.remove(SAVED_KEY)
        else store.set(SAVED_KEY, routes.mapNotNull(::encode).joinToString("\n"))
        return routes
    }

    @Synchronized
    fun readFollowed(): SavedRoute? = store.get(FOLLOWED_KEY)?.let(::decode)

    @Synchronized
    fun setFollowed(route: SavedRoute?) {
        if (route == null) store.remove(FOLLOWED_KEY)
        else encode(route)?.let { store.set(FOLLOWED_KEY, it) }
    }

    companion object {
        const val SAVED_KEY = "rfq_train_saved_routes_v1"
        const val FOLLOWED_KEY = "rfq_train_followed_route_v1"
    }
}
