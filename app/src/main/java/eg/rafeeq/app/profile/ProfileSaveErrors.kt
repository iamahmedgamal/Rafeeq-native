package eg.rafeeq.app.profile

import eg.rafeeq.app.i18n.HomeProfileChrome

/**
 * Profile-save failures are identified by the server's stable `code`, never by
 * matching Arabic message text: a server wording change must not silently
 * break the mapping. Unknown codes and legacy text-only responses fall back
 * to one generic translated message; raw server text is never shown.
 * Callers pass only the response's `code` field (ProfileLane does); the
 * server's `error`/`message` text is never read, matched, or displayed.
 * Guard: scripts/pre-push-check.py section 3 (stable-code keys, no text
 * matching, every message key present in HomeProfileChrome).
 */
object ProfileSaveErrors {
    private val KEYS = mapOf(
        "profile_unconfirmed" to "تعذر تأكيد البروفايل الحالي. مفيش تغيير اتحفظ.",
        "username_length" to "الاسم الجديد لازم يكون من {min} إلى 20 حرف أو رقم. الاسم الحالي المخصص من الإدارة ممكن يفضل زي ما هو.",
        "display_name_length" to "اكتب الاسم اللي هيظهر للناس، من حرف لـ40 حرف. اسم واحد يكفي، ومش لازم الاسم الرسمي. اسم واحد يكفي، ومش لازم الاسم الرسمي.",
        "background_invalid" to "الخلفية غير صالحة.",
        "asset_unpublished_or_pro" to "الصورة أو الإطار ده مش متاح دلوقتي. حدّث التطبيق وجرّب تاني.",
        "asset_reward_unconfirmed" to "مقدرناش نتأكد إن الصورة أو الإطار ده ساري. مفيش تغيير اتحفظ، جرّب تاني.",
        "avatar_unpublished" to "الصورة الرمزية مش منشورة.",
        "avatar_not_allowed" to "الصورة الرمزية محتاجة صلاحية أو مكافأة سارية.",
        "frame_not_allowed" to "الإطار محتاج صلاحية أو مكافأة سارية.",
        "name_not_allowed" to "الاسم أو اليوزرنيم يحتوي على كلمات غير مسموحة",
        "username_reserved" to "اسم المستخدم محجوز للإدارة أو من الأسماء المميزة المحمية.",
        "username_invalid" to "اسم المستخدم غير صالح. مسح الاسم الحالي مش متاح من هنا.",
        "username_taken" to "اسم المستخدم مستخدم بالفعل أو ملكيته محتاجة مراجعة.",
        "username_unconfirmed" to "تعذر تأكيد توافر اسم المستخدم. مفيش تغيير اتحفظ.",
        "username_previous_unconfirmed" to "تعذر تأكيد حجز الاسم السابق. مفيش تغيير اتحفظ.",
        "profile_changed" to "الاسم أو بيانات الحساب اتغيرت أثناء الحفظ. مفيش تغيير جزئي اتحفظ، حاول تاني.",
    )

    fun message(code: String?, minUsernameLen: Int? = null): String {
        val key = code?.trim()?.let { KEYS[it] } ?: return HomeProfileChrome.tr("تعذر الحفظ")
        return if (minUsernameLen != null) HomeProfileChrome.tr(key, mapOf("min" to minUsernameLen.toString()))
        else HomeProfileChrome.tr(key)
    }
}
