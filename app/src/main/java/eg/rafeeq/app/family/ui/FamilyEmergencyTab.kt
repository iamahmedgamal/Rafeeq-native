package eg.rafeeq.app.family.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.family.MedicalCard
import eg.rafeeq.app.family.MedicalQr
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.ShieldPlusIcon
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/**
 * The emergency card (EmergencyCard.jsx): the six fields, saved on the member and on the device only.
 *
 * [qr] is the code renderer, supplied by the screen (it is the native encoder in eg.rafeeq.app.qr). Null means
 * no renderer, and then the durations picker and the button are absent rather than a button that draws nothing.
 * The text and the expiry rule behind them are MedicalCard, tested against legacy.
 *
 * [initialQr] exists so a render can show the card with its code already on screen; the app always passes
 * nothing and the code appears when the user asks for it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmergencyTab(
    ui: FamilyUi,
    ink: Color,
    onSave: (Map<String, String>) -> Unit,
    qr: (@Composable (String) -> Unit)? = null,
    initialQr: MedicalQr? = null
) {
    val p = LocalRafeeq.current
    var card by remember(ui.active.id) { mutableStateOf(ui.active.medicalCard) }
    var hours by remember { mutableStateOf(1) }
    var shown by remember(ui.active.id) { mutableStateOf<MedicalQr?>(initialQr) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }

    // The card hides itself when the stamp inside the code passes. Legacy re-checks every 15 seconds; the code
    // text and the stamp come from MedicalCard, so only the hiding is here.
    LaunchedEffect(shown) {
        val current = shown ?: return@LaunchedEffect
        while (!MedicalCard.isExpired(current.expiresAt, now)) {
            delay(15_000)
            now = System.currentTimeMillis()
        }
    }
    val expired = shown?.let { MedicalCard.isExpired(it.expiresAt, now) } == true

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // EmergencyCard.jsx's header: a rose-to-red gradient, white text, the shield beside the title. The
        // shield is lucide's ShieldPlus in legacy; here it is a drawn path, since this build carries no icon
        // dependency and cannot add one offline.
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFE11D48), Color(0xFFB91C1C))))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShieldPlusIcon(Color.White)
                Text("بطاقة طوارئ " + ui.active.name, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
            Text(
                "بيانات الطوارئ بتتحفظ على موبايلك بس ومش بتتبعت لأي سيرفر. الرمز بيطلع نص عادي يقرأه أي كاميرا، فاعرضه لحد تثق فيه وقت الحاجة.",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        RfCard(Modifier.fillMaxWidth()) {
            MedicalCard.FIELDS.forEach { field ->
                OutlinedTextField(
                    card[field.id] ?: "",
                    { card = card + (field.id to it.take(field.max)) },
                    label = { Text(field.label, fontSize = 12.sp) },
                    singleLine = field.id == "bloodType" || field.id == "contactPhone",
                    modifier = Modifier.fillMaxWidth()
                )
            }
            RfButton("حفظ البيانات", { onSave(MedicalCard.normalize(card)) }, enabled = ui.editable)
        }

        if (qr != null) {
            RfCard(Modifier.fillMaxWidth()) {
                MutedText("مدة ظهور الرمز")
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MedicalCard.DURATIONS.forEach { (value, label) -> RfChip(label, value == hours) { hours = value } }
                }
                RfButton("اعرض رمز QR", {
                    val built = MedicalCard.buildQr(ui.active.name, card, hours, System.currentTimeMillis())
                    if (built != null) {
                        onSave(MedicalCard.normalize(card))
                        shown = built
                        now = System.currentTimeMillis()
                    }
                }, enabled = MedicalCard.hasData(card))
            }
        }

        val live = shown
        when {
            live != null && !expired -> EmergencyCodeCard(qr!!, live.text, live.expiresAt) { shown = null }
            live != null -> RfCard(Modifier.fillMaxWidth()) {
                Text("انتهت مدة الرمز واتخفى. اعرضه تاني لو محتاج.", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink)
            }
        }
    }
}

/**
 * The code, the line that says until when, and the line that hides it (EmergencyCard.jsx's shown block).
 * Split out so the code can be rendered on its own at a small width: the snapshot tests cannot press the button
 * that opens it, because this build has no compose-ui-test dependency and no network to add one.
 */
@Composable
fun EmergencyCodeCard(qr: @Composable (String) -> Unit, text: String, expiresAt: Long, onHide: () -> Unit) {
    RfCard(Modifier.fillMaxWidth()) {
        qr(text)
        // The stamp is a date and a time next to Arabic text: isolated, or the pair reverses and reads as the
        // time first. Legacy prints the same string and its browser reorders it the same way; the isolate is the
        // fix the bidi sweep already settled on for dates.
        Text(
            "يظهر لحد " + ltr(MedicalCard.formatExpiry(expiresAt)),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            // The card is dark in dark mode, and the material default text colour does not follow this theme.
            color = if (LocalIsDark.current) Color.White else LocalRafeeq.current.nile
        )
        MutedText("الوقت ده علامة مكتوبة جوه الرمز وبيختفي من الشاشة بعده. لو حد صوّره، الصورة تفضل تتقرأ.")
        RfButton("إخفاء الآن", onHide)
    }
}
