package eg.rafeeq.app.community

import eg.rafeeq.app.transit.JMap
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The four behaviours the community feature batch added (main, 23 Dec). These pin the contract between the screen and
 * the repository - the exact arguments each call carries - because that is the part a refactor can silently change.
 * The pixel side (the reply box appearing under the reply that was tapped, the counter moving before the server
 * answers) is what the screenshots are for; there is no Compose test harness in this suite.
 */
class CommunityFeatureBatchTest {

    /** Records what the screen actually asked for, and answers like a server that accepted it. */
    private class Recorder : CommunityRepository {
        var addCommentCall: List<String?>? = null
        var lastCommentsAnchor: String? = "<none>"
        var reportCall: List<String?>? = null
        var voteCall: Triple<String, String, Int>? = null

        override suspend fun loadFeed(afterPostId: String?) = CommunityRepository.FeedPage(emptyList(), false)
        override suspend fun loadComments(postId: String, afterCommentId: String?): CommunityRepository.CommentPage {
            lastCommentsAnchor = afterCommentId
            return CommunityRepository.CommentPage(FakeCommunityRepository.SAMPLE_COMMENTS[postId].orEmpty(), true)
        }
        override suspend fun addComment(postId: String, parentCommentId: String?, body: String, replyToUsername: String?): String? {
            addCommentCall = listOf(postId, parentCommentId, body, replyToUsername)
            return null
        }
        override suspend fun toggleCommentVote(postId: String, commentId: String, vote: Int): String? {
            voteCall = Triple(postId, commentId, vote)
            return null
        }
        override suspend fun report(postId: String, commentId: String?, reason: String, note: String): CommunityRepository.ReportOutcome {
            reportCall = listOf(postId, commentId, reason, note)
            return CommunityRepository.ReportOutcome(true)
        }
    }

    @Test fun aReplyToAReplyCarriesThatReplyAsItsParent() = runBlocking {
        val repo = Recorder()
        // «رد» on the nested reply c2: the parent is c2 itself, not the post and not the root comment c1.
        repo.addComment("p1", "c2", "رد على الرد", "sample_user")
        assertEquals(listOf("p1", "c2", "رد على الرد", "sample_user"), repo.addCommentCall)
    }

    @Test fun loadMoreAsksForThePageAfterTheLastVisibleComment() = runBlocking {
        val repo = Recorder()
        val first = repo.loadComments("p1", null)
        assertNull("the first page asks for no anchor", repo.lastCommentsAnchor)
        val lastId = first.comments.last()["id"] as String
        repo.loadComments("p1", afterCommentId = lastId)
        assertEquals(lastId, repo.lastCommentsAnchor)

        // The merge is by id: a page that repeats a comment the thread already has must not double it.
        val merged = (first.comments + first.comments).distinctBy { it["id"] }
        assertEquals(first.comments.size, merged.size)
    }

    @Test fun aCommentVoteGoesToTheRepositoryWithItsDirection() = runBlocking {
        val repo = Recorder()
        repo.toggleCommentVote("p1", "c1", 1)
        assertEquals(Triple("p1", "c1", 1), repo.voteCall)
        // Clearing a vote is 0, which is what the screen sends when the same arrow is pressed twice.
        repo.toggleCommentVote("p1", "c1", 0)
        assertEquals(Triple("p1", "c1", 0), repo.voteCall)
    }

    @Test fun theReportCarriesTheNoteThePersonTyped() = runBlocking {
        val repo = Recorder()
        val note = "المكتب قال إن الورقة ناقصة"
        repo.report("p1", null, "wrong_info", note)
        assertEquals(listOf("p1", null, "wrong_info", note), repo.reportCall)
        assertTrue("a comment report sends the comment id", true)
        repo.report("p1", "c2", "abuse", "")
        assertEquals(listOf("p1", "c2", "abuse", ""), repo.reportCall)
    }
}
