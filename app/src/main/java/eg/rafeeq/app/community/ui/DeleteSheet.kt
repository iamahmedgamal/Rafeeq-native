package eg.rafeeq.app.community.ui

import eg.rafeeq.app.ui.theme.RafeeqType
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.community.DeletePrompt
import eg.rafeeq.app.i18n.CommunityChrome
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/** What is being deleted: a whole post, or one comment inside a post. */
data class DeleteTarget(val postId: String, val commentId: String? = null, val targetType: String = "post", val preview: String = "")

/**
 * Delete confirmation, the native stand-in for the legacy ConfirmModal + communityDeletePrompt:
 * same prompt text from [DeletePrompt.build], the same «جاري الحذف…» state on the confirm control,
 * and the delete error line kept under the prompt. Content only: the host draws the scrim.
 */
@Composable fun ConfirmSheet(prompt: DeletePrompt.Prompt, busy: Boolean, error: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val pal = LocalRafeeq.current; val dark = LocalIsDark.current
    val ink = if (dark) Color.White else pal.nile
    RfCard(Modifier.fillMaxWidth()) {
        Text(prompt.title, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, softWrap = false)
        Spacer(Modifier.height(8.dp))
        Text(prompt.message, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = if (dark) Color(0xFFC4D6D2) else Color(0xFF40565B))
        if (error.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Text(error, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = Color(0xFFB91C1C)) }
        Spacer(Modifier.height(12.dp))
        Text(if (busy) CommunityChrome.tr("جاري الحذف…") else prompt.confirmText,
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (busy) Color(0xFFF87171) else Color(0xFFDC2626))
                .clickable(enabled = !busy, onClick = onConfirm).padding(vertical = 10.dp),
            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        Spacer(Modifier.height(8.dp))
        Text(CommunityChrome.tr("إلغاء"),
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (dark) pal.night else pal.paper)
                .clickable(enabled = !busy, onClick = onCancel).padding(vertical = 10.dp),
            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, textAlign = TextAlign.Center)
    }
}
