package eg.rafeeq.app.community

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.util.FailureText
import kotlinx.coroutines.tasks.await

/**
 * Real Firestore backend for the community lane (Instinct native brief, item 4).
 *
 * Replaces [NoBackendCommunityRepository], which returned empty feeds with no server.
 * Shape follows the [CommunityRepository] contract and its header note: legacy uses
 * Firestore `communityPosts` ordered by createdAt desc, 10 per page, status == active.
 * Call conventions copy [eg.rafeeq.app.support.FirestoreTicketSource]: constructor takes
 * (FirebaseFirestore, FirebaseAuth), auth is `auth.currentUser?.uid`, server stamps are
 * [FieldValue.serverTimestamp], multi-write operations use a batch, and failures go
 * through [FailureText.failureText] with an Arabic fallback.
 *
 * VERIFIED on branch muse/native-phase1 @ 32af59d1bfa3ebdc48fcb138a9057454ba0f4fef:
 * the [CommunityRepository] interface, FirestoreTicketSource, and app/build.gradle.kts
 * (firebase-bom 33.1.2, firebase-firestore-ktx and firebase-auth-ktx are already present,
 * so no dependency was added).
 *
 * Write keys are the canonical ones the rules allow: post — room, tag, title, body,
 * authorUid, authorName, official, status, createdAt, likeCount, likedBy, commentCount,
 * bestAnswerId; comment — authorUid, authorName, body, parentCommentId, status, createdAt,
 * upvoters, downvoters, voteCount; bookmark — postId, savedAt; report — postId, commentId,
 * reason, reporterUid, status, createdAt; profile — the users/{uid} document plus its
 * recent posts. The screens read the legacy spellings (uid, likesCount, commentsCount,
 * createdAtMs…), so reads are normalised through [CommunityDoc] — which also accepts
 * old documents written with either spelling — and writes never carry the legacy keys.
 *
 * Composite indexes required (see firestore.indexes.json at the repo root):
 * communityPosts (status ASC, createdAt DESC) for the feed, and communityPosts
 * (authorUid ASC, status ASC, createdAt DESC) for loadProfile's recent posts.
 * Deploying the rules/indexes needs a real checkout / Firebase console — not done here.
 *
 * NOT compile-verified and NOT run-verified in this VM (no Android build here). The live
 * check that still needs a real device: post on one device appears on another.
 */
class FirestoreCommunityRepository(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) : CommunityRepository {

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
            CommunityRepository.FeedPage(posts, posts.size == FEED_PAGE_SIZE)
        } catch (e: Exception) {
            CommunityRepository.FeedPage(emptyList(), false, FEED_ERROR)
        }
    }

    override suspend fun loadPost(postId: String): JMap? {
        return try {
            val snap = firestore.collection(POSTS).document(postId).get().await()
            if (!snap.exists()) null
            else toPostJMap(snap).takeIf { CommunityDoc.isVisible(it) }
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
        val uid = auth.currentUser?.uid ?: return SIGNED_OUT_AR
        if (title.isBlank() || body.isBlank()) return "اكتب عنواناً ونصاً للمنشور أولاً."
        return try {
            val doc = mutableMapOf<String, Any?>(
                "room" to room,
                "tag" to tag,
                "title" to title.trim(),
                "body" to body.trim(),
                "authorUid" to uid,
                "authorName" to (auth.currentUser?.displayName ?: ""),
                "official" to asOfficial,
                "status" to ACTIVE,
                "createdAt" to FieldValue.serverTimestamp(),
                "likeCount" to 0,
                "likedBy" to emptyList<String>(),
                "commentCount" to 0,
                "bestAnswerId" to null
            )
            firestore.collection(POSTS).add(doc).await()
            null
        } catch (e: Exception) {
            FailureText.failureText(e, "ar", "تعذّر نشر المنشور، حاول مرة أخرى.")
        }
    }

    override suspend fun toggleLike(postId: String): String? {
        val uid = auth.currentUser?.uid ?: return SIGNED_OUT_AR
        return try {
            val ref = firestore.collection(POSTS).document(postId)
            val snap = ref.get().await()
            if (!snap.exists()) return "المنشور غير موجود."
            // Transaction, not read-then-write: two devices liking at once cannot
            // lose each other's like or drift likeCount away from likedBy.
            firestore.runTransaction { tx ->
                val current = tx.get(ref)
                // Only likedBy/likeCount change — the two fields the rules
                // let a non-author touch. The count moves by delta so a
                // legacy count recorded before likedBy existed survives.
                val stored = ((current.get("likeCount") as? Number) ?: (current.get("likesCount") as? Number))?.toInt() ?: 0
                val t = CommunityDoc.toggleLike(stringList(current, "likedBy"), stored, uid)
                tx.update(
                    ref,
                    mapOf("likedBy" to t.likedBy, "likeCount" to t.likeCount)
                )
            }.await()
            null
        } catch (e: Exception) {
            FailureText.failureText(e, "ar", "تعذّر تسجيل الإعجاب، حاول مرة أخرى.")
        }
    }

    override suspend fun toggleBookmark(postId: String): String? {
        val uid = auth.currentUser?.uid ?: return SIGNED_OUT_AR
        return try {
            val ref = firestore.collection(USERS).document(uid)
                .collection(BOOKMARKS).document(postId)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "postId" to postId,
                        "savedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            null
        } catch (e: Exception) {
            FailureText.failureText(e, "ar", "تعذّر حفظ المنشور، حاول مرة أخرى.")
        }
    }

    override suspend fun addComment(
        postId: String,
        parentCommentId: String?,
        body: String
    ): String? {
        val uid = auth.currentUser?.uid ?: return SIGNED_OUT_AR
        if (body.isBlank()) return "اكتب تعليقاً أولاً."
        return try {
            val postRef = firestore.collection(POSTS).document(postId)
            if (!postRef.get().await().exists()) return "المنشور غير موجود."
            val comment = mutableMapOf<String, Any?>(
                "authorUid" to uid,
                "authorName" to (auth.currentUser?.displayName ?: ""),
                "body" to body.trim(),
                "status" to ACTIVE,
                "createdAt" to FieldValue.serverTimestamp(),
                "upvoters" to emptyList<String>(),
                "downvoters" to emptyList<String>(),
                "voteCount" to 0
            )
            if (parentCommentId != null) comment["parentCommentId"] = parentCommentId
            // Comment + counter go together in one transaction: a comment
            // without the count moving would leave the post badge wrong.
            // The counter is computed from whichever spelling the post
            // carries — a plain increment would start commentCount at 1 on
            // a legacy post whose commentsCount already says 10.
            val commentRef = postRef.collection(COMMENTS).document()
            firestore.runTransaction { tx ->
                val post = tx.get(postRef)
                val stored = ((post.get("commentCount") as? Number) ?: (post.get("commentsCount") as? Number))?.toInt() ?: 0
                tx.set(commentRef, comment)
                tx.update(postRef, "commentCount", stored + 1)
            }.await()
            null
        } catch (e: Exception) {
            FailureText.failureText(e, "ar", "تعذّر إضافة التعليق، حاول مرة أخرى.")
        }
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
        } catch (e: Exception) {
            CommunityRepository.CommentPage(emptyList(), false, COMMENTS_ERROR)
        }
    }

    override suspend fun toggleCommentVote(
        postId: String,
        commentId: String,
        vote: Int
    ): String? {
        val uid = auth.currentUser?.uid ?: return SIGNED_OUT_AR
        if (vote !in -1..1) return "تصويت غير صالح."
        return try {
            val ref = firestore.collection(POSTS).document(postId)
                .collection(COMMENTS).document(commentId)
            if (!ref.get().await().exists()) return "التعليق غير موجود."
            firestore.runTransaction { tx ->
                val current = tx.get(ref)
                val ups = stringList(current, "upvoters")
                val downs = stringList(current, "downvoters")
                val newUps = when (vote) {
                    1 -> if (uid in ups) ups else ups + uid
                    else -> ups - uid
                }
                val newDowns = when (vote) {
                    -1 -> if (uid in downs) downs else downs + uid
                    else -> downs - uid
                }
                tx.update(
                    ref,
                    mapOf(
                        "upvoters" to newUps,
                        "downvoters" to newDowns,
                        "voteCount" to (newUps.size - newDowns.size)
                    )
                )
            }.await()
            null
        } catch (e: Exception) {
            FailureText.failureText(e, "ar", "تعذّر تسجيل التصويت، حاول مرة أخرى.")
        }
    }

    override suspend fun deleteComment(postId: String, commentId: String): String? {
        val uid = auth.currentUser?.uid ?: return SIGNED_OUT_AR
        return try {
            val postRef = firestore.collection(POSTS).document(postId)
            val ref = postRef.collection(COMMENTS).document(commentId)
            val snap = ref.get().await()
            if (!snap.exists()) return "التعليق غير موجود."
            if (!CommunityDoc.isMine(snap.data.orEmpty(), uid)) return "لا يمكنك حذف تعليق لا يخصّك."
            firestore.runTransaction { tx ->
                val post = tx.get(postRef)
                val stored = ((post.get("commentCount") as? Number) ?: (post.get("commentsCount") as? Number))?.toInt() ?: 0
                tx.delete(ref)
                tx.update(postRef, "commentCount", (stored - 1).coerceAtLeast(0))
            }.await()
            null
        } catch (e: Exception) {
            FailureText.failureText(e, "ar", "تعذّر حذف التعليق، حاول مرة أخرى.")
        }
    }

    override suspend fun editPost(postId: String, title: String, body: String): String? {
        val uid = auth.currentUser?.uid ?: return SIGNED_OUT_AR
        if (title.isBlank() || body.isBlank()) return "اكتب عنواناً ونصاً للمنشور أولاً."
        return try {
            val ref = firestore.collection(POSTS).document(postId)
            val snap = ref.get().await()
            if (!snap.exists()) return "المنشور غير موجود."
            if (!CommunityDoc.isMine(snap.data.orEmpty(), uid)) return "لا يمكنك تعديل منشور لا يخصّك."
            ref.update(
                mapOf(
                    "title" to title.trim(),
                    "body" to body.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            null
        } catch (e: Exception) {
            FailureText.failureText(e, "ar", "تعذّر تعديل المنشور، حاول مرة أخرى.")
        }
    }

    override suspend fun deletePost(postId: String): String? {
        val uid = auth.currentUser?.uid ?: return SIGNED_OUT_AR
        return try {
            val ref = firestore.collection(POSTS).document(postId)
            val snap = ref.get().await()
            if (!snap.exists()) return "المنشور غير موجود."
            if (!CommunityDoc.isMine(snap.data.orEmpty(), uid)) return "لا يمكنك حذف منشور لا يخصّك."
            // Soft delete: the feed only lists status == active, and keeping the
            // document preserves its comments and reports for review.
            ref.update(
                mapOf(
                    "status" to "deleted",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            null
        } catch (e: Exception) {
            FailureText.failureText(e, "ar", "تعذّر حذف المنشور، حاول مرة أخرى.")
        }
    }

    override suspend fun loadBookmarkIds(): Set<String> {
        val uid = auth.currentUser?.uid ?: return emptySet()
        return try {
            firestore.collection(USERS).document(uid)
                .collection(BOOKMARKS).get().await()
                .documents.mapNotNull { it.getString("postId") ?: it.id }.toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    override suspend fun loadSaved(afterPostId: String?): CommunityRepository.FeedPage {
        val uid = auth.currentUser?.uid ?: return CommunityRepository.FeedPage(
            emptyList(), false, FEED_ERROR
        )
        return try {
            val base = firestore.collection(USERS).document(uid)
                .collection(BOOKMARKS)
                .orderBy("savedAt", Query.Direction.DESCENDING)
                .limit(SAVED_PAGE_SIZE.toLong())
            val query = if (afterPostId == null) {
                base
            } else {
                val anchor = firestore.collection(USERS).document(uid)
                    .collection(BOOKMARKS).document(afterPostId).get().await()
                if (!anchor.exists()) {
                    return CommunityRepository.FeedPage(emptyList(), false, FEED_ERROR)
                }
                base.startAfter(anchor)
            }
            val marks = query.get().await().documents
            val posts = marks.mapNotNull { mark ->
                val postId = mark.getString("postId") ?: mark.id
                val post = firestore.collection(POSTS).document(postId).get().await()
                if (post.exists()) toPostJMap(post).takeIf { CommunityDoc.isVisible(it) } else null
            }
            CommunityRepository.FeedPage(posts, marks.size == SAVED_PAGE_SIZE)
        } catch (e: Exception) {
            CommunityRepository.FeedPage(emptyList(), false, FEED_ERROR)
        }
    }

    override suspend fun report(
        postId: String,
        commentId: String?,
        reason: String
    ): CommunityRepository.ReportOutcome {
        val uid = auth.currentUser?.uid ?: return CommunityRepository.ReportOutcome(
            false, message = SIGNED_OUT_AR
        )
        return try {
            val doc = mutableMapOf<String, Any?>(
                "postId" to postId,
                "commentId" to commentId,
                "reason" to reason,
                "reporterUid" to uid,
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp()
            )
            firestore.collection(REPORTS).add(doc).await()
            // Legacy "content held for review": once several distinct reports pile up
            // on the same post/comment, hide it pending review. The threshold (3) is
            // an assumption — confirm against legacy before treating it as policy.
            val targetReports = firestore.collection(REPORTS)
                .whereEqualTo("postId", postId).get().await().documents
                .filter { if (commentId == null) it.getString("commentId") == null else it.getString("commentId") == commentId }
            val autoHidden = if (targetReports.size >= REPORTS_TO_AUTO_HIDE) {
                val target = if (commentId == null) {
                    firestore.collection(POSTS).document(postId)
                } else {
                    firestore.collection(POSTS).document(postId)
                        .collection(COMMENTS).document(commentId)
                }
                target.update("status", "hidden").await()
                true
            } else {
                false
            }
            CommunityRepository.ReportOutcome(
                accepted = true,
                autoHidden = autoHidden,
                message = "تم إرسال البلاغ، شكراً لك."
            )
        } catch (e: Exception) {
            CommunityRepository.ReportOutcome(
                false,
                message = FailureText.failureText(e, "ar", "تعذّر إرسال البلاغ، حاول مرة أخرى.")
            )
        }
    }

    override suspend fun markBestAnswer(postId: String, commentId: String?): String? {
        val uid = auth.currentUser?.uid ?: return SIGNED_OUT_AR
        return try {
            val ref = firestore.collection(POSTS).document(postId)
            val snap = ref.get().await()
            if (!snap.exists()) return "المنشور غير موجود."
            if (!CommunityDoc.isMine(snap.data.orEmpty(), uid)) {
                return "فقط صاحب المنشور يختار أفضل إجابة."
            }
            if (commentId != null) {
                val comment = ref.collection(COMMENTS).document(commentId).get().await()
                if (!comment.exists()) return "التعليق غير موجود."
            }
            ref.update("bestAnswerId", commentId).await()
            null
        } catch (e: Exception) {
            FailureText.failureText(e, "ar", "تعذّر اختيار أفضل إجابة، حاول مرة أخرى.")
        }
    }

    override suspend fun loadProfile(uid: String): CommunityRepository.ProfileResult {
        return try {
            val snap = firestore.collection(USERS).document(uid).get().await()
            if (!snap.exists()) {
                return CommunityRepository.ProfileResult(null, PROFILE_ERROR)
            }
            val profile = (snap.data.orEmpty()).toMutableMap()
            // Recent posts ride inside the profile map; if that query fails (e.g.
            // its composite index is not deployed yet) the profile still loads.
            try {
                val recent = firestore.collection(POSTS)
                    .whereEqualTo("authorUid", uid)
                    .whereEqualTo("status", ACTIVE)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(5).get().await()
                profile["recentPosts"] = recent.documents.map { toPostJMap(it) }
            } catch (ignored: Exception) {
            }
            CommunityRepository.ProfileResult(CommunityDoc.normalizeProfile(profile, uid))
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

    private fun stringList(doc: DocumentSnapshot, field: String): List<String> {
        @Suppress("UNCHECKED_CAST")
        val raw = doc.get(field) as? List<*>
        return raw.orEmpty().filterIsInstance<String>()
    }

    companion object {
        const val POSTS = "communityPosts"
        const val COMMENTS = "comments"
        const val REPORTS = "communityReports"
        const val USERS = "users"
        const val BOOKMARKS = "bookmarks"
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
