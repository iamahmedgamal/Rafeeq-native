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
        val all = "$body $title"
        if (nationalId.containsMatchIn(all) || phone.containsMatchIn(all))
            return CommunityChrome.tr("لحماية خصوصيتك، يمنع نشر الرقم القومي (14 رقماً) أو أرقام الهواتف الشخصية في المجتمع العام.")
        return null
    }
    fun privacyNote(health: Boolean) = CommunityChrome.tr(if (health) "مشاركات الصحة تجارب شخصية. حافظ على خصوصية البيانات الصحية وأي معلومات بتعرّف بالأشخاص." else "حافظ على خصوصية بياناتك وأي معلومات بتعرّف بالأشخاص.")
}
