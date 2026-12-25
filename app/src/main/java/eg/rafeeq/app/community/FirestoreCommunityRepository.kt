package eg.rafeeq.app.community

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import eg.rafeeq.app.core.AndroidHttp
import eg.rafeeq.app.core.Http
import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.util.FailureText
import org.json.JSONObject
import kotlinx.coroutines.tasks.await
import eg.rafeeq.app.i18n.CommunityChrome

/**
 * Community backend: Firestore for reads, the server API for every write
 * (see apiWrite below — firestore.rules denies direct client writes to all
 * community collections, so writes must go through /api/community exactly
 * like the web client, with its identity, profanity, edit-window, points
 * and notification gates).
 *
 * Reads: communityPosts status == active ordered by createdAt desc, 10 per
 * page; comments under the post; bookmarks from communityBookmarks where
 * uid == me; profile from communityProfiles/{uid} plus recent posts where
 * uid == author. Screens read the legacy spellings (uid, likesCount,
 * commentsCount, createdAtMs…), so reads are normalised through
 * [CommunityDoc], which also accepts old documents in either spelling.
 *
 * NOT compile-verified and NOT run-verified in this VM (no Android build
 * here). The live check that still needs a real signed-in device: post,
 * comment, like, bookmark, edit within 15 minutes, report, best answer.
 */
class FirestoreCommunityRepository(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val http: Http = AndroidHttp()
) : CommunityRepository {

    /**
     * Every community WRITE goes through the server API, exactly like the web
     * client. firestore.rules denies direct client writes to communityPosts,
     * comments, communityVotes, communityBookmarks, communityProfiles and
     * communityReports (allow write: if false — "Writes happen only through
     * the server"), so the direct-Firestore writes this class used to make
     * could only fail with permission-denied on a real device, and they also
     * skipped the server's gates: profile identity, profanity review, the
     * 15-minute/Pro edit window, points and notifications. Reads stay on
     * Firestore, which the rules allow for a signed-in account with an email.
     * Returns null on {ok:true}, else the server's own Arabic refusal.
     */
    private suspend fun apiWriteJson(body: JSONObject, fallback: String): Pair<JSONObject?, String?> {
        val user = auth.currentUser ?: return null to SIGNED_OUT_AR
        val token = try { user.getIdToken(false).await().token } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) { null }
        if (token.isNullOrBlank()) return null to SIGNED_OUT_AR
        return try {
            val res = http.postJson("/api/community", body, mapOf("Authorization" to "Bearer $token"))
            when {
                res == null -> null to fallback
                res.optBoolean("ok") -> res to null
                else -> res to res.optString("error").ifBlank { fallback }
            }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            null to FailureText.failureText(e, "ar", fallback)
        }
    }

    private suspend fun apiWrite(body: JSONObject, fallback: String): String? =
        apiWriteJson(body, fallback).second

    private fun writeBody(action: String, vararg fields: Pair<String, Any?>): JSONObject =
        JSONObject().apply {
            put("action", action)
            for ((k, v) in fields) if (v != null) put(k, v)
        }

    override suspend fun loadFeed(afterPostId: String?): CommunityRepository.FeedPage {
        return try {
            val base = firestore.collection(POSTS)
                .whereEqualTo("status", ACTIVE)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(FEED_PAGE_SIZE.toLong())
            val query = if (afterPostId == null) {
                base
            } else {
                val anchor = firestore.collection(POSTS).document(afterPostId).get().await()
                if (!anchor.exists()) {
                    return CommunityRepository.FeedPage(emptyList(), false, FEED_ERROR)
                }
                base.startAfter(anchor)
            }
            val snap = query.get().await()
            val posts = snap.documents.map { toPostJMap(it) }.filter { CommunityDoc.isVisible(it) }
            // hasMore counts the page the query returned, not the rows left after the visibility filter (build
            // review, 25 Dec): a page that held one hidden post answered "no more" and the feed stopped early with
            // newer posts still behind it. The limit asked for FEED_PAGE_SIZE documents, so that is what a full
            // page is - whatever survived the filter is simply a shorter page.
            CommunityRepository.FeedPage(
                posts,
                snap.documents.size == FEED_PAGE_SIZE,
                nextAnchor = snap.documents.lastOrNull()?.id,
            )
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            CommunityRepository.FeedPage(emptyList(), false, FEED_ERROR)
        }
    }

    override suspend fun loadPost(postId: String): JMap? {
        return try {
            val snap = firestore.collection(POSTS).document(postId).get().await()
            if (!snap.exists()) null
            else toPostJMap(snap).takeIf { CommunityDoc.isVisible(it) }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun createPost(
        room: String,
        tag: String,
        title: String,
        body: String,
        asOfficial: Boolean
    ): String? {
        if (auth.currentUser == null) return SIGNED_OUT_AR
        if (title.isBlank() || body.isBlank()) return CommunityChrome.tr("اكتب عنوان ونص المشاركة الأول.")
        return apiWrite(
            writeBody(
                "create_post",
                "room" to room, "tag" to tag,
                "title" to title.trim(), "body" to body.trim(),
                "asOfficialRafeeq" to asOfficial
            ),
            CommunityChrome.tr("تعذّر نشر المنشور، حاول مرة أخرى.")
        )
    }

    override suspend fun toggleLike(postId: String): String? {
        if (auth.currentUser == null) return SIGNED_OUT_AR
        // The server vote toggles: voting 1 again withdraws the like.
        return apiWrite(
            writeBody("vote", "targetType" to "post", "postId" to postId, "vote" to 1),
            CommunityChrome.tr("تعذّر تسجيل الإعجاب، حاول مرة أخرى.")
        )
    }

    override suspend fun toggleBookmark(postId: String): String? {
        if (auth.currentUser == null) return SIGNED_OUT_AR
        // The cached set is now wrong by exactly this post; dropping it is cheaper than guessing.
        bookmarkIds = null
        return apiWrite(
            writeBody("bookmark", "postId" to postId),
            CommunityChrome.tr("تعذّر حفظ المنشور، حاول مرة أخرى.")
        )
    }

    override suspend fun addComment(
        postId: String,
        parentCommentId: String?,
        body: String,
        replyToUsername: String?
    ): String? {
        if (auth.currentUser == null) return SIGNED_OUT_AR
        if (body.isBlank()) return CommunityChrome.tr("اكتب تعليقاً أولاً.")
        return apiWrite(
            writeBody(
                "create_comment",
                "postId" to postId,
                "parentCommentId" to (parentCommentId ?: ""),
                "replyToUsername" to (replyToUsername ?: ""),
                "body" to body.trim()
            ),
            CommunityChrome.tr("تعذّر إضافة التعليق، حاول مرة أخرى.")
        )
    }

    override suspend fun loadComments(
        postId: String,
        afterCommentId: String?
    ): CommunityRepository.CommentPage {
        return try {
            val base = firestore.collection(POSTS).document(postId)
                .collection(COMMENTS)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(COMMENT_PAGE_SIZE.toLong())
            val query = if (afterCommentId == null) {
                base
            } else {
                val anchor = firestore.collection(POSTS).document(postId)
                    .collection(COMMENTS).document(afterCommentId).get().await()
                if (!anchor.exists()) {
                    return CommunityRepository.CommentPage(emptyList(), false, COMMENTS_ERROR)
                }
                base.startAfter(anchor)
            }
            val snap = query.get().await()
            // Deleted/hidden comments never reach the thread. The query has
            // no status condition (that would need its own composite index),
            // so the filter is here; hasMore still counts the raw page, or
            // a page of hidden comments would end paging early.
            val comments = CommunityDoc.visibleComments(
                snap.documents.map { toCommentJMap(it) }
            )
            CommunityRepository.CommentPage(comments, snap.documents.size == COMMENT_PAGE_SIZE)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            CommunityRepository.CommentPage(emptyList(), false, COMMENTS_ERROR)
        }
    }

    override suspend fun toggleCommentVote(
        postId: String,
        commentId: String,
        vote: Int
    ): String? {
        if (auth.currentUser == null) return SIGNED_OUT_AR
        if (vote !in -1..1) return CommunityChrome.tr("تصويت غير صالح.")
        return apiWrite(
            writeBody(
                "vote", "targetType" to "comment",
                "postId" to postId, "commentId" to commentId, "vote" to vote
            ),
            CommunityChrome.tr("تعذّر تسجيل التصويت، حاول مرة أخرى.")
        )
    }

    override suspend fun deleteComment(postId: String, commentId: String): String? {
        if (auth.currentUser == null) return SIGNED_OUT_AR
        return apiWrite(
            writeBody(
                "delete_item", "targetType" to "comment",
                "postId" to postId, "commentId" to commentId
            ),
            CommunityChrome.tr("تعذّر حذف التعليق، حاول مرة أخرى.")
        )
    }

    override suspend fun editPost(postId: String, title: String, body: String): String? {
        if (auth.currentUser == null) return SIGNED_OUT_AR
        if (title.isBlank() || body.isBlank()) return CommunityChrome.tr("اكتب عنوان ونص المشاركة الأول.")
        // The server enforces the free 15-minute window / Pro any time and
        // stamps editedAt; the UI gate alone was never the rule.
        return apiWrite(
            writeBody(
                "edit_own_post", "postId" to postId,
                "title" to title.trim(), "body" to body.trim()
            ),
            CommunityChrome.tr("تعذّر تعديل المنشور، حاول مرة أخرى.")
        )
    }

    override suspend fun deletePost(postId: String): String? {
        if (auth.currentUser == null) return SIGNED_OUT_AR
        return apiWrite(
            writeBody("delete_item", "targetType" to "post", "postId" to postId),
            CommunityChrome.tr("تعذّر حذف المنشور، حاول مرة أخرى.")
        )
    }

    /**
     * Bookmark ids for the signed-in account. The screen asks for these on every open, and the query used to read
     * every bookmark document each time (main, 20 Dec: unbounded queries were the largest unattributed read
     * source). The set is kept for the session and dropped whenever a bookmark is toggled, so a normal browse
     * costs nothing after the first load.
     */
    // The cache belongs to one account (build review, 25 Dec): one shared field was served to whoever was signed in,
    // so a second account on the same device saw the first account's bookmarks until the ten-minute TTL ran out.
    // The uid is stored with the set and checked on every read, so signing out and signing in as someone else can
    // never hand back the previous account's bookmarks - and nothing has to remember to clear it on the way out.
    // One field, not three (main, 25 Dec): the set, its account and its timestamp were three volatiles written one
    // after the other, so a reader on another thread could pair the new set with the previous account's uid - the
    // very leak the per-account key was added to close.
    private data class BookmarkIds(val uid: String, val ids: Set<String>, val atMs: Long)

    @Volatile private var bookmarkIds: BookmarkIds? = null

    private fun rememberBookmarkIds(uid: String, ids: Set<String>) {
        bookmarkIds = BookmarkIds(uid, ids, System.currentTimeMillis())
    }

    override suspend fun loadBookmarkIds(): Set<String> {
        val uid = auth.currentUser?.uid ?: return emptySet()
        bookmarkIds?.let { cached ->
            if (cached.uid == uid && System.currentTimeMillis() - cached.atMs < BOOKMARK_IDS_TTL_MS) {
                return cached.ids
            }
        }
        return try {
            // Server bookmarks live in communityBookmarks as {uid}_{postId}
            // with a uid field (api/community.js bookmark); the old
            // users/{uid}/bookmarks subcollection is written by nobody.
            val ids = firestore.collection(BOOKMARKS)
                .whereEqualTo("uid", uid).get().await()
                .documents.mapNotNull { it.getString("postId") }.toSet()
            rememberBookmarkIds(uid, ids)
            ids
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptySet()
        }
    }

    override suspend fun loadSaved(afterPostId: String?): CommunityRepository.FeedPage {
        val uid = auth.currentUser?.uid ?: return CommunityRepository.FeedPage(
            emptyList(), false, FEED_ERROR
        )
        return try {
            // One page of bookmarks, ordered by the server: this used to read every bookmark document on every
            // page, then keep ten (main, 20 Dec). The anchor is one read, and only after the first page.
            val base = firestore.collection(BOOKMARKS)
                .whereEqualTo("uid", uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit((SAVED_PAGE_SIZE + 1).toLong())
            val query = if (afterPostId == null) {
                base
            } else {
                val anchor = firestore.collection(BOOKMARKS).document("${uid}_$afterPostId").get().await()
                if (!anchor.exists()) return CommunityRepository.FeedPage(emptyList(), false, FEED_ERROR)
                base.startAfter(anchor)
            }
            val marks = query.get().await().documents
            val page = marks.take(SAVED_PAGE_SIZE)
            val posts = page.mapNotNull { mark ->
                val postId = mark.getString("postId") ?: return@mapNotNull null
                val post = firestore.collection(POSTS).document(postId).get().await()
                if (post.exists()) toPostJMap(post).takeIf { CommunityDoc.isVisible(it) } else null
            }
            CommunityRepository.FeedPage(posts, marks.size > SAVED_PAGE_SIZE)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            CommunityRepository.FeedPage(emptyList(), false, FEED_ERROR)
        }
    }

    override suspend fun report(
        postId: String,
        commentId: String?,
        reason: String,
        note: String
    ): CommunityRepository.ReportOutcome {
        if (auth.currentUser == null) return CommunityRepository.ReportOutcome(
            false, message = SIGNED_OUT_AR
        )
        // The server stores the report, counts only trusted reporters toward
        // auto-hide at 3, and refuses a duplicate; the client never hides
        // content itself.
        val (res, err) = apiWriteJson(
            writeBody(
                "report",
                "targetType" to if (commentId == null) "post" else "comment",
                "postId" to postId,
                "commentId" to (commentId ?: ""),
                "reason" to reason,
                "note" to note.trim().take(300)
            ),
            CommunityChrome.tr("تعذّر إرسال البلاغ، حاول مرة أخرى.")
        )
        return if (err == null) CommunityRepository.ReportOutcome(
            accepted = true, autoHidden = res?.optBoolean("autoHidden") == true, message = CommunityChrome.tr("وصل البلاغ، شكرًا ليك.")
        ) else CommunityRepository.ReportOutcome(false, message = err)
    }

    override suspend fun markBestAnswer(postId: String, commentId: String?): String? {
        if (auth.currentUser == null) return SIGNED_OUT_AR
        // Clearing (commentId == null) still has to name the accepted comment:
        // the server refuses an unselect that does not match what is stored.
        val target = commentId ?: try {
            val snap = firestore.collection(POSTS).document(postId).get().await()
            snap.getString("acceptedCommentId")?.takeIf { it.isNotBlank() }
                ?: snap.getString("bestAnswerId")?.takeIf { it.isNotBlank() }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) { null }
        if (target.isNullOrBlank()) return if (commentId == null) null else CommunityChrome.tr("تعذّر اختيار أفضل إجابة، حاول مرة أخرى.")
        return apiWrite(
            writeBody(
                "best_answer", "postId" to postId,
                "commentId" to target,
                "unselect" to (commentId == null)
            ),
            CommunityChrome.tr("تعذّر اختيار أفضل إجابة، حاول مرة أخرى.")
        )
    }

    override suspend fun loadProfile(uid: String): CommunityRepository.ProfileResult {
        return try {
            val snap = firestore.collection(PROFILES).document(uid).get().await()
            if (!snap.exists()) {
                return CommunityRepository.ProfileResult(null, PROFILE_ERROR)
            }
            val profile = (snap.data.orEmpty()).toMutableMap()
            // Recent posts ride inside the profile map; if that query fails (e.g.
            // its composite index is not deployed yet) the profile still loads.
            try {
                val recent = firestore.collection(POSTS)
                    .whereEqualTo("uid", uid)
                    .whereEqualTo("status", ACTIVE)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(5).get().await()
                profile["recentPosts"] = recent.documents.map { toPostJMap(it) }
            } catch (ignored: Exception) {
            }
            CommunityRepository.ProfileResult(
                CommunityDoc.normalizeProfile(profile, uid, viewerUid = auth.currentUser?.uid)
            )
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            CommunityRepository.ProfileResult(null, PROFILE_ERROR)
        }
    }

    /**
     * A post document in the shape the screens read (see [CommunityDoc]):
     * canonical and legacy keys side by side, createdAtMs derived from the
     * server timestamp, isMine/likedByMe resolved for the signed-in user.
     */
    private fun toPostJMap(doc: DocumentSnapshot): JMap =
        CommunityDoc.normalizePost(doc.data.orEmpty(), doc.id, auth.currentUser?.uid)

    /** A comment document in the shape the thread reads (see [CommunityDoc]). */
    private fun toCommentJMap(doc: DocumentSnapshot): JMap =
        CommunityDoc.normalizeComment(doc.data.orEmpty(), doc.id, auth.currentUser?.uid)


    companion object {
        const val POSTS = "communityPosts"
        const val COMMENTS = "comments"
        const val PROFILES = "communityProfiles"
        const val BOOKMARKS = "communityBookmarks"
        /** How long the session keeps the bookmark id set before asking again. */
        private const val BOOKMARK_IDS_TTL_MS = 10 * 60 * 1000L
        const val ACTIVE = "active"

        /** Legacy feed page size from the CommunityRepository header: 10 per page. */
        const val FEED_PAGE_SIZE = 10
        const val SAVED_PAGE_SIZE = 10

        /** Paging size for comments; legacy COMMENT_PAGE_SIZE value was not verified. */
        const val COMMENT_PAGE_SIZE = 20

        /** Reports on one post/comment that auto-hide it pending review (assumption). */
        const val REPORTS_TO_AUTO_HIDE = 3

        // Error codes for paged loads; the interface notes FeedError.text maps them
        // like legacy communityFeedError.
        const val FEED_ERROR = "communityFeedError"
        const val COMMENTS_ERROR = "communityCommentsError"
        const val PROFILE_ERROR = "communityProfileError"

        const val SIGNED_OUT_AR = "سجّل الدخول أولاً لاستخدام المجتمع."
    }
}
