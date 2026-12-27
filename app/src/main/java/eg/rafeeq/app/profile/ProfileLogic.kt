package eg.rafeeq.app.profile

import eg.rafeeq.app.i18n.HomeProfileChrome

import eg.rafeeq.app.community.CommunityProfile

/** The signed-in person as the Profile page needs them. */
data class ProfileUser(
    val email: String, val uid: String, val displayName: String? = null,
    val communityName: String = "", val username: String = "", val avatarId: String = "av_1", val frameId: String = "default",
    val points: Int = 0, val referralsCount: Int = 0, val referralCode: String = "", val badges: List<String> = emptyList(),
    val nameColor: String = "", val backgroundId: String = "",
    // The profile document carries these, and the edit sheet needs them (21 Dec, Muse): without the owned
    // sets a reward the person already earned showed as locked, and the save sent the fallback id, wiping it.
    // gender likewise: it was hard-coded "unspecified" at the call site, so every save erased the choice.
    val gender: String = "unspecified", val ownedAvatars: Set<String> = emptySet(),
    val ownedFrames: Set<String> = emptySet(), val grantedThemes: Set<String> = emptySet(),
    val referredBy: String = "",
)

/** Share text and link pieces from Profile (App.jsx 475-478). */
object ProfileLogic {
    /** CommunityDoc writes this literal into `users/{uid}` when no name was chosen; it is data, not UI copy. */
    const val FALLBACK_DISPLAY_NAME = "مستخدم رفيق"
    val DEFAULT_SHARE get() = HomeProfileChrome.tr("أنا بستخدم تطبيق رفيق — تطبيق مصري شامل للخدمات الحكومية والمواصلات، وفيه مصحف أوفلاين بعد أول تحميل! نزّله من هنا واستخدم كود الدعوة بتاعي {CODE} عشان تاخد نقط هدية فورًا:")
    /** The same invitation with no promise of points, for as long as rewards are not live. */
    val DEFAULT_SHARE_NO_POINTS get() = HomeProfileChrome.tr("أنا بستخدم تطبيق رفيق — تطبيق مصري شامل للخدمات الحكومية والمواصلات، وفيه مصحف أوفلاين بعد أول تحميل! نزّله من هنا واستخدم كود الدعوة بتاعي {CODE}:")

    /**
     * `rewards` decides which text the code is shared with: the legacy one promises gift points, so it is only used
     * when points actually exist for the person reading it.
     */
    fun shareBase(remote: String?, code: String, rewards: Boolean = false) =
        (if (!remote.isNullOrEmpty()) remote else if (rewards) DEFAULT_SHARE else DEFAULT_SHARE_NO_POINTS).replace("{CODE}", code)
    fun inviteHint(invitee: Int = 5, inviter: Int = 15) = HomeProfileChrome.tr("صاحبك ياخد {invitee} نقط وإنت تاخد {inviter}", mapOf("invitee" to (invitee), "inviter" to (inviter)))
    fun tier(points: Int) = CommunityProfile.tierForPoints(points)

    /**
     * The signed-in person as the account header needs them, with the community profile merged in.
     *
     * Before this the header was built from the sign-in alone, so a member's avatar, frame and background
     * never reached it: the sheet saved them and the header kept the defaults (ProfileLane.kt:34). The
     * profile document is the authority for the appearance; the sign-in only supplies the e-mail and the
     * fallback name. A missing or unreadable profile leaves the account exactly as it was.
     */
    fun userFromProfile(email: String, uid: String, authName: String?, profile: Map<String, Any?>?): ProfileUser {
        fun text(key: String): String = (profile?.get(key) as? String)?.trim().orEmpty()
        fun count(key: String): Int = (profile?.get(key) as? Number)?.toInt() ?: 0
        fun strSet(key: String): Set<String> = (profile?.get(key) as? Collection<*>)
            ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }?.toSet() ?: emptySet()
        val profileName = text("displayName")
        // The document's fallback name is «مستخدم رفيق», which is not a name the person chose; the header
        // keeps the account name in that case rather than showing the placeholder.
        val chosen = profileName.takeUnless { it.isEmpty() || it == FALLBACK_DISPLAY_NAME }.orEmpty()
        return ProfileUser(
            email = email,
            uid = uid,
            displayName = chosen.ifEmpty { authName },
            communityName = chosen,
            username = text("username"),
            avatarId = text("avatarId").ifEmpty { "av_1" },
            frameId = text("frameId").ifEmpty { "default" },
            backgroundId = text("backgroundId"),
            nameColor = text("nameColor"),
            points = count("points"),
            referralsCount = count("referralsCount"),
            referralCode = registeredReferralCode(text("referralCode")),
            referredBy = text("referredBy"),
            gender = text("gender").ifEmpty { "unspecified" },
            ownedAvatars = strSet("ownedAvatars"),
            ownedFrames = strSet("ownedFrames"),
            grantedThemes = strSet("grantedThemes"),
        )
    }
    fun headerName(u: ProfileUser) = u.communityName.ifEmpty { u.displayName ?: "" }.ifEmpty { HomeProfileChrome.tr("ملفك الشخصي") }

    /** Only the registered value read from the account; never derive an invitation from a UID. */
    fun registeredReferralCode(stored: String?): String =
        stored.orEmpty().trim().takeIf { Regex("^[A-Z0-9]{6,32}$").matches(it) }.orEmpty()

    fun claimReferralCode(input: String): String =
        input.trim().uppercase(java.util.Locale.ROOT).takeIf { Regex("^[A-Z0-9]{6,32}$").matches(it) }.orEmpty()

    /** Legacy derivation retained for old parity fixtures only; never used for a live invitation. */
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
