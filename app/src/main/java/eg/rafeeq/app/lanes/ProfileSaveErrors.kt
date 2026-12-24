package eg.rafeeq.app.lanes

import eg.rafeeq.app.i18n.LanesChrome

/**
 * The profile save answers with a sentence, not a code (`api/community.js`, `update_profile`), and
 * the screen was showing that sentence raw: fine in Arabic, and Arabic-only in English mode, where
 * the rest of the screen had already been translated (Muse's audit, 17 Dec 2026).
 *
 * Each known sentence maps to one app message, so English mode says it in English and a sentence
 * the app does not recognise becomes the generic refusal instead of leaking server Arabic into an
 * English screen. Matching is on the opening of the sentence, which is the part that names the
 * cause; the tail (lengths, dates) is not needed for the message.
 */
object ProfileSaveErrors {
    private val known: List<Pair<String, String>> = listOf(
        "تعذر تأكيد البروفايل الحالي" to "تعذر تأكيد البروفايل الحالي. مفيش تغيير اتحفظ.",
        "اكتب اسم عرض" to "اكتب الاسم اللي هيظهر للناس، من حرف لـ40 حرف. اسم واحد يكفي، ومش لازم الاسم الرسمي.",
        "الاسم الجديد لازم يكون" to "اسم المستخدم لازم يكون بالطول المسموح، حروف أو أرقام.",
        "اسم المستخدم غير صالح" to "اسم المستخدم لازم يكون بالطول المسموح، حروف أو أرقام.",
        "اسم المستخدم مستخدم بالفعل" to "الاسم ده متاخد بالفعل.",
        "اسم المستخدم محجوز" to "اسم المستخدم محجوز أو من الأسماء المحمية.",
        "تعذر تأكيد توافر اسم المستخدم" to "تعذر تأكيد اسم المستخدم دلوقتي. مفيش تغيير اتحفظ، جرّب تاني.",
        "تعذر تأكيد نسخة حجز الاسم السابق" to "تعذر تأكيد اسم المستخدم دلوقتي. مفيش تغيير اتحفظ، جرّب تاني.",
        "تعذر تأكيد حجز الاسم السابق" to "تعذر تأكيد اسم المستخدم دلوقتي. مفيش تغيير اتحفظ، جرّب تاني.",
        "الاسم أو اليوزرنيم" to "الاسم أو اسم المستخدم فيه كلمات غير مسموحة.",
        "الخلفية غير صالحة" to "الخلفية غير صالحة.",
        "الأصل مش منشور" to "الصورة أو الإطار ده مش متاح دلوقتي. حدّث التطبيق وجرّب تاني.",
        "الصورة الرمزية مش منشورة" to "الصورة أو الإطار ده مش متاح دلوقتي. حدّث التطبيق وجرّب تاني.",
        "الصورة الرمزية محتاجة" to "الصورة أو الإطار ده مش متاح دلوقتي. حدّث التطبيق وجرّب تاني.",
        "الإطار محتاج" to "الصورة أو الإطار ده مش متاح دلوقتي. حدّث التطبيق وجرّب تاني.",
        "مقدرناش نتأكد إن مكافأة" to "مقدرناش نتأكد من مكافأة الأصل ده. مفيش تغيير اتحفظ، جرّب تاني.",
        "الاسم أو بيانات الحساب اتغيرت" to "بيانات الحساب اتغيرت أثناء الحفظ. مفيش تغيير اتحفظ، حاول تاني.",
    )

    /** Arabic source message for the API's answer; the generic refusal when nothing matches. */
    fun key(raw: String?): String {
        val msg = raw?.trim().orEmpty()
        if (msg.isEmpty()) return "تعذر الحفظ"
        return known.firstOrNull { msg.startsWith(it.first) }?.second ?: "تعذر الحفظ"
    }

    /** What the screen shows: the mapped message in the chosen language. */
    fun text(raw: String?): String = LanesChrome.tr(key(raw))
}
