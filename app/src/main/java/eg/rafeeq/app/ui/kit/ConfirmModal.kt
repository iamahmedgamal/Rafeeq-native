package eg.rafeeq.app.ui.kit

import eg.rafeeq.app.ui.theme.RafeeqType

import eg.rafeeq.app.i18n.UiKitChrome
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/** Port of components/ui/ConfirmModal.jsx. The panel is separate so screenshot tests can render it (Paparazzi does not draw dialogs). */
@Composable
fun ConfirmPanel(title: String, message: String, onConfirm: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier,
    confirmText: String = UiKitChrome.tr("تأكيد"), cancelText: String = "إلغاء", danger: Boolean = false, error: String = "",
    /** A question that belongs to this confirm and has to be answered before it, such as what happens to a
     *  folder in the person's own Drive. Rendered between the message and the buttons. */
    extra: (@Composable () -> Unit)? = null) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Surface(modifier.widthIn(max = 384.dp).fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = eg.rafeeq.app.ui.theme.rafeeqCard(), shadowElevation = 12.dp) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile)
            Text(message, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = if (dark) Color(0xFFC4D6D2) else Color(0xFF40565B))
            extra?.invoke()
            if (error.isNotEmpty()) Text(error, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (dark) Color(0x66881337) else Color(0xFFFFF1F2)).padding(8.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = if (dark) Color(0xFFFFE4E6) else Color(0xFF881337))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (danger) Color(0xFFE11D48) else p.brand).heightIn(min = 48.dp).semantics { role = Role.Button }.clickable(onClick = onConfirm).padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) { Text(confirmText, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = Color.White) }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (dark) p.night else Color(0xFFEFF4F2)).heightIn(min = 48.dp).semantics { role = Role.Button }.clickable(onClick = onCancel).padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) { Text(cancelText, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) Color(0xFFDFE9E6) else Color(0xFF2E434A)) }
            }
        }
    }
}

@Composable
fun ConfirmModal(open: Boolean, title: String = UiKitChrome.tr("تأكيد الإجراء"), message: String, onConfirm: () -> Unit, onCancel: () -> Unit,
    confirmText: String = UiKitChrome.tr("تأكيد"), cancelText: String = "إلغاء", danger: Boolean = false, error: String = "",
    extra: (@Composable () -> Unit)? = null) {
    if (!open) return
    Dialog(onDismissRequest = onCancel) { ConfirmPanel(title, message, onConfirm, onCancel, confirmText = confirmText, cancelText = cancelText, danger = danger, error = error, extra = extra) }
}
