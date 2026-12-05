package eg.rafeeq.app.transit

/**
 * Test-source sample routes for renders. Every value here is an invented placeholder for layout only:
 * not a real route, fare, schedule or review. Never used in main.
 */
class FakeTransitCommunityRepository(private val routes: List<JMap> = SAMPLE, private val failWith: String? = null) : TransitCommunityRepository {
    val submitted = ArrayList<JMap>()
    val confirmed = ArrayList<String>()
    val reported = ArrayList<Triple<String, String, String>>()

    override suspend fun loadRoutes(): TransitCommunityRepository.RoutesResult =
        if (failWith != null) TransitCommunityRepository.RoutesResult(emptyList(), failWith)
        else TransitCommunityRepository.RoutesResult(routes)

    override suspend fun submitRoute(draft: JMap): String? {
        if (failWith != null) return failWith
        submitted.add(draft)
        return null
    }

    override suspend fun confirm(routeId: String): String? {
        if (failWith != null) return failWith
        confirmed.add(routeId)
        return null
    }

    override suspend fun report(routeId: String, reason: String, note: String, proposed: String): String? {
        if (failWith != null) return failWith
        reported.add(Triple(routeId, reason, note))
        return null
    }

    companion object {
        private fun route(id: String, mode: String, name: String, origin: String, destination: String, stops: List<String>,
                          fare: String, schedule: String, status: String, confirmCount: Double, reportCount: Double,
                          description: String = "", review: JMap? = null): JMap = linkedMapOf(
            "id" to id, "mode" to mode, "name" to name, "provider" to name, "origin" to origin, "destination" to destination,
            "stops" to stops, "fare" to fare, "schedule" to schedule, "status" to status,
            "confirmCount" to confirmCount, "reportCount" to reportCount, "description" to description,
            "fareReview" to review, "version" to 1.0
        )

        val SAMPLE: List<JMap> = listOf(
            route(
                "t1", "bus", "أتوبيس (مواصلات مصر) خط M5 التحرير - المعادي", "التحرير", "المعادي",
                listOf("السيدة زينب", "دار السلام"), "", "كل 15 دقيقة", "unconfirmed", 0.0, 0.0,
                "بيقف قدام مخرج المترو"
            ),
            route(
                "t2", "microbus", "ميكروباص رمسيس - المنيب", "رمسيس", "المنيب",
                listOf("العجوزة", "الجيزة"), "10 جنيه", "من 6 ص لـ 11 م", "community_confirmed", 4.0, 0.0
            ),
            route(
                "t3", "train", "قطار (درجة ثانية مكيفة) خط 980 القاهرة - أسوان", "القاهرة", "أسوان",
                listOf("أسيوط", "قنا"), "250 جنيه", "قيام 8:00 م", "needs_review", 1.0, 2.0,
                review = linkedMapOf("verifiedAt" to "2026-11-20T10:00:00Z", "evidence" to "لوحة تعريفة تجريبية", "fare" to "250 جنيه")
            )
        )
    }
}
