package eg.rafeeq.app.worship

import java.time.LocalDate
import kotlin.math.floor

/**
 * Port of the parts of src/utils/dateFormat.js the worship screens use: Egyptian date
 * order (day/month/year), the live mask for typed dates, Hijri wording from the AlAdhan
 * string, and the one countdown format shared by home and the prayer tab.
 */
object WorshipDateFormat {
    private val ISO_DATE = Regex("(?<![\\d-])(\\d{4})-(\\d{2})-(\\d{2})(?![\\dT])")
    private val DMY = Regex("^(\\d{1,2})[/.\\-](\\d{1,2})[/.\\-](\\d{4})$")
    private val HIJRI_API = Regex("^(\\d{1,2})-(\\d{1,2})-(\\d{4})$")
    /** AlAdhan's own `date.readable`, e.g. «13 Dec 2026» — English month, day first. */
    private val EN_READABLE = Regex("^(\\d{1,2})\\s+([A-Za-z]{3,9})\\s+(\\d{4})$")
    private val EN_MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    val HIJRI_MONTHS_AR = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )

    fun dmy(value: String?): String? {
        if (value == null) return null
        val iso = ISO_DATE.replace(value) { m -> "${m.groupValues[3]}/${m.groupValues[2]}/${m.groupValues[1]}" }
        if (iso != value) return iso
        // AlAdhan also sends the same day as «13 Dec 2026». Left alone it reached the screen as an English month in an
        // Arabic line, where bidi drew it as «Dec 2026 13»; the numeric form keeps the day first, like every other date.
        val en = EN_READABLE.find(value.trim()) ?: return iso
        val month = EN_MONTHS.indexOf(en.groupValues[2].take(3).lowercase()) + 1
        if (month == 0) return iso
        return "${en.groupValues[1].toInt()}/$month/${en.groupValues[3]}"
    }

    /**
     * The prayer tab's one date line: Hijri in words, then the Gregorian day as d/m/yyyy — «4 رجب 1448 · 13/12/2026».
     *
     * [dateKey] is the ISO day the calendar row was built for and always wins. [dateReadable] is the English string
     * the API sends and is only a fallback for a snapshot cached before the line was built from [dateKey]. Either way
     * the line is Arabic-ordered with a numeric month, never a Latin month name.
     */
    fun dateLine(hijri: String?, dateKey: String?, dateReadable: String?): String {
        val h = hijriApiToWords(hijri)
        val g = dmy(dateKey)?.takeIf { it.isNotBlank() } ?: dmy(dateReadable)
        return listOfNotNull(h.takeIf { it.isNotBlank() }, g?.takeIf { it.isNotBlank() }).joinToString(" · ")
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
        if (h == 0) return "متبقي $m د"
        return if (m != 0) "متبقي $h س و $m د" else "متبقي $h س"
    }
}
