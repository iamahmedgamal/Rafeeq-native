package eg.rafeeq.app.pro

/** Entitlement policy (utils/entitlements.js ENTITLEMENT_DEFAULTS). Live values come from remote config later. */
data class ProPolicy(
    val freeChildren: Int = 1, val proMembers: Int = 12, val freeDocuments: Int = 1, val proDocuments: Int = 40,
    val documentMiB: Int = 6, val vaultMiB: Int = 150, val freeReminders: Int = 2, val proReminders: Int = 30, val reminderGraceDays: Int = 7,
    val renewalGraceHours: Int = 48,
)

data class ProRow(val id: String, val label: String, val free: String, val pro: String)

/** Port of utils/proCopy.js. `health` is HEALTH_FEATURES (false on the Play build). Arabic only: the app forces lang 'ar'. */
object ProCopy {
    fun comparisonRows(p: ProPolicy, health: Boolean): List<ProRow> = buildList {
        if (health) add(ProRow("members", "ملفات الأسرة", "${p.freeChildren} طفل", "لحد ${p.proMembers} فرد"))
        add(ProRow("documents", "مستندات الخزنة", p.freeDocuments.toString(), "لحد ${p.proDocuments}"))
        if (health) {
            add(ProRow("meds", "تذكيرات الدواء النشطة", p.freeReminders.toString(), "لحد ${p.proReminders}"))
            add(ProRow("share", "مشاركة الأسرة مع شريكك", "-", "متاحة"))
        }
        add(ProRow("ai", "أسئلة مساعد رفيق اليومية", "حد يومي", "حد أعلى"))
        add(ProRow("edit", "تعديل منشوراتك في المجتمع", "أول 15 دقيقة", "في أي وقت"))
        add(ProRow("report", "تقرير مصروفات شهري PDF وتصدير CSV", "-", "متاح"))
        // «أشكال إضافية لبطاقات رفيق» — restored for parity with proCopy.js (the Pro table carries it in both
        // builds, and benefits() already advertises the card designs). The card screen itself is still held back;
        // the row sells the designs, not the screen, so it stays.
        add(ProRow("cards", "أشكال إضافية لبطاقات رفيق", "الكلاسيك", "ذهبي، زمردي، ليلي"))
        add(ProRow("look", "سمات وأفاتارات وإطارات وشارة PRO", "الأساسي", "الكل"))
    }

    /** kind: child, member, medication, document. Unknown kinds fall back like the JS (child, then document). */
    fun limitMessage(kind: String, p: ProPolicy, health: Boolean, isPro: Boolean = false): String {
        val key = if (isPro && kind == "child") "member" else kind
        val doc = if (health) "الباقة المجانية بتحفظ ${p.freeDocuments} مستند في الخزنة. مع رفيق Pro لحد ${p.proDocuments} مستند. مستنداتك الحالية بتفضل محفوظة."
        else "الباقة المجانية بتحفظ ${p.freeDocuments} مستند في الخزنة. مع الاشتراك لحد ${p.proDocuments} مستند. مستنداتك الحالية بتفضل محفوظة."
        if (!health) return doc // the Play build has only the document text, every kind falls back to it
        return when (key) {
            "child" -> "وصلت لحد ملفات الأسرة المجانية (${p.freeChildren} طفل). مع رفيق Pro تضيف لحد ${p.proMembers} فرد. بياناتك الحالية بتفضل محفوظة."
            "member" -> "وصلت لحد ملفات الأسرة في باقتك (${p.proMembers} فرد)."
            "medication" -> "وصلت لحد تذكيرات الدواء النشطة (${p.freeReminders} في المجاني). مع رفيق Pro لحد ${p.proReminders}. تقدر كمان توقف جدول انتهى."
            "document" -> doc
            else -> limitMessage("child", p, health, false)
        }
    }

    fun benefits(proDocuments: Int = 40, health: Boolean): List<String> = buildList {
        if (health) add("مشاركة الأسرة مع شريكك، وأفراد أكتر في الملفات.")
        add(if (health) "مستندات أكتر في الخزنة (لحد $proDocuments) وجداول أدوية أكتر، مع فلتر حسب نوع المستند." else "مستندات أكتر في الخزنة (لحد $proDocuments) مع فلتر حسب نوع المستند.")
        add("حد يومي أعلى لأسئلة مساعد رفيق.")
        add("سمات ألوان وأفاتارات وإطارات حصرية، اسم متوهج، وشارة «رفيق Pro».")
        add("أشكال إضافية لبطاقات رفيق (ذهبي، زمردي، ليلي).")
        add("تعديل منشوراتك في المجتمع في أي وقت (المجاني: أول 15 دقيقة بعد النشر).")
        add(if (health) "تصدير مصروفاتك كملف CSV وتقرير PDF شهري، وتقرير PDF للتطعيمات والنمو، ونسخة احتياطية مشفرة للأسرة والمصروفات." else "تصدير مصروفاتك كملف CSV وتقرير PDF شهري، ونسخة احتياطية مشفرة للمصروفات.")
    }

    fun shouldShowPayment(isPro: Boolean = false, inRenewalGrace: Boolean = false): Boolean = !isPro || inRenewalGrace

    fun dataNote(p: ProPolicy, health: Boolean): String =
        if (!health) "بياناتك بتفضل محفوظة بعد انتهاء الاشتراك."
        else "بياناتك بتفضل محفوظة بعد انتهاء الاشتراك. جداول الأدوية الإضافية ليها فترة انتقالية ${p.reminderGraceDays} أيام."
}
