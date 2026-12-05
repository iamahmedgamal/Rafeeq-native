package eg.rafeeq.app.community

import eg.rafeeq.app.transit.JMap

/**
 * Backend boundary for the community lane. The app supplies a real implementation later (legacy uses Firestore
 * `communityPosts` ordered by createdAt desc, 10 per page, status == active). Tests and renders use a fake from test sources.
 * Failures are reported through [FeedPage.errorCode] so FeedError.text can map them like legacy communityFeedError.
 */
interface CommunityRepository {
    data class FeedPage(val posts: List<JMap>, val hasMore: Boolean, val errorCode: String? = null)
    data class CommentPage(val comments: List<JMap>, val hasMore: Boolean, val errorCode: String? = null)
    data class ProfileResult(val profile: JMap?, val errorCode: String? = null)
    /** Legacy action report. accepted=false carries the message the sheet shows; autoHidden is the legacy "content held for review" case. */
    data class ReportOutcome(val accepted: Boolean, val autoHidden: Boolean = false, val message: String? = null)
    suspend fun loadFeed(afterPostId: String?): FeedPage
    /** Legacy action create_post. Returns null on success or an Arabic error message. */
    suspend fun createPost(room: String, tag: String, title: String, body: String, asOfficial: Boolean): String? = OFFLINE
    suspend fun toggleLike(postId: String): String? = OFFLINE
    suspend fun toggleBookmark(postId: String): String? = OFFLINE
    suspend fun addComment(postId: String, parentCommentId: String?, body: String): String? = OFFLINE
    /** Comments of one post, oldest first (legacy commentThreads + COMMENT_PAGE_SIZE paging). */
    suspend fun loadComments(postId: String, afterCommentId: String? = null): CommentPage = CommentPage(emptyList(), false, OFFLINE)
    /** vote is -1, 0 (clear) or 1, matching the legacy comment vote action. */
    suspend fun toggleCommentVote(postId: String, commentId: String, vote: Int): String? = OFFLINE
    suspend fun deleteComment(postId: String, commentId: String): String? = OFFLINE
    /** Legacy saveOwnEdit. Returns null on success or an Arabic error message. */
    suspend fun editPost(postId: String, title: String, body: String): String? = OFFLINE
    suspend fun deletePost(postId: String): String? = OFFLINE
    /** Bookmarked post ids of the signed-in user (legacy bookmarkedIds). */
    suspend fun loadBookmarkIds(): Set<String> = emptySet()
    /** Saved posts, paged like the feed (legacy readSavedPostPage / SAVED_PAGE_SIZE). */
    suspend fun loadSaved(afterPostId: String?): FeedPage = FeedPage(emptyList(), false, OFFLINE)
    /** Post report when commentId is null, comment report otherwise (legacy action report). */
    suspend fun report(postId: String, commentId: String?, reason: String): ReportOutcome = ReportOutcome(false, message = OFFLINE)
    suspend fun markBestAnswer(postId: String, commentId: String?): String? = OFFLINE
    /** Public profile of one user (legacy openUserModal: users/{uid} plus that user's last posts). */
    suspend fun loadProfile(uid: String): ProfileResult = ProfileResult(null, OFFLINE)

    companion object { const val OFFLINE = "المجتمع غير متاح بدون اتصال بالخادم." }
}

/** Honest placeholder until a real backend is wired by the app shell: no posts, no error. */
object NoBackendCommunityRepository : CommunityRepository {
    override suspend fun loadFeed(afterPostId: String?) = CommunityRepository.FeedPage(emptyList(), false)
}
