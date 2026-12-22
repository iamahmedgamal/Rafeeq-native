package eg.rafeeq.app.community.ui

import eg.rafeeq.app.ui.theme.RafeeqType

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.RfTextAction
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.goldSurface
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
    highlightCommentId: String? = null,
    onVote: (commentId: String, v: Int) -> Unit,
    onSubmit: (parentId: String?, body: String, onResult: (Boolean) -> Unit) -> Unit,
    onDelete: (commentId: String) -> Unit, onReport: (commentId: String) -> Unit, onBest: (commentId: String) -> Unit
) {
    val visible = CommunityDoc.visibleComments(comments)
    val th = Comments.threads(visible)
    val locked = post["locked"] == true
    val isOwner = CommunityDoc.isMine(post, myUid)
    var replyTo by remember { mutableStateOf<JMap?>(null) }
    var draft by remember { mutableStateOf("") }
    var replySending by remember { mutableStateOf(false) }
    var top by remember { mutableStateOf("") }
    var topSending by remember { mutableStateOf(false) }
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
                c, myVotes["comment_$id"] ?: 0, best = best, highlighted = highlighted,
                modifier = if (highlighted) Modifier.bringIntoViewRequester(highlightRequester) else Modifier,
                onVote = { onVote(id, it) }
            )
            // FlowRow: the long best-answer label wraps instead of crushing رد/حذف/إبلاغ.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!locked) RfTextAction(CommunityChrome.tr("رد"), { replyTo = c; draft = if (c.s("authorUsername").isNotEmpty()) "@${c.s("authorUsername")} " else "" })
                if (isOwner || isAdmin) RfTextAction(CommunityChrome.tr(if (best) "إزالة اختيار أفضل إجابة" else "اختيار أفضل إجابة"), { onBest(id) })
                if (CommunityDoc.isMine(c, myUid) || isAdmin) RfTextAction(CommunityChrome.tr("حذف"), { onDelete(id) })
                RfTextAction(CommunityChrome.tr("إبلاغ"), { onReport(id) })
            }
            th.replies[id].orEmpty().forEach { rc ->
                val rcHighlighted = rc.s("id") == highlightCommentId
                Box(Modifier.padding(start = 28.dp)) {
                    Comment(
                        rc, myVotes["comment_${rc.s("id")}"] ?: 0, highlighted = rcHighlighted,
                        modifier = if (rcHighlighted) Modifier.bringIntoViewRequester(highlightRequester) else Modifier,
                        onVote = { onVote(rc.s("id"), it) }
                    )
                }
            }
            if (replyTo?.s("id") == id) Row(Modifier.fillMaxWidth().padding(start = 28.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val target = replyTo
                OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), enabled = !replySending, placeholder = { Text(CommunityChrome.tr("رد على {username}...", mapOf("username" to target?.s("authorUsername")?.ifEmpty { target.s("authorName") }.orEmpty())), maxLines = 1, overflow = TextOverflow.Ellipsis) })
                RfButton(
                    CommunityChrome.tr("رد"),
                    {
                        replySending = true
                        onSubmit(id, draft) { success ->
                            replySending = false
                            draft = ReplyDraft.afterSubmit(draft, success)
                            if (success) replyTo = null
                        }
                    },
                    enabled = ReplyDraft.canSend(draft, replySending)
                )
            }
        }
        if (locked) Text(CommunityChrome.tr("التعليقات مقفولة على المشاركة دي."), fontSize = RafeeqType.caption)
        else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(top, { top = it }, Modifier.weight(1f), enabled = !topSending, placeholder = { Text(CommunityChrome.tr("اكتب تعليقك أو منشن @username..."), maxLines = 1, overflow = TextOverflow.Ellipsis) })
                RfButton(
                    CommunityChrome.tr("رد"),
                    {
                        topSending = true
                        onSubmit(null, top) { success ->
                            topSending = false
                            top = ReplyDraft.afterSubmit(top, success)
                        }
                    },
                    enabled = ReplyDraft.canSend(top, topSending)
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable private fun Comment(c: JMap, vote: Int, best: Boolean = false, highlighted: Boolean = false, modifier: Modifier = Modifier, onVote: (Int) -> Unit) {
    val pal = LocalRafeeq.current
    val frame = if (highlighted) {
        modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control)).background(pal.goldSurface)
            .border(1.dp, pal.brass, RoundedCornerShape(RafeeqRadius.control)).padding(8.dp)
    } else modifier.fillMaxWidth()
    Column(frame, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(c.s("authorName") + if (c.s("authorUsername").isNotEmpty()) "  @${c.s("authorUsername")}" else "", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            if (best) Text(CommunityChrome.tr("أفضل إجابة"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.brandText, maxLines = 1, softWrap = false)
        }
        if (c.s("replyToUsername").isNotEmpty()) Text(CommunityChrome.tr("↩ رداً على @{username}", mapOf("username" to c.s("replyToUsername"))), fontSize = RafeeqType.caption, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        Text(c.s("body"), fontSize = RafeeqType.caption)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Named votes, not emoji: there is no thumbs drawable in the lucide set
            // the app ships, and the selected fill/border already says which
            // vote is mine (the ✓ glyph said it a second time).
            RfChip("${CommunityChrome.tr("إعجاب")} ${c.n("likesCount")}", selected = vote == 1) { onVote(1) }
            RfChip("${CommunityChrome.tr("عدم إعجاب")} ${c.n("dislikesCount")}", selected = vote == -1) { onVote(-1) }
        }
    }
}
