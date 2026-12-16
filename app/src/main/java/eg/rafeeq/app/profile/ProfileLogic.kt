package eg.rafeeq.app.profile

import eg.rafeeq.app.i18n.HomeProfileChrome

import eg.rafeeq.app.community.CommunityProfile

/** The signed-in person as the Profile page needs them. */
data class ProfileUser(
    val email: String, val uid: String, val displayName: String? = null,
    val communityName: String = "", val username: String = "", val avatarId: String = "av_1", val frameId: String = "default",
    val points: Int = 0, val referralsCount: Int = 0, val referralCode: String = "", val badges: List<String> = emptyList(),
    val nameColor: String = "",
)

/** Share text and link pieces from Profile (App.jsx 475-478). */
object ProfileLogic {
    const val DEFAULT_SHARE = HomeProfileChrome.tr("أنا بستخدم تطبيق رفيق — تطبيق مصري شامل للمصالح الحكومية، المواصلات، والمصحف أوفلاين بعد أول تحميل! نزّله من هنا واستخدم كود الدعوة بتاعي {CODE} عشان تاخد نقط هدية فوراً:")
    /** The same invitation with no promise of points, for as long as rewards are not live. */
    const val DEFAULT_SHARE_NO_POINTS = HomeProfileChrome.tr("أنا بستخدم تطبيق رفيق — تطبيق مصري شامل للمصالح الحكومية، المواصلات، والمصحف أوفلاين بعد أول تحميل! نزّله من هنا واستخدم كود الدعوة بتاعي {CODE}:")

    /**
     * `rewards` decides which text the code is shared with: the legacy one promises gift points, so it is only used
     * when points actually exist for the person reading it.
     */
    fun shareBase(remote: String?, code: String, rewards: Boolean = false) =
        (if (!remote.isNullOrEmpty()) remote else if (rewards) DEFAULT_SHARE else DEFAULT_SHARE_NO_POINTS).replace("{CODE}", code)
    fun inviteHint(invitee: Int = 5, inviter: Int = 15) = HomeProfileChrome.tr("صاحبك ياخد {invitee} نقط وانت تاخد {inviter}", mapOf("invitee" to (invitee), "inviter" to (inviter)))
    fun tier(points: Int) = CommunityProfile.tierForPoints(points)
    fun headerName(u: ProfileUser) = u.communityName.ifEmpty { u.displayName ?: "" }.ifEmpty { HomeProfileChrome.tr("ملفك الشخصي") }

    /** utils/communityProfile.js referralCodeForUid (FNV-1a over UTF-16 units). */
    fun referralCodeForUid(uid: String = ""): String {
        var h = 2166136261L
        for (c in uid) { h = h xor c.code.toLong(); h = (h * 16777619L) and 0xFFFFFFFFL }
        return "RFQ" + h.toString(36).uppercase().padStart(6, '0').take(6)
    }

    private val CODE = Regex("^[A-Z0-9_-]{3,32}$")
    /** utils/referralLink.js withReferral for absolute http(s) URLs; anything unparsable comes back unchanged. */
    fun withReferral(url: String = "", code: String = ""): String {
        val clean = code.trim().uppercase()
        if (url.isEmpty() || !CODE.matches(clean)) return url
        val m = Regex("^(https?)://([^/?#]+)([^?#]*)(?:\\?([^#]*))?(#.*)?$").find(url) ?: return url
        val (scheme, host, path0, query, frag) = m.destructured
        val path = path0.ifEmpty { "/" }
        val isPlay = host.substringBefore(':').lowercase() == "play.google.com"
        val key = if (isPlay) "referrer" else "ref"
        val value = if (isPlay) java.net.URLEncoder.encode("ref=$clean", "UTF-8") else clean
        val kept = if (query.isEmpty()) emptyList() else query.split("&").filter { it.substringBefore("=") != key }
        return "$scheme://$host$path?" + (kept + "$key=$value").joinToString("&") + frag
    }
}
