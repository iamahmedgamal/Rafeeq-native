// GENERATED from legacy src/utils/communityProfile.js by gen_profile.mjs. Do not edit by hand.
package eg.rafeeq.app.community

data class Avatar(val id: String, val label: String, val labelPlay: String, val gender: String, val bg: Long, val fg: Long, val accent: Long, val shape: String, val anim: String?, val proOnly: Boolean, val vipOnly: Boolean) {
    fun label(healthFeatures: Boolean) = if (healthFeatures) label else labelPlay
}
data class Frame(val id: String, val label: String, val labelPlay: String, val proOnly: Boolean, val vipOnly: Boolean) { fun label(h: Boolean) = if (h) label else labelPlay }
data class Emote(val id: String, val label: String, val labelPlay: String, val icon: String, val proOnly: Boolean, val vipOnly: Boolean) { fun label(h: Boolean) = if (h) label else labelPlay }
data class Tier(val id: String, val min: Int, val label: String)
data class BadgeDef(val id: String, val label: String, val labelPlay: String, val proOnly: Boolean) { fun label(h: Boolean) = if (h) label else labelPlay }
data class Room(val id: String, val label: String, val desc: String, val descPlay: String) { fun desc(h: Boolean) = if (h) desc else descPlay }
data class PostTag(val id: String, val label: String)
data class Gender(val id: String, val label: String)

object CommunityData {
    val AVATARS: List<Avatar> = listOf(
        Avatar("av_1", "قطة لطيفة", "قطة لطيفة", "unspecified", 0xFFE4F2EEL, 0xFF123F46L, 0xFF168B78L, "cat", null, false, false),
        Avatar("av_2", "كلب وفي", "كلب وفي", "unspecified", 0xFFFEF3C7L, 0xFF78350FL, 0xFFD97706L, "dog", null, false, false),
        Avatar("av_3", "باندا هادئ", "باندا هادئ", "unspecified", 0xFFEBF3F0L, 0xFF0F172AL, 0xFF168B78L, "panda", null, false, false),
        Avatar("av_4", "بومة حكيمة", "بومة حكيمة", "unspecified", 0xFFEDE9FEL, 0xFF4C1D95L, 0xFF8B5CF6L, "owl", null, false, false),
        Avatar("av_5", "ثعلب ذكي", "ثعلب ذكي", "unspecified", 0xFFFFEDD5L, 0xFF9A3412L, 0xFFF97316L, "fox", null, true, false),
        Avatar("av_6", "أسد شجاع", "أسد شجاع", "male", 0xFFFEF9C3L, 0xFF713F12L, 0xFFEAB308L, "lion", null, true, false),
        Avatar("av_7", "أرنب مرح", "أرنب مرح", "female", 0xFFFCE7F3L, 0xFF831843L, 0xFFEC4899L, "rabbit", null, true, false),
        Avatar("av_8", "كوالا لطيف", "كوالا لطيف", "unspecified", 0xFFDBEAFEL, 0xFF1E3A8AL, 0xFF3B82F6L, "koala", null, true, false),
        Avatar("av_9", "صقر مصري", "صقر مصري", "male", 0xFFCCFBF1L, 0xFF134E4AL, 0xFF14B8A6L, "falcon", null, true, false),
        Avatar("av_10", "بطريق ظريف", "بطريق ظريف", "unspecified", 0xFFE0F2FEL, 0xFF0C4A6EL, 0xFF0284C7L, "penguin", null, true, false),
        Avatar("av_11", "غزال رشيق", "غزال رشيق", "female", 0xFFFFE4E6L, 0xFF881337L, 0xFFF43F5EL, "deer", null, true, false),
        Avatar("av_12", "دب ودود", "دب ودود", "unspecified", 0xFFDCFCE7L, 0xFF14532DL, 0xFF22C55EL, "bear", null, true, false),
        Avatar("av_13", "جمل الصحراء", "جمل الصحراء", "male", 0xFFFEF3C7L, 0xFF92400EL, 0xFFF59E0BL, "camel", null, true, false),
        Avatar("av_14", "زهرة اللوتس", "زهرة اللوتس", "female", 0xFFFCE7F3L, 0xFF9D174DL, 0xFFEC4899L, "lotus", null, true, false),
        Avatar("av_15", "رائد فضاء", "رائد فضاء", "unspecified", 0xFFE0E7FFL, 0xFF1E1B4BL, 0xFF6366F1L, "astronaut", null, true, false),
        Avatar("av_16", "بوصلة المغامر", "بوصلة المغامر", "unspecified", 0xFFCCFBF1L, 0xFF115E59L, 0xFF0D9488L, "compass", null, true, false),
        Avatar("av_17", "شاب مصري", "شاب مصري", "male", 0xFFE5F2EEL, 0xFF123F46L, 0xFF168B78L, "h_man", null, false, false),
        Avatar("av_18", "شاب بالنظارة", "شاب بالنظارة", "male", 0xFFE0F2FEL, 0xFF123F46L, 0xFF0284C7L, "h_man_glasses", null, false, false),
        Avatar("av_19", "فتاة محجبة", "فتاة محجبة", "female", 0xFFFCE7F3L, 0xFF123F46L, 0xFF168B78L, "h_hijab", null, false, false),
        Avatar("av_20", "أم مصرية", "أم مصرية", "female", 0xFFFEF3C7L, 0xFF123F46L, 0xFFD97706L, "h_hijab2", null, true, false),
        Avatar("av_21", "فتاة عصرية", "فتاة عصرية", "female", 0xFFFFE4E6L, 0xFF123F46L, 0xFFE11D48L, "h_girl_hair", null, false, false),
        Avatar("av_22", "جد حكيم", "جد حكيم", "male", 0xFFF1F5F9L, 0xFF123F46L, 0xFF64748BL, "h_elder", null, false, false),
        Avatar("av_23", "جدة حنونة", "جدة حنونة", "female", 0xFFEDE9FEL, 0xFF123F46L, 0xFF7C3AEDL, "h_elder_f", null, true, false),
        Avatar("av_24", "مبدع تقني", "مبدع تقني", "male", 0xFFCCFBF1L, 0xFF123F46L, 0xFF0D9488L, "h_tech", null, true, false),
        Avatar("av_25", "مركب النيل (فلوكة)", "مركب النيل (فلوكة)", "unspecified", 0xFFE0F2FEL, 0xFF0C4A6EL, 0xFF0284C7L, "nile_felucca", null, true, false),
        Avatar("av_26", "فانوس التراث", "فانوس التراث", "unspecified", 0xFFFEF3C7L, 0xFF78350FL, 0xFFF59E0BL, "islamic_lantern", null, true, false),
        Avatar("av_27", "واحة النخيل", "واحة النخيل", "unspecified", 0xFFDCFCE7L, 0xFF14532DL, 0xFF16A34AL, "palm_oasis", null, true, false),
        Avatar("av_28", "قمة ذهبية", "قمة ذهبية", "unspecified", 0xFFFEF9C3L, 0xFF713F12L, 0xFFD97706L, "pharaoh_crown", null, true, false),
        Avatar("av_29", "طبيب العائلة", "طبيب العائلة", "unspecified", 0xFFCCFBF1L, 0xFF115E59L, 0xFF0D9488L, "doctor_care", null, true, false),
        Avatar("av_30", "مهندس البناء", "مهندس البناء", "unspecified", 0xFFFFEDD5L, 0xFF9A3412L, 0xFFEA580CL, "engineer_helmet", null, true, false),
        Avatar("av_pro_1", "أمير النيل (Pro)", "أمير النيل", "male", 0xFF123F46L, 0xFFF4B942L, 0xFFF59E0BL, "eg_man_1", "flame", true, false),
        Avatar("av_pro_2", "رائدة النور (Pro)", "رائدة النور", "female", 0xFF0B2529L, 0xFFF4B942L, 0xFF10B981L, "eg_hijab_1", "pulse", true, false),
        Avatar("av_pro_3", "مبدع رفيق (Pro)", "مبدع رفيق", "male", 0xFF1E293BL, 0xFF38BDF8L, 0xFFF4B942L, "eg_tech_man", "float", true, false),
        Avatar("av_pro_4", "نجمة المجتمع (رفيق Pro)", "نجمة المجتمع", "female", 0xFF451A03L, 0xFFFDE68AL, 0xFFF59E0BL, "eg_woman_1", "pulse", true, false),
        Avatar("av_pro_5", "حكيم العائلة (Pro)", "حكيم العائلة", "male", 0xFF064E3BL, 0xFFFDE68AL, 0xFF34D399L, "eg_elder_man", "float", true, false),
        Avatar("av_pro_6", "ست الكل (Pro)", "ست الكل", "female", 0xFF1E3A8AL, 0xFFF4B942L, 0xFF38BDF8L, "eg_elder_woman", "pulse", true, false),
        Avatar("av_pro_7", "فارس الأناقة (Pro)", "فارس الأناقة", "male", 0xFF3B0764L, 0xFFFDE047L, 0xFFC084FCL, "eg_man_glasses", "flame", true, false),
        Avatar("av_pro_8", "رفيقة الأسرة (Pro)", "رفيقة الأسرة", "female", 0xFF4C0519L, 0xFFFDE68AL, 0xFFFB7185L, "eg_hijab_2", "float", true, false),
        Avatar("av_31", "بنت بفيونكة", "بنت بفيونكة", "female", 0xFFFEF3C7L, 0xFF123F46L, 0xFFEC4899L, "h_girl_bow", null, false, false),
        Avatar("av_32", "شاب بدقن", "شاب بدقن", "male", 0xFFFFEDD5L, 0xFF123F46L, 0xFFEA580CL, "h_man_beard", null, true, false),
        Avatar("av_33", "ولد بكاب", "ولد بكاب", "male", 0xFFE0F2FEL, 0xFF123F46L, 0xFFDC2626L, "h_boy_cap", null, true, false),
        Avatar("av_34", "بنت شعر مجعد", "بنت شعر مجعد", "female", 0xFFCCFBF1L, 0xFF123F46L, 0xFF0D9488L, "h_girl_curly", null, true, false),
        Avatar("av_35", "بنت بوب", "بنت بوب", "female", 0xFFE0E7FFL, 0xFF123F46L, 0xFF6366F1L, "h_girl_bob", null, true, false),
        Avatar("av_vip_1", "تنين الزمرد (VIP)", "تنين الزمرد (VIP)", "unspecified", 0xFF022C22L, 0xFF34D399L, 0xFFF4B942L, "flame", "flame", true, true),
        Avatar("av_vip_2", "نجم المجرة (VIP)", "نجم المجرة (VIP)", "unspecified", 0xFF0F172AL, 0xFFE879F9L, 0xFF38BDF8L, "star", "float", true, true),
        Avatar("av_vip_3", "ذهبي VIP", "ذهبي VIP", "unspecified", 0xFF450A0AL, 0xFFFDE047L, 0xFFFB7185L, "crown", "flame", true, true),
        Avatar("av_vip_4", "سيف العدالة (VIP)", "سيف العدالة (VIP)", "unspecified", 0xFF172554L, 0xFF93C5FDL, 0xFFF4B942L, "shield", "pulse", true, true),
        Avatar("av_vip_5", "جوهرة القمر (VIP)", "جوهرة القمر (VIP)", "unspecified", 0xFF2E1065L, 0xFFF0ABFCL, 0xFFFDE68AL, "gem", "float", true, true),
        Avatar("av_vip_6", "شعار رفيق الذهبي (VIP)", "شعار رفيق الذهبي (VIP)", "unspecified", 0xFF123F46L, 0xFFF4B942L, 0xFFFFFFFFL, "star", "pulse", true, true)
    )
    val FRAMES: List<Frame> = listOf(
        Frame("default", "كلاسيكي", "كلاسيكي", false, false),
        Frame("emerald", "زمردي", "زمردي", false, false),
        Frame("achievement", "إطار الإنجاز", "إطار الإنجاز", false, false),
        Frame("gold", "ذهبي Pro", "ذهبي", true, false),
        Frame("flame", "متوهج Pro", "متوهج", true, false),
        Frame("vip_royal", "ذهبي VIP مخفي", "ذهبي VIP مخفي", true, true)
    )
    val EMOTES: List<Emote> = listOf(
        Emote("none", "بدون إيموت", "بدون إيموت", "", false, false),
        Emote("star", "نجمة", "نجمة", "★", false, false),
        Emote("crown", "وميض Pro", "وميض", "✧", true, false),
        Emote("flame", "شعلة Pro", "شعلة", "✦", true, false),
        Emote("vip_gem", "جوهرة VIP (مخفي)", "جوهرة VIP (مخفي)", "◆", true, true),
        Emote("vip_shield", "درع المؤسس (مخفي)", "درع المؤسس (مخفي)", "⛨", true, true)
    )
    val TIERS: List<Tier> = listOf(
        Tier("new", 0, "عضو جديد"),
        Tier("active", 25, "مشارك"),
        Tier("guide", 75, "مساهم"),
        Tier("expert", 200, "مرشد"),
        Tier("ambassador", 500, "قدوة")
    )
    val BADGES: Map<String, BadgeDef> = linkedMapOf(
        "first_post" to BadgeDef("first_post", "أول مشاركة", "أول مشاركة", false),
        "helper_5" to BadgeDef("helper_5", "مساعد نشط", "مساعد نشط", false),
        "best_answer" to BadgeDef("best_answer", "إجابة معتمدة", "إجابة معتمدة", false),
        "liked_10" to BadgeDef("liked_10", "محبوب المجتمع", "محبوب المجتمع", false),
        "top_expert" to BadgeDef("top_expert", "مرشد 200+", "مرشد 200+", false),
        "pro_supporter" to BadgeDef("pro_supporter", "رفيق Pro", "عضو مميز", false),
        "vip_founder" to BadgeDef("vip_founder", "VIP مميز", "VIP مميز", false),
        "organized" to BadgeDef("organized", "منظم", "منظم", false),
        "family_companion" to BadgeDef("family_companion", "رفيق الأسرة", "رفيق الأسرة", false),
        "explorer" to BadgeDef("explorer", "مستكشف", "مستكشف", false),
        "pro_leader" to BadgeDef("pro_leader", "قائد ملهم Pro", "قائد ملهم", true),
        "pro_impact" to BadgeDef("pro_impact", "صانع أثر Pro", "صانع أثر", true)
    )
    val ROOMS: List<Room> = listOf(
        Room("services", "ورقك ومصالحك", "الأوراق والرسوم وخطوات المكاتب والخدمات الحكومية وتجارب الناس فيها", "الأوراق والرسوم وخطوات المكاتب والخدمات الحكومية وتجارب الناس فيها"),
        Room("transit", "مواصلاتك", "مترو وقطارات وسوبر جيت وميكروباص: الطرق والزحمة والأسعار والتحديثات", "مترو وقطارات وسوبر جيت وميكروباص: الطرق والزحمة والأسعار والتحديثات")
    )
    val POST_TAGS: List<PostTag> = listOf(
        PostTag("question", "استفسار"),
        PostTag("experience", "تجربة ناجحة"),
        PostTag("warning", "تحذير"),
        PostTag("fee_update", "تحديث رسوم")
    )
    val GENDERS: List<Gender> = listOf(
        Gender("male", "ذكر"),
        Gender("female", "أنثى"),
        Gender("unspecified", "يفضل عدم التحديد")
    )
    const val POINTS_POST = 1; const val POINTS_COMMENT = 1; const val POINTS_LIKE = 5
    const val POINTS_BEST_ANSWER = 20; const val DAILY_ACTION_CAP = 10; const val DAILY_LIKE_CAP = 25
}

/** GENERATED from legacy usernames.js RESERVED_USERNAMES. */
val RESERVED_USERNAMES: List<String> = listOf(
    "rafeeq",
    "rafeeqapp",
    "rafeeq_app",
    "rafeeqeg",
    "rafeeq_eg",
    "app_rafeeq",
    "rafeeq_official",
    "rafeeq_team",
    "rafeeq_support",
    "admin",
    "administrator",
    "administration",
    "admins",
    "superadmin",
    "super_admin",
    "root",
    "system",
    "sysadmin",
    "owner",
    "founder",
    "ceo",
    "support",
    "support_team",
    "support_admin",
    "help",
    "helpdesk",
    "help_desk",
    "customer_support",
    "service",
    "staff",
    "staff_team",
    "team",
    "mod",
    "mods",
    "moderator",
    "moderation",
    "official",
    "official_team",
    "verified",
    "verification",
    "security",
    "safety",
    "trust",
    "abuse",
    "contact",
    "info",
    "mail",
    "email",
    "notifications",
    "notification",
    "noreply",
    "no_reply",
    "bot",
    "api",
    "app",
    "www",
    "web",
    "website",
    "login",
    "logout",
    "signup",
    "register",
    "account",
    "accounts",
    "profile",
    "settings",
    "billing",
    "payment",
    "payments",
    "refund",
    "refunds",
    "free",
    "pro",
    "vip",
    "premium",
    "gold",
    "platinum",
    "diamond",
    "legend",
    "champion",
    "king",
    "queen",
    "elite",
    "top",
    "best",
    "one",
    "qwerty",
    "asdfgh",
    "zxcvbn",
    "abcdef",
    "abc123",
    "123abc",
    "allah",
    "quran",
    "alquran",
    "azhar",
    "alazhar",
    "al_azhar",
    "dar_alifta",
    "daralifta",
    "dar_al_ifta",
    "mufti",
    "egypt",
    "masr",
    "egypt_gov",
    "egypt_government",
    "government",
    "gov",
    "ministry",
    "moi",
    "police",
    "passports",
    "civil_registry",
    "cairo_governorate"
)
