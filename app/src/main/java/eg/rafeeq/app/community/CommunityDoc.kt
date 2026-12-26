package eg.rafeeq.app.community

/**
 * One read-side shape for community documents, whichever keys wrote them.
 *
 * Firestore writes (and the security rules) use the canonical keys:
 * `authorUid`, `likeCount`, `commentCount`, `createdAt` (server timestamp),
 * `likedBy`, `bestAnswerId`, `official`. The screens were ported from the
 * legacy web UI and read `uid`, `likesCount`, `commentsCount`,
 * `createdAtMs`, `acceptedCommentId`, `isOfficialRafeeq`, `authorAvatar`…
 * Passing raw documents through therefore showed every post with no owner
 * (no edit/delete, profile opened with an empty uid), zero likes/comments
 * and no time.
 *
 * The fix is read-side only: writes keep the canonical keys the rules
 * allow, and every document is normalised here before a screen sees it.
 * Both spellings are present in the normalised map, so canonical readers
 * and legacy readers agree, and old documents written with either spelling
 * (or a mix) read correctly. Nothing here writes to Firestore.
 */
object CommunityDoc {

    private fun str(v: Any?): String = if (v == null) "" else Js.str(v).trim()

    private fun firstStr(m: JMap, vararg keys: String): String {
        for (k in keys) {
            val s = str(m[k])
            if (s.isNotEmpty()) return s
        }
        return ""
    }

    /** First numeric value among [keys], or null when none of them is a number. */
    private fun firstNum(m: JMap, vararg keys: String): Double? {
        for (k in keys) {
            val v = m[k] ?: continue
            val n = Js.number(v)
            if (!n.isNaN()) return n
        }
        return null
    }

    fun stringList(v: Any?): List<String> =
        (v as? List<*>)?.mapNotNull { it as? String }?.filter { it.isNotEmpty() }?.distinct()
            ?: emptyList()

    /** Author uid under either spelling (`authorUid` canonical, `uid` legacy). */
    fun authorUid(m: JMap): String = firstStr(m, "authorUid", "uid", "userId")

    /** The official persona is not a link to the private staff account behind the post. */
    fun publicProfileUid(m: JMap): String? =
        if (m["official"] == true || m["isOfficialRafeeq"] == true || m["isOfficial"] == true) null
        else authorUid(m).takeIf { it.isNotEmpty() }

    /** True when [m] (post or comment) belongs to [myUid], either spelling. */
    fun isMine(m: JMap, myUid: String?): Boolean =
        !myUid.isNullOrBlank() && authorUid(m) == myUid

    /**
     * Deleted/hidden content never renders. A missing status is visible:
     * legacy documents predate the field, and the feed query already asks
     * Firestore for `status == active` — this filter is what keeps a
     * soft-deleted or report-hidden comment out of the thread, where the
     * comments query carries no status condition.
     */
    fun isVisible(m: JMap): Boolean {
        if (Js.truthy(m["deletedByUser"])) return false
        return when (str(m["status"]).lowercase()) {
            "deleted", "hidden", "removed", "hold" -> false
            else -> true
        }
    }

    fun visibleComments(comments: List<JMap>): List<JMap> = comments.filter { isVisible(it) }

    /**
     * Epoch millis from every shape a timestamp arrives in: a number
     * (millis, or seconds when it is too small to be millis), an ISO
     * string, a `{seconds, nanoseconds}` / `{toDateMs}` map, a
     * [java.util.Date], or a Firestore Timestamp (duck-typed through
     * `toDate()`/`getSeconds()` so this file stays free of Firebase types
     * and unit-testable on the JVM).
     */
    fun epochMs(v: Any?): Double? {
        if (v == null) return null
        return when (v) {
            is Number -> {
                val n = v.toDouble()
                when {
                    n.isNaN() || n <= 0.0 -> null
                    n < 1e11 -> n * 1000.0 // epoch seconds
                    else -> n // epoch millis
                }
            }
            is String -> {
                val t = v.trim()
                if (t.isEmpty()) null
                else t.toDoubleOrNull()?.let { epochMs(it) }
                    ?: Js.parseDate(t).takeIf { it.isFinite() && it > 0.0 }
            }
            is Map<*, *> -> {
                val toDateMs = Js.number(v["toDateMs"])
                if (!toDateMs.isNaN() && toDateMs > 0.0) return toDateMs
                val seconds = Js.number(v["seconds"] ?: v["_seconds"])
                if (seconds.isNaN() || seconds <= 0.0) return null
                val nanos = Js.number(v["nanoseconds"] ?: v["_nanoseconds"])
                seconds * 1000.0 + if (nanos.isNaN()) 0.0 else nanos / 1_000_000.0
            }
            is java.util.Date -> v.time.toDouble().takeIf { it > 0.0 }
            else -> epochMsFromObject(v)
        }
    }

    private fun epochMsFromObject(v: Any): Double? {
        // Firestore Timestamp: toDate() is the documented conversion.
        runCatching {
            val date = v.javaClass.getMethod("toDate").invoke(v)
            if (date is java.util.Date) return date.time.toDouble().takeIf { it > 0.0 }
        }
        runCatching {
            val seconds = (v.javaClass.getMethod("getSeconds").invoke(v) as? Number)?.toDouble()
            if (seconds != null && seconds > 0.0) {
                val nanos = runCatching {
                    (v.javaClass.getMethod("getNanoseconds").invoke(v) as? Number)?.toDouble()
                }.getOrNull() ?: 0.0
                return seconds * 1000.0 + nanos / 1_000_000.0
            }
        }
        return null
    }

    private fun putAuthor(out: MutableMap<String, Any?>, raw: JMap, myUid: String?) {
        val uid = authorUid(raw)
        out["uid"] = uid
        out["authorUid"] = uid
        val name = firstStr(raw, "authorName", "displayName", "name", "authorDisplayName")
        out["authorName"] = name.ifEmpty { "مستخدم رفيق" }
        out["displayName"] = out["authorName"]
        val username = firstStr(raw, "authorUsername", "username")
        out["authorUsername"] = username
        out["username"] = username
        val avatar = firstStr(raw, "authorAvatar", "avatarId", "avatar")
        out["authorAvatar"] = avatar
        out["avatarId"] = avatar
        val frame = firstStr(raw, "authorFrame", "frameId", "frame")
        out["authorFrame"] = frame
        out["frameId"] = frame
        val points = firstNum(raw, "authorPoints", "points") ?: 0.0
        out["authorPoints"] = points
        out["points"] = points
        val pro = raw["authorIsPro"] == true || raw["isPro"] == true
        out["authorIsPro"] = pro
        out["isPro"] = pro
        out["isMine"] = isMine(raw, myUid)
    }

    private fun putTimes(out: MutableMap<String, Any?>, raw: JMap) {
        val created = epochMs(raw["createdAtMs"]) ?: epochMs(raw["createdAt"])
        if (created != null) out["createdAtMs"] = created
        val edited = epochMs(raw["editedAtMs"]) ?: epochMs(raw["editedAt"]) ?: epochMs(raw["updatedAt"])
        if (edited != null) out["editedAtMs"] = edited
    }

    /**
     * A post as the screens read it, from a document written with either
     * spelling. [id] is the Firestore document id when the caller has it.
     * [myUid] fills `isMine`/`likedByMe`; pass null for a guest.
     */
    fun normalizePost(raw: JMap, id: String? = null, myUid: String? = null): JMap {
        val out = LinkedHashMap<String, Any?>(raw)
        val docId = id?.takeIf { it.isNotEmpty() } ?: str(raw["id"])
        if (docId.isNotEmpty()) out["id"] = docId
        putAuthor(out, raw, myUid)
        putTimes(out, raw)

        val likedBy = stringList(raw["likedBy"])
        out["likedBy"] = likedBy
        // Canonical count wins when present; a legacy count is kept when it
        // is larger than the voter list (likes recorded before likedBy
        // existed must not vanish), and the list is the floor.
        // Server currently writes likesCount; old singular count/voter arrays are fallback only.
        val storedLikes = firstNum(raw, "likeCount") ?: 0.0
        val likeCount = (firstNum(raw, "likesCount") ?: maxOf(storedLikes, likedBy.size.toDouble())).toInt().coerceAtLeast(0)
        out["likeCount"] = likeCount
        out["likesCount"] = likeCount
        out["likedByMe"] = !myUid.isNullOrBlank() && myUid in likedBy

        val commentCount = (firstNum(raw, "commentsCount", "commentCount") ?: 0.0)
            .toInt().coerceAtLeast(0)
        out["commentCount"] = commentCount
        out["commentsCount"] = commentCount

        val best = if (raw.containsKey("acceptedCommentId")) str(raw["acceptedCommentId"]) else firstStr(raw, "bestAnswerId")
        out["bestAnswerId"] = best.ifEmpty { null }
        out["acceptedCommentId"] = best.ifEmpty { null }

        val official = raw["official"] == true || raw["isOfficialRafeeq"] == true ||
            raw["isOfficial"] == true
        out["official"] = official
        out["isOfficialRafeeq"] = official
        out["isOfficial"] = official
        return out
    }

    /** A comment as the thread reads it, from either spelling. */
    fun normalizeComment(raw: JMap, id: String? = null, myUid: String? = null): JMap {
        val out = LinkedHashMap<String, Any?>(raw)
        val docId = id?.takeIf { it.isNotEmpty() } ?: str(raw["id"])
        if (docId.isNotEmpty()) out["id"] = docId
        putAuthor(out, raw, myUid)
        putTimes(out, raw)

        val upvoters = stringList(raw["upvoters"])
        val downvoters = stringList(raw["downvoters"])
        out["upvoters"] = upvoters
        out["downvoters"] = downvoters
        // When a voter list is stored it is authoritative (a vote updates
        // the list, not the legacy counters); otherwise the legacy
        // likesCount/dislikesCount counters are all there is.
        val likes = (firstNum(raw, "likesCount", "likeCount") ?: upvoters.size.toDouble()).toInt().coerceAtLeast(0)
        val dislikes = (firstNum(raw, "dislikesCount", "dislikeCount") ?: downvoters.size.toDouble()).toInt().coerceAtLeast(0)
        out["likesCount"] = likes
        out["likeCount"] = likes
        out["dislikesCount"] = dislikes
        out["voteCount"] = (firstNum(raw, "voteCount") ?: (likes - dislikes).toDouble()).toInt()
        // Which way the person reading voted (main, 23 Dec, Gemini item 3). The counts were already read here and the
        // voter lists were already in hand, but the one thing the thread draws lived in a session map instead, so a
        // vote vanished on the next load. The lists are the record; a comment that carries only counters reports no
        // vote rather than a guessed one.
        out["myVote"] = when {
            myUid.isNullOrBlank() -> 0
            myUid in upvoters -> 1
            myUid in downvoters -> -1
            else -> 0
        }
        return out
    }

    /**
     * A profile as ProfileSheet reads it. The repository stored the recent
     * posts under `recentPosts` while the sheet reads `posts`, so the
     * «آخر المشاركات» section never appeared; both keys now carry the
     * normalised posts.
     */
    /**
     * [uid] is whose profile this is; [viewerUid] is who is looking. They are different people (build review,
     * 25 Dec): the profile's posts were normalized with `myUid = uid`, so every visitor saw the owner's posts as
     * their own and the UI offered delete and edit that the server then refused.
     */
    fun normalizeProfile(raw: JMap, uid: String, viewerUid: String? = null): JMap {
        val out = LinkedHashMap<String, Any?>(raw)
        if (uid.isNotEmpty()) {
            out["uid"] = uid
            out["id"] = uid
        }
        val name = firstStr(raw, "displayName", "authorName", "name")
        out["displayName"] = name.ifEmpty { "مستخدم رفيق" }
        out["authorName"] = out["displayName"]
        val username = firstStr(raw, "username", "authorUsername")
        out["username"] = username
        out["authorUsername"] = username
        val avatar = firstStr(raw, "avatarId", "authorAvatar", "avatar")
        out["avatarId"] = avatar
        out["authorAvatar"] = avatar
        val frame = firstStr(raw, "frameId", "authorFrame", "frame")
        out["frameId"] = frame.ifEmpty { "default" }
        out["authorFrame"] = out["frameId"]

        @Suppress("UNCHECKED_CAST")
        val rawPosts = (raw["posts"] as? List<JMap>) ?: (raw["recentPosts"] as? List<JMap>)
            ?: emptyList()
        val posts = rawPosts.filter { isVisible(it) }.map { normalizePost(it, myUid = viewerUid) }
        out["posts"] = posts
        out["recentPosts"] = posts

        out["postsCount"] = (firstNum(raw, "postsCount", "postCount") ?: posts.size.toDouble()).toInt()
        out["commentsCount"] = (firstNum(raw, "commentsCount", "commentCount") ?: 0.0).toInt()
        out["bestAnswersCount"] =
            (firstNum(raw, "bestAnswersCount", "bestAnswerCount") ?: 0.0).toInt()
        return out
    }

    data class LikeToggle(val likedBy: List<String>, val likeCount: Int, val liked: Boolean)

    /**
     * The one like arithmetic, shared by the Firestore transaction and the
     * optimistic UI patch. The count moves by the same delta as the voter
     * list instead of snapping to `likedBy.size`, so likes recorded before
     * `likedBy` existed (a legacy count with an empty list) survive the
     * first toggle. The list size stays the floor.
     */
    fun toggleLike(likedBy: List<String>, currentCount: Int, uid: String): LikeToggle {
        val liked = uid in likedBy
        val updated = if (liked) likedBy - uid else likedBy + uid
        val delta = if (liked) -1 else 1
        val count = maxOf(updated.size, currentCount + delta).coerceAtLeast(0)
        return LikeToggle(updated, count, !liked)
    }

    /** [post] with [uid]'s like toggled locally (optimistic patch / revert). */
    fun applyLikeToggle(post: JMap, uid: String): JMap {
        val current = (firstNum(post, "likeCount", "likesCount") ?: 0.0).toInt()
        val t = toggleLike(stringList(post["likedBy"]), current, uid)
        val out = LinkedHashMap<String, Any?>(post)
        out["likedBy"] = t.likedBy
        out["likeCount"] = t.likeCount
        out["likesCount"] = t.likeCount
        out["likedByMe"] = t.liked
        return out
    }

    /** [post] with its comment counter moved by [delta] (never below zero). */
    fun withCommentDelta(post: JMap, delta: Int): JMap {
        val current = (firstNum(post, "commentCount", "commentsCount") ?: 0.0).toInt()
        val next = (current + delta).coerceAtLeast(0)
        val out = LinkedHashMap<String, Any?>(post)
        out["commentCount"] = next
        out["commentsCount"] = next
        return out
    }
}

/**
 * Notification → post/comment deep link, carried as the lane route.
 *
 * Inbox rows already carry postId/commentId and [eg.rafeeq.app.inbox]
 * NotificationRouting already resolves them to a destination; what was
 * missing was the last hop — the tap opened the community tab and dropped
 * the post. The route is `post:<postId>` or
 * `post:<postId>:comment:<commentId>`; CommunityLane parses it and hands
 * the ids to the feed, which opens the thread, scrolls to the post (and
 * the comment) and highlights it. Ids are validated so a stale or invented
 * value from stored data can never become a route.
 */
object CommunityDeepLink {

    data class Target(val postId: String, val commentId: String? = null)

    private val ID = Regex("^[A-Za-z0-9_-]{1,128}$")

    fun isValidId(id: String?): Boolean = id != null && ID.matches(id)

    /** The lane route for a notification target, or null when the post id is unusable. */
    fun route(postId: String, commentId: String? = null): String? {
        if (!isValidId(postId)) return null
        return if (isValidId(commentId)) "post:$postId:comment:$commentId" else "post:$postId"
    }

    /** Parse a lane route back to its target; anything else is not a deep link. */
    fun parse(route: String?): Target? {
        if (route.isNullOrBlank()) return null
        val parts = route.trim().split(":")
        return when {
            parts.size == 2 && parts[0] == "post" && isValidId(parts[1]) ->
                Target(parts[1])
            parts.size == 4 && parts[0] == "post" && isValidId(parts[1]) &&
                parts[2] == "comment" && isValidId(parts[3]) ->
                Target(parts[1], parts[3])
            else -> null
        }
    }

    /** Index of [postId] in [posts], or -1 when the page does not hold it. */
    fun indexOfPost(posts: List<JMap>, postId: String): Int =
        posts.indexOfFirst { it["id"] == postId }
}

/**
 * Reply-draft lifetime: a draft is cleared only after the send succeeds.
 * The thread used to clear the field the moment the button was tapped, so
 * a failed send (offline, permission) silently ate the reply.
 */
object ReplyDraft {

    /** What the field holds after a send attempt: empty on success, the draft untouched on failure. */
    fun afterSubmit(draft: String, success: Boolean): String = if (success) "" else draft

    /** The send button is live only with text and no send already in flight. */
    fun validationError(draft: String): String? {
        val text = draft.trim()
        if (text.length !in 2..1000) return eg.rafeeq.app.i18n.CommunityChrome.tr("التعليق من حرفين لـ1000 حرف.")
        return PostDraft.privacyError(text)
    }

    fun canSend(draft: String, sending: Boolean, mentionPrefix: String? = null): Boolean =
        !sending && validationError(draft) == null &&
            (mentionPrefix.isNullOrBlank() || draft.trim() != mentionPrefix.trim())
}
