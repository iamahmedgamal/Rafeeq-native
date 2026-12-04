package eg.rafeeq.app.community

import eg.rafeeq.app.transit.JMap

/** Test-source sample data for renders. Never used in main. Names and text are invented placeholders, not real users or confirmed facts. */
class FakeCommunityRepository(private val posts: List<JMap> = SAMPLE, private val failWith: String? = null) : CommunityRepository {
    override suspend fun loadFeed(afterPostId: String?): CommunityRepository.FeedPage {
        if (failWith != null) return CommunityRepository.FeedPage(emptyList(), false, failWith)
        val start = if (afterPostId == null) 0 else posts.indexOfFirst { it["id"] == afterPostId } + 1
        val page = posts.drop(start).take(10)
        return CommunityRepository.FeedPage(page, start + page.size < posts.size)
    }
    companion object {
        val NOW = 1_800_000_000_000.0
        val SAMPLE: List<JMap> = listOf(
            mapOf("id" to "p1", "uid" to "u1", "authorName" to "عينة اختبار", "authorUsername" to "sample_user", "authorAvatar" to "av_1", "authorFrame" to "default", "authorPoints" to 80.0, "room" to "transit", "tag" to "question",
                "title" to "سؤال تجريبي", "body" to "نص تجريبي بيذكر @sample_user للاختبار", "likesCount" to 3.0, "commentsCount" to 1.0, "createdAtMs" to NOW - 5 * 60000.0, "pinned" to true),
            mapOf("id" to "p2", "uid" to "u2", "authorName" to "عينة تانية", "authorAvatar" to "h_man", "authorPoints" to 520.0, "room" to "services", "tag" to "experience",
                "body" to "منشور تجريبي تاني", "likesCount" to 9.0, "commentsCount" to 0.0, "createdAtMs" to NOW - 3 * 3600000.0, "editedAtMs" to NOW - 3600000.0)
        )
    }
}
