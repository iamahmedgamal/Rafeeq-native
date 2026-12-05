package eg.rafeeq.app.family

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One input on a vital type: the stored key, the label, and the range a value has to fall in. */
data class VitalField(val id: String, val label: String, val min: Double, val max: Double)

data class VitalContext(val id: String, val label: String)

data class VitalType(
    val id: String,
    val label: String,
    val unit: String,
    val fields: List<VitalField>,
    val pulse: Boolean = false,
    val contexts: List<VitalContext> = emptyList(),
    val decimals: Boolean = false
)

/** One reading. [values] is keyed by the field ids of its type, so blood pressure carries sys and dia. */
data class VitalReading(
    val id: String,
    val memberId: String,
    val type: String,
    val at: Long,
    val note: String = "",
    val values: Map<String, Double> = emptyMap(),
    val pulse: Double? = null,
    val ctx: String? = null
) {
    val v: Double get() = values["v"] ?: 0.0
    val sys: Double get() = values["sys"] ?: 0.0
    val dia: Double get() = values["dia"] ?: 0.0
}

/** What the screen says about a reading: a level for the colour, a short label, and the plain-language note. */
data class Verdict(val level: String, val label: String, val note: String, val red: String = "")

/**
 * The vitals rules from utils/vitals.js (2.10.53): fixed public adult ranges, plain-language notes, and local
 * red-flag warnings. No network, no model. Ported line for line and tested against a fixture generated from the
 * legacy source, because a range that drifts by one point tells a parent the wrong thing.
 */
object Vitals {
    /** VitalsLog.jsx caps the note at 120 characters on input; the form counts them against this. */
    const val NOTE_MAX = 120

    /** What the note field stores: the input cut at [NOTE_MAX], the way the legacy maxLength does. */
    fun noteInput(text: String): String = if (text.length <= NOTE_MAX) text else text.substring(0, NOTE_MAX)


    const val DISCLAIMER = "معلومة عامة مش تشخيص ومش بديل للدكتور. لو حاسس بأعراض راجع دكتور."
    const val MAX_READINGS = 1000

    val TYPES: List<VitalType> = listOf(
        VitalType(
            "bp", "ضغط الدم", "mmHg",
            listOf(VitalField("sys", "الانقباضي (العالي)", 40.0, 300.0), VitalField("dia", "الانبساطي (الواطي)", 20.0, 200.0)),
            pulse = true
        ),
        VitalType(
            "sugar", "السكر", "mg/dL", listOf(VitalField("v", "القراءة", 10.0, 800.0)),
            contexts = listOf(VitalContext("fasting", "صايم"), VitalContext("after", "بعد الأكل بساعتين"), VitalContext("random", "أي وقت"))
        ),
        VitalType("temp", "الحرارة", "°C", listOf(VitalField("v", "القراءة", 30.0, 45.0)), decimals = true),
        VitalType("spo2", "الأكسجين", "%", listOf(VitalField("v", "القراءة", 50.0, 100.0))),
        VitalType("pulse", "النبض", "نبضة/د", listOf(VitalField("v", "القراءة", 20.0, 250.0))),
        VitalType("weight", "الوزن", "كجم", listOf(VitalField("v", "القراءة", 1.0, 400.0)), decimals = true)
    )

    fun typeOf(id: String?): VitalType? = TYPES.firstOrNull { it.id == id }

    /** Legacy num(): a comma reads as a decimal point, an empty string is not a number, and infinity is not one. */
    private fun num(raw: String?): Double? {
        val text = (raw ?: "").replace(',', '.').trim()
        if (text.isEmpty()) return null
        return text.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private fun text(value: Double): String =
        if (value == Math.floor(value) && value.isFinite()) value.toLong().toString() else value.toString()

    /** The reading a form would store, or null when a value is missing or outside the range its type allows. */
    fun normalize(raw: Map<String, String?>, type: String?, memberId: String?, id: String, now: Long): VitalReading? {
        val t = typeOf(type) ?: return null
        if (memberId.isNullOrBlank()) return null
        val at = raw["at"]?.let { num(it) }?.toLong() ?: now
        val note = (raw["note"] ?: "").replace(Regex("\\s+"), " ").trim().take(120)
        val values = LinkedHashMap<String, Double>()
        for (field in t.fields) {
            val n = num(raw[field.id]) ?: return null
            if (n < field.min || n > field.max) return null
            values[field.id] = if (t.decimals) Math.round(n * 10) / 10.0 else Math.round(n).toDouble()
        }
        var pulse: Double? = null
        val rawPulse = raw["pulse"]
        if (t.pulse && !rawPulse.isNullOrEmpty()) {
            val p = num(rawPulse)
            if (p != null && p >= 20 && p <= 250) pulse = Math.round(p).toDouble()
        }
        val ctx = if (t.contexts.isEmpty()) null else {
            val given = raw["ctx"]
            if (t.contexts.any { it.id == given }) given else "random"
        }
        return VitalReading(id, memberId, t.id, at, note, values, pulse, ctx)
    }

    /** Legacy classifyReading, branch for branch. */
    fun classify(reading: VitalReading?, adult: Boolean = true): Verdict {
        val r = reading ?: return Verdict("none", "", "")
        if (r.type == "weight") return Verdict("none", "تسجيل", "الوزن بيتقيّم من خلال التغيّر بمرور الوقت، مش رقم واحد.")
        if (r.type == "temp") {
            if (r.v >= 40) return Verdict("red", "حرارة عالية جدًا", "الحرارة 40 أو أكتر محتاجة تقييم طبي النهاردة.", "روح الطوارئ أو كلم دكتور فورًا.")
            if (r.v >= 39) return Verdict("high", "حمى عالية", "خد خافض حرارة مناسب لسنه ووزنه واشرب سوائل. لو مستمرة أكتر من يوم أو يومين كلم دكتور.")
            if (r.v >= 37.6) return Verdict("watch", "حمى خفيفة", "ارتفاع بسيط. راقب الحرارة واشرب سوائل وارتاح.")
            if (r.v < 35) return Verdict("red", "حرارة منخفضة", "الحرارة تحت 35 غير طبيعية، خصوصًا عند الأطفال وكبار السن.", "كلم دكتور أو روح الطوارئ.")
            if (r.v < 36.1) return Verdict("watch", "حرارة أقل من المعتاد", "قيس تاني بعد شوية. لو معاها رعشة أو إرهاق كلم دكتور.")
            return Verdict("ok", "طبيعية", "الحرارة في المعدل الطبيعي.")
        }
        if (r.type == "spo2") {
            if (r.v < 92) return Verdict("red", "أكسجين منخفض", "تحت 92 محتاج تقييم طبي سريع، خصوصًا مع ضيق نفس.", "روح الطوارئ لو معاك ضيق نفس أو زرقة.")
            if (r.v < 95) return Verdict("watch", "أقل من المعتاد", "قيس تاني وإيدك دافية ومرتاحة. لو فضل أقل من 95 اسأل دكتور.")
            return Verdict("ok", "طبيعي", "نسبة الأكسجين في المعدل الطبيعي.")
        }
        if (!adult) return Verdict("none", "للأطفال مدى مختلف", "مدى " + (typeOf(r.type)?.label ?: "") + " بيختلف حسب السن عند الأطفال. اعرض القراءة على دكتور الأطفال.")
        if (r.type == "bp") {
            if (r.sys >= 180 || r.dia >= 120) return Verdict("red", "ضغط مرتفع جدًا", "القراءة دي في مستوى خطر.", "اقعد ارتاح وقيس تاني بعد 5 دقايق. لو لسه كده أو معاك صداع شديد أو ألم صدر أو ضعف، روح الطوارئ.")
            if (r.sys < 80 || r.dia < 50) return Verdict("red", "ضغط منخفض جدًا", "القراءة دي واطية جدًا.", "اقعد أو نام وارفع رجليك. لو معاك دوخة أو إغماء روح الطوارئ.")
            if (r.sys >= 140 || r.dia >= 90) return Verdict("high", "ضغط مرتفع", "القراءة أعلى من المعدل. كرر القياس في أيام مختلفة واعرض السجل على دكتور.")
            if (r.sys >= 130 || r.dia >= 80) return Verdict("watch", "أعلى من المثالي", "قليل الملح والحركة بتفرق. كمّل القياس وراقب.")
            if (r.sys < 90 || r.dia < 60) return Verdict("watch", "منخفض نسبيًا", "لو معاك دوخة أو تعب اسأل دكتور. اشرب سوائل كفاية.")
            return Verdict("ok", "طبيعي", "الضغط في المعدل الطبيعي للبالغين (أقل من 130/80).")
        }
        if (r.type == "sugar") {
            if (r.v < 70) return Verdict("red", "سكر منخفض", "تحت 70 ممكن يسبب رعشة وعرق وتشوش.", "خد 15 جم سكر سريع (عصير أو مكعبات سكر) وقيس بعد 15 دقيقة. لو مفيش تحسن أو في تشوش روح الطوارئ.")
            if (r.v > 300) return Verdict("red", "سكر مرتفع جدًا", "فوق 300 محتاج تقييم طبي.", "كلم دكتور النهاردة. لو معاك قيء أو عطش شديد أو نفس غريب روح الطوارئ.")
            if (r.ctx == "after") {
                if (r.v >= 200) return Verdict("high", "مرتفع بعد الأكل", "فوق 200 بعد ساعتين محتاج مراجعة دكتور.")
                if (r.v >= 140) return Verdict("watch", "أعلى من الطبيعي", "بين 140 و199 بعد الأكل بيتسمى ما قبل السكر. اعرضه على دكتور.")
                return Verdict("ok", "طبيعي بعد الأكل", "أقل من 140 بعد ساعتين في المعدل الطبيعي.")
            }
            if (r.ctx == "fasting") {
                if (r.v >= 126) return Verdict("high", "مرتفع على الريق", "126 أو أكتر على الريق محتاج تأكيد وتقييم دكتور.")
                if (r.v >= 100) return Verdict("watch", "أعلى من الطبيعي", "بين 100 و125 على الريق بيتسمى ما قبل السكر. اعرضه على دكتور.")
                return Verdict("ok", "طبيعي على الريق", "من 70 لـ 99 على الريق هو المعدل الطبيعي.")
            }
            if (r.v >= 200) return Verdict("high", "مرتفع", "قراءة عشوائية 200 أو أكتر محتاجة تقييم دكتور.")
            // utils/vitals.js names «بعد الأكل» here while the chip says «بعد الأكل بساعتين». Ruled
            // 2026-12-05: a reader who sees both believes one of them is wrong about their own reading, so
            // this one departs from legacy and matches the chip.
            return Verdict("ok", "ضمن المدى", "حدّد «صايم» أو «بعد الأكل بساعتين» عشان تقييم أدق.")
        }
        if (r.type == "pulse") {
            if (r.v < 40 || r.v > 150) return Verdict("red", "نبض خارج المعدل جدًا", "النبض ده محتاج تقييم سريع، خصوصًا مع دوخة أو ألم صدر.", "لو معاك أعراض روح الطوارئ.")
            if (r.v > 100) return Verdict("watch", "نبض سريع", "ممكن من مجهود أو قلق أو كافيين أو حمى. ارتاح وقيس تاني.")
            if (r.v < 60) return Verdict("watch", "نبض بطيء", "عند الرياضيين طبيعي. لو معاه دوخة اسأل دكتور.")
            return Verdict("ok", "طبيعي", "النبض في المعدل الطبيعي للبالغين وهو راحة.")
        }
        return Verdict("none", "", "")
    }

    fun format(reading: VitalReading?): String {
        if (reading == null) return ""
        return if (reading.type == "bp") text(reading.sys) + "/" + text(reading.dia) else text(reading.v)
    }

    fun formatTime(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.forLanguageTag("ar-EG")))

    /** The list with the new reading in place, oldest first, capped. Null when the reading is not storable. */
    fun addReading(
        list: List<VitalReading>,
        raw: Map<String, String?>,
        type: String?,
        memberId: String?,
        id: String,
        now: Long
    ): List<VitalReading>? {
        val reading = normalize(raw, type, memberId, id, now) ?: return null
        return (list + reading).sortedBy { it.at }.takeLast(MAX_READINGS)
    }

    /** One member's readings, newest first, optionally of one type. */
    fun readingsFor(list: List<VitalReading>, memberId: String, type: String? = null): List<VitalReading> =
        list.filter { it.memberId == memberId && (type == null || it.type == type) }.sortedByDescending { it.at }

    /** Sparkline series: the newest twenty, oldest to newest, systolic for blood pressure. */
    fun seriesOf(rows: List<VitalReading>): List<Double> =
        rows.take(20).reversed().map { if (it.type == "bp") it.sys else it.v }

    fun pruneMember(list: List<VitalReading>, memberId: String): List<VitalReading> = list.filter { it.memberId != memberId }
}
