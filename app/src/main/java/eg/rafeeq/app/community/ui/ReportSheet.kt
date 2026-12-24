package eg.rafeeq.app.community.ui

import eg.rafeeq.app.ui.theme.RafeeqType
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.i18n.CommunityChrome
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** Legacy REPORT_REASONS (Community.jsx 34-39). Keys go to the report action, labels are what the user picks. */
val REPORT_REASONS: List<Pair<String, String>> = listOf(
    "spam" to "إعلان أو سبام",
    "abuse" to "ألفاظ غير لائقة أو إساءة",
    "misleading" to "معلومة مضللة أو غير صحيحة",
    "personal_info" to "نشر أرقام هواتف أو بيانات شخصية"
)

/** What is being reported: a post, or one comment inside a post. */
data class ReportTarget(val postId: String, val commentId: String? = null, val targetUid: String? = null)

/**
 * Report sheet, port of the legacy modal (Community.jsx 1146-1160): the four reasons, the error line,
 * the send button, and block/cancel. There is no free-text note in the legacy sheet, so there is none here.
 * Content only: the host draws the scrim.
 */
@Composable fun ReportSheet(reason: String, sending: Boolean, error: String, canBlock: Boolean,
                            onReason: (String) -> Unit, onSend: () -> Unit, onBlock: () -> Unit, onCancel: () -> Unit,
                            note: String = "", onNote: ((String) -> Unit)? = null) {
    val pal = LocalRafeeq.current; val dark = LocalIsDark.current
    val ink = if (dark) Color.White else pal.nile
    RfCard(Modifier.fillMaxWidth()) {
        Text(CommunityChrome.tr("إبلاغ عن مخالفة"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, softWrap = false)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            REPORT_REASONS.forEach { (key, label) ->
                val on = reason == key
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control))
                    .background(if (on) pal.brand.copy(alpha = 0.10f) else (if (dark) pal.night else pal.paper))
                    .border(1.dp, if (on) pal.brand else (if (dark) pal.nightLine else pal.line), RoundedCornerShape(RafeeqRadius.control))
                    .clickable(enabled = !sending) { onReason(key) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(CommunityChrome.tr(label), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = if (on) pal.brandText else ink)
                }
            }
        }
        if (onNote != null) {
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 300) onNote(it) },
                enabled = !sending,
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(RafeeqRadius.control),
                colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
                placeholder = { Text(CommunityChrome.tr("تفاصيل إضافية (اختياري)..."), fontSize = RafeeqType.caption) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (error.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Text(error, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = pal.failure) }
        Spacer(Modifier.height(12.dp))
        Text(CommunityChrome.tr(if (sending) "جارٍ الإرسال…" else "إرسال البلاغ"),
            Modifier.fillMaxWidth().heightIn(min = eg.rafeeq.app.ui.fusion.FusionTokens.actionHeight).clip(RoundedCornerShape(RafeeqRadius.control)).background(if (sending) pal.dangerFill.copy(alpha = .6f) else pal.dangerFill)
                .clickable(enabled = !sending, onClick = onSend).padding(vertical = 10.dp).wrapContentHeight(Alignment.CenterVertically),
            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, softWrap = false)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canBlock) Text(CommunityChrome.tr("حظر المستخدم"),
                Modifier.weight(1f).clip(RoundedCornerShape(RafeeqRadius.control)).border(1.dp, pal.danger, RoundedCornerShape(RafeeqRadius.control))
                    .clickable(enabled = !sending, onClick = onBlock).padding(vertical = 10.dp),
                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.danger, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text(CommunityChrome.tr("إلغاء"),
                Modifier.weight(1f).clip(RoundedCornerShape(RafeeqRadius.control)).background(if (dark) pal.night else pal.paper)
                    .clickable(enabled = !sending, onClick = onCancel).padding(vertical = 10.dp),
                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
