package eg.rafeeq.app.community
import eg.rafeeq.app.i18n.CommunityChrome

/** Pure validation for the compose form, mirroring Community.jsx submitPost. */
object PostDraft {
    private val nationalId = Regex("\\b[23]\\d{13}\\b")
    private val phone = Regex("\\b01[0125]\\d{8}\\b")
    fun bodyReady(body: String) = body.trim().length >= 4
    /** Returns the Arabic message legacy shows, or null when the draft may be sent. */
    fun error(title: String, body: String): String? {
        val n = body.trim().length
        if (n < 4) return CommunityChrome.tr("اكتب تفاصيل واضحة للمشاركة (4 أحرف على الأقل — الحالي {n}).", mapOf("n" to n))
        if (title.trim().length > 120 || n > 1500) return CommunityChrome.tr("العنوان بحد أقصى 120 حرف، والنص من 4 إلى 1500 حرف.")
        return privacyError("$body $title")
    }
    /** Include Arabic-Indic digits when checking the same privacy rule for posts or comments. */
    fun privacyError(text: String): String? {
        val normalized = text.map { c -> Character.digit(c, 10).takeIf { it >= 0 }?.let { ('0'.code + it).toChar() } ?: c }.joinToString("")
        return if (nationalId.containsMatchIn(normalized) || phone.containsMatchIn(normalized))
            CommunityChrome.tr("لحماية خصوصيتك، يمنع نشر الرقم القومي (14 رقماً) أو أرقام الهواتف الشخصية في المجتمع العام.")
        else null
    }
    fun privacyNote(health: Boolean) = CommunityChrome.tr(if (health) "مشاركات الصحة تجارب شخصية. حافظ على خصوصية البيانات الصحية وأي معلومات بتعرّف بالأشخاص." else "حافظ على خصوصية بياناتك وأي معلومات بتعرّف بالأشخاص.")
}
