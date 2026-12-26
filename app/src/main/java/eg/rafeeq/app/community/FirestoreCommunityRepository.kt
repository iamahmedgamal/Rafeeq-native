package eg.rafeeq.app.community

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestoreException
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
    private suspend fun apiWriteJson(body: JSONObject, fallback: String, expectedUid: String? = null): Pair<JSONObject?, String?> {
        val user = auth.currentUser ?: return null to SIGNED_OUT_AR
        if (expectedUid != null && user.uid != expectedUid) return null to SIGNED_OUT_AR
        val token = try { user.getIdToken(false).await().token } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) { null }
        if (token.isNullOrBlank() || auth.currentUser?.uid != user.uid) return null to SIGNED_OUT_AR
        return try {
            val res = http.postJson("/api/community", body, mapOf("Authorization" to "Bearer $token"))
            if (auth.currentUser?.uid != user.uid) return null to SIGNED_OUT_AR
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

    private fun publishResult(res: JSONObject?, err: String?, key: String, uid: String?): CommunityRepository.PublishResult {
        if (err != null) return CommunityRepository.PublishResult(error = err)
        if (res?.optBoolean("reviewRequired") == true) return CommunityRepository.PublishResult(
            reviewRequired = true,
            message = CommunityChrome.tr(res.optString("message").ifBlank { "النص اتحفظ للمراجعة ومش منشور دلوقتي." }),
        )
        val raw = res?.optJSONObject(key)?.let { eg.rafeeq.app.expenses.Json.asObject(eg.rafeeq.app.expenses.Json.parse(it.toString())) }
        val row = raw?.let {
            if (key == "comment") CommunityDoc.normalizeComment(it, myUid = uid)
            else CommunityDoc.normalizePost(it, myUid = uid)
        }
        return CommunityRepository.PublishResult(row = row)
    }

    private suspend fun readVotes(rows: List<JMap>, targetType: String, uid: String): List<JMap> {
        val refIds = rows.mapNotNull { row -> (row["id"] as? String)?.let { CommunityVotes.documentId(targetType, it, uid) } }
        if (refIds.isEmpty()) return rows
        return try {
            // Only the current viewer's deterministic vote IDs, one bounded query per page, not all votes in the community.
            val votes = firestore.collection(VOTES)
                .whereIn(FieldPath.documentId(), refIds.distinct())
                .get().await().documents.associate { doc -> doc.id to (doc.getLong("vote")?.toInt() ?: 0) }
            if (auth.currentUser?.uid != uid) return emptyList()
            rows.map { row ->
                val refId = (row["id"] as? String)?.let { CommunityVotes.documentId(targetType, it, uid) }
                CommunityVotes.withViewerVote(row, refId?.let { votes[it] } ?: 0)
            }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Counts and content remain readable; selection is unknown rather than invented from obsolete voter arrays.
            if (auth.currentUser?.uid != uid) emptyList() else rows.map { CommunityVotes.withViewerVote(it, null) }
        }
    }

    private suspend fun submitVote(postId: String, commentId: String?, pressed: Int): CommunityRepository.VoteResult {
        if (pressed != 1 && pressed != -1) return CommunityRepository.VoteResult(error = CommunityChrome.tr("تصويت غير صالح."))
        val (res, err) = apiWriteJson(
            writeBody("vote", "targetType" to if (commentId == null) "post" else "comment",
                "postId" to postId, "commentId" to commentId, "vote" to pressed),
            CommunityChrome.tr("تعذّر تسجيل التصويت، حاول مرة أخرى."),
        )
        return CommunityRepository.VoteResult(
            error = err,
            myVote = res?.takeIf { it.has("myVote") }?.optInt("myVote"),
            likesCount = res?.takeIf { it.has("likesCount") }?.optInt("likesCount"),
            dislikesCount = res?.takeIf { it.has("dislikesCount") }?.optInt("dislikesCount"),
        )
    }

    override suspend fun loadFeed(afterPostId: String?): CommunityRepository.FeedPage {
        val uid = auth.currentUser?.uid ?: return CommunityRepository.FeedPage(emptyList(), false, SIGNED_OUT_AR)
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
            val posts = readVotes(snap.documents.map { toPostJMap(it, uid) }.filter { CommunityDoc.isVisible(it) }, "post", uid)
            if (auth.currentUser?.uid != uid) return CommunityRepository.FeedPage(emptyList(), false, SIGNED_OUT_AR)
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
        val uid = auth.currentUser?.uid ?: return null
        return try {
            val snap = firestore.collection(POSTS).document(postId).get().await()
            if (!snap.exists() || auth.currentUser?.uid != uid) null
            else readVotes(listOf(toPostJMap(snap, uid)).filter { CommunityDoc.isVisible(it) }, "post", uid).firstOrNull()
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun createPost(room: String, tag: String, title: String, body: String, asOfficial: Boolean): String? =
        publishPost(room, tag, title, body, asOfficial).error

    override suspend fun publishPost(
        room: String, tag: String, title: String, body: String, asOfficial: Boolean
    ): CommunityRepository.PublishResult {
        val uid = auth.currentUser?.uid ?: return CommunityRepository.PublishResult(error = SIGNED_OUT_AR)
        PostDraft.error(title, body)?.let { return CommunityRepository.PublishResult(error = it) }
        val (res, err) = apiWriteJson(
            writeBody(
                "create_post",
                "room" to room, "tag" to tag,
                "title" to title.trim(), "body" to body.trim(),
                "asOfficialRafeeq" to asOfficial
            ),
            CommunityChrome.tr("تعذّر نشر المنشور، حاول مرة أخرى.")
        )
        return publishResult(res, err, "post", uid)
    }

    override suspend fun toggleLike(postId: String): String? = votePost(postId).error
    override suspend fun votePost(postId: String): CommunityRepository.VoteResult = submitVote(postId, null, 1)

    override suspend fun toggleBookmark(postId: String): String? {
        if (auth.currentUser == null) return SIGNED_OUT_AR
        // The cached set is now wrong by exactly this post; dropping it is cheaper than guessing.
        bookmarkIds = null
        return apiWrite(
            writeBody("bookmark", "postId" to postId),
            CommunityChrome.tr("تعذّر حفظ المنشور، حاول مرة أخرى.")
        )
    }

    override suspend fun addComment(postId: String, parentCommentId: String?, body: String, replyToUsername: String?): String? =
        publishComment(postId, parentCommentId, body, replyToUsername).error

    override suspend fun publishComment(
        postId: String, parentCommentId: String?, body: String, replyToUsername: String?
    ): CommunityRepository.PublishResult {
        val uid = auth.currentUser?.uid ?: return CommunityRepository.PublishResult(error = SIGNED_OUT_AR)
        ReplyDraft.validationError(body)?.let { return CommunityRepository.PublishResult(error = it) }
        val (res, err) = apiWriteJson(
            writeBody(
                "create_comment",
                "postId" to postId,
                "parentCommentId" to (parentCommentId ?: ""),
                "replyToUsername" to (replyToUsername?.takeIf { Usernames.isStored(it) } ?: ""),
                "body" to body.trim()
            ),
            CommunityChrome.tr("تعذّر إضافة التعليق، حاول مرة أخرى.")
        )
        return publishResult(res, err, "comment", uid)
    }

    override suspend fun loadComments(
        postId: String,
        afterCommentId: String?
    ): CommunityRepository.CommentPage {
        val uid = auth.currentUser?.uid ?: return CommunityRepository.CommentPage(emptyList(), false, SIGNED_OUT_AR)
        return try {
            // Firestore rules require active status in the query. Document-ID order matches the deployed web query
            // and needs no new composite index; c_<epoch> IDs sort chronologically. Render also sorts legacy rows by time.
            val base = firestore.collection(POSTS).document(postId)
                .collection(COMMENTS)
                .whereEqualTo("status", ACTIVE)
                .orderBy(FieldPath.documentId(), Query.Direction.ASCENDING)
                .limit(COMMENT_PAGE_SIZE.toLong())
            val query = if (afterCommentId == null) base else base.startAfter(afterCommentId)
            val snap = query.get().await()
            val comments = readVotes(CommunityDoc.visibleComments(snap.documents.map { toCommentJMap(it, uid, postId) }), "comment", uid)
            if (auth.currentUser?.uid != uid) return CommunityRepository.CommentPage(emptyList(), false, SIGNED_OUT_AR)
            CommunityRepository.CommentPage(comments, snap.documents.size == COMMENT_PAGE_SIZE, nextAnchor = snap.documents.lastOrNull()?.id)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            CommunityRepository.CommentPage(emptyList(), false, COMMENTS_ERROR)
        }
    }

    override suspend fun toggleCommentVote(postId: String, commentId: String, vote: Int): String? =
        voteComment(postId, commentId, vote).error
    override suspend fun voteComment(postId: String, commentId: String, pressed: Int): CommunityRepository.VoteResult =
        submitVote(postId, commentId, pressed)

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

    override suspend fun editPost(postId: String, title: String, body: String): String? =
        publishEdit(postId, title, body, null, null).error

    override suspend fun publishEdit(postId: String, title: String, body: String, expectedTitle: String?, expectedBody: String?): CommunityRepository.PublishResult {
        val uid = auth.currentUser?.uid ?: return CommunityRepository.PublishResult(error = SIGNED_OUT_AR)
        PostDraft.error(title, body)?.let { return CommunityRepository.PublishResult(error = it) }
        // The server enforces the free 15-minute window / Pro any time and
        // stamps editedAt; the UI gate alone was never the rule.
        val (res, err) = apiWriteJson(
            writeBody(
                "edit_own_post", "postId" to postId,
                "title" to title.trim(), "body" to body.trim(),
                "expectedTitle" to expectedTitle, "expectedBody" to expectedBody,
            ),
            CommunityChrome.tr("تعذّر تعديل المنشور، حاول مرة أخرى.")
        )
        return publishResult(res, err, "post", uid)
    }

    override suspend fun deletePost(postId: String): String? {
        if (auth.currentUser == null) return SIGNED_OUT_AR
        return apiWrite(
            writeBody("delete_item", "targetType" to "post", "postId" to postId),
            CommunityChrome.tr("تعذّر حذف المنشور، حاول مرة أخرى.")
        )
    }

    override suspend fun canModerateCommunity(expectedUid: String): Boolean {
        val (response, error) = apiWriteJson(writeBody("moderation_capabilities"), CommunityRepository.OFFLINE, expectedUid)
        return error == null && ModerationAccess.granted(expectedUid, auth.currentUser?.uid,
            response?.opt("ok"), response?.opt("canModerateCommunity"))
    }

    override suspend fun hideModeratedContent(expectedUid: String, target: ModerationTarget): String? {
        val fallback = CommunityChrome.tr("تعذّر إخفاء المحتوى. حدّث المجتمع وحاول تاني.")
        if (auth.currentUser?.uid != expectedUid || !target.otherThan(expectedUid)) return fallback
        val expectedContent = JSONObject().apply {
            put("uid", target.uid); put("status", target.status)
            put("title", target.title ?: JSONObject.NULL); put("body", target.body ?: JSONObject.NULL)
        }
        val (response, error) = apiWriteJson(
            writeBody("admin_moderate", "targetType" to target.targetType,
                "postId" to target.postId, "commentId" to target.commentId,
                "status" to "hidden", "expectedContent" to expectedContent),
            fallback, expectedUid)
        return if (error == null && response?.opt("ok") == true) null else error ?: fallback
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
            if (auth.currentUser?.uid != uid) return emptySet()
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
                .orderBy(FieldPath.documentId(), Query.Direction.ASCENDING)
                .limit((SAVED_PAGE_SIZE + 1).toLong())
            val query = if (afterPostId == null) base else base.startAfter(afterPostId)
            val marks = query.get().await().documents
            val page = marks.take(SAVED_PAGE_SIZE)
            val posts = page.mapNotNull { mark ->
                val postId = mark.getString("postId") ?: return@mapNotNull null
                try {
                    val post = firestore.collection(POSTS).document(postId).get().await()
                    if (post.exists()) toPostJMap(post, uid).takeIf { CommunityDoc.isVisible(it) } else null
                } catch (e: FirebaseFirestoreException) {
                    // A previously bookmarked post can now be deleted/held. Do not let its denied read hide the rest.
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED || e.code == FirebaseFirestoreException.Code.NOT_FOUND) null else throw e
                }
            }
            val hydrated = readVotes(posts, "post", uid)
            if (auth.currentUser?.uid != uid) return CommunityRepository.FeedPage(emptyList(), false, SIGNED_OUT_AR)
            CommunityRepository.FeedPage(hydrated, marks.size > SAVED_PAGE_SIZE, nextAnchor = page.lastOrNull()?.id)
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
        val viewer = auth.currentUser?.uid ?: return CommunityRepository.ProfileResult(null, SIGNED_OUT_AR)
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
                    .limit(5).get().await()
                profile["recentPosts"] = recent.documents.map { toPostJMap(it, viewer) }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (ignored: Exception) {
            }
            if (auth.currentUser?.uid != viewer) return CommunityRepository.ProfileResult(null, SIGNED_OUT_AR)
            CommunityRepository.ProfileResult(
                CommunityDoc.normalizeProfile(profile, uid, viewerUid = viewer)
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
    private fun toPostJMap(doc: DocumentSnapshot, viewerUid: String?): JMap {
        val raw = doc.data.orEmpty()
        return CommunityDoc.normalizePost(raw, doc.id, viewerUid).toMutableMap().apply {
            remove(ModerationTarget.LOCAL_KEY)
            ModerationTarget.capture(raw, doc.id)?.let { put(ModerationTarget.LOCAL_KEY, it) }
        }
    }

    /** A comment document in the shape the thread reads (see [CommunityDoc]). */
    private fun toCommentJMap(doc: DocumentSnapshot, viewerUid: String?, postId: String): JMap {
        val raw = doc.data.orEmpty()
        return CommunityDoc.normalizeComment(raw, doc.id, viewerUid).toMutableMap().apply {
            remove(ModerationTarget.LOCAL_KEY)
            ModerationTarget.capture(raw, postId, doc.id)?.let { put(ModerationTarget.LOCAL_KEY, it) }
        }
    }


    companion object {
        const val POSTS = "communityPosts"
        const val COMMENTS = "comments"
        const val PROFILES = "communityProfiles"
        const val BOOKMARKS = "communityBookmarks"
        const val VOTES = "communityVotes"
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
