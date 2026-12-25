package eg.rafeeq.app.community

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The community fix batch: Firestore write keys (authorUid/likeCount/
 * commentCount/createdAt) versus the legacy keys the screens read (uid/
 * likesCount/commentsCount/createdAtMs), the like toggle, the notification
 * deep link, reply-draft lifetime, and deleted/hidden comments.
 */
class CommunityFixesTest {

    // 1) Key normalisation -------------------------------------------------

    @Test fun canonicalPostReadsWithLegacyKeys() {
        val post = CommunityDoc.normalizePost(
            mapOf(
                "authorUid" to "u1", "authorName" to "أحمد", "title" to "سؤال",
                "likeCount" to 7L, "likedBy" to listOf("u2", "u3"),
                "commentCount" to 4L, "createdAt" to mapOf("seconds" to 1_800_000_000L, "nanoseconds" to 500_000_000L),
                "bestAnswerId" to "c9", "official" to true, "status" to "active"
            ),
            id = "p1", myUid = "u1"
        )
        assertEquals("p1", post["id"])
        assertEquals("u1", post["uid"])
        assertEquals("u1", post["authorUid"])
        assertEquals(7, post["likesCount"])
        assertEquals(7, post["likeCount"])
        assertEquals(4, post["commentsCount"])
        assertEquals(4, post["commentCount"])
        assertEquals(1_800_000_000_500.0, post["createdAtMs"])
        assertEquals("c9", post["acceptedCommentId"])
        assertEquals(true, post["isOfficialRafeeq"])
        assertEquals(true, post["isMine"])
        assertEquals(false, post["likedByMe"])
    }

    @Test fun legacyPostReadsWithCanonicalKeys() {
        val post = CommunityDoc.normalizePost(
            mapOf(
                "uid" to "u2", "displayName" to "سارة", "username" to "sara",
                "avatarId" to "av_2", "frameId" to "gold", "points" to 120.0,
                "likesCount" to 3.0, "commentsCount" to 2.0,
                "createdAtMs" to 1_800_000_000_000.0,
                "acceptedCommentId" to "c1", "isOfficialRafeeq" to false
            ),
            id = "p2", myUid = "u1"
        )
        assertEquals("u2", post["authorUid"])
        assertEquals("سارة", post["authorName"])
        assertEquals("sara", post["authorUsername"])
        assertEquals("av_2", post["authorAvatar"])
        assertEquals("gold", post["authorFrame"])
        assertEquals(120.0, post["authorPoints"])
        assertEquals(3, post["likeCount"])
        assertEquals(2, post["commentCount"])
        assertEquals(1_800_000_000_000.0, post["createdAtMs"])
        assertEquals("c1", post["bestAnswerId"])
        assertEquals(false, post["isMine"])
    }

    @Test fun ownershipWorksUnderEitherSpelling() {
        assertTrue(CommunityDoc.isMine(mapOf("authorUid" to "u1"), "u1"))
        assertTrue(CommunityDoc.isMine(mapOf("uid" to "u1"), "u1"))
        assertFalse(CommunityDoc.isMine(mapOf("authorUid" to "u2"), "u1"))
        assertFalse(CommunityDoc.isMine(mapOf("authorUid" to "u1"), null))
        assertFalse(CommunityDoc.isMine(emptyMap(), "u1"))
        assertEquals("u1", CommunityDoc.authorUid(mapOf("uid" to "u1")))
    }

    @Test fun timestampShapesAllBecomeMillis() {
        assertEquals(1_800_000_000_000.0, CommunityDoc.epochMs(1_800_000_000_000.0))
        assertEquals(1_800_000_000_000.0, CommunityDoc.epochMs(1_800_000_000L)) // seconds
        assertEquals(1_800_000_000_000.0, CommunityDoc.epochMs(mapOf("seconds" to 1_800_000_000L)))
        assertEquals(1_800_000_000_000.0, CommunityDoc.epochMs(mapOf("toDateMs" to 1_800_000_000_000.0)))
        assertEquals(1_800_000_000_000.0, CommunityDoc.epochMs(java.util.Date(1_800_000_000_000L)))
        assertNull(CommunityDoc.epochMs(null))
        assertNull(CommunityDoc.epochMs(""))
        assertNull(CommunityDoc.epochMs(0))
        assertNull(CommunityDoc.epochMs("not a date"))
    }

    @Test fun commentNormalisesVotesAndAuthor() {
        val canonical = CommunityDoc.normalizeComment(
            mapOf(
                "authorUid" to "u2", "authorName" to "سارة", "body" to "رد",
                "upvoters" to listOf("u1", "u3"), "downvoters" to listOf("u4"),
                "voteCount" to 1L, "createdAt" to mapOf("seconds" to 1_800_000_000L)
            ),
            id = "c1", myUid = "u2"
        )
        assertEquals("u2", canonical["uid"])
        assertEquals(2, canonical["likesCount"])
        assertEquals(1, canonical["dislikesCount"])
        assertEquals(1_800_000_000_000.0, canonical["createdAtMs"])
        assertEquals(true, canonical["isMine"])

        val legacy = CommunityDoc.normalizeComment(
            mapOf("uid" to "u3", "likesCount" to 5.0, "dislikesCount" to 1.0, "createdAtMs" to 1_800_000_000_000.0),
            id = "c2"
        )
        assertEquals("u3", legacy["authorUid"])
        assertEquals(5, legacy["likesCount"])
        assertEquals(1, legacy["dislikesCount"])
        assertEquals(4, legacy["voteCount"])
    }

    @Test fun theViewersOwnCommentVoteComesBackWithTheComment() {
        // Gemini item 3, closed on 23 Dec: the thread drew the viewer's vote from a session map, so a like vanished
        // on the next load. The voter lists were always in the document; this is the assertion that the reader's own
        // direction is read out of them.
        val raw = mapOf(
            "authorUid" to "u2", "body" to "رد",
            "upvoters" to listOf("u1", "u3"), "downvoters" to listOf("u4")
        )
        assertEquals(1, CommunityDoc.normalizeComment(raw, id = "c1", myUid = "u1")["myVote"])
        assertEquals(-1, CommunityDoc.normalizeComment(raw, id = "c1", myUid = "u4")["myVote"])
        assertEquals(0, CommunityDoc.normalizeComment(raw, id = "c1", myUid = "u9")["myVote"])
        // Signed out: no vote is invented.
        assertEquals(0, CommunityDoc.normalizeComment(raw, id = "c1")["myVote"])
        // A legacy comment that carries counters only has no voter list to read, so it reports no vote.
        val legacy = mapOf("uid" to "u3", "likesCount" to 5.0, "dislikesCount" to 1.0)
        assertEquals(0, CommunityDoc.normalizeComment(legacy, id = "c2", myUid = "u3")["myVote"])
    }

    @Test fun profileRecentPostsReachTheSheetKeys() {
        val profile = CommunityDoc.normalizeProfile(
            mapOf(
                "displayName" to "أحمد", "username" to "ahmed", "avatarId" to "av_1",
                "recentPosts" to listOf(
                    mapOf("id" to "p1", "authorUid" to "u1", "likeCount" to 2L, "commentCount" to 1L),
                    mapOf("id" to "p2", "authorUid" to "u1", "status" to "deleted")
                )
            ),
            uid = "u1"
        )
        assertEquals("u1", profile["uid"])
        @Suppress("UNCHECKED_CAST")
        val posts = profile["posts"] as List<JMap>
        assertEquals(1, posts.size) // the deleted one is gone
        assertEquals(2, posts[0]["likesCount"])
        assertEquals(1, posts[0]["commentsCount"])
        assertEquals(posts, profile["recentPosts"])
    }

    // 2) Like toggle --------------------------------------------------------

    @Test fun likeToggleAddsAndRemoves() {
        val liked = CommunityDoc.toggleLike(listOf("u2"), 1, "u1")
        assertEquals(listOf("u2", "u1"), liked.likedBy)
        assertEquals(2, liked.likeCount)
        assertTrue(liked.liked)

        val unliked = CommunityDoc.toggleLike(liked.likedBy, liked.likeCount, "u1")
        assertEquals(listOf("u2"), unliked.likedBy)
        assertEquals(1, unliked.likeCount)
        assertFalse(unliked.liked)
    }

    @Test fun likeToggleKeepsLegacyCountWithoutVoterList() {
        // 5 likes recorded before likedBy existed: the first toggle must
        // not snap the count down to the list size.
        val liked = CommunityDoc.toggleLike(emptyList(), 5, "u1")
        assertEquals(6, liked.likeCount)
        val unliked = CommunityDoc.toggleLike(liked.likedBy, liked.likeCount, "u1")
        assertEquals(5, unliked.likeCount)
        assertTrue(unliked.likedBy.isEmpty())
    }

    @Test fun applyLikeTogglePatchesBothCountKeysAndReverts() {
        val post = CommunityDoc.normalizePost(
            mapOf("authorUid" to "u2", "likeCount" to 3L, "likedBy" to listOf("u3")),
            id = "p1", myUid = "u1"
        )
        val liked = CommunityDoc.applyLikeToggle(post, "u1")
        assertEquals(4, liked["likeCount"])
        assertEquals(4, liked["likesCount"])
        assertEquals(true, liked["likedByMe"])
        val reverted = CommunityDoc.applyLikeToggle(liked, "u1")
        assertEquals(3, reverted["likeCount"])
        assertEquals(false, reverted["likedByMe"])
        assertEquals(listOf("u3"), reverted["likedBy"])
    }

    @Test fun commentDeltaNeverGoesBelowZero() {
        val post = CommunityDoc.normalizePost(mapOf("commentCount" to 0L), id = "p1")
        assertEquals(1, CommunityDoc.withCommentDelta(post, 1)["commentsCount"])
        assertEquals(0, CommunityDoc.withCommentDelta(post, -1)["commentCount"])
    }

    // 3) Notification deep link ---------------------------------------------

    @Test fun deepLinkRouteRoundTrips() {
        assertEquals("post:p1", CommunityDeepLink.route("p1"))
        assertEquals("post:p1:comment:c2", CommunityDeepLink.route("p1", "c2"))
        assertEquals(CommunityDeepLink.Target("p1"), CommunityDeepLink.parse("post:p1"))
        assertEquals(
            CommunityDeepLink.Target("p1", "c2"),
            CommunityDeepLink.parse("post:p1:comment:c2")
        )
    }

    @Test fun deepLinkRejectsInventedOrMalformedRoutes() {
        assertNull(CommunityDeepLink.route(""))
        assertNull(CommunityDeepLink.route("p1/with/slashes"))
        assertEquals("post:p1", CommunityDeepLink.route("p1", "bad comment id"))
        assertNull(CommunityDeepLink.parse(null))
        assertNull(CommunityDeepLink.parse(""))
        assertNull(CommunityDeepLink.parse("community"))
        assertNull(CommunityDeepLink.parse("post:"))
        assertNull(CommunityDeepLink.parse("post:p1:comment:"))
        assertNull(CommunityDeepLink.parse("family:p1"))
    }

    @Test fun deepLinkFindsTheTargetInThePage() {
        val posts = listOf(mapOf<String, Any?>("id" to "p1"), mapOf<String, Any?>("id" to "p2"))
        assertEquals(1, CommunityDeepLink.indexOfPost(posts, "p2"))
        assertEquals(-1, CommunityDeepLink.indexOfPost(posts, "p9"))
    }

    // 4) Reply draft ----------------------------------------------------------

    @Test fun draftClearsOnlyAfterSuccess() {
        assertEquals("", ReplyDraft.afterSubmit("رد مهم", success = true))
        assertEquals("رد مهم", ReplyDraft.afterSubmit("رد مهم", success = false))
    }

    @Test fun sendButtonNeedsTextAndNoSendInFlight() {
        assertTrue(ReplyDraft.canSend("رد", sending = false))
        assertFalse(ReplyDraft.canSend("رد", sending = true))
        assertFalse(ReplyDraft.canSend("   ", sending = false))
        assertFalse(ReplyDraft.canSend("", sending = false))
    }

    // 5) Deleted / hidden comments -------------------------------------------

    @Test fun deletedAndHiddenCommentsNeverShow() {
        val comments = listOf(
            mapOf<String, Any?>("id" to "c1", "status" to "active"),
            mapOf<String, Any?>("id" to "c2", "status" to "deleted"),
            mapOf<String, Any?>("id" to "c3", "status" to "hidden"),
            mapOf<String, Any?>("id" to "c4", "deletedByUser" to true),
            mapOf<String, Any?>("id" to "c5") // legacy: no status field
        )
        assertEquals(
            listOf("c1", "c5"),
            CommunityDoc.visibleComments(comments).map { it["id"] }
        )
        assertFalse(CommunityDoc.isVisible(mapOf("status" to "Deleted")))
        assertTrue(CommunityDoc.isVisible(mapOf("status" to "active")))
    }

    @Test fun apiVoteTogglesPressedDirectionAndUsesServerCounts() {
        assertEquals(0, CommunityVotes.nextAfterPress(1, 1))
        assertEquals(0, CommunityVotes.nextAfterPress(-1, -1))
        assertEquals(-1, CommunityVotes.nextAfterPress(1, -1))
        val row = mapOf("likesCount" to 5, "dislikesCount" to 4, "myVote" to 1)
        val result = CommunityVotes.applyResult(row, 1,
            CommunityRepository.VoteResult(myVote = 0, likesCount = 11, dislikesCount = 2))
        assertEquals(0, result["myVote"])
        assertEquals(11, result["likesCount"])
        assertEquals(2, result["dislikesCount"])
        assertEquals("comment_c1_u1", CommunityVotes.documentId("comment", "c1", "u1"))
        assertEquals(false, CommunityVotes.withViewerVote(row, null)["myVoteKnown"])
    }

    @Test fun serverCountersWinAndHeldRowsAreNotPublic() {
        val row = CommunityDoc.normalizePost(mapOf("likeCount" to 1, "likesCount" to 9,
            "commentCount" to 2, "commentsCount" to 4), "p1")
        assertEquals(9, row["likesCount"])
        assertEquals(4, row["commentsCount"])
        assertFalse(CommunityDoc.isVisible(mapOf("status" to "hold")))
        assertNull(CommunityDoc.publicProfileUid(mapOf("authorUid" to "staff", "isOfficialRafeeq" to true)))
    }

    @Test fun rawAnchorCanAdvanceThroughAnEmptyVisiblePage() {
        assertEquals("hidden-tail", Comments.nextAnchor(true, null, "hidden-tail"))
        assertNull(Comments.nextAnchor(true, "same", "same"))
        assertNull(Comments.nextAnchor(false, null, "tail"))
    }

    @Test fun deepReplyRetainsActualParentButRendersBelowRoot() {
        val rows: List<JMap> = listOf(
            mapOf("id" to "a"),
            mapOf("id" to "b", "parentCommentId" to "a"),
            mapOf("id" to "c", "parentCommentId" to "b")
        )
        val tree = Comments.threadedRows(rows)
        assertEquals(listOf("a"), tree.roots.map { it["id"] })
        assertEquals(listOf("b", "c"), tree.replies["a"]?.map { it["id"] })
        assertEquals("b", tree.replies["a"]?.last()?.get("parentCommentId"))
    }

    @Test fun optionalTitleAndReplyValidationMatchPublishingLimits() {
        assertNull(PostDraft.error("", "نص مفيد"))
        assertFalse(ReplyDraft.canSend("@sara ", false, "@sara "))
        assertTrue(ReplyDraft.canSend("@sara رد", false, "@sara "))
        assertFalse(ReplyDraft.canSend("x".repeat(1001), false))
        assertFalse(ReplyDraft.canSend("رقمي ٠١٠١٢٣٤٥٦٧٨", false))
    }
}
