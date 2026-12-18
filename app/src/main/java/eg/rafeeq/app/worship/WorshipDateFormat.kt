package eg.rafeeq.app.worship

import java.time.LocalDate
import kotlin.math.floor
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * Port of the parts of src/utils/dateFormat.js the worship screens use: Egyptian date
 * order (day/month/year), the live mask for typed dates, Hijri wording from the AlAdhan
 * string, and the one countdown format shared by home and the prayer tab.
 */
object WorshipDateFormat {
    private val ISO_DATE = Regex("(?<![\\d-])(\\d{4})-(\\d{2})-(\\d{2})(?![\\dT])")
    private val DMY = Regex("^(\\d{1,2})[/.\\-](\\d{1,2})[/.\\-](\\d{4})$")
    private val HIJRI_API = Regex("^(\\d{1,2})-(\\d{1,2})-(\\d{4})$")

    val HIJRI_MONTHS_AR get() = listOf(
        WorshipChrome.tr("محرم"), WorshipChrome.tr("صفر"), WorshipChrome.tr("ربيع الأول"), WorshipChrome.tr("ربيع الآخر"), WorshipChrome.tr("جمادى الأولى"), WorshipChrome.tr("جمادى الآخرة"),
        WorshipChrome.tr("رجب"), WorshipChrome.tr("شعبان"), WorshipChrome.tr("رمضان"), WorshipChrome.tr("شوال"), WorshipChrome.tr("ذو القعدة"), WorshipChrome.tr("ذو الحجة")
    )

    fun dmy(value: String?): String? {
        if (value == null) return null
        return ISO_DATE.replace(value) { m -> "${m.groupValues[3]}/${m.groupValues[2]}/${m.groupValues[1]}" }
    }

    val GREGORIAN_MONTHS_AR get() = listOf(
        WorshipChrome.tr("يناير"), WorshipChrome.tr("فبراير"), WorshipChrome.tr("مارس"), WorshipChrome.tr("أبريل"), WorshipChrome.tr("مايو"), WorshipChrome.tr("يونيو"),
        WorshipChrome.tr("يوليو"), WorshipChrome.tr("أغسطس"), WorshipChrome.tr("سبتمبر"), WorshipChrome.tr("أكتوبر"), WorshipChrome.tr("نوفمبر"), WorshipChrome.tr("ديسمبر")
    )
    private val MONTHS_EN = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12
    )
    private val READABLE_EN = Regex("^(\\d{1,2})\\s+([A-Za-z]{3,9})\\s+(\\d{4})$")
    private val READABLE_EN_MDY = Regex("^([A-Za-z]{3,9})\\s+(\\d{1,2}),?\\s+(\\d{4})$")

    /** Any provider date shape («13 Dec 2026», ISO, d/m/yyyy) as «13 ديسمبر 2026»; unparseable passes through. */
    fun arabicDate(value: String?): String? {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return null
        READABLE_EN.find(raw)?.let { m ->
            val month = MONTHS_EN[m.groupValues[2].take(3).lowercase()] ?: return raw
            return "${m.groupValues[1].toInt()} ${GREGORIAN_MONTHS_AR[month - 1]} ${m.groupValues[3]}"
        }
        READABLE_EN_MDY.find(raw)?.let { m ->
            val month = MONTHS_EN[m.groupValues[1].take(3).lowercase()] ?: return raw
            return "${m.groupValues[2].toInt()} ${GREGORIAN_MONTHS_AR[month - 1]} ${m.groupValues[3]}"
        }
        Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(raw)?.let { m ->
            val month = m.groupValues[2].toInt()
            if (month in 1..12) return "${m.groupValues[3].toInt()} ${GREGORIAN_MONTHS_AR[month - 1]} ${m.groupValues[1]}"
        }
        DMY.find(raw)?.let { m ->
            val month = m.groupValues[2].toInt()
            if (month in 1..12) return "${m.groupValues[1].toInt()} ${GREGORIAN_MONTHS_AR[month - 1]} ${m.groupValues[3]}"
        }
        return raw
    }

    fun isoToDmy(iso: String?): String {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(iso ?: "") ?: return ""
        return "${m.groupValues[3]}/${m.groupValues[2]}/${m.groupValues[1]}"
    }

    /** Accepts d/m/yyyy typed with / . or -, returns yyyy-mm-dd for a real calendar day, else "". */
    fun dmyToIso(text: String?): String {
        val m = DMY.find((text ?: "").trim()) ?: return ""
        val d = m.groupValues[1].toInt()
        val mo = m.groupValues[2].toInt()
        val y = m.groupValues[3].toInt()
        return try {
            val date = LocalDate.of(y, mo, d)
            "${date.year.toString().padStart(4, '0')}-${date.monthValue.toString().padStart(2, '0')}-${date.dayOfMonth.toString().padStart(2, '0')}"
        } catch (e: Exception) {
            ""
        }
    }

    /** Live masking while typing: digits only, slashes added after day and month. */
    fun maskDmy(raw: String?): String {
        val digits = (raw ?: "").filter { it in '0'..'9' }.take(8)
        if (digits.length <= 2) return digits
        if (digits.length <= 4) return "${digits.substring(0, 2)}/${digits.substring(2)}"
        return "${digits.substring(0, 2)}/${digits.substring(2, 4)}/${digits.substring(4)}"
    }

    /** Aladhan "DD-MM-YYYY" Hijri string to «23 جمادى الآخرة 1448», passed through when unparseable. */
    fun hijriApiToWords(value: String?): String {
        val raw = value ?: ""
        val m = HIJRI_API.find(raw.trim()) ?: return raw
        val name = HIJRI_MONTHS_AR.getOrNull(m.groupValues[2].toInt() - 1) ?: return raw
        return "${m.groupValues[1].toInt()} $name ${m.groupValues[3]}"
    }

    /** «متبقي 39 د», «متبقي 2 س و 12 د», «متبقي 3 س». */
    fun remainingAr(totalMinutes: Int): String {
        val t = maxOf(0, floor(totalMinutes.toDouble()).toInt())
        val h = t / 60
        val m = t % 60
        if (h == 0) return WorshipChrome.tr("متبقي {m} د", mapOf("m" to (m)))
        return if (m != 0) WorshipChrome.tr("متبقي {h} س و {m} د", mapOf("h" to (h), "m" to (m))) else WorshipChrome.tr("متبقي {h} س", mapOf("h" to (h)))
    }
}
