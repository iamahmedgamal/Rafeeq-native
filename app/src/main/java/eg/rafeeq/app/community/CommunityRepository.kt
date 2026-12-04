package eg.rafeeq.app.community

import eg.rafeeq.app.transit.JMap

/**
 * Backend boundary for the community lane. The app supplies a real implementation later (legacy uses Firestore
 * `communityPosts` ordered by createdAt desc, 10 per page, status == active). Tests and renders use a fake from test sources.
 * Failures are reported through [FeedPage.errorCode] so FeedError.text can map them like legacy communityFeedError.
 */
interface CommunityRepository {
    data class FeedPage(val posts: List<JMap>, val hasMore: Boolean, val errorCode: String? = null)
    suspend fun loadFeed(afterPostId: String?): FeedPage
    /** Legacy action create_post. Returns null on success or an Arabic error message. */
    suspend fun createPost(room: String, tag: String, title: String, body: String, asOfficial: Boolean): String? = "المجتمع غير متاح بدون اتصال بالخادم."
    suspend fun toggleLike(postId: String): String? = "المجتمع غير متاح بدون اتصال بالخادم."
    suspend fun toggleBookmark(postId: String): String? = "المجتمع غير متاح بدون اتصال بالخادم."
    suspend fun addComment(postId: String, parentCommentId: String?, body: String): String? = "المجتمع غير متاح بدون اتصال بالخادم."
}

/** Honest placeholder until a real backend is wired by the app shell: no posts, no error. */
object NoBackendCommunityRepository : CommunityRepository {
    override suspend fun loadFeed(afterPostId: String?) = CommunityRepository.FeedPage(emptyList(), false)
}
