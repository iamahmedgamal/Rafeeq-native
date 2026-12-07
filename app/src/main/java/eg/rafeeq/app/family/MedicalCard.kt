package eg.rafeeq.app.family

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One line of the emergency card (utils/medicalCard.js MEDICAL_FIELDS). */
data class MedicalField(val id: String, val label: String, val max: Int)

/** The QR payload: the plain text a scanner reads, and the instant after which the screen hides it. */
data class MedicalQr(val text: String, val expiresAt: Long)

/**
 * The emergency medical card from utils/medicalCard.js (2.10.53): plain text built on the phone and shown as a
 * QR. Nothing is uploaded. The expiry is a stamp inside the text, and the app hides the code after it, but a
 * scanner can still read a photo of it, which the screen says out loud.
 */
object MedicalCard {

    val FIELDS: List<MedicalField> = listOf(
        MedicalField("bloodType", "فصيلة الدم", 12),
        MedicalField("allergies", "الحساسية", 200),
        MedicalField("conditions", "أمراض مزمنة", 200),
        MedicalField("medicines", "أدوية مستمرة", 200),
        MedicalField("contactName", "اسم شخص للطوارئ", 60),
        MedicalField("contactPhone", "رقم الطوارئ", 20)
    )

    /** The durations the picker offers, in hours and in the words the screen shows. */
    val DURATIONS: List<Pair<Int, String>> = listOf(1 to "ساعة", 24 to "24 ساعة", 168 to "7 أيام")

    /** Control characters become spaces, runs of whitespace collapse, and the value is cut to its field's limit. */
    private fun clean(value: String?, max: Int): String = (value ?: "")
        .replace(Regex("[\\u0000-\\u001F]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(max)

    fun normalize(raw: Map<String, String?>): Map<String, String> =
        FIELDS.associate { field -> field.id to clean(raw[field.id], field.max) }

    fun hasData(card: Map<String, String?>): Boolean = FIELDS.any { clean(card[it.id], it.max).isNotEmpty() }

    fun formatExpiry(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.forLanguageTag("ar-EG")))

    /** The text the code carries, or null when there is nothing on the card to show. */
    fun buildQr(name: String?, raw: Map<String, String?>, hours: Int, now: Long, zone: ZoneId = ZoneId.systemDefault()): MedicalQr? {
        val card = normalize(raw)
        val span = if (DURATIONS.any { it.first == hours }) hours else 1
        if (!hasData(card)) return null
        val expiresAt = now + span * 3_600_000L
        val lines = mutableListOf("بطاقة طوارئ طبية - رفيق")
        clean(name, 60).takeIf { it.isNotEmpty() }?.let { lines += "الاسم: $it" }
        FIELDS.forEach { field ->
            val value = card[field.id].orEmpty()
            if (value.isNotEmpty()) lines += field.label + ": " + value
        }
        lines += "صالحة حتى: " + formatExpiry(expiresAt, zone)
        return MedicalQr(lines.joinToString("\n"), expiresAt)
    }

    fun isExpired(expiresAt: Long, now: Long): Boolean = now >= expiresAt
}
