@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.family.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.family.MedicalCard
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.theme.LocalRafeeq

/**
 * The emergency card (EmergencyCard.jsx): the six fields, saved on the member and on the device only.
 *
 * [qr] is the code image. This build has no QR encoder, so it arrives as null and the code section is absent
 * rather than a button that draws nothing; when the build supplies a renderer, the durations picker, the code
 * and its expiry line appear. The text and the expiry rule behind them are MedicalCard, tested against legacy.
 */
@Composable
fun EmergencyTab(
    ui: FamilyUi,
    ink: Color,
    onSave: (Map<String, String>) -> Unit,
    qr: (@Composable (String) -> Unit)? = null
) {
    val p = LocalRafeeq.current
    var card by remember(ui.active.id) { mutableStateOf(ui.active.medicalCard) }
    var hours by remember { mutableStateOf(1) }
    var shown by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RfCard(Modifier.fillMaxWidth()) {
            Text("بطاقة طوارئ " + ui.active.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ink)
            // The first half of EmergencyCard.jsx's header line: the rest talks about the code, which this build
            // does not draw, so it would be describing something the screen cannot do.
            MutedText("بيانات الطوارئ بتتحفظ على موبايلك بس ومش بتتبعت لأي سيرفر.")
        }

        RfCard(Modifier.fillMaxWidth()) {
            MedicalCard.FIELDS.forEach { field ->
                OutlinedTextField(
                    card[field.id] ?: "",
                    { card = card + (field.id to it.take(field.max)) },
                    label = { Text(field.label, fontSize = 11.sp) },
                    singleLine = field.id == "bloodType" || field.id == "contactPhone",
                    modifier = Modifier.fillMaxWidth()
                )
            }
            RfButton("حفظ البيانات", { onSave(MedicalCard.normalize(card)) }, enabled = ui.editable)
        }

        if (qr != null) {
            RfCard(Modifier.fillMaxWidth()) {
                MutedText("مدة ظهور الرمز")
                androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
                    MedicalCard.DURATIONS.forEach { (value, label) -> RfChip(label, value == hours) { hours = value } }
                }
                RfButton("اعرض رمز QR", {
                    val built = MedicalCard.buildQr(ui.active.name, card, hours, System.currentTimeMillis())
                    if (built != null) {
                        onSave(MedicalCard.normalize(card))
                        shown = built.text
                    }
                }, enabled = MedicalCard.hasData(card))
                shown?.let { text ->
                    qr(text)
                    RfButton("إخفاء الآن", { shown = null })
                }
            }
        }
    }
}
