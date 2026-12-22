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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** Port of components/ui/ConfirmModal.jsx. The panel is separate so screenshot tests can render it (Paparazzi does not draw dialogs). */
@Composable
fun ConfirmPanel(title: String, message: String, onConfirm: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier,
    confirmText: String = UiKitChrome.tr("تأكيد"), cancelText: String = UiKitChrome.tr("إلغاء"), danger: Boolean = false, error: String = "",
    /** A question that belongs to this confirm and has to be answered before it, such as what happens to a
     *  folder in the person's own Drive. Rendered between the message and the buttons. */
    extra: (@Composable () -> Unit)? = null,
    /** The action is running. The confirm button says so, both buttons stop taking taps, and the panel cannot be
     *  dismissed by a second tap on the same button (22 Dec: the confirm had no running state, so a slow delete could
     *  be pressed twice and a slow save looked like a dead button). */
    busy: Boolean = false,
    /** The action cannot run yet - a required answer is missing. The confirm greys out and says why through [error]. */
    confirmEnabled: Boolean = true) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Surface(modifier.widthIn(max = 384.dp).fillMaxWidth(), shape = RoundedCornerShape(RafeeqRadius.sheet), color = eg.rafeeq.app.ui.theme.rafeeqCard(), shadowElevation = 1.dp) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(title, fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile)
            Text(message, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = if (dark) p.subtle else p.muted)
            extra?.invoke()
            if (error.isNotEmpty()) Text(error, Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control)).background(if (dark) Color(0x66881337) else p.failureWash).padding(8.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.failureDeep)
            val confirmFill = when { busy -> (if (danger) p.dangerFill else p.brand).copy(alpha = .6f); !confirmEnabled -> (if (danger) p.dangerFill else p.brand).copy(alpha = .38f); danger -> p.dangerFill; else -> p.brand }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(RafeeqRadius.row)).background(confirmFill).heightIn(min = 48.dp)
                    .semantics { role = Role.Button; if (busy) stateDescription = UiKitChrome.tr("جاري التنفيذ…") }
                    .clickable(enabled = !busy && confirmEnabled, onClick = onConfirm).padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (busy) androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White,
                        )
                        Text(if (busy) UiKitChrome.tr("جاري التنفيذ…") else confirmText, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(RafeeqRadius.row)).background(if (dark) p.night else p.surfaceMuted).heightIn(min = 48.dp).semantics { role = Role.Button }.clickable(enabled = !busy, onClick = onCancel).padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) { Text(cancelText, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) p.hairlineSoft else p.inkMuted) }
            }
        }
    }
}

@Composable
fun ConfirmModal(open: Boolean, title: String = UiKitChrome.tr("تأكيد الإجراء"), message: String, onConfirm: () -> Unit, onCancel: () -> Unit,
    confirmText: String = UiKitChrome.tr("تأكيد"), cancelText: String = "إلغاء", danger: Boolean = false, error: String = "",
    extra: (@Composable () -> Unit)? = null, busy: Boolean = false, confirmEnabled: Boolean = true) {
    if (!open) return
    // A dialog that closes on an outside tap while the action is running would leave the person unsure whether it
    // happened, so the dismiss is refused while busy.
    Dialog(onDismissRequest = { if (!busy) onCancel() }) { ConfirmPanel(title, message, onConfirm, onCancel, confirmText = confirmText, cancelText = cancelText, danger = danger, error = error, extra = extra, busy = busy, confirmEnabled = confirmEnabled) }
}

/**
 * The app's own dialog for a picker (main, 22 Dec).
 *
 * The two time pickers were Material AlertDialogs, so they wore Material's shape, colours and text buttons while every
 * other dialog in the app wore the app's. Same panel as [ConfirmPanel]: the picker is the content, the panel's buttons
 * are the actions. A picker is not a confirmation, which is why it is not a [ConfirmModal].
 */
@Composable
fun RfPickerDialog(
    open: Boolean,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    if (!open) return
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(Modifier.widthIn(max = 384.dp).fillMaxWidth(), shape = RoundedCornerShape(RafeeqRadius.sheet),
            color = eg.rafeeq.app.ui.theme.rafeeqCard(), shadowElevation = 1.dp) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(title, fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile)
                content()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
            }
        }
    }
}
