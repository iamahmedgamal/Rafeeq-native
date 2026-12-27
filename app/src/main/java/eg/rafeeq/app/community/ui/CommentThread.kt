package eg.rafeeq.app.community.ui

import eg.rafeeq.app.ui.theme.RafeeqType

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.RfTextAction
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.community.*
import eg.rafeeq.app.i18n.CommunityChrome
import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.ui.theme.RafeeqRadius

private fun JMap.s(k: String) = if (this[k] == null) "" else Js.str(this[k])
private fun JMap.n(k: String) = Js.number(this[k]).let { if (it.isNaN()) 0 else it.toInt() }

/**
 * Comment list of a post (Community.jsx expanded-post section). Votes and replies call back to the host.
 *
 * A reply draft is cleared only when the host reports the send succeeded
 * ([ReplyDraft]): the field used to empty on tap, so a failed send ate the
 * reply. Deleted/hidden comments are filtered here as well as in the
 * repository, so no caller can render them. [highlightCommentId] is the
 * notification deep-link target: it scrolls into view and is ringed.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun CommentThread(
    post: JMap, comments: List<JMap>, myVotes: Map<String, Int>, isAdmin: Boolean, myUid: String?,
    pendingVotes: Set<String> = emptySet(),
    highlightCommentId: String? = null,
    nowMs: Double = System.currentTimeMillis().toDouble(),
    onOpenProfile: (uid: String) -> Unit = {},
    onVote: (commentId: String, v: Int) -> Unit,
    onSubmit: (parentId: String?, replyToUsername: String?, body: String, onResult: (Boolean) -> Unit) -> Unit,
    onDelete: (commentId: String) -> Unit, onReport: (commentId: String) -> Unit, onBest: (commentId: String) -> Unit,
    onHide: ((JMap) -> Unit)? = null,
) {
    val visible = CommunityDoc.visibleComments(comments)
    val th = Comments.threadedRows(visible)
    val locked = post["locked"] == true
    val isOwner = CommunityDoc.isMine(post, myUid)
    var replyParentId by remember { mutableStateOf<String?>(null) }
    var replyTo by remember { mutableStateOf<JMap?>(null) }
    var draft by remember { mutableStateOf("") }
    var replySending by remember { mutableStateOf(false) }
    var top by remember { mutableStateOf("") }
    var topSending by remember { mutableStateOf(false) }
    fun handleOf(target: JMap?): String? = target?.s("authorUsername")?.takeIf { Usernames.isStored(it) }
    fun startReply(rootId: String, target: JMap) {
        if (replySending || replyTo?.s("id") == target.s("id")) return
        // Switching a target must not silently discard text already typed. Cancel is explicit.
        val oldPrefix = handleOf(replyTo)?.let { "@$it" }.orEmpty()
        if (draft.trim().isNotEmpty() && draft.trim() != oldPrefix) return
        replyParentId = rootId
        replyTo = target
        draft = handleOf(target)?.let { "@$it " }.orEmpty()
    }
    val highlightRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(highlightCommentId, visible) {
        if (highlightCommentId != null && visible.any { it.s("id") == highlightCommentId }) {
            runCatching { highlightRequester.bringIntoView() }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The empty line moved here (21 Dec): the thread is now always drawn so its compose field exists,
        // and this is the one place that says the post has no comments yet.
        if (th.roots.isEmpty()) {
            eg.rafeeq.app.ui.kit.MutedText(
                eg.rafeeq.app.i18n.CommunityChrome.tr("لسه مفيش تعليقات على المشاركة دي. ابدأ إنت."),
            )
        }
        th.roots.forEach { c ->
            // Firestore writes bestAnswerId; acceptedCommentId is the older map key.
            val id = c.s("id"); val best = id.isNotEmpty() && (post.s("bestAnswerId") == id || post.s("acceptedCommentId") == id)
            val highlighted = id == highlightCommentId
            Comment(
                c, (c["myVote"] as? Number)?.toInt() ?: myVotes["comment_$id"] ?: 0,
                best = best, highlighted = highlighted, nowMs = nowMs,
                voteEnabled = id !in pendingVotes && !CommunityDoc.isMine(c, myUid),
                profileEnabled = CommunityDoc.publicProfileUid(c) != null,
                modifier = if (highlighted) Modifier.bringIntoViewRequester(highlightRequester) else Modifier,
                onOpenProfile = { CommunityDoc.publicProfileUid(c)?.let(onOpenProfile) },
                onVote = { onVote(id, it) }
            )
            // FlowRow: the long best-answer label wraps instead of crushing رد/حذف/إبلاغ.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!locked) RfTextAction(CommunityChrome.tr("رد"), { startReply(id, c) }, enabled = !replySending)
                if (isOwner || isAdmin) RfTextAction(CommunityChrome.tr(if (best) "إزالة اختيار أفضل إجابة" else "اختيار أفضل إجابة"), { onBest(id) })
                if (CommunityDoc.isMine(c, myUid) || isAdmin) RfTextAction(CommunityChrome.tr("حذف"), { onDelete(id) })
                if (onHide != null && ModerationTarget.fromRow(c)?.otherThan(myUid) == true) RfTextAction(CommunityChrome.tr("إخفاء المحتوى"), { onHide(c) })
                RfTextAction(CommunityChrome.tr("إبلاغ"), { onReport(id) })
            }
            th.replies[id].orEmpty().forEach { rc ->
                val rcId = rc.s("id")
                val rcHighlighted = rcId == highlightCommentId
                val rcBest = rcId.isNotEmpty() && (post.s("bestAnswerId") == rcId || post.s("acceptedCommentId") == rcId)
                Column(Modifier.padding(start = 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Comment(
                        rc, (rc["myVote"] as? Number)?.toInt() ?: myVotes["comment_$rcId"] ?: 0,
                        best = rcBest, highlighted = rcHighlighted, nowMs = nowMs,
                        voteEnabled = rcId !in pendingVotes && !CommunityDoc.isMine(rc, myUid),
                        profileEnabled = CommunityDoc.publicProfileUid(rc) != null,
                        modifier = if (rcHighlighted) Modifier.bringIntoViewRequester(highlightRequester) else Modifier,
                        onOpenProfile = { CommunityDoc.publicProfileUid(rc)?.let(onOpenProfile) },
                        onVote = { onVote(rcId, it) }
                    )
                    // Full reply-to-reply, delete, and report actions on nested replies (Facebook/Reddit parity).
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!locked) RfTextAction(CommunityChrome.tr("رد"), { startReply(id, rc) }, enabled = !replySending)
                        if (isOwner || isAdmin) RfTextAction(CommunityChrome.tr(if (rcBest) "إزالة اختيار أفضل إجابة" else "اختيار أفضل إجابة"), { onBest(rcId) })
                        if (CommunityDoc.isMine(rc, myUid) || isAdmin) RfTextAction(CommunityChrome.tr("حذف"), { onDelete(rcId) })
                        if (onHide != null && ModerationTarget.fromRow(rc)?.otherThan(myUid) == true) RfTextAction(CommunityChrome.tr("إخفاء المحتوى"), { onHide(rc) })
                        RfTextAction(CommunityChrome.tr("إبلاغ"), { onReport(rcId) })
                    }
                }
            }
            if (replyParentId == id) Column(Modifier.fillMaxWidth().padding(start = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val target = replyTo
                val targetHandle = handleOf(target)
                val targetLabel = targetHandle ?: target?.s("authorName").orEmpty()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(CommunityChrome.tr("رد على {username}...", mapOf("username" to targetLabel)), fontSize = RafeeqType.caption, modifier = Modifier.weight(1f))
                    RfTextAction(CommunityChrome.tr("إلغاء"), { replyParentId = null; replyTo = null; draft = "" }, enabled = !replySending)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    draft, { draft = it }, Modifier.weight(1f), enabled = !replySending,
                    shape = RoundedCornerShape(RafeeqRadius.control),
                    colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
                    placeholder = { Text(CommunityChrome.tr("رد على {username}...", mapOf("username" to targetLabel)), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                RfButton(
                    CommunityChrome.tr("رد"),
                    {
                        replySending = true
                        // The actual clicked comment is the parent on the server, not just its visual root.
                        onSubmit(target?.s("id")?.takeIf { it.isNotEmpty() } ?: id, targetHandle, draft) { success ->
                            replySending = false
                            draft = ReplyDraft.afterSubmit(draft, success)
                            if (success) { replyParentId = null; replyTo = null }
                        }
                    },
                    enabled = ReplyDraft.canSend(draft, replySending, targetHandle?.let { "@$it" })
                )
                }
                if (draft.isNotBlank()) ReplyDraft.validationError(draft)?.let {
                    Text(it, fontSize = RafeeqType.caption, color = LocalRafeeq.current.failure)
                }
            }
        }
        if (locked) Text(CommunityChrome.tr("التعليقات مقفولة على المشاركة دي."), fontSize = RafeeqType.caption)
        else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    top, { top = it }, Modifier.weight(1f), enabled = !topSending,
                    shape = RoundedCornerShape(RafeeqRadius.control),
                    colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
                    placeholder = { Text(CommunityChrome.tr("اكتب تعليقك أو منشن @username..."), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                RfButton(
                    CommunityChrome.tr("إرسال"),
                    {
                        topSending = true
                        onSubmit(null, null, top) { success ->
                            topSending = false
                            top = ReplyDraft.afterSubmit(top, success)
                        }
                    },
                    enabled = ReplyDraft.canSend(top, topSending)
                )
            }
            if (top.isNotBlank()) ReplyDraft.validationError(top)?.let {
                Text(it, fontSize = RafeeqType.caption, color = LocalRafeeq.current.failure)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable private fun Comment(
    c: JMap, vote: Int, best: Boolean = false, highlighted: Boolean = false,
    nowMs: Double = System.currentTimeMillis().toDouble(),
    modifier: Modifier = Modifier,
    voteEnabled: Boolean = true,
    profileEnabled: Boolean = true,
    onOpenProfile: () -> Unit = {},
    onVote: (Int) -> Unit
) {
    val pal = LocalRafeeq.current; val dark = LocalIsDark.current
    val frame = if (highlighted) {
        modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control)).background(pal.goldSurface)
            .border(1.dp, pal.brass, RoundedCornerShape(RafeeqRadius.control)).padding(8.dp)
    } else {
        modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control))
            .background(if (dark) pal.night.copy(alpha = 0.55f) else pal.paper.copy(alpha = 0.7f))
            .padding(8.dp)
    }
    Column(frame, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().clickable(enabled = profileEnabled, onClick = onOpenProfile), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AvatarView(c.s("authorAvatar"), c.s("authorFrame"), IdentityBadge.author(c) == IdentityBadge.OFFICIAL, c["authorIsPro"] == true, "sm")
            Column(Modifier.weight(1f)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(c.s("authorName"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) pal.paper else pal.nile, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    if (c.s("authorUsername").isNotEmpty() && "@" !in c.s("authorUsername")) Text("@${c.s("authorUsername")}", fontSize = RafeeqType.caption, color = pal.mutedText, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    IdentityBadgeView(IdentityBadge.author(c))
                    val customTag = (c["authorCustomTag"] as? Map<*, *>)?.get("label")?.toString().orEmpty()
                    if (customTag.isNotEmpty()) Text(customTag, Modifier.clip(RoundedCornerShape(50)).background(pal.brand.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 1.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.brandText, maxLines = 1, softWrap = false)
                    if (best) Text(CommunityChrome.tr("أفضل إجابة"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.brandText, maxLines = 1, softWrap = false)
                }
                c["createdAtMs"]?.let { Text(communityRelTime(Js.number(it), nowMs), fontSize = RafeeqType.caption, color = pal.mutedText, maxLines = 1, softWrap = false) }
            }
        }
        if (Usernames.isStored(c.s("replyToUsername"))) Text(CommunityChrome.tr("↩ بتردّ على @{username}", mapOf("username" to c.s("replyToUsername"))), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = pal.brandText, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        val parts = Usernames.mentions(c.s("body")).parts
        Text(
            buildAnnotatedString {
                parts.forEach { part ->
                    if (part.handle != null) withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = pal.brandText, background = pal.brand.copy(alpha = 0.15f))) { append(part.text) }
                    else append(part.text)
                }
            },
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Named votes, not emoji: there is no thumbs drawable in the lucide set
            // the app ships, and the selected fill/border already says which
            // vote is mine (the ✓ glyph said it a second time).
            RfChip("${CommunityChrome.tr("إعجاب")} ${c.n("likesCount")}", selected = vote == 1, enabled = voteEnabled) { onVote(1) }
            RfChip("${CommunityChrome.tr("عدم إعجاب")} ${c.n("dislikesCount")}", selected = vote == -1, enabled = voteEnabled) { onVote(-1) }
        }
    }
}
