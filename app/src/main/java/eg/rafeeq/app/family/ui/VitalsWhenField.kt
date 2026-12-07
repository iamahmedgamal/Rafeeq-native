@file:OptIn(ExperimentalMaterial3Api::class)

package eg.rafeeq.app.family.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The reading's date and time, the way VitalsLog.jsx offers it: a real picker, not a typed string. Nothing is
 * parsed, so nothing can silently fall back to now; the caller decides whether the picked instant is allowed.
 */
@Composable
fun VitalsWhenField(
    pickedMs: Long?,
    onChange: (Long?) -> Unit,
    enabled: Boolean,
    error: Boolean
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val zone = ZoneId.systemDefault()
    val fmt = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.forLanguageTag("ar-EG")) }
    var dateOpen by remember { mutableStateOf(false) }
    var timeOpen by remember { mutableStateOf(false) }
    val shown = Instant.ofEpochMilli(pickedMs ?: System.currentTimeMillis()).atZone(zone)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // A plain label above the field: the floating label drew the outline stroke through its own letters.
        Text(
            "التاريخ والوقت",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (dark) Color(0xFF94A3B8) else Color(0xFF475569)
        )
        OutlinedTextField(
            // Isolated: RTL would otherwise put the time before the date around the space.
            ltr(shown.format(fmt)),
            {},
            readOnly = true,
            singleLine = true,
            enabled = enabled,
            isError = error,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PickerLink("التاريخ", dark, p.brand, p.brandLight) { dateOpen = true }
            PickerLink("الوقت", dark, p.brand, p.brandLight) { timeOpen = true }
            PickerLink("الآن", dark, p.nile, Color(0xFFCBD5E1)) { onChange(null) }
        }
    }

    if (dateOpen) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = shown.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { dateOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = state.selectedDateMillis
                    if (picked != null) {
                        val day = Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate()
                        val at = shown.toLocalTime().atDate(day).atZone(zone).toInstant().toEpochMilli()
                        onChange(at)
                    }
                    dateOpen = false
                }) { Text("تم") }
            },
            dismissButton = { TextButton(onClick = { dateOpen = false }) { Text("إلغاء") } }
        ) { DatePicker(state = state) }
    }

    if (timeOpen) {
        val state = rememberTimePickerState(initialHour = shown.hour, initialMinute = shown.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { timeOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    val at = shown.toLocalDate().atTime(state.hour, state.minute).atZone(zone).toInstant().toEpochMilli()
                    onChange(at)
                    timeOpen = false
                }) { Text("تم") }
            },
            dismissButton = { TextButton(onClick = { timeOpen = false }) { Text("إلغاء") } },
            text = { TimePicker(state = state) }
        )
    }
}

/** A small text action, the shape the legacy uses for its inline field actions. */
@Composable
private fun PickerLink(text: String, dark: Boolean, lightColor: Color, darkColor: Color, onClick: () -> Unit) {
    Text(
        text,
        Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = if (dark) darkColor else lightColor
    )
}
