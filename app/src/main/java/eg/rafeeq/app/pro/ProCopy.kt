package eg.rafeeq.app.pro

/** Entitlement policy (utils/entitlements.js ENTITLEMENT_DEFAULTS). Live values come from remote config later. */
data class ProPolicy(
    val freeChildren: Int = 1, val proMembers: Int = 12, val freeDocuments: Int = 1, val proDocuments: Int = 40,
    val documentMiB: Int = 6, val vaultMiB: Int = 150, val freeReminders: Int = 2, val proReminders: Int = 30, val reminderGraceDays: Int = 7,
    val renewalGraceHours: Int = 48,
)

data class ProRow(val id: String, val label: String, val free: String, val pro: String)

/**
 * Pro sales copy. Only features that exist in the app may appear here
 * (Muse review 2026-12-14): the CSV export, the monthly PDF report, the
 * gold/emerald/night card designs and the encrypted expenses backup were
 * removed because none of them is built, and the family/medication rows
 * were removed because «بيتك»/medical is cancelled in both variants
 * (Ahmed, 2026-12-13). The `health` parameter stays for call-site
 * compatibility and no longer changes the copy.
 */
object ProCopy {
    fun comparisonRows(p: ProPolicy, health: Boolean): List<ProRow> = buildList {
        add(ProRow("documents", "مستندات الخزنة", p.freeDocuments.toString(), "لحد ${p.proDocuments}"))
        add(ProRow("ai", "أسئلة مساعد رفيق اليومية", "حد يومي", "حد أعلى"))
        add(ProRow("edit", "تعديل منشوراتك في المجتمع", "أول 15 دقيقة", "في أي وقت"))
        add(ProRow("look", "سمات وأفاتارات وإطارات وشارة PRO", "الأساسي", "الكل"))
    }

    /** Only the document limit is sold now; every kind answers with it. */
    fun limitMessage(kind: String, p: ProPolicy, health: Boolean, isPro: Boolean = false): String =
        "الباقة المجانية بتحفظ ${p.freeDocuments} مستند في الخزنة. مع الاشتراك لحد ${p.proDocuments} مستند. مستنداتك الحالية بتفضل محفوظة."

    fun benefits(proDocuments: Int = 40, health: Boolean): List<String> = buildList {
        add("مستندات أكتر في الخزنة (لحد $proDocuments) مع فلتر حسب نوع المستند.")
        add("حد يومي أعلى لأسئلة مساعد رفيق.")
        add("سمات ألوان وأفاتارات وإطارات حصرية، اسم متوهج، وشارة «رفيق Pro».")
        add("تعديل منشوراتك في المجتمع في أي وقت (المجاني: أول 15 دقيقة بعد النشر).")
    }

    fun shouldShowPayment(isPro: Boolean = false, inRenewalGrace: Boolean = false): Boolean = !isPro || inRenewalGrace

    fun dataNote(p: ProPolicy, health: Boolean): String =
        "بياناتك بتفضل محفوظة بعد انتهاء الاشتراك."
}
