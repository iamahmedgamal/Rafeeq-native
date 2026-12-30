package eg.rafeeq.app.community.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.community.*
import eg.rafeeq.app.i18n.CommunityChrome
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.core.AuthUser
import eg.rafeeq.app.core.FirebaseAuthState
import com.google.firebase.auth.FirebaseAuth
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.transit.MiniJson
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.ltr
// brandText is an extension property on RafeeqPalette (theme/Roles.kt), not a member: without the import every
// `pal.brandText` in this file is an unresolved reference (compile-check on 3c7da6da).
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import kotlinx.coroutines.launch
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.subtleText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * Blocked authors belong to the account that blocked them (build review, 25 Dec): one device-wide key meant a
 * second account on the same phone inherited the first one's blocks - and, worse, saw nothing of people it never
 * chose to hide. Signed out keeps its own list, because there is no account to own it.
 */
private fun blockedKey(uid: String?): String =
    if (uid.isNullOrBlank()) "rfq_blocked_uids" else "rfq_blocked_uids_$uid"
private fun readBlocked(store: KeyValueStore, uid: String?): Set<String> =
    ((MiniJson.parse(store.get(blockedKey(uid)) ?: "[]") as? List<*>) ?: emptyList<Any?>()).mapNotNull { it as? String }.toSet()
private fun writeBlocked(store: KeyValueStore, uid: String?, ids: Set<String>) { store.set(blockedKey(uid), MiniJson.write(ids.toList())) }

private fun JMap.s(k: String) = Js.str(this[k]).let { if (this[k] == null) "" else it }
private fun JMap.n(k: String) = Js.number(this[k]).let { if (it.isNaN()) 0.0 else it }

/** Arabic count word: 1 -> the singular alone, 2 -> the dual, 3-10 -> the plural with the number,
 *  11+ -> the singular with the number. Numbers are Western digits (Locale.ENGLISH below does the same
 *  for the date). So 5 minutes is «منذ 5 دقائق», never «من 5 دقيقة». */
private fun arabicCount(n: Int, one: String, two: String, few: String): String = when (n) {
    1 -> one
    2 -> two
    in 3..10 -> "$n $few"
    else -> "$n $one"
}

/** Relative time, port of CommunityTime (Arabic). `nowMs` is injected for tests; created/edited are epoch millis or null. */
fun communityRelTime(thenMs: Double, nowMs: Double): String {
    val mins = maxOf(0, Math.round((nowMs - thenMs) / 60000.0).toInt())
    val en = Strings.lang == "en"
    return when {
        mins < 1 -> CommunityChrome.tr("دلوقتي")
        mins < 60 -> CommunityChrome.tr("منذ {count}", mapOf("count" to if (en) "${mins}m" else arabicCount(mins, CommunityChrome.tr("دقيقة"), CommunityChrome.tr("دقيقتين"), CommunityChrome.tr("دقائق"))))
        mins < 1440 -> CommunityChrome.tr("منذ {count}", mapOf("count" to if (en) "${mins / 60}h" else arabicCount(mins / 60, CommunityChrome.tr("ساعة"), CommunityChrome.tr("ساعتين"), CommunityChrome.tr("ساعات"))))
        mins < 10080 -> CommunityChrome.tr("منذ {count}", mapOf("count" to if (en) "${mins / 1440}d" else arabicCount(mins / 1440, CommunityChrome.tr("يوم"), CommunityChrome.tr("يومين"), CommunityChrome.tr("أيام"))))
        // Date isolated LTR: inside an Arabic sentence the bidi algorithm
        // reversed its parts (Ahmed's video, 2026-12-14).
        else -> eg.rafeeq.app.transit.DateFormat.ar(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(thenMs.toLong())))
    }
}

/**
 * Feed of legacy Community.jsx with the comment thread wired into each card (expand loads through
 * [CommunityRepository.loadComments]). Votes, replies and deletes go through the repository; the report
 * reason sheet is not built yet, so the report control says so instead of inventing a reason.
 * The author row opens the profile sheet through [CommunityRepository.loadProfile].
 * Still not ported: bookmarks and the saved view, edit post, delete confirm prompt, search, badges.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun CommunityFeedScreen(nav: Nav, services: AppServices, repo: CommunityRepository, nowMs: () -> Double = { System.currentTimeMillis().toDouble() }, initialOpenPostId: String? = null, initialHighlightCommentId: String? = null) {
    var account by remember(services.auth) { mutableStateOf(services.auth.user) }
    DisposableEffect(services.auth) {
        val firebase = if (services.auth is FirebaseAuthState) runCatching { FirebaseAuth.getInstance() }.getOrNull() else null
        val listener = FirebaseAuth.AuthStateListener { account = services.auth.user }
        firebase?.addAuthStateListener(listener)
        onDispose { firebase?.removeAuthStateListener(listener) }
    }
    // Every account owns a composition, including pending requests, drafts, votes, cursors and saved items.
    key(account?.uid, account?.email) {
        CommunityFeedForAccount(nav, services, repo, nowMs, initialOpenPostId, initialHighlightCommentId, account) {
            account = services.auth.user
        }
    }
}

private data class CommentRead(
    val loaded: Boolean = false, val anchor: String? = null, val loading: Boolean = false,
    val error: String = "", val retryMore: Boolean = false,
)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun CommunityFeedForAccount(
    nav: Nav, services: AppServices, repo: CommunityRepository, nowMs: () -> Double,
    initialOpenPostId: String?, initialHighlightCommentId: String?, account: AuthUser?, refreshAccount: () -> Unit,
) {
    val health = services.flags.healthFeatures
    // A Pro member may edit a post at any time; a free one has the first 15 minutes. The composer needs the real
    // answer, and it was being handed a literal false.
    val proNow = eg.rafeeq.app.ui.kit.rememberPro(services)
    // Community is account-only: the rules let only a signed-in account with
    // an email read posts/comments. A guest gets the sign-in state below and
    // no load is ever attempted for them (no loading, no permission error).
    val canRead = CommunityGate.canRead(account?.email)
    // Read once per composition: the official identity and the moderation tools belong to the verified admin account
    // (main, 23 Dec). The interface follows this flag; firestore.rules is what enforces it.
    val adminNow = eg.rafeeq.app.community.CommunityAdmin.isAdmin(account)
    // The sign-in coroutine belongs to this composition, not its saved instance state.
    var signInBusy by remember { mutableStateOf(false) }
    var posts by remember { mutableStateOf<List<JMap>>(emptyList()) }
    var loading by rememberSaveable { mutableStateOf(false) }; var more by rememberSaveable { mutableStateOf(false) }; var error by rememberSaveable { mutableStateOf("") }
    var room by rememberSaveable { mutableStateOf("all") }; var sort by rememberSaveable { mutableStateOf("latest") }
    var showNew by rememberSaveable { mutableStateOf(false) }; var msg by rememberSaveable { mutableStateOf("") }
    // msg carries both failures and confirmations; the colour must know which.
    var msgError by rememberSaveable { mutableStateOf(true) }
    // The account is read before the cursor state (review, 25 Dec): afterId and feedAnchor are both keyed on it, so
    // a different account starts at the top of its own feed instead of resuming the previous account's page.
    val accountUid = account?.uid
    var modAccess by remember(accountUid) { mutableStateOf<ModerationAccess?>(null) }
    var modRefresh by remember(accountUid) { mutableStateOf(0) }
    var modTarget by remember(accountUid) { mutableStateOf<ModerationTarget?>(null) }
    var modBusy by remember(accountUid) { mutableStateOf(false) }
    LaunchedEffect(accountUid, canRead, modRefresh) {
        modAccess = null
        if (!modBusy) modTarget = null
        val uid = accountUid ?: return@LaunchedEffect
        if (!canRead) return@LaunchedEffect
        val allowed = try { repo.canModerateCommunity(uid) }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { false }
        if (allowed && services.auth.user?.uid == uid) {
            val grant = ModerationAccess(uid, android.os.SystemClock.elapsedRealtime())
            modAccess = grant
            kotlinx.coroutines.delay(ModerationAccess.MAX_AGE_MS)
            if (modAccess == grant) { modAccess = null; if (!modBusy) modTarget = null }
        }
    }
    val canModerate = modAccess?.allows(accountUid, android.os.SystemClock.elapsedRealtime()) == true
    var reload by remember { mutableStateOf(0) }; var afterId by remember { mutableStateOf<String?>(null) }
    var feedLoaded by remember { mutableStateOf(false) }
    // Keyed on the account (build review, 25 Dec): without the key the list was read once for whoever was signed
    // in at first composition, so signing out and in as someone else in the same session kept showing the first
    // account's blocks - and would have written them under the second account on the next block.
    /** The server cursor for the next page; null until a page has been loaded. Saved like afterId (review, 25 Dec):
     *  a process death used to restore the offset and lose the cursor, so the first «تحميل المزيد» fell back to the
     *  last visible post - the very anchor this change replaced. */
    var feedAnchor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reload, canRead) {
        if (!canRead) return@LaunchedEffect
        loading = true; error = ""
        val page = repo.loadFeed(afterId)
        if (page.errorCode != null) error = CommunityGate.errorText(page.errorCode) else {
            posts = if (afterId == null) page.posts else SavedPosts.merge(posts, page.posts)
            feedAnchor = Comments.nextAnchor(page.hasMore, afterId, page.nextAnchor)
            more = feedAnchor != null
        }
        loading = false; feedLoaded = true
    }
    var blockedUids by remember(accountUid) { mutableStateOf(readBlocked(services.store, accountUid)) }
    val visible = Rooms.filter(posts, room).filterNotNull().filter { CommunityDoc.isVisible(it) && CommunityDoc.authorUid(it) !in blockedUids }.let { l -> if (sort == "helpful") l.sortedByDescending { it.n("likesCount") } else l }

    val scope = rememberCoroutineScope()
    var openPostId by remember(initialOpenPostId) { mutableStateOf(initialOpenPostId) }
    var commentsByPost by remember { mutableStateOf<Map<String, List<JMap>>>(emptyMap()) }
    var commentReads by remember { mutableStateOf<Map<String, CommentRead>>(emptyMap()) }
    var pendingCommentVotes by remember { mutableStateOf<Set<Pair<String, String>>>(emptySet()) }
    var reportNote by rememberSaveable { mutableStateOf("") }
    var profileUid by rememberSaveable { mutableStateOf<String?>(null) }
    // remember, not rememberSaveable (21 Dec, Muse): JMap is not Parcelable, so saving it threw on rotation.
    var profile by remember { mutableStateOf<JMap?>(null) }
    // remember, not rememberSaveable (21 Dec, Muse): ReportTarget is not Parcelable, so saving it threw on rotation.
    var reportTarget by remember { mutableStateOf<ReportTarget?>(null) }
    var reportReason by remember { mutableStateOf(REPORT_REASONS.first().first) }
    var reportSending by rememberSaveable { mutableStateOf(false) }
    var reportError by rememberSaveable { mutableStateOf("") }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var editTitle by rememberSaveable { mutableStateOf("") }
    var editBody by rememberSaveable { mutableStateOf("") }
    var expectedTitle by rememberSaveable { mutableStateOf("") }
    var expectedBody by rememberSaveable { mutableStateOf("") }
    // Preserve the edit draft, but never restore the disposed coroutine's busy flag.
    var editBusy by remember { mutableStateOf(false) }
    var editError by rememberSaveable { mutableStateOf("") }
    // remember, not rememberSaveable (21 Dec, Muse): DeleteTarget is not Parcelable, so saving it threw on rotation.
    var deleteTarget by remember { mutableStateOf<DeleteTarget?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var deleteError by rememberSaveable { mutableStateOf("") }
    var savedMode by rememberSaveable { mutableStateOf(false) }
    var savedPosts by remember { mutableStateOf<List<JMap>>(emptyList()) }
    var savedLoading by rememberSaveable { mutableStateOf(false) }
    var savedError by rememberSaveable { mutableStateOf("") }
    var savedMore by rememberSaveable { mutableStateOf(false) }
    var savedAfterId by remember { mutableStateOf<String?>(null) }
    var savedAnchor by remember { mutableStateOf<String?>(null) }
    var bookmarkPending by remember { mutableStateOf<Set<String>>(emptySet()) }
    /** Bumped by «إعادة المحاولة» in the saved view: setting savedAfterId to null again changed nothing. */
    var savedReload by remember { mutableStateOf(0) }
    var bookmarks by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun loadComments(postId: String, append: Boolean = false) {
        val previous = commentReads[postId] ?: CommentRead()
        if (previous.loading) return
        val anchor = if (append) previous.anchor ?: return else null
        commentReads = commentReads + (postId to previous.copy(loading = true, error = "", retryMore = append))
        scope.launch {
            try {
                val page = repo.loadComments(postId, anchor)
                if (page.errorCode != null) {
                    commentReads = commentReads + (postId to previous.copy(error = CommunityGate.errorText(page.errorCode), retryMore = append))
                } else {
                    val rows = if (append) SavedPosts.merge(commentsByPost[postId].orEmpty(), page.comments) else page.comments
                    commentsByPost = commentsByPost + (postId to rows)
                    commentReads = commentReads + (postId to CommentRead(loaded = true,
                        anchor = Comments.nextAnchor(page.hasMore, anchor, page.nextAnchor)))
                }
            } finally {
                val state = commentReads[postId] ?: previous
                commentReads = commentReads + (postId to state.copy(loading = false))
            }
        }
    }
    fun toggleComments(postId: String) {
        if (openPostId == postId) { openPostId = null; return }
        openPostId = postId
        if (commentReads[postId]?.loaded != true) loadComments(postId)
    }
    fun submitComment(postId: String, parentId: String?, replyToUsername: String?, body: String, onResult: (Boolean) -> Unit) {
        val text = body.trim()
        ReplyDraft.validationError(text)?.let { msgError = true; msg = it; onResult(false); return }
        scope.launch {
            val result = repo.publishComment(postId, parentId, text, replyToUsername)
            if (result.error != null) { msgError = true; msg = result.error; onResult(false) }
            else if (result.reviewRequired) {
                msgError = false; msg = result.message.orEmpty(); onResult(true)
            } else {
                val patch: (List<JMap>) -> List<JMap> = { list ->
                    list.map { if (it.s("id") == postId) CommunityDoc.withCommentDelta(it, 1) else it }
                }
                posts = patch(posts); savedPosts = patch(savedPosts)
                val published = result.row
                if (published != null && published.s("id").isNotEmpty()) {
                    commentsByPost = commentsByPost + (postId to SavedPosts.merge(commentsByPost[postId].orEmpty(), listOf(published)))
                } else loadComments(postId)
                onResult(true)
            }
        }
    }
    var likingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    fun toggleLike(p: JMap) {
        val id = p.s("id")
        if (id.isEmpty() || id in likingIds || CommunityDoc.isMine(p, accountUid)) return
        likingIds = likingIds + id
        scope.launch {
            try {
                val result = repo.votePost(id)
                if (result.error != null) { msgError = true; msg = result.error }
                else {
                    val patch: (List<JMap>) -> List<JMap> = { list ->
                        list.map { if (it.s("id") == id) CommunityVotes.applyResult(it, 1, result) else it }
                    }
                    posts = patch(posts); savedPosts = patch(savedPosts)
                }
            } finally { likingIds = likingIds - id }
        }
    }
    fun voteComment(postId: String, commentId: String, pressed: Int) {
        val key = postId to commentId
        val comment = commentsByPost[postId].orEmpty().find { it.s("id") == commentId } ?: return
        if (key in pendingCommentVotes || CommunityDoc.isMine(comment, accountUid)) return
        pendingCommentVotes = pendingCommentVotes + key
        scope.launch {
            try {
                val result = repo.voteComment(postId, commentId, pressed)
                if (result.error != null) { msgError = true; msg = result.error }
                else commentsByPost = commentsByPost + (postId to commentsByPost[postId].orEmpty().map {
                    if (it.s("id") == commentId) CommunityVotes.applyResult(it, pressed, result) else it
                })
            } finally { pendingCommentVotes = pendingCommentVotes - key }
        }
    }
    fun startEdit(p: JMap) {
        editingId = p.s("id"); editTitle = p.s("title"); editBody = p.s("body"); editError = ""
        expectedTitle = editTitle; expectedBody = editBody
    }
    fun saveEdit() {
        val id = editingId ?: return
        PostDraft.error(editTitle, editBody)?.let { editError = it; return }
        editBusy = true; editError = ""
        scope.launch {
            val result = repo.publishEdit(id, editTitle.trim(), editBody.trim(), expectedTitle, expectedBody)
            editBusy = false
            if (result.error != null) editError = result.error
            else if (result.reviewRequired) {
                editingId = null; msgError = false; msg = result.message.orEmpty()
            } else {
                // The saved list is a copy of the posts the person kept (build review, 25 Dec): without this the
                // edited post kept its old text there until the screen was rebuilt.
                savedPosts = savedPosts.map { p ->
                    if (p.s("id") == id) {
                        val patched = LinkedHashMap<String, Any?>(p)
                        patched["title"] = editTitle.trim()
                        patched["body"] = editBody.trim()
                        patched
                    } else p
                }
                editingId = null; afterId = null; reload++
            }
        }
    }
    fun openDelete(target: DeleteTarget) { deleteTarget = target; deleteError = ""; deleting = false }
    fun confirmDelete() {
        val target = deleteTarget ?: return
        deleting = true; deleteError = ""
        scope.launch {
            val err = if (target.commentId != null) repo.deleteComment(target.postId, target.commentId) else repo.deletePost(target.postId)
            deleting = false
            if (err != null) deleteError = err
            else {
                deleteTarget = null
                if (target.commentId != null) {
                    val patch: (List<JMap>) -> List<JMap> = { list ->
                        list.map { if (it.s("id") == target.postId) CommunityDoc.withCommentDelta(it, -1) else it }
                    }
                    posts = patch(posts); savedPosts = patch(savedPosts)
                    loadComments(target.postId)
                } else {
                    // A deleted post leaves the saved list too (build review, 25 Dec).
                    savedPosts = savedPosts.filterNot { it.s("id") == target.postId }
                    afterId = null; reload++
                }
            }
        }
    }

    LaunchedEffect(canRead) {
        if (canRead) {
            bookmarks = repo.loadBookmarkIds()
        }
    }
    LaunchedEffect(savedMode, savedAfterId, savedReload, canRead) {
        if (!savedMode || !canRead) return@LaunchedEffect
        savedLoading = true; savedError = ""
        val page = repo.loadSaved(savedAfterId)
        if (page.errorCode != null) savedError = CommunityGate.errorText(page.errorCode)
        else {
            savedPosts = if (savedAfterId == null) page.posts else SavedPosts.merge(savedPosts, page.posts)
            savedAnchor = Comments.nextAnchor(page.hasMore, savedAfterId, page.nextAnchor)
            savedMore = savedAnchor != null
        }
        savedLoading = false
    }
    fun toggleBookmark(postId: String) {
        if (postId in bookmarkPending) return
        bookmarkPending = bookmarkPending + postId
        scope.launch {
            try {
                val err = repo.toggleBookmark(postId)
                if (err != null) { msgError = true; msg = err } else {
                    val removing = postId in bookmarks
                    bookmarks = if (removing) bookmarks - postId else bookmarks + postId
                    if (removing) savedPosts = savedPosts.filterNot { it.s("id") == postId }
                }
            } finally { bookmarkPending = bookmarkPending - postId }
        }
    }

    fun toggleBest(post: JMap, commentId: String) {
        // Firestore stores bestAnswerId; older maps may carry acceptedCommentId. Read both,
        // write both locally so the badge/button flip without a feed reload.
        val cur = post.s("bestAnswerId").ifEmpty { post.s("acceptedCommentId") }
        val next: String? = if (cur == commentId) null else commentId
        scope.launch {
            val err = repo.markBestAnswer(post.s("id"), next)
            if (err != null) { msgError = true; msg = err } else {
                val patch: (List<JMap>) -> List<JMap> = { list ->
                    list.map { if (it.s("id") == post.s("id")) it + mapOf<String, Any?>("bestAnswerId" to next, "acceptedCommentId" to next) else it }
                }
                posts = patch(posts); savedPosts = patch(savedPosts)
                msgError = false; msg = CommunityChrome.tr(if (next == null) "اتشال اختيار أفضل إجابة." else "اتعلّمت كأفضل إجابة.")
            }
        }
    }

    fun openProfile(uid: String) {
        if (uid.isEmpty() || uid in blockedUids) return
        profileUid = uid; profile = null
        scope.launch {
            val r = repo.loadProfile(uid)
            if (profileUid != uid) return@launch
            if (r.errorCode != null) { msgError = true; msg = CommunityGate.errorText(r.errorCode); profileUid = null } else profile = r.profile
        }
    }

    fun openReport(target: ReportTarget) {
        reportTarget = target; reportError = ""; reportSending = false; reportReason = REPORT_REASONS.first().first; reportNote = ""
    }
    fun sendReport() {
        val target = reportTarget ?: return
        reportSending = true; reportError = ""
        scope.launch {
            val out = repo.report(target.postId, target.commentId, reportReason, reportNote)
            reportSending = false
            if (!out.accepted) reportError = out.message ?: CommunityGate.errorText(null)
            else {
                if (out.autoHidden) {
                    if (target.commentId == null) {
                        posts = posts.filterNot { it.s("id") == target.postId }
                        savedPosts = savedPosts.filterNot { it.s("id") == target.postId }
                    } else commentsByPost = commentsByPost + (target.postId to commentsByPost[target.postId].orEmpty().filterNot { it.s("id") == target.commentId })
                }
                reportTarget = null; reportNote = ""
                msgError = false; msg = CommunityChrome.tr(if (out.autoHidden) "وصل البلاغ، والمحتوى متوقف لحد ما نراجعه." else "وصل البلاغ للإدارة.")
            }
        }
    }
    fun openModeration(row: JMap) {
        if (modBusy || modAccess?.allows(accountUid, android.os.SystemClock.elapsedRealtime()) != true) return
        modTarget = ModerationTarget.fromRow(row)?.takeIf { it.otherThan(accountUid) }
    }
    fun confirmModeration() {
        if (modBusy) return
        val uid = accountUid ?: return
        val target = modTarget ?: return
        if (modAccess?.allows(uid, android.os.SystemClock.elapsedRealtime()) != true || !target.otherThan(uid)) {
            modAccess = null; modTarget = null; return
        }
        modBusy = true
        scope.launch {
            val err = try { repo.hideModeratedContent(uid, target) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { CommunityChrome.tr("تعذّر إخفاء المحتوى. حدّث المجتمع وحاول تاني.") }
            finally { modBusy = false }
            modTarget = null
            if (err != null) { modAccess = null; msgError = true; msg = err }
            else {
                if (target.commentId == null) {
                    posts = posts.filterNot { it.s("id") == target.postId }
                    savedPosts = savedPosts.filterNot { it.s("id") == target.postId }
                } else {
                    commentsByPost = commentsByPost + (target.postId to commentsByPost[target.postId].orEmpty().filterNot { it.s("id") == target.commentId })
                    loadComments(target.postId)
                }
                afterId = null; feedAnchor = null; reload++
                if (savedMode) { savedAfterId = null; savedAnchor = null; savedReload++ }
                msgError = false; msg = CommunityChrome.tr("اتخفى المحتوى من المجتمع.")
            }
        }
    }

    fun blockUser(uid: String?) {
        if (uid.isNullOrEmpty()) return
        val next = blockedUids + uid
        blockedUids = next; writeBlocked(services.store, accountUid, next); reportTarget = null
    }

    // Notification deep link: open the target post's thread, fetch the post
    // itself when the first feed page does not hold it, then scroll to it
    // (the comment, when named, scrolls/highlights inside the thread).
    val focusRequester = remember { BringIntoViewRequester() }
    var focusTried by remember(initialOpenPostId) { mutableStateOf(false) }
    LaunchedEffect(initialOpenPostId, canRead) {
        if (canRead && initialOpenPostId != null) {
            // The target must be in the shown list: a leftover room filter
            // or saved view would hide the very post the tap pointed at.
            room = "all"; savedMode = false
            openPostId = initialOpenPostId
            if (commentsByPost[initialOpenPostId] == null) loadComments(initialOpenPostId)
        }
    }
    LaunchedEffect(initialOpenPostId, canRead, feedLoaded, posts) {
        val target = initialOpenPostId ?: return@LaunchedEffect
        if (!canRead || !feedLoaded || focusTried) return@LaunchedEffect
        if (CommunityDeepLink.indexOfPost(posts, target) >= 0) { focusTried = true; return@LaunchedEffect }
        focusTried = true
        val post = repo.loadPost(target)
        if (post != null) posts = listOf(post) + posts
        else { msgError = true; msg = CommunityChrome.tr("المشاركة اللي جالك إشعار عنها مش متاحة أو اتحذفت.") }
    }
    LaunchedEffect(initialOpenPostId, posts, openPostId) {
        val target = initialOpenPostId ?: return@LaunchedEffect
        if (CommunityDeepLink.indexOfPost(posts, target) >= 0) {
            runCatching { focusRequester.bringIntoView() }
        }
    }

    if (!repo.available) {
        // No Firebase in this build: an honest unavailable state, not an empty feed
        // with a composer that can never publish.
        ScreenScaffold(HomeProfileChrome.tr("اسأل مجرب"), nav) {
            EmptyState(CommunityChrome.tr("المجتمع غير متاح حاليًا"), art = eg.rafeeq.app.ui.kit.EmptyArt.CHAT)
        }
        return
    }
    if (!canRead) {
        // Guest (or an account without an email): the rules would refuse the
        // read, so say what is needed and offer the sign-in, nothing else.
        val guestSignIn: () -> Unit = {
                if (!signInBusy) {
                    signInBusy = true
                    scope.launch {
                        val token = runCatching { services.googlePicker.idToken() }.getOrNull()
                        val signedIn = token != null && runCatching { services.auth.signInWithGoogle(token) }.getOrDefault(false)
                        signInBusy = false
                        val allowed = CommunityGate.canRead(services.auth.user?.email)
                        refreshAccount()
                        // No picker / refused: the account screen owns the full sign-in.
                        if (!signedIn || !allowed) nav.open("profile")
                    }
                }
            }
        ScreenScaffold(HomeProfileChrome.tr("اسأل مجرب"), nav) {
            CommunityGuest(signInBusy, onSignIn = guestSignIn)
            CommunityGuestFeed(services.http, onSignIn = guestSignIn)
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
    ScreenScaffold(HomeProfileChrome.tr("اسأل مجرب"), nav) {
        // ScreenScaffold already pads horizontally (lg) and spaces children (md):
        // no second padding/arrangement here, or the cards sit in a double frame.
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
            // The section and sort are distinct selected controls, not a clipped strip of unrelated chips.
            val roomOptions = listOf("all" to CommunityChrome.tr("الكل")) +
                CommunityData.ROOMS.filter { it.id != "family" }.map { it.id to CommunityChrome.tr(it.label) }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FeedFilter(
                    CommunityChrome.tr("القسم"), room, roomOptions,
                    onSelect = { room = it },
                )
                FeedFilter(
                    CommunityChrome.tr("الترتيب"), sort,
                    listOf("latest" to CommunityChrome.tr("الأحدث"), "helpful" to CommunityChrome.tr("الأكثر فائدة")),
                    onSelect = { sort = it },
                )
                FlatFeedControl(
                    text = CommunityChrome.tr("المحفوظات"), icon = eg.rafeeq.app.R.drawable.rf_community_bookmark,
                    selected = savedMode,
                    onClick = { savedMode = !savedMode; savedAfterId = null; savedAnchor = null },
                )
                IconButton(
                    modifier = Modifier.size(48.dp),
                    enabled = !modBusy,
                    onClick = {
                        modAccess = null; modTarget = null; modRefresh++
                        if (savedMode) { savedAfterId = null; savedAnchor = null; savedReload++ }
                        else { afterId = null; feedAnchor = null; reload++ }
                    },
                ) {
                    // The press answered only when the feed was empty (main, 29 Dec 2026): the loading
                    // state is drawn only for an empty list, so on a feed that already had posts the
                    // button looked like it did nothing. While a reload is in flight the button shows it,
                    // whether or not the list already has rows.
                    val refreshing = if (savedMode) savedLoading else loading
                    if (FeedRefresh.showsSpinner(modBusy, refreshing)) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = LocalRafeeq.current.brandText,
                        )
                    } else {
                        Icon(androidx.compose.ui.res.painterResource(eg.rafeeq.app.R.drawable.rf_refresh_cw), CommunityChrome.tr("تحديث"), tint = LocalRafeeq.current.mutedText)
                    }
                }
            }
            if (canModerate) Text(CommunityChrome.tr("أدوات الإشراف متاحة · الإخفاء فقط"), fontSize = RafeeqType.caption, color = LocalRafeeq.current.brandText)
            // The ask button is the screen's one action, so it takes the full width instead of half of it.
            RfButton(CommunityChrome.tr(if (showNew) "إلغاء" else "اسأل أو شارك تجربتك..."), { showNew = !showNew }, modifier = Modifier.fillMaxWidth())
            if (msg.isNotEmpty()) Text(msg, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (msgError) LocalRafeeq.current.failure else LocalRafeeq.current.goldText)
            if (showNew) PostComposer(repo, health, proNow, adminNow,
                onDone = { showNew = false; afterId = null; reload++ },
                onMessage = { msgError = true; msg = it },
                onHeld = { showNew = false; msgError = false; msg = it })
            val shown = if (savedMode) Rooms.filter(savedPosts, room).filterNotNull()
                 .filter { CommunityDoc.isVisible(it) && CommunityDoc.authorUid(it) !in blockedUids }
                 .let { rows -> if (sort == "helpful") rows.sortedByDescending { it.n("likesCount") } else rows }
                 else visible
            val shownLoading = if (savedMode) savedLoading else loading
            val shownError = if (savedMode) savedError else error
            if (shownLoading && shown.isEmpty()) LoadingState(if (savedMode) CommunityGate.LOADING_SAVED else CommunityGate.LOADING_POSTS)
            if (shownError.isNotEmpty()) ErrorState(shownError, onRetry = { if (savedMode) { savedAfterId = null; savedReload++ } else reload++ })
            val shownMore = if (savedMode) savedMore else more
             if (!shownLoading && shownError.isEmpty() && shown.isEmpty() && !shownMore) {
                 val emptyLabel = if (room != "all") "لسه مفيش مشاركات هنا"
                     else if (savedMode) "مفيش مشاركات محفوظة" else "لسه مفيش مشاركات"
                 EmptyState(CommunityChrome.tr(emptyLabel), null, art = eg.rafeeq.app.ui.kit.EmptyArt.CHAT)
             }
            shown.forEach { p ->
                val id = p.s("id")
                val read = commentReads[id] ?: CommentRead()
                key(id) { PostCard(
                    p, health, nowMs(),
                    highlighted = id == initialOpenPostId,
                    highlightCommentId = if (id == initialOpenPostId) initialHighlightCommentId else null,
                    focusModifier = if (id == initialOpenPostId) Modifier.bringIntoViewRequester(focusRequester) else Modifier,
                    onToggleLike = { toggleLike(p) },
                    expanded = openPostId == id,
                    comments = commentsByPost[id].orEmpty().filter { CommunityDoc.publicProfileUid(it)?.let { uid -> uid !in blockedUids } ?: true },
                    commentsLoaded = read.loaded,
                    commentsLoading = read.loading,
                    commentsError = read.error,
                    pendingCommentVotes = pendingCommentVotes.filter { it.first == id }.map { it.second }.toSet(),
                    likePending = id in likingIds,
                    bookmarkPending = id in bookmarkPending,
                    myUid = accountUid,
                    isAdmin = adminNow,
                    onToggleComments = { toggleComments(id) },
                    onRetryComments = { loadComments(id, read.retryMore) },
                    hasMoreComments = read.anchor != null,
                    onLoadMoreComments = { loadComments(id, append = true) },
                    onOpenUserProfile = { uid -> openProfile(uid) },
                    onSubmitComment = { parentId, replyToUser, body, onResult -> submitComment(id, parentId, replyToUser, body, onResult) },
                    onVoteComment = { commentId, v -> voteComment(id, commentId, v) },
                    onDeleteComment = { commentId ->
                        val c = commentsByPost[id].orEmpty().firstOrNull { it.s("id") == commentId }
                        openDelete(DeleteTarget(postId = id, commentId = commentId, targetType = "comment", preview = c?.s("body").orEmpty()))
                    },
                    onOpenProfile = { CommunityDoc.publicProfileUid(p)?.let(::openProfile) },
                    bookmarked = id in bookmarks, onToggleBookmark = { toggleBookmark(id) },
                    canEdit = CommunityDoc.isMine(p, accountUid) && PostEdit.allowed(p["createdAtMs"], proNow, nowMs()),
                    canDelete = CommunityDoc.isMine(p, accountUid),
                    editing = editingId == id, editTitle = editTitle, editBody = editBody, editBusy = editBusy, editError = editError,
                    onStartEdit = { startEdit(p) }, onEditTitle = { editTitle = it }, onEditBody = { editBody = it },
                    onSaveEdit = { saveEdit() }, onCancelEdit = { editingId = null; editError = "" },
                    onDeletePost = { openDelete(DeleteTarget(postId = id, targetType = "post", preview = p.s("title").ifEmpty { p.s("body") })) },
                    onReportPost = { openReport(ReportTarget(postId = id, targetUid = CommunityDoc.publicProfileUid(p))) },
                    onBestComment = { commentId -> toggleBest(p, commentId) },
                    onReportComment = { commentId ->
                        val uid = commentsByPost[id].orEmpty().firstOrNull { it.s("id") == commentId }?.let { CommunityDoc.publicProfileUid(it) }
                        openReport(ReportTarget(postId = id, commentId = commentId, targetUid = uid))
                    },
                    onHidePost = if (canModerate && ModerationTarget.fromRow(p)?.otherThan(accountUid) == true) ({ openModeration(p) }) else null,
                    onHideComment = if (canModerate) ({ row -> openModeration(row) }) else null,
                ) }
            }
            if (savedMode) { if (savedMore && !savedLoading) RfButton(CommunityChrome.tr("تحميل المزيد"), { savedAnchor?.let { savedAfterId = it } }) }
            else if (more && !loading) RfButton(CommunityChrome.tr("تحميل المزيد"), { feedAnchor?.let { afterId = it; reload++ } })
        }
    }
        if (deleteTarget != null) {
            val prompt = DeletePrompt.build(deleteTarget!!.targetType, deleteTarget!!.preview)
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { if (!deleting) deleteTarget = null }, contentAlignment = Alignment.Center) {
                Box(Modifier.padding(RafeeqSpacing.xl)) {
                    ConfirmSheet(prompt, deleting, deleteError, onConfirm = { confirmDelete() }, onCancel = { if (!deleting) deleteTarget = null })
                }
            }
        }
        if (modTarget != null) AlertDialog(
            onDismissRequest = { if (!modBusy) modTarget = null },
            title = { Text(CommunityChrome.tr("إخفاء المحتوى")) },
            text = { Text(CommunityChrome.tr("المحتوى هيختفي من المجتمع. المراجعة والاسترجاع من لوحة التحكم.")) },
            confirmButton = { eg.rafeeq.app.ui.kit.RfAction(CommunityChrome.tr(if (modBusy) "جارٍ الإخفاء..." else "إخفاء المحتوى"), onClick = { confirmModeration() }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Danger, small = true, enabled = canModerate && !modBusy, loading = modBusy) },
            dismissButton = { eg.rafeeq.app.ui.kit.RfAction(CommunityChrome.tr("إلغاء"), onClick = { modTarget = null }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, small = true, enabled = !modBusy) },
        )
        if (reportTarget != null) {
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { if (!reportSending) reportTarget = null }, contentAlignment = Alignment.Center) {
                Box(Modifier.padding(RafeeqSpacing.xl)) {
                    ReportSheet(
                        reason = reportReason, sending = reportSending, error = reportError,
                        canBlock = reportTarget?.targetUid != null,
                        onReason = { reportReason = it }, onSend = { sendReport() },
                        onBlock = { blockUser(reportTarget?.targetUid); reportNote = "" }, onCancel = { if (!reportSending) { reportTarget = null; reportNote = "" } },
                        note = reportNote, onNote = { reportNote = it }
                    )
                }
            }
        }
        if (profileUid != null) {
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { profileUid = null; profile = null }, contentAlignment = Alignment.Center) {
                Box(Modifier.padding(RafeeqSpacing.xl)) { ProfileSheet(profile, health) { profileUid = null; profile = null } }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable private fun PostCard(
    p: JMap, health: Boolean, now: Double,
    highlighted: Boolean = false, highlightCommentId: String? = null,
    focusModifier: Modifier = Modifier, onToggleLike: () -> Unit = {},
    expanded: Boolean, comments: List<JMap>, commentsLoaded: Boolean, commentsLoading: Boolean, commentsError: String,
    pendingCommentVotes: Set<String>, likePending: Boolean, bookmarkPending: Boolean, myUid: String?, isAdmin: Boolean,
    hasMoreComments: Boolean = false, onLoadMoreComments: () -> Unit = {},
    onOpenUserProfile: (String) -> Unit = {},
    onToggleComments: () -> Unit, onRetryComments: () -> Unit,
    onSubmitComment: (String?, String?, String, (Boolean) -> Unit) -> Unit, onVoteComment: (String, Int) -> Unit,
    onDeleteComment: (String) -> Unit, onReportComment: (String) -> Unit, onOpenProfile: () -> Unit,
    onBestComment: (String) -> Unit,
    onReportPost: () -> Unit,
    canEdit: Boolean, canDelete: Boolean,
    editing: Boolean, editTitle: String, editBody: String, editBusy: Boolean, editError: String,
    onStartEdit: () -> Unit, onEditTitle: (String) -> Unit, onEditBody: (String) -> Unit,
    onSaveEdit: () -> Unit, onCancelEdit: () -> Unit, onDeletePost: () -> Unit,
    bookmarked: Boolean, onToggleBookmark: () -> Unit,
    onHidePost: (() -> Unit)? = null,
    onHideComment: ((JMap) -> Unit)? = null,
) {
    val pal = LocalRafeeq.current; val dark = LocalIsDark.current
    val tier = CommunityProfile.tierForPoints(p["authorPoints"] ?: 0.0)
    val official = p["isOfficialRafeeq"] == true
    val tag = CommunityData.POST_TAGS.firstOrNull { it.id == (p.s("tag").ifEmpty { "question" }) } ?: CommunityData.POST_TAGS[0]
    // A deep-linked post retains its brass focus ring; ordinary cards use the shared kit edge.
    var overflowOpen by remember { mutableStateOf(false) }
    val shareCtx = androidx.compose.ui.platform.LocalContext.current
    val lowResource = remember(shareCtx) {
        val activity = shareCtx.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val power = shareCtx.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
        activity?.isLowRamDevice == true || power?.isPowerSaveMode == true
    }
    // System motion preference (shared kit) plus an inexpensive low-resource path.
    val quietMotion = RafeeqMotion.reduced() || lowResource
    fun sharePost() {
        val shareText = listOf(p.s("title"), p.s("body")).filter { it.isNotBlank() }.joinToString("\n\n") +
            "\n\n— " + HomeProfileChrome.tr("اسأل مجرب") + " · " + (if (Strings.lang == "en") "Rafeeq" else "رفيق")
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, shareText)
        }
        runCatching { shareCtx.startActivity(android.content.Intent.createChooser(intent, CommunityChrome.tr("مشاركة المنشور"))) }
    }
    // The shared RfCard already paints its own edge. Only deep-link focus gets an added highlight.
    RfCard(if (highlighted) focusModifier.border(2.dp, pal.brass, RoundedCornerShape(RafeeqRadius.sheet)) else focusModifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Top) {
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(enabled = CommunityDoc.publicProfileUid(p) != null, role = Role.Button, onClick = onOpenProfile), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AvatarView(p.s("authorAvatar"), p.s("authorFrame"), official, p["authorIsPro"] == true, "sm")
            Column(Modifier.weight(1f)) {
                Text(p.s("authorName"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold,
                    color = if (dark) pal.paper else pal.nile, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val customTag = (p["authorCustomTag"] as? Map<*, *>)?.get("label")?.toString().orEmpty()
                val identity = IdentityBadge.author(p)
                if (identity != null || p["authorIsPro"] == true || customTag.isNotEmpty())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    IdentityBadgeView(identity)
                    if (p["authorIsPro"] == true && !official) {
                        Text("PRO", Modifier.clip(RoundedCornerShape(50)).background(pal.goldSurface).padding(horizontal = 5.dp, vertical = 1.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.goldText, maxLines = 1, softWrap = false)
                    }
                    if (customTag.isNotEmpty()) {
                        Text(customTag, Modifier.clip(RoundedCornerShape(50)).background(pal.brand.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 1.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.brandText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    // Never show an email on the card: accounts whose
                    // username is their email rendered «@ahmed@…» clipped
                    // (video 2026-12-14). The name above is enough.
                    // Points are NOT wrapped in ltr() any more (main, 23 Dec, from Ahmed's video): forcing an LTR
                    // run over «{n} نقطة» put the number on the left and the word on the right, so the line read
                    // «نقطة 0». Left alone, the Arabic paragraph direction puts the number first, «0 نقطة».
                    if (Usernames.isStored(p.s("authorUsername"))) Text(ltr("@${p.s("authorUsername")}"), fontSize = RafeeqType.caption, color = pal.mutedText, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    if (!official) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        RankInsignia(tier.id, 16.dp)
                        Text(CommunityChrome.tr(tier.label) + " · " + CommunityChrome.tr("{n} نقطة", mapOf("n" to CommunityProfile.formatPoints(p["authorPoints"] ?: 0.0))),
                            fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium, color = pal.brandText)
                    }
                }
                val createdAt = Js.number(p["createdAtMs"])
                val editedAt = Js.number(p["editedAtMs"])
                val created = createdAt.takeIf { it.isFinite() && it > 0 }?.let { communityRelTime(it, now) }
                val edited = editedAt.takeIf { FeedPresentation.meaningfulEdit(createdAt, it) }?.let { communityRelTime(it, now) }
                val editLabel = edited?.let {
                    if (it == created) CommunityChrome.tr("اتعدّل") else CommunityChrome.tr("اتعدّل {time}", mapOf("time" to it))
                }
                val stamp = listOfNotNull(created, editLabel).joinToString(" · ")
                if (stamp.isNotBlank()) Text(stamp, fontSize = RafeeqType.caption, color = pal.mutedText)
            }
            }
            Box {
                IconButton(onClick = { overflowOpen = true }, modifier = Modifier.size(48.dp)) {
                    Icon(androidx.compose.ui.res.painterResource(eg.rafeeq.app.R.drawable.rf_ui_more),
                        CommunityChrome.tr("المزيد"), tint = pal.mutedText)
                }
                DropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }) {
                    DropdownMenuItem(text = { Text(CommunityChrome.tr("مشاركة المنشور")) },
                        onClick = { overflowOpen = false; sharePost() })
                    if (canEdit) DropdownMenuItem(text = { Text(CommunityChrome.tr("تعديل")) },
                        onClick = { overflowOpen = false; onStartEdit() })
                    if (canDelete) DropdownMenuItem(text = { Text(CommunityChrome.tr("حذف"), color = pal.failure) },
                        onClick = { overflowOpen = false; onDeletePost() })
                    if (onHidePost != null) DropdownMenuItem(text = { Text(CommunityChrome.tr("إخفاء المحتوى")) },
                        onClick = { overflowOpen = false; onHidePost() })
                    DropdownMenuItem(text = { Text(CommunityChrome.tr("إبلاغ")) },
                        onClick = { overflowOpen = false; onReportPost() })
                }
            }
        }
        // Tag + one combined status pill on their own row: «مثبت مغلق»
        // squeezed into the author meta line crowded it (video 2026-12-14).
        FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val caution = FeedPresentation.isCautionTag(tag.id)
            // Only the two cases that change how a person should interpret a post get a warm semantic accent.
            val tagInk = if (caution) pal.warningInk else pal.brandText
            val tagFill = if (caution) pal.warningSurface else pal.brand.copy(alpha = 0.10f)
            Row(Modifier.heightIn(min = 24.dp).clip(RoundedCornerShape(RafeeqRadius.small)).background(tagFill)
                .padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(5.dp).clip(RoundedCornerShape(50)).background(tagInk))
                Text(CommunityChrome.tr(tag.label), fontSize = RafeeqType.caption,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.SemiBold, color = tagInk)
            }
            val status = listOfNotNull(if (p["pinned"] == true) CommunityChrome.tr("مثبت") else null, if (p["locked"] == true) CommunityChrome.tr("مغلق") else null).joinToString(" · ")
            if (status.isNotEmpty()) Text(status, Modifier.heightIn(min = 26.dp).clip(RoundedCornerShape(50)).background(pal.goldSurface).padding(horizontal = 8.dp, vertical = 2.dp).wrapContentHeight(Alignment.CenterVertically), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = pal.goldText, maxLines = 1, softWrap = false)
        }
        if (editing) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(editTitle, onEditTitle, Modifier.fillMaxWidth(), singleLine = true, enabled = !editBusy,
                    placeholder = { Text(CommunityChrome.tr("العنوان (اختياري)"), fontSize = RafeeqType.caption) }, textStyle = androidx.compose.ui.text.TextStyle(fontSize = RafeeqType.caption), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                OutlinedTextField(editBody, onEditBody, Modifier.fillMaxWidth(), enabled = !editBusy, minLines = 3,
                    placeholder = { Text(CommunityChrome.tr("اكتب المشاركة"), fontSize = RafeeqType.caption) }, textStyle = androidx.compose.ui.text.TextStyle(fontSize = RafeeqType.caption), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                if (editError.isNotEmpty()) Text(editError, fontSize = RafeeqType.caption, color = pal.failure)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RfAction(CommunityChrome.tr("حفظ"), onSaveEdit, enabled = !editBusy)
                    RfAction(CommunityChrome.tr("إلغاء"), onCancelEdit, family = RfActionFamily.Secondary, enabled = !editBusy)
                }
            }
        } else {
            if (p.s("title").isNotEmpty()) Text(p.s("title"), fontSize = RafeeqType.title, fontWeight = FontWeight.SemiBold, color = if (dark) pal.paper else pal.nile, lineHeight = RafeeqType.lineHeight(RafeeqType.title))
            val parts = Usernames.mentions(p.s("body")).parts
            Text(buildAnnotatedString { parts.forEach { part -> if (part.handle != null) withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = pal.brandText, background = pal.brand.copy(alpha = 0.15f))) { append(part.text) } else append(part.text) } },
                fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = if (dark) pal.paper else pal.ink)
        }
        androidx.compose.material3.HorizontalDivider(color = if (dark) pal.nightLine else pal.line, thickness = 1.dp)
        // Three equal core touch zones, no six-pill frame. Labels may grow at large font scales.
        val liked = p["likedByMe"] == true
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PostCoreAction(
                eg.rafeeq.app.R.drawable.rf_feed_heart, eg.rafeeq.app.R.drawable.rf_feed_heart_active,
                CommunityChrome.tr("{n} إعجاب", mapOf("n" to p.n("likesCount").toInt().coerceAtLeast(0))),
                selected = liked, quietMotion = quietMotion, enabled = !likePending && !CommunityDoc.isMine(p, myUid),
                modifier = Modifier.weight(1f), onClick = onToggleLike,
            )
            PostCoreAction(
                eg.rafeeq.app.R.drawable.rf_feed_comment, eg.rafeeq.app.R.drawable.rf_feed_comment_active,
                if (expanded) CommunityChrome.tr("إخفاء التعليقات") else CommunityChrome.tr("{n} تعليق", mapOf("n" to p.n("commentsCount").toInt().coerceAtLeast(0))),
                selected = expanded, quietMotion = quietMotion, modifier = Modifier.weight(1f), onClick = onToggleComments,
            )
            PostCoreAction(
                eg.rafeeq.app.R.drawable.rf_feed_bookmark, eg.rafeeq.app.R.drawable.rf_feed_bookmark_active,
                CommunityChrome.tr(if (bookmarked) "محفوظة" else "احفظ"),
                selected = bookmarked, quietMotion = quietMotion, enabled = !bookmarkPending,
                modifier = Modifier.weight(1f), onClick = onToggleBookmark,
            )
        }
        if (expanded) {
            Spacer(Modifier.height(RafeeqSpacing.sm))
            if (commentsError.isNotEmpty()) ErrorState(commentsError, onRetry = onRetryComments)
            if (commentsLoading) LoadingState(CommunityGate.LOADING_COMMENTS)
            if (commentsLoaded || (!commentsLoading && commentsError.isEmpty())) CommentThread(
                // The thread renders even with no comments (21 Dec): it owns the compose field and the send
                // button, so an empty post had no way to receive its first comment. The empty line lives in
                // the thread's own list area.
                // (the "no comments yet" sentence moved inside CommentThread)
                post = p, comments = comments, myVotes = emptyMap(), pendingVotes = pendingCommentVotes, isAdmin = isAdmin, myUid = myUid,
                highlightCommentId = highlightCommentId,
                nowMs = now,
                onOpenProfile = onOpenUserProfile,
                onVote = { commentId, v -> onVoteComment(commentId, v) },
                onSubmit = { parentId, replyToUser, body, onResult -> onSubmitComment(parentId, replyToUser, body, onResult) },
                onDelete = { commentId -> onDeleteComment(commentId) },
                onReport = { commentId -> onReportComment(commentId) }, onHide = onHideComment,
                onBest = { commentId -> onBestComment(commentId) }
            )
            if (hasMoreComments) {
                Spacer(Modifier.height(6.dp))
                RfAction(CommunityChrome.tr("تحميل المزيد من التعليقات"), onLoadMoreComments, family = RfActionFamily.Secondary, small = true, modifier = Modifier.fillMaxWidth(), enabled = !commentsLoading)
            }
        }
    }
}


/** Real press feedback, confirmed selected state, 48dp touch zone; no idle animation. */
@Composable private fun PostCoreAction(icon: Int, iconActive: Int, text: String, selected: Boolean,
    quietMotion: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val pal = LocalRafeeq.current
    val isSelected = selected
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val sharedColor = RafeeqMotion.smoothSpec<Color>(160)
    val sharedScale = RafeeqMotion.smoothSpec<Float>(120)
    val color by animateColorAsState(
        if (selected) pal.brandText else pal.mutedText,
        animationSpec = if (quietMotion) snap() else sharedColor, label = "community-action-ink",
    )
    val wash by animateColorAsState(
        if (selected) pal.brand.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = if (quietMotion) snap() else sharedColor, label = "community-action-wash",
    )
    val markScale by animateFloatAsState(
        FeedPresentation.pressScale(pressed, enabled, quietMotion),
        animationSpec = if (quietMotion) snap() else sharedScale, label = "community-action-press",
    )
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control))
            .semantics { this.selected = isSelected }
            .clickable(enabled = enabled, role = Role.Button, interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        val stacked = maxWidth < 78.dp || density.fontScale >= 1.3f
        val mark: @Composable () -> Unit = {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(RafeeqRadius.small)).background(wash),
                contentAlignment = Alignment.Center) {
                Icon(androidx.compose.ui.res.painterResource(if (selected) iconActive else icon), null,
                    Modifier.size(24.dp).graphicsLayer { scaleX = markScale; scaleY = markScale }, tint = color)
            }
        }
        val caption: @Composable () -> Unit = {
            Text(text, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = color,
                textAlign = TextAlign.Center)
        }
        if (stacked) Column(horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) { mark(); caption() }
        else Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)) { mark(); caption() }
    }
}

@Composable private fun FlatFeedControl(text: String, icon: Int, selected: Boolean, onClick: () -> Unit) {
    val pal = LocalRafeeq.current
    val color = if (selected) pal.brandText else pal.mutedText
    val isSelected = selected
    Row(
        Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control))
            .background(if (selected) pal.brand.copy(alpha = 0.12f) else Color.Transparent)
            .semantics { this.selected = isSelected }.clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = color)
        Icon(androidx.compose.ui.res.painterResource(icon), null, Modifier.size(16.dp), tint = color)
    }
}

@Composable private fun FeedFilter(label: String, selected: String, options: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FlatFeedControl(
            text = label + ": " + (options.firstOrNull { it.first == selected }?.second ?: options.first().second),
            icon = eg.rafeeq.app.R.drawable.rf_chevron_down, selected = true, onClick = { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (id, text) ->
                DropdownMenuItem(text = { Text(text, fontWeight = if (id == selected) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; onSelect(id) })
            }
        }
    }
}
