package eg.rafeeq.app.community.ui

import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.community.ReportDraft
import eg.rafeeq.app.i18n.CommunityChrome
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import kotlinx.coroutines.launch
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** Port of RateReport.jsx. onSubmitReport must throw on failure (shows the retry message). Sending happens behind the caller's interface. */
@Composable fun RateReport(rateUrl: String = "", onRateFallback: (() -> Unit)? = null, onSubmitReport: suspend (ReportDraft.Payload) -> Unit, appVersion: String = "") {
    var open by remember { mutableStateOf(false) }; var kind by remember { mutableStateOf("info") }; var text by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("idle") }
    val scope = rememberCoroutineScope(); val uri = LocalUriHandler.current; val p = LocalRafeeq.current; val dark = LocalIsDark.current
    val ink = if (dark) Color.White else p.nile
    val hasUrl = rateUrl.startsWith("https://")
    RfCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(CommunityChrome.tr(if (hasUrl) "قيّم رفيق" else "ادّينا رأيك"), p.brass.copy(alpha = 0.15f), if (dark) p.brass else p.warningInk, Modifier.weight(1f)) {
                // A device with no browser threw out of openUri and took the screen down (build review, 25 Dec);
                // the fallback the caller already provides is the answer when the link cannot be opened.
                if (hasUrl) runCatching { uri.openUri(rateUrl) }.onFailure { onRateFallback?.invoke() }
                else onRateFallback?.invoke()
            }
            Btn(CommunityChrome.tr("بلّغ عن مشكلة"), if (dark) p.night else p.surfaceMuted, if (dark) p.mint else p.nile, Modifier.weight(1f)) {
                // Reopening the form must not erase «وصلنا بلاغك» (build review, 25 Dec): the confirmation is the
                // only sign the report landed, and one more tap on the same button used to wipe it. But the form
                // has to open again afterwards too (review item 3, 25 Dec): «sent» used to keep it shut for the
                // rest of the session, so a second report was impossible. Reopening after a send starts a clean
                // form; the confirmation stays until the user asks to report again.
                open = !open
                if (open && state != "sending") { if (state == "sent") { text = ""; kind = "info" }; state = "idle" }
            }
        }
        if (open && state != "sent") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ReportDraft.KINDS.forEach { (id, label) -> val sel = kind == id
                    Text(CommunityChrome.tr(label), Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(50)).background(if (sel) (if (dark) p.brand else p.nile) else if (dark) p.night else p.surfaceMuted).clickable { kind = id }.padding(horizontal = 12.dp, vertical = 10.dp).wrapContentHeight(Alignment.CenterVertically),
                        fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (sel) Color.White else p.muted) }
            }
            OutlinedTextField(text, { if (it.length <= ReportDraft.MAX) { text = it; if (state == "short") state = "idle" } }, Modifier.fillMaxWidth(), minLines = 4,
                placeholder = { Text(CommunityChrome.tr("إيه اللي حصل؟ ماتكتبش بياناتك الشخصية."), fontSize = RafeeqType.body) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(ltr("${text.length}/${ReportDraft.MAX}"), fontSize = RafeeqType.caption, color = p.muted)
                Btn(CommunityChrome.tr(if (state == "sending") "جارٍ الإرسال…" else "إرسال"), p.brand, Color.White, Modifier, enabled = state != "sending") {
                    val r = ReportDraft.build(text, kind, appVersion)
                    if (!r.ok) state = "short" else { state = "sending"; scope.launch { state = try { onSubmitReport(r.payload!!); text = ""; "sent" } catch (e: Exception) { "failed" } } }
                }
            }
            if (state == "short") Text(CommunityChrome.tr("اكتب كلمتين على الأقل عشان نفهم المشكلة."), fontSize = RafeeqType.caption, color = p.warning)
            if (state == "failed") Text(CommunityChrome.tr("البلاغ ما اتبعتش. اتأكد من النت وجرّب تاني، وكلامك لسه موجود."), fontSize = RafeeqType.caption, color = p.danger)
        }
        if (state == "sent") Text(CommunityChrome.tr("وصلنا بلاغك، شكراً ليك."), Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control)).background(if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash.copy(alpha = 0.6f)).padding(10.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
    }
}

@Composable private fun Btn(label: String, bg: Color, fg: Color, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.row)).background(bg).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = fg)
    }
}
