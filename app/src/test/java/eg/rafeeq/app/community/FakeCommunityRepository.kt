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
    override suspend fun loadComments(postId: String, afterCommentId: String?): CommunityRepository.CommentPage {
        if (failWith != null) return CommunityRepository.CommentPage(emptyList(), false, failWith)
        return CommunityRepository.CommentPage(SAMPLE_COMMENTS[postId].orEmpty(), false)
    }
    override suspend fun toggleCommentVote(postId: String, commentId: String, vote: Int): String? = null
    // note is the interface's fourth parameter (the pack added it for the report sheet's free-text field).
    // A three-parameter override stopped overriding anything and the unit-test source would not compile.
    override suspend fun report(postId: String, commentId: String?, reason: String, note: String): CommunityRepository.ReportOutcome =
        if (failWith != null) CommunityRepository.ReportOutcome(false, message = CommunityRepository.OFFLINE) else CommunityRepository.ReportOutcome(true)
    override suspend fun deleteComment(postId: String, commentId: String): String? = null
    override suspend fun editPost(postId: String, title: String, body: String): String? = null
    override suspend fun deletePost(postId: String): String? = null
    override suspend fun loadBookmarkIds(): Set<String> = if (failWith != null) emptySet() else setOf("p1")
    override suspend fun loadSaved(afterPostId: String?): CommunityRepository.FeedPage {
        if (failWith != null) return CommunityRepository.FeedPage(emptyList(), false, failWith)
        val saved = posts.filter { it["id"] == "p1" }
        return CommunityRepository.FeedPage(saved, false)
    }
    override suspend fun loadProfile(uid: String): CommunityRepository.ProfileResult {
        if (failWith != null) return CommunityRepository.ProfileResult(null, failWith)
        return CommunityRepository.ProfileResult(SAMPLE_PROFILE)
    }

    companion object {
        val NOW = 1_800_000_000_000.0
        /** Public profile of the sample author, for the profile sheet shot. Invented values, not a real user. */
        val SAMPLE_PROFILE: JMap = mapOf(
            "uid" to "u1", "displayName" to "عينة اختبار", "username" to "sample_user", "avatarId" to "av_1", "frameId" to "default",
            "points" to 80.0, "isPro" to false, "postsCount" to 2.0, "commentsCount" to 5.0, "bestAnswersCount" to 1.0,
            "badges" to listOf("first_post", "helper_5", "best_answer"),
            "posts" to listOf(mapOf("id" to "p1", "title" to "سؤال تجريبي", "likesCount" to 3.0, "commentsCount" to 1.0))
        )
        /** One root comment and one reply on p1, so the thread shot shows grouping, votes and the reply indentation. */
        val SAMPLE_COMMENTS: Map<String, List<JMap>> = mapOf(
            "p1" to listOf(
                mapOf("id" to "c1", "uid" to "u2", "authorName" to "عينة تانية", "authorUsername" to "sample_two", "body" to "تعليق تجريبي على السؤال", "likesCount" to 2.0, "dislikesCount" to 0.0, "createdAtMs" to NOW - 120000.0),
                mapOf("id" to "c2", "uid" to "u1", "parentCommentId" to "c1", "authorName" to "عينة اختبار", "authorUsername" to "sample_user", "replyToUsername" to "sample_two", "body" to "رد تجريبي على التعليق", "likesCount" to 1.0, "dislikesCount" to 0.0, "createdAtMs" to NOW - 60000.0)
            )
        )
        val SAMPLE: List<JMap> = listOf(
            mapOf("id" to "p1", "uid" to "u1", "authorName" to "عينة اختبار", "authorUsername" to "sample_user", "authorAvatar" to "av_1", "authorFrame" to "default", "authorPoints" to 80.0, "room" to "transit", "tag" to "question",
                "title" to "سؤال تجريبي", "body" to "نص تجريبي بيذكر @sample_user للاختبار", "likesCount" to 3.0, "commentsCount" to 1.0, "createdAtMs" to NOW - 5 * 60000.0, "pinned" to true),
            mapOf("id" to "p2", "uid" to "u2", "authorName" to "عينة تانية", "authorAvatar" to "h_man", "authorPoints" to 520.0, "room" to "services", "tag" to "experience",
                "body" to "منشور تجريبي تاني", "likesCount" to 9.0, "commentsCount" to 0.0, "createdAtMs" to NOW - 3 * 3600000.0, "editedAtMs" to NOW - 3600000.0)
        )
    }
}
