package eg.rafeeq.app.pro

import eg.rafeeq.app.i18n.ProTravelChrome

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
        add(ProRow("documents", ProTravelChrome.tr("مستندات الخزنة"), p.freeDocuments.toString(), ProTravelChrome.tr("لحد {proDocuments}", mapOf("proDocuments" to p.proDocuments))))
        add(ProRow("ai", ProTravelChrome.tr("أسئلة مساعد رفيق اليومية"), ProTravelChrome.tr("حد يومي"), ProTravelChrome.tr("حد أعلى")))
        add(ProRow("edit", ProTravelChrome.tr("تعديل منشوراتك في المجتمع"), ProTravelChrome.tr("أول 15 دقيقة"), ProTravelChrome.tr("في أي وقت")))
        add(ProRow("look", ProTravelChrome.tr("سمات وأفاتارات وإطارات وشارة PRO"), ProTravelChrome.tr("الأساسي"), ProTravelChrome.tr("الكل")))
    }

    /** Only the document limit is sold now; every kind answers with it. */
    fun limitMessage(kind: String, p: ProPolicy, health: Boolean, isPro: Boolean = false): String =
        ProTravelChrome.tr("الباقة المجانية بتحفظ {freeDocuments} مستند في الخزنة. مع الاشتراك لحد {proDocuments} مستند. مستنداتك الحالية بتفضل محفوظة.", mapOf("freeDocuments" to p.freeDocuments, "proDocuments" to p.proDocuments))

    fun benefits(proDocuments: Int = 40, health: Boolean): List<String> = buildList {
        add(ProTravelChrome.tr("مستندات أكتر في الخزنة (لحد {proDocuments}) مع فلتر حسب نوع المستند.", mapOf("proDocuments" to proDocuments)))
        add(ProTravelChrome.tr("حد يومي أعلى لأسئلة مساعد رفيق."))
        add(ProTravelChrome.tr("سمات ألوان وأفاتارات وإطارات حصرية، اسم متوهج، وشارة «رفيق Pro»."))
        add(ProTravelChrome.tr("تعديل منشوراتك في المجتمع في أي وقت (المجاني: أول 15 دقيقة بعد النشر)."))
    }

    // Plans stay visible for an active Pro user too, as renewal/extension; hiding them until
    // expiry left the user who most needs to renew with no plan to renew from. The caller
    // still hides payment while subscription state is loading.
    fun shouldShowPayment(isPro: Boolean = false, inRenewalGrace: Boolean = false): Boolean = true

    fun dataNote(p: ProPolicy, health: Boolean): String =
        ProTravelChrome.tr("بياناتك بتفضل محفوظة بعد انتهاء الاشتراك.")
}
