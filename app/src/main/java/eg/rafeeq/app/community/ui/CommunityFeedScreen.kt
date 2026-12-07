package eg.rafeeq.app.community.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.community.*
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.transit.MiniJson
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import kotlinx.coroutines.launch

private const val BLOCKED_KEY = "rfq_blocked_uids"
private fun readBlocked(store: KeyValueStore): Set<String> =
    ((MiniJson.parse(store.get(BLOCKED_KEY) ?: "[]") as? List<*>) ?: emptyList<Any?>()).mapNotNull { it as? String }.toSet()
private fun writeBlocked(store: KeyValueStore, ids: Set<String>) { store.set(BLOCKED_KEY, MiniJson.write(ids.toList())) }

private fun JMap.s(k: String) = Js.str(this[k]).let { if (this[k] == null) "" else it }
private fun JMap.n(k: String) = Js.number(this[k]).let { if (it.isNaN()) 0.0 else it }

/** Relative time, port of CommunityTime (Arabic). `nowMs` is injected for tests; created/edited are epoch millis or null. */
fun communityRelTime(thenMs: Double, nowMs: Double): String {
    val mins = maxOf(0.0, Math.round((nowMs - thenMs) / 60000.0).toDouble()).toInt()
    return when {
        mins < 1 -> "دلوقتي"
        mins < 60 -> "من $mins دقيقة"
        mins < 1440 -> "من ${mins / 60} ساعة"
        mins < 10080 -> "من ${mins / 1440} يوم"
        else -> java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.ENGLISH).format(java.util.Date(thenMs.toLong()))
    }
}

/**
 * Feed of legacy Community.jsx with the comment thread wired into each card (expand loads through
 * [CommunityRepository.loadComments]). Votes, replies and deletes go through the repository; the report
 * reason sheet is not built yet, so the report control says so instead of inventing a reason.
 * The author row opens the profile sheet through [CommunityRepository.loadProfile].
 * Still not ported: bookmarks and the saved view, edit post, delete confirm prompt, search, badges.
 */
@Composable fun CommunityFeedScreen(nav: Nav, services: AppServices, repo: CommunityRepository, nowMs: () -> Double = { System.currentTimeMillis().toDouble() }, initialOpenPostId: String? = null) {
    val health = services.flags.healthFeatures
    // A Pro member may edit a post at any time; a free one has the first 15 minutes. The composer needs the real
    // answer, and it was being handed a literal false.
    val proNow = eg.rafeeq.app.ui.kit.rememberPro(services)
    var posts by remember { mutableStateOf<List<JMap>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }; var more by remember { mutableStateOf(false) }; var error by remember { mutableStateOf("") }
    var room by remember { mutableStateOf("all") }; var sort by remember { mutableStateOf("latest") }
    var showNew by remember { mutableStateOf(false) }; var msg by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }; var afterId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reload) {
        loading = true; error = ""
        val page = repo.loadFeed(afterId)
        if (page.errorCode != null) error = FeedError.text(page.errorCode) else { posts = if (afterId == null) page.posts else SavedPosts.merge(posts, page.posts); more = page.hasMore }
        loading = false
    }
    var blockedUids by remember { mutableStateOf(readBlocked(services.store)) }
    val visible = Rooms.filter(posts, room).filterNotNull().filter { it.s("uid") !in blockedUids }.let { l -> if (sort == "helpful") l.sortedByDescending { it.n("likesCount") } else l }

    val scope = rememberCoroutineScope()
    var openPostId by remember { mutableStateOf(initialOpenPostId) }
    var commentsByPost by remember { mutableStateOf<Map<String, List<JMap>>>(emptyMap()) }
    var commentsLoading by remember { mutableStateOf(false) }
    var commentsError by remember { mutableStateOf("") }
    var commentVotes by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var profileUid by remember { mutableStateOf<String?>(null) }
    var profile by remember { mutableStateOf<JMap?>(null) }
    var reportTarget by remember { mutableStateOf<ReportTarget?>(null) }
    var reportReason by remember { mutableStateOf(REPORT_REASONS.first().first) }
    var reportSending by remember { mutableStateOf(false) }
    var reportError by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editBody by remember { mutableStateOf("") }
    var editBusy by remember { mutableStateOf(false) }
    var editError by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<DeleteTarget?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf("") }
    var savedMode by remember { mutableStateOf(false) }
    var savedPosts by remember { mutableStateOf<List<JMap>>(emptyList()) }
    var savedLoading by remember { mutableStateOf(false) }
    var savedError by remember { mutableStateOf("") }
    var savedMore by remember { mutableStateOf(false) }
    var savedAfterId by remember { mutableStateOf<String?>(null) }
    var bookmarks by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun loadComments(postId: String) {
        commentsLoading = true; commentsError = ""
        scope.launch {
            val page = repo.loadComments(postId)
            if (page.errorCode != null) commentsError = FeedError.text(page.errorCode) else commentsByPost = commentsByPost + (postId to page.comments)
            commentsLoading = false
        }
    }
    fun toggleComments(postId: String) {
        if (openPostId == postId) { openPostId = null; return }
        openPostId = postId; commentsError = ""
        if (commentsByPost[postId] == null) loadComments(postId)
    }
    fun submitComment(postId: String, parentId: String?, body: String) {
        val text = body.trim(); if (text.isEmpty()) return
        scope.launch {
            val err = repo.addComment(postId, parentId, text)
            if (err != null) msg = err else loadComments(postId)
        }
    }
    fun voteComment(postId: String, commentId: String, vote: Int) {
        val key = "comment_$commentId"
        val prev = commentVotes[key] ?: 0
        val next = if (prev == vote) 0 else vote
        scope.launch {
            val err = repo.toggleCommentVote(postId, commentId, next)
            if (err != null) msg = err else commentVotes = commentVotes + (key to next)
        }
    }
    fun startEdit(p: JMap) {
        editingId = p.s("id"); editTitle = p.s("title"); editBody = p.s("body"); editError = ""
    }
    fun saveEdit() {
        val id = editingId ?: return
        if (editBody.trim().isEmpty()) { editError = "نص المشاركة فاضي. اكتب حاجة قبل الحفظ."; return }
        editBusy = true; editError = ""
        scope.launch {
            val err = repo.editPost(id, editTitle.trim(), editBody.trim())
            editBusy = false
            if (err != null) editError = err else { editingId = null; afterId = null; reload++ }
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
                if (target.commentId != null) loadComments(target.postId) else { afterId = null; reload++ }
            }
        }
    }

    LaunchedEffect(Unit) { bookmarks = repo.loadBookmarkIds() }
    LaunchedEffect(savedMode, savedAfterId) {
        if (!savedMode) return@LaunchedEffect
        savedLoading = true; savedError = ""
        val page = repo.loadSaved(savedAfterId)
        if (page.errorCode != null) savedError = FeedError.text(page.errorCode)
        else { savedPosts = if (savedAfterId == null) page.posts else SavedPosts.merge(savedPosts, page.posts); savedMore = page.hasMore }
        savedLoading = false
    }
    fun toggleBookmark(postId: String) {
        scope.launch {
            val err = repo.toggleBookmark(postId)
            if (err != null) msg = err else bookmarks = if (postId in bookmarks) bookmarks - postId else bookmarks + postId
        }
    }

    fun openProfile(uid: String) {
        if (uid.isEmpty()) return
        profileUid = uid; profile = null
        scope.launch {
            val r = repo.loadProfile(uid)
            if (r.errorCode != null) { msg = FeedError.text(r.errorCode); profileUid = null } else profile = r.profile
        }
    }

    fun openReport(target: ReportTarget) {
        reportTarget = target; reportError = ""; reportSending = false; reportReason = REPORT_REASONS.first().first
    }
    fun sendReport() {
        val target = reportTarget ?: return
        reportSending = true; reportError = ""
        scope.launch {
            val out = repo.report(target.postId, target.commentId, reportReason)
            reportSending = false
            if (!out.accepted) reportError = out.message ?: FeedError.text(null)
            else {
                reportTarget = null
                msg = if (out.autoHidden) "تم إرسال البلاغ وتعليق المحتوى للمراجعة." else "تم إرسال البلاغ للإدارة بنجاح."
            }
        }
    }
    fun blockUser(uid: String?) {
        if (uid.isNullOrEmpty()) return
        val next = blockedUids + uid
        blockedUids = next; writeBlocked(services.store, next); reportTarget = null
    }

    // Legacy opens a post from a deep link (rfq_focus_post); the same entry point lets a render show the thread in context.
    LaunchedEffect(initialOpenPostId) {
        if (initialOpenPostId != null && commentsByPost[initialOpenPostId] == null) loadComments(initialOpenPostId)
    }

    Box(Modifier.fillMaxSize()) {
    ScreenScaffold("المجتمع", nav) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LazyRow(contentPadding = PaddingValues(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { CChip("الكل", room == "all") { room = "all" } }
                items(CommunityData.ROOMS) { r -> CChip(r.label, room == r.id) { room = r.id } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                CChip("الأحدث", sort == "latest") { sort = "latest" }; CChip("الأكثر فائدة", sort == "helpful") { sort = "helpful" }
                CChip("المحفوظات", savedMode) { savedMode = !savedMode; savedAfterId = null }
                Spacer(Modifier.weight(1f)); CChip("تحديث", false) { afterId = null; reload++ }
            }
            RfButton(if (showNew) "إلغاء" else "اسأل أو شارك تجربتك...", { showNew = !showNew })
            if (msg.isNotEmpty()) Text(msg, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF78350F))
            if (showNew) PostComposer(repo, health, proNow, false, onDone = { showNew = false; afterId = null; reload++ }, onMessage = { msg = it })
            val shown = if (savedMode) savedPosts.filter { it.s("uid") !in blockedUids } else visible
            val shownLoading = if (savedMode) savedLoading else loading
            val shownError = if (savedMode) savedError else error
            if (shownLoading && shown.isEmpty()) LoadingState()
            if (shownError.isNotEmpty()) ErrorState(shownError, onRetry = { if (savedMode) savedAfterId = null else reload++ })
            if (!shownLoading && shownError.isEmpty() && shown.isEmpty()) EmptyState(if (savedMode) "مفيش مشاركات محفوظة" else "لسه مفيش مشاركات", null)
            shown.forEach { p ->
                val id = p.s("id")
                PostCard(
                    p, health, nowMs(),
                    expanded = openPostId == id,
                    comments = commentsByPost[id].orEmpty(),
                    commentsLoading = commentsLoading && openPostId == id,
                    commentsError = if (openPostId == id) commentsError else "",
                    commentVotes = commentVotes,
                    myUid = services.auth.user?.uid,
                    onToggleComments = { toggleComments(id) },
                    onRetryComments = { loadComments(id) },
                    onSubmitComment = { parentId, body -> submitComment(id, parentId, body) },
                    onVoteComment = { commentId, v -> voteComment(id, commentId, v) },
                    onDeleteComment = { commentId ->
                        val c = commentsByPost[id].orEmpty().firstOrNull { it.s("id") == commentId }
                        openDelete(DeleteTarget(postId = id, commentId = commentId, targetType = "comment", preview = c?.s("body").orEmpty()))
                    },
                    onOpenProfile = { openProfile(p.s("uid")) },
                    bookmarked = id in bookmarks, onToggleBookmark = { toggleBookmark(id) },
                    canEdit = services.auth.user?.uid != null && p.s("uid") == services.auth.user?.uid && PostEdit.allowed(p["createdAtMs"], proNow, nowMs()),
                    canDelete = services.auth.user?.uid != null && p.s("uid") == services.auth.user?.uid,
                    editing = editingId == id, editTitle = editTitle, editBody = editBody, editBusy = editBusy, editError = editError,
                    onStartEdit = { startEdit(p) }, onEditTitle = { editTitle = it }, onEditBody = { editBody = it },
                    onSaveEdit = { saveEdit() }, onCancelEdit = { editingId = null; editError = "" },
                    onDeletePost = { openDelete(DeleteTarget(postId = id, targetType = "post", preview = p.s("title").ifEmpty { p.s("body") })) },
                    onReportPost = { openReport(ReportTarget(postId = id, targetUid = p.s("uid").takeIf { it.isNotEmpty() })) },
                    onReportComment = { commentId ->
                        val uid = commentsByPost[id].orEmpty().firstOrNull { it.s("id") == commentId }?.s("uid")?.takeIf { it.isNotEmpty() }
                        openReport(ReportTarget(postId = id, commentId = commentId, targetUid = uid))
                    }
                )
            }
            if (savedMode) { if (savedMore && !savedLoading) RfButton("تحميل المزيد", { savedAfterId = savedPosts.lastOrNull()?.s("id") }) }
            else if (more && !loading) RfButton("تحميل المزيد", { afterId = posts.lastOrNull()?.s("id"); reload++ })
        }
    }
        if (deleteTarget != null) {
            val prompt = DeletePrompt.build(deleteTarget!!.targetType, deleteTarget!!.preview)
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { if (!deleting) deleteTarget = null }, contentAlignment = Alignment.Center) {
                Box(Modifier.padding(24.dp)) {
                    ConfirmSheet(prompt, deleting, deleteError, onConfirm = { confirmDelete() }, onCancel = { if (!deleting) deleteTarget = null })
                }
            }
        }
        if (reportTarget != null) {
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { if (!reportSending) reportTarget = null }, contentAlignment = Alignment.Center) {
                Box(Modifier.padding(24.dp)) {
                    ReportSheet(
                        reason = reportReason, sending = reportSending, error = reportError,
                        canBlock = reportTarget?.targetUid != null,
                        onReason = { reportReason = it }, onSend = { sendReport() },
                        onBlock = { blockUser(reportTarget?.targetUid) }, onCancel = { if (!reportSending) reportTarget = null }
                    )
                }
            }
        }
        if (profileUid != null) {
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { profileUid = null; profile = null }, contentAlignment = Alignment.Center) {
                Box(Modifier.padding(24.dp)) { ProfileSheet(profile, health) { profileUid = null; profile = null } }
            }
        }
    }
}

@Composable private fun PostCard(
    p: JMap, health: Boolean, now: Double,
    expanded: Boolean, comments: List<JMap>, commentsLoading: Boolean, commentsError: String,
    commentVotes: Map<String, Int>, myUid: String?,
    onToggleComments: () -> Unit, onRetryComments: () -> Unit,
    onSubmitComment: (String?, String) -> Unit, onVoteComment: (String, Int) -> Unit,
    onDeleteComment: (String) -> Unit, onReportComment: (String) -> Unit, onOpenProfile: () -> Unit,
    onReportPost: () -> Unit,
    canEdit: Boolean, canDelete: Boolean,
    editing: Boolean, editTitle: String, editBody: String, editBusy: Boolean, editError: String,
    onStartEdit: () -> Unit, onEditTitle: (String) -> Unit, onEditBody: (String) -> Unit,
    onSaveEdit: () -> Unit, onCancelEdit: () -> Unit, onDeletePost: () -> Unit,
    bookmarked: Boolean, onToggleBookmark: () -> Unit
) {
    val pal = LocalRafeeq.current; val dark = LocalIsDark.current
    val tier = CommunityProfile.tierForPoints(p["authorPoints"] ?: 0.0)
    val official = p["isOfficialRafeeq"] == true
    val tag = CommunityData.POST_TAGS.firstOrNull { it.id == (p.s("tag").ifEmpty { "question" }) } ?: CommunityData.POST_TAGS[0]
    val border = if (p["pinned"] == true) pal.brass else if (dark) pal.nightLine else pal.line
    RfCard(Modifier.border(1.dp, border, RoundedCornerShape(24.dp))) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onOpenProfile), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AvatarView(p.s("authorAvatar"), p.s("authorFrame"), official, p["authorIsPro"] == true, "sm")
            Column(Modifier.weight(1f)) {
                Text(p.s("authorName"), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (dark) Color.White else pal.nile)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (p.s("authorUsername").isNotEmpty()) Text("@${p.s("authorUsername")}", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    if (!official) { RankInsignia(tier.id, 18.dp); Text("${tier.label} · ${CommunityProfile.formatPoints(p["authorPoints"] ?: 0.0)} نقطة", Modifier.weight(1f, fill = false), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pal.brand, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                    if (p["pinned"] == true) Text("مثبت", fontSize = 12.sp, color = Color(0xFF92400E))
                    if (p["locked"] == true) Text("مغلق", fontSize = 12.sp, color = Color(0xFF334155))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    p["createdAtMs"]?.let { Text(communityRelTime(Js.number(it), now), fontSize = 12.sp, color = Color(0xFF475569)) }
                    p["editedAtMs"]?.let { Text("اتعدّل " + communityRelTime(Js.number(it), now), fontSize = 12.sp, color = Color(0xFF475569)) }
                }
            }
        }
        Text("#${tag.label}", Modifier.clip(RoundedCornerShape(6.dp)).background(pal.brand.copy(alpha = 0.12f)).padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pal.brand)
        if (editing) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(editTitle, onEditTitle, Modifier.fillMaxWidth(), singleLine = true, enabled = !editBusy,
                    placeholder = { Text("العنوان (اختياري)", fontSize = 12.sp) }, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp))
                OutlinedTextField(editBody, onEditBody, Modifier.fillMaxWidth(), enabled = !editBusy, minLines = 3,
                    placeholder = { Text("اكتب المشاركة", fontSize = 12.sp) }, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp))
                if (editError.isNotEmpty()) Text(editError, fontSize = 12.sp, color = Color(0xFFB91C1C))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("حفظ", Modifier.clip(RoundedCornerShape(12.dp)).background(pal.brand).clickable(enabled = !editBusy, onClick = onSaveEdit).padding(horizontal = 12.dp, vertical = 6.dp),
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("إلغاء", Modifier.clip(RoundedCornerShape(12.dp)).background(if (dark) pal.night else pal.paper).clickable(enabled = !editBusy, onClick = onCancelEdit).padding(horizontal = 12.dp, vertical = 6.dp),
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dark) Color.White else pal.nile)
                }
            }
        } else {
            if (p.s("title").isNotEmpty()) Text(p.s("title"), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (dark) Color.White else pal.nile)
            val parts = Usernames.mentions(p.s("body")).parts
            Text(buildAnnotatedString { parts.forEach { part -> if (part.handle != null) withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = pal.brand, background = pal.brand.copy(alpha = 0.15f))) { append(part.text) } else append(part.text) } },
                fontSize = 12.sp, lineHeight = 24.sp, color = if (dark) Color(0xFFCBD5E1) else Color(0xFF475569))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("👍 ${p.n("likesCount").toInt()}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
            Row(Modifier.clickable(onClick = onToggleComments), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("💬 ${p.n("commentsCount").toInt()}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                Text(if (expanded) "إخفاء التعليقات" else "التعليقات", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pal.brand)
            }
            Spacer(Modifier.weight(1f))
            Text(if (bookmarked) "🔖 محفوظة" else "🔖 احفظ", Modifier.clickable(onClick = onToggleBookmark).padding(horizontal = 4.dp, vertical = 2.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (bookmarked) pal.brand else Color(0xFF94A3B8))
            if (canEdit) Text("تعديل", Modifier.clickable(onClick = onStartEdit).padding(horizontal = 4.dp, vertical = 2.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pal.brand)
            if (canDelete) Text("حذف", Modifier.clickable(onClick = onDeletePost).padding(horizontal = 4.dp, vertical = 2.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFBE123C))
            Text("إبلاغ", Modifier.clickable(onClick = onReportPost).padding(horizontal = 4.dp, vertical = 2.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
        }
        if (expanded) {
            if (commentsLoading) LoadingState()
            else if (commentsError.isNotEmpty()) ErrorState(commentsError, onRetry = onRetryComments)
            else if (comments.isEmpty()) MutedText("لسه مفيش تعليقات على المشاركة دي. ابدأ إنت.")
            else CommentThread(
                post = p, comments = comments, myVotes = commentVotes, isAdmin = false, myUid = myUid,
                onVote = { commentId, v -> onVoteComment(commentId, v) },
                onSubmit = { parentId, body -> onSubmitComment(parentId, body) },
                onDelete = { commentId -> onDeleteComment(commentId) },
                onReport = { commentId -> onReportComment(commentId) },
                onBest = {}
            )
        }
    }
}


/** Single-line pill chip (kit RfChip wraps in tight rows). */
@Composable private fun CChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Surface(onClick = onClick, shape = RoundedCornerShape(50), color = if (selected) p.brand else (if (dark) p.night2 else Color.White),
        border = BorderStroke(1.dp, if (selected) p.brand else if (dark) p.nightLine else p.line)) {
        Text(text, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
            color = if (selected || dark) Color.White else p.nile)
    }
}
