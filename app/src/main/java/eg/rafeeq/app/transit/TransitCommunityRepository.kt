package eg.rafeeq.app.transit

/**
 * Backend boundary for the community transit routes, the same shape as the community lane's repository.
 * Legacy keeps the routes in Firestore (`transitRoutes`, ordered by createdAt desc, capped at 100), submits
 * by direct Firestore create, and sends confirmations and reports to `/api/transit` with the user's Firebase
 * token. The production implementation is [FirestoreTransitCommunityRepository], wired by the transit lane
 * whenever the app has a Firebase config. Tests and renders use a fake from test sources.
 *
 * Writes return null on success or the Arabic message the card shows, so the legacy error branches survive the port.
 */
interface TransitCommunityRepository {
    data class RoutesResult(val routes: List<JMap>, val errorCode: String? = null)

    suspend fun loadRoutes(): RoutesResult

    /** Legacy submitRoute addDoc payload. Null on success, or the message to show. */
    suspend fun submitRoute(draft: JMap): String? = OFFLINE

    /** Legacy confirmRoute (action vote, 5 s cooldown enforced by the card). */
    suspend fun confirm(routeId: String): String? = OFFLINE

    /** Legacy sendReport (action report, 10 s cooldown enforced by the card). */
    suspend fun report(routeId: String, reason: String, note: String, proposed: String): String? = OFFLINE

    companion object {
        const val OFFLINE = "خطوط المجتمع غير متاحة بدون اتصال بالخادم."
    }
}

/** Tests/previews only — never the production default (2026-12-11: NoBackend must not ship). */
object NoBackendTransitCommunityRepository : TransitCommunityRepository {
    override suspend fun loadRoutes() = TransitCommunityRepository.RoutesResult(emptyList())
}
