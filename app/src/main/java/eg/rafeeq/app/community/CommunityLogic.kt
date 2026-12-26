package eg.rafeeq.app.community
import eg.rafeeq.app.i18n.CommunityChrome

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import kotlin.math.floor
import kotlin.math.max

typealias JMap = Map<String, Any?>

/** JS-compatible helpers. */
internal object Js {
    const val WS = "\\s\\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff"
    private fun isWs(c: Char) = c.isWhitespace() || c == '\u00a0' || c == '\ufeff' || c == '\u2028' || c == '\u2029' || c == '\u202f' || c == '\u205f' || c == '\u3000' || c == '\u1680' || c in '\u2000'..'\u200a'
    fun trim(s: String): String { var a = 0; var b = s.length; while (a < b && isWs(s[a])) a++; while (b > a && isWs(s[b - 1])) b--; return s.substring(a, b) }
    fun truthy(v: Any?) = !(v == null || v == false || v == "" || v == 0.0 || (v is Double && v.isNaN()))
    fun number(v: Any?): Double = when (v) {
        null -> 0.0; is Double -> v; is Int -> v.toDouble(); is Long -> v.toDouble(); is Boolean -> if (v) 1.0 else 0.0
        is String -> { val t = trim(v); if (t.isEmpty()) 0.0 else t.toDoubleOrNull() ?: Double.NaN }
        else -> Double.NaN
    }
    fun str(v: Any?): String = when (v) { null -> "null"; is Double -> if (v == floor(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString() else v.toString(); else -> v.toString() }
    fun round(x: Double) = floor(x + 0.5)
    fun parseDate(v: Any?): Double = try { if (v is String) Instant.parse(v).toEpochMilli().toDouble() else Double.NaN } catch (e: Exception) { Double.NaN }
}

object CommunityProfile {
    fun normalizeUsername(raw: Any? = ""): String {
        val s = if (Js.truthy(raw)) Js.str(raw) else ""
        return Js.trim(s).lowercase().replace(Regex("[${Js.WS}]+"), "_").replace(Regex("[^a-z0-9_]"), "").take(20)
    }
    fun pickDefaultAvatar(uid: String = ""): Avatar {
        val free = CommunityData.AVATARS.filter { !it.proOnly && !it.vipOnly }
        return free[uid.sumOf { it.code } % free.size]
    }
    fun getAvatarById(id: String?) = CommunityData.AVATARS.find { it.id == id } ?: CommunityData.AVATARS[0]
    /**
     * The built-in avatar for this value, or null when the value is not one of them (a studio asset id, a custom
     * avatar's data URI, an id from a newer build). The picker and the community sheets keep [getAvatarById]'s
     * default — they are choosing among built-ins — but a profile header must not: there, "not found" means
     * "this member's picture is not a built-in", not "draw the first one".
     */
    fun avatarOrNull(id: String?) = CommunityData.AVATARS.find { it.id == id }
    fun getFrameById(id: String?) = CommunityData.FRAMES.find { it.id == id } ?: CommunityData.FRAMES[0]
    fun tierForPoints(points: Any? = 0): Tier {
        var p = Js.number(points); if (p.isNaN()) p = 0.0
        var cur = CommunityData.TIERS[0]
        for (t in CommunityData.TIERS) if (p >= t.min) cur = t
        return cur
    }
    fun computeEarnedBadges(stats: JMap = emptyMap()): List<Any?> {
        val out = ArrayList<Any?>((stats["manualBadges"] as? List<*>) ?: emptyList<Any?>())
        fun n(k: String) = Js.number(if (Js.truthy(stats[k])) stats[k] else 0.0)
        fun add(id: String) { if (!out.contains(id)) out.add(id) }
        if (n("postsCount") >= 1) add("first_post")
        if (n("commentsCount") >= 5) add("helper_5")
        if (n("bestAnswersCount") >= 1) add("best_answer")
        if (n("likesReceived") >= 10) add("liked_10")
        if (n("points") >= 200) add("top_expert")
        if (Js.truthy(stats["isPro"])) add("pro_supporter")
        return out
    }
    fun suggestUsername(displayName: String = "", email: String = "", uid: String = "", minLen: Int = 5, withSuffix: Boolean = false, randomSuffix: () -> Int = { 100 + (Math.random() * 900).toInt() }): String {
        val fromName = normalizeUsername(displayName)
        val fromEmail = normalizeUsername(email.split("@")[0])
        var base = (if (fromName.length >= 3) fromName else fromEmail).take(16)
        if (base.length < 3) base = "rafeeq"
        if (!withSuffix && base.length >= minLen) return base
        val clean = uid.replace(Regex("[^a-zA-Z0-9]"), "")
        val suffix = (if (clean.isEmpty()) "" else clean.takeLast(4).lowercase()).ifEmpty { randomSuffix().toString() }
        return "${base}_$suffix".take(20)
    }
    fun formatPoints(n: Any? = 0): String {
        var num = Js.number(n); if (num.isNaN() || num == 0.0) num = 0.0
        val v = max(0.0, num)
        if (v < 1000) return Js.round(v).toLong().toString()
        val k = floor(v / 100) / 10
        val s = if (k == floor(k)) k.toLong().toString() else BigDecimal(k).setScale(1, RoundingMode.HALF_UP).toPlainString().replace(Regex("\\.0$"), "")
        return s + "k"
    }
}

object Usernames {
    private val STORED = Regex("^[a-z0-9_]{1,64}$")
    fun isStored(v: Any?) = v is String && STORED.matches(v)
    fun adminUsername(raw: Any?): String? { if (raw !is String) return null; val v = Js.trim(raw).lowercase(); return if (isStored(v)) v else null }
    data class ProfileUsername(val ok: Boolean, val username: String, val retained: Boolean)
    fun profileUsername(requested: Any?, current: String?, requestedGiven: Boolean = true, minLength: Int = 5): ProfileUsername {
        val value = if (!requestedGiven) (current ?: "") else Js.trim(if (requested == null) "" else Js.str(requested)).lowercase()
        if (isStored(current) && value == current) return ProfileUsername(true, current!!, true)
        val username = CommunityProfile.normalizeUsername(value)
        return ProfileUsername(value.length <= 20 && username.length >= minLength, username, false)
    }
    data class Part(val text: String, val handle: String? = null)
    data class Mentions(val parts: List<Part>, val handles: List<String>)
    private val MENTION = Regex("(^|[^a-z0-9_@])@([a-z0-9_]{1,64})(?![a-z0-9_])", RegexOption.IGNORE_CASE)
    fun mentions(text: Any? = ""): Mentions {
        val value = if (Js.truthy(text)) Js.str(text) else ""
        val parts = ArrayList<Part>(); val handles = ArrayList<String>(); var end = 0
        for (m in MENTION.findAll(value)) {
            val start = m.range.first + m.groupValues[1].length
            if (start > end) parts.add(Part(value.substring(end, start)))
            val handle = m.groupValues[2].lowercase(); val shown = "@" + m.groupValues[2]
            parts.add(Part(shown, handle)); handles.add(handle); end = start + shown.length
        }
        if (end < value.length) parts.add(Part(value.substring(end)))
        return Mentions(parts, handles.distinct().take(5))
    }
    private val fixed = RESERVED_USERNAMES.toSet()
    private fun spoof(n: String) = n.replace("_", "").replace("0", "o").replace(Regex("[1!]"), "i").replace("3", "e").replace("4", "a").replace("5", "s").replace("7", "t")
    fun isReserved(value: Any?, configured: List<Any?> = emptyList()): Boolean {
        val name = (if (Js.truthy(value)) Js.str(value) else "").lowercase()
        if (name in fixed || configured.any { Js.trim(Js.str(it)).lowercase() == name }) return true
        if (Regex("^_*(?:rafeeq|admin|superadmin|support|official|moderator)[a-z0-9_]*$").matches(name)) return true
        if (Regex("^(?:rafeeq|administrator|admin|support|official|moderator)[a-z]*$").matches(spoof(name))) return true
        if (Regex("^([a-z0-9_])\\1{2,}$").matches(name)) return true
        return name.length >= 3 && listOf("0123456789", "1234567890", "9876543210", "abcdefghijklmnopqrstuvwxyz").any { it.startsWith(name) }
    }
}

/** Current API vote contract: send the pressed +/-1; same direction clears it on the server. */
object CommunityVotes {
    fun documentId(targetType: String, targetId: String, uid: String): String =
        "${targetType}_${targetId}_${uid}"

    fun nextAfterPress(previous: Int, pressed: Int): Int {
        require(pressed == 1 || pressed == -1)
        return if (previous == pressed) 0 else pressed
    }

    fun withViewerVote(row: JMap, vote: Int?): JMap = row + mapOf(
        "myVote" to (vote?.takeIf { it in -1..1 } ?: 0),
        "myVoteKnown" to (vote != null),
        "likedByMe" to (vote == 1),
    )

    fun applyResult(row: JMap, pressed: Int, result: CommunityRepository.VoteResult): JMap {
        val previous = (row["myVote"] as? Number)?.toInt() ?: if (row["likedByMe"] == true) 1 else 0
        val next = result.myVote?.takeIf { it in -1..1 } ?: nextAfterPress(previous, pressed)
        fun count(key: String) = (row[key] as? Number)?.toInt() ?: 0
        val likes = (result.likesCount ?: (count("likesCount") + (if (next == 1) 1 else 0) - (if (previous == 1) 1 else 0))).coerceAtLeast(0)
        val dislikes = (result.dislikesCount ?: (count("dislikesCount") + (if (next == -1) 1 else 0) - (if (previous == -1) 1 else 0))).coerceAtLeast(0)
        return withViewerVote(row, next) + mapOf("likesCount" to likes, "likeCount" to likes, "dislikesCount" to dislikes, "voteCount" to likes - dislikes)
    }
}

object Comments {
    const val PAGE_SIZE = 25
    data class Doc(val id: String, val data: JMap)
    data class Page(val rows: List<JMap>, val cursor: String?, val hasMore: Boolean)
    fun page(docs: List<Doc>): Page {
        val sel = docs.take(PAGE_SIZE)
        val rows = sel.map { LinkedHashMap(it.data).also { m -> m["id"] = it.id } as JMap }.filter { it["status"] == "active" && !Js.truthy(it["deletedByUser"]) }
        return Page(rows, sel.lastOrNull()?.id, docs.size > PAGE_SIZE)
    }
    data class Threads(val roots: List<JMap>, val replies: Map<String, List<JMap>>)
    fun threads(rows: List<JMap>): Threads {
        val byId = LinkedHashMap<Any?, JMap>(); for (r in rows) byId[r["id"]] = r
        val roots = ArrayList<JMap>(); val replies = LinkedHashMap<String, MutableList<JMap>>()
        for (row in rows) {
            val parent = byId[row["parentCommentId"]]
            if (parent == null || Js.truthy(parent["parentCommentId"]) || parent["id"] == row["id"]) roots.add(row)
            else replies.getOrPut(parent["id"] as String) { ArrayList() }.add(row)
        }
        return Threads(roots, replies)
    }

    /** Real parent IDs are retained in data; display deeper replies under their root without accumulating indentation. */
    fun threadedRows(rows: List<JMap>): Threads {
        val sorted = rows.sortedWith(compareBy<JMap> { CommunityDoc.epochMs(it["createdAtMs"] ?: it["createdAt"]) ?: Double.MAX_VALUE }
            .thenBy { it["id"]?.toString().orEmpty() })
        val byId = sorted.mapNotNull { r -> (r["id"] as? String)?.let { it to r } }.toMap()
        val roots = ArrayList<JMap>()
        val replies = LinkedHashMap<String, MutableList<JMap>>()
        for (row in sorted) {
            val id = row["id"] as? String ?: continue
            var at = id
            val visited = HashSet<String>()
            while (visited.add(at)) {
                val parent = byId[at]?.get("parentCommentId") as? String
                if (parent.isNullOrBlank() || parent !in byId) break
                at = parent
            }
            val cycle = (byId[at]?.get("parentCommentId") as? String)?.let { it in visited } == true
            if (at == id || cycle) roots.add(row)
            else replies.getOrPut(at) { ArrayList() }.add(row)
        }
        return Threads(roots, replies)
    }

    /** Cursor comes from the raw query even when it returned no visible rows; stop on repeated/missing cursors. */
    fun nextAnchor(hasMore: Boolean, previous: String?, rawAnchor: String?): String? =
        rawAnchor?.takeIf { hasMore && it.isNotBlank() && it != previous }
}

object SavedPosts {
    const val PAGE_SIZE = 25
    data class Entry(val id: String, val postId: String)
    data class Page(val checked: Int, val entries: List<Entry>, val cursor: String?, val hasMore: Boolean)
    private val ID = Regex("^[A-Za-z0-9_-]{1,128}$")
    fun bookmarkPage(docs: List<Comments.Doc>): Page {
        val sel = docs.take(PAGE_SIZE)
        return Page(sel.size, sel.mapNotNull { d -> (d.data["postId"] as? String)?.takeIf { ID.matches(it) }?.let { Entry(d.id, it) } }, sel.lastOrNull()?.id, docs.size > PAGE_SIZE)
    }
    fun merge(previous: List<JMap>, next: List<JMap>): List<JMap> { val m = LinkedHashMap<Any?, JMap>(); for (p in previous + next) m[p["id"]] = p; return m.values.toList() }
}

object PostEdit {
    const val FREE_MINUTES = 15
    val LOCKED_MESSAGE get() = CommunityChrome.tr("التعديل مجاني لأول 15 دقيقة بعد النشر. بعد كده التعديل لمشتركي رفيق Pro.")
    /** createdAt: epoch ms Double, Map with "seconds" (Firestore Timestamp) or "toDateMs", or an ISO string. */
    private fun toMs(v: Any?): Double {
        if (!Js.truthy(v)) return Double.NaN
        return when (v) {
            // Firestore hands back Long, and `as? Double` turned every real timestamp into NaN - the post then
            // looked undated and the fifteen-minute window was unknowable. Any Number is a number here.
            is Map<*, *> -> (v["toDateMs"] as? Number)?.toDouble() ?: (v["seconds"] as? Number)?.let { it.toDouble() * 1000 } ?: Double.NaN
            is Number -> v.toDouble()
            is String -> Js.parseDate(v)
            else -> Double.NaN
        }
    }
    /** Whether the post's date can be read at all - the case where the fifteen-minute window is unknowable. */
    fun hasReadableDate(createdAt: Any?): Boolean = toMs(createdAt).isFinite()

    fun allowed(createdAt: Any?, isPro: Boolean, now: Double): Boolean {
        if (isPro) return true
        // An unreadable createdAt used to lock the button for good with no explanation. A post whose date we
        // cannot read is not a post the author should be unable to fix: the edit stays available, and the
        // screen says why the fifteen-minute window cannot be checked (review 2, 19 Dec).
        val c = toMs(createdAt); if (!c.isFinite()) return true
        val age = now - c
        return age >= -60000 && age <= FREE_MINUTES * 60000
    }
}

object Rooms {
    fun filter(posts: List<JMap?>, roomFilter: String? = "all"): List<JMap?> = if (roomFilter.isNullOrEmpty() || roomFilter == "all") posts else posts.filter { it?.get("room") == roomFilter }
}

/**
 * Who may read the community. Firestore rules allow reading posts/comments
 * only to a signed-in account with an email (authed() && email != null), so
 * a guest must never be sent into a load that can only fail with
 * permission-denied: the screen shows the sign-in state instead, and no
 * loading or error state is shown for a load that was never attempted.
 * The rules are NOT loosened for guests.
 */
object CommunityGate {
    val SIGN_IN_TITLE get() = CommunityChrome.tr("سجّل دخولك عشان تشوف مشاركات المجتمع وتشارك")
    val SIGN_IN_BUTTON get() = CommunityChrome.tr("المتابعة بجوجل")
    /** Guest empty state: the one continuation of the title, not the title again. */
    // One sign-in sentence on the guest screen, not three: the title asks for it and the button does it, so the
    // hint says only who the wall is for (Muse removal list, item 5). The old line had also lost its first half
    // in an earlier edit and read «بحساب جوجل، وبعدها اختار غرفة…» with no sentence in front of it.
    val SIGN_IN_HINT get() = CommunityChrome.tr("المشاركات والتعليقات للأعضاء المسجّلين بس.")
    val LOADING_POSTS get() = CommunityChrome.tr("جارٍ تحميل المشاركات...")
    val LOADING_SAVED get() = CommunityChrome.tr("جارٍ تحميل المشاركات المحفوظة...")
    val LOADING_COMMENTS get() = CommunityChrome.tr("جارٍ تحميل التعليقات...")

    /** True only for a signed-in account carrying an email, matching the rules. */
    fun canRead(email: String?): Boolean = !email.isNullOrBlank()

    /**
     * User-facing load error. Internal codes (permission-denied,
     * failed-precondition) never reach the screen; FeedError keeps the legacy
     * parity text for the other codes.
     */
    fun errorText(code: String?): String = when (code) {
        "permission-denied" -> CommunityChrome.tr("المشاركات ما اتحمّلتش. سجّل دخولك بحسابك وحاول تاني.")
        "failed-precondition" -> CommunityChrome.tr("المشاركات ما اتحمّلتش دلوقتي. حاول تاني بعد شوية.")
        else -> FeedError.text(code)
    }
}

object FeedError {
    fun text(code: String?, en: Boolean = false): String {
        // Explicit en keeps the legacy English; otherwise the Arabic pieces go
        // through CommunityChrome so Strings.lang decides at display time.
        val base = if (en) "Could not load the feed." else CommunityChrome.tr("المشاركات ما اتحمّلتش.")
        return when (code) {
            // The provider's error code is a log detail, not a sentence for a person (review 2, 19 Dec):
            // «(failed-precondition)» and «(permission-denied)» were reaching the screen in English inside an
            // Arabic feed. The Arabic explanation stays; the code goes to the log at the call site.
            "failed-precondition" -> base + if (en) " The feed is still being prepared." else CommunityChrome.tr(" الفهرس لسه بيتجهّز.")
            "permission-denied" -> base + if (en) " Reading the feed was refused. Loaded posts are kept; try again." else CommunityChrome.tr(" القراءة اترفضت. المشاركات المحمّلة محفوظة؛ حاول تاني.")
            "unavailable" -> base + if (en) " Check your connection." else CommunityChrome.tr(" اتأكد من الاتصال بالنت.")
            else -> base + if (en) " Try again." else CommunityChrome.tr(" حاول تاني.")
        }
    }
}

object Tags {
    data class Tag(val id: String, val label: String, val color: String?)
    fun normalize(input: Any?): List<Tag> {
        val seen = HashSet<String>(); val out = ArrayList<Tag>()
        for (t in (input as? List<*>) ?: emptyList<Any?>()) {
            val m = t as? Map<*, *>
            val id = Js.trim(if (m != null && Js.truthy(m["id"])) Js.str(m["id"]) else "")
            val label = Js.trim(if (m != null && Js.truthy(m["label"])) Js.str(m["label"]) else "").take(40)
            if (!Regex("^[a-z0-9_-]{2,32}$", RegexOption.IGNORE_CASE).matches(id) || label.isEmpty() || !seen.add(id)) continue
            out.add(Tag(id, label, (m!!["color"] as? String)?.takeIf { it.isNotEmpty() }))
        }
        val tags = out.take(30)
        return if (tags.isNotEmpty()) tags else CommunityData.POST_TAGS.map { Tag(it.id, it.label, null) }
    }
}

object DeletePrompt {
    data class Prompt(val title: String, val message: String, val confirmText: String)
    fun build(targetType: String, preview: String? = ""): Prompt {
        require(targetType == "post" || targetType == "comment") { "Unsupported community deletion target" }
        val name = CommunityChrome.tr(if (targetType == "comment") "التعليق" else "المنشور")
        val text = Js.trim((preview ?: "").replace(Regex("[${Js.WS}]+"), " "))
        val short = if (text.length > 70) text.take(70) + "…" else text
        return Prompt(
            CommunityChrome.tr("حذف {name}", mapOf("name" to name)),
            CommunityChrome.tr("تحذف {name}{preview}؟ مش هتقدر ترجعه من التطبيق. قد تفضل نسخة في سجل الإدارة حسب سياسة الخصوصية.", mapOf("name" to name, "preview" to if (short.isNotEmpty()) " «$short»" else "")),
            CommunityChrome.tr("احذف {name}", mapOf("name" to name))
        )
    }
}

object Cosmetics {
    private val IMG = Regex("^data:image/jpeg;base64,/9j/[a-z0-9+/]+={0,2}$", RegexOption.IGNORE_CASE)
    fun validAvatarImage(v: Any?) = v is String && v.length <= 40000 && IMG.matches(v)
    data class Appearance(val isPro: Boolean, val avatarId: String?, val frameId: String?, val nameColor: String?, val badges: List<Any?>)
    fun publicAppearance(profile: JMap, now: Double): Appearance {
        val isPro = profile["isPro"] == true && Js.parseDate(profile["proAppearanceUntil"]) > now
        val avatar = CommunityData.AVATARS.find { it.id == profile["avatarId"] }
        val frame = CommunityData.FRAMES.find { it.id == profile["frameId"] }
        fun visible(proOnly: Boolean?, vip: Boolean?, expiry: Any?) = proOnly != true || Js.parseDate(expiry) > now || (isPro && vip != true)
        return Appearance(isPro,
            if (visible(avatar?.proOnly, avatar?.vipOnly, profile["avatarRewardUntil"])) profile["avatarId"] as? String else "av_1",
            if (visible(frame?.proOnly, frame?.vipOnly, profile["frameRewardUntil"])) profile["frameId"] as? String else "default",
            if (isPro) profile["nameColor"] as? String else "",
            ((profile["badges"] as? List<*>) ?: emptyList<Any?>()).filter { id -> isPro || !(id == "pro_supporter" || CommunityData.BADGES[id]?.proOnly == true) })
    }
}

object ReportDraft {
    val KINDS = listOf("info" to "غلط في معلومة", "bug" to "مشكلة في التطبيق", "idea" to "اقتراح")
    const val MAX = 900
    const val MIN = 5
    data class Payload(val text: String, val kind: String, val appVersion: String)
    data class Result(val ok: Boolean, val reason: String? = null, val payload: Payload? = null)
    fun build(text: Any? = "", kind: String? = "info", appVersion: Any? = ""): Result {
        val body = Js.trim((if (text == null) "" else Js.str(text)).replace("\r", "").replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n"))
        if (body.length < MIN) return Result(false, "short")
        val k = if (KINDS.any { it.first == kind }) kind!! else "info"
        return Result(true, null, Payload(body.take(MAX), k, (if (Js.truthy(appVersion)) Js.str(appVersion) else "").take(30)))
    }
}
