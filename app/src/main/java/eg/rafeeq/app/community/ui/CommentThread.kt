package eg.rafeeq.app.community.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.community.*
import eg.rafeeq.app.transit.JMap

private fun JMap.s(k: String) = if (this[k] == null) "" else Js.str(this[k])
private fun JMap.n(k: String) = Js.number(this[k]).let { if (it.isNaN()) 0 else it.toInt() }

/** Comment list of a post (Community.jsx expanded-post section). Votes and replies call back to the host. */
@Composable fun CommentThread(
    post: JMap, comments: List<JMap>, myVotes: Map<String, Int>, isAdmin: Boolean, myUid: String?,
    onVote: (commentId: String, v: Int) -> Unit, onSubmit: (parentId: String?, body: String) -> Unit,
    onDelete: (commentId: String) -> Unit, onReport: (commentId: String) -> Unit, onBest: (commentId: String) -> Unit
) {
    val th = Comments.threads(comments)
    val locked = post["locked"] == true
    val isOwner = myUid != null && post.s("uid") == myUid
    var replyTo by remember { mutableStateOf<JMap?>(null) }
    var draft by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        th.roots.forEach { c ->
            val id = c.s("id"); val best = post.s("acceptedCommentId") == id
            Comment(c, myVotes["comment_$id"] ?: 0, onVote = { onVote(id, it) })
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!locked) TextButton({ replyTo = c; draft = if (c.s("authorUsername").isNotEmpty()) "@${c.s("authorUsername")} " else "" }) { Text("رد", fontSize = 12.sp) }
                if (isOwner || isAdmin) TextButton({ onBest(id) }) { Text(if (best) "إزالة اختيار أفضل إجابة" else "اختيار أفضل إجابة", fontSize = 12.sp) }
                if (myUid == c.s("uid") || isAdmin) TextButton({ onDelete(id) }) { Text("حذف", fontSize = 12.sp) }
                TextButton({ onReport(id) }) { Text("إبلاغ", fontSize = 12.sp) }
            }
            th.replies[id].orEmpty().forEach { rc ->
                Box(Modifier.padding(start = 28.dp)) { Comment(rc, myVotes["comment_${rc.s("id")}"] ?: 0, onVote = { onVote(rc.s("id"), it) }) }
            }
            if (replyTo?.s("id") == id) Row(Modifier.padding(start = 28.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), placeholder = { Text("رد على ${replyTo!!.s("authorUsername").ifEmpty { replyTo!!.s("authorName") }}...") })
                Button({ onSubmit(id, draft); draft = ""; replyTo = null }) { Text("رد") }
            }
        }
        if (locked) Text("تم إغلاق التعليقات على هذه المشاركة.", fontSize = 12.sp)
        else {
            var top by remember { mutableStateOf("") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(top, { top = it }, Modifier.weight(1f), placeholder = { Text("اكتب تعليقك أو منشن @username...") })
                Button({ onSubmit(null, top); top = "" }) { Text("رد") }
            }
        }
    }
}

@Composable private fun Comment(c: JMap, vote: Int, onVote: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(c.s("authorName") + if (c.s("authorUsername").isNotEmpty()) "  @${c.s("authorUsername")}" else "", fontSize = 12.sp)
        if (c.s("replyToUsername").isNotEmpty()) Text("↩ رداً على @${c.s("replyToUsername")}", fontSize = 12.sp)
        Text(c.s("body"), fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ onVote(1) }, enabled = true) { Text("👍 ${c.n("likesCount")}${if (vote == 1) " ✓" else ""}", fontSize = 12.sp) }
            FilledTonalButton({ onVote(-1) }) { Text("👎 ${c.n("dislikesCount")}${if (vote == -1) " ✓" else ""}", fontSize = 12.sp) }
        }
    }
}
