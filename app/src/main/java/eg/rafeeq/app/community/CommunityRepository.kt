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
}

/** Honest placeholder until a real backend is wired by the app shell: no posts, no error. */
object NoBackendCommunityRepository : CommunityRepository {
    override suspend fun loadFeed(afterPostId: String?) = CommunityRepository.FeedPage(emptyList(), false)
}
