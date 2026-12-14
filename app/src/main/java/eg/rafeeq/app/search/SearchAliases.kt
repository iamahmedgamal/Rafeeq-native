package eg.rafeeq.app.search

/**
 * The words people actually type, mapped to the corpus rows they mean.
 *
 * The app already knows these equivalences: AssistantGuidance matches «باسبور», «فيش» and «توكيل» to the same service
 * ids to answer an offline question. Reusing that vocabulary here is the app's own data, not new content. A term that
 * means more than one row maps to all of them, and the screen shows every match rather than picking one; a term whose
 * row is not in the corpus resolves to nothing, because the search only ever returns items that exist.
 */
object SearchAliases {
    val MAP: Map<String, List<String>> = mapOf(
        // national ID
        "بطاقتي" to listOf("service:id-card", "service:id-lost", "service:address-change"),
        "رقم قومي" to listOf("service:id-card", "service:id-lost"),
        "سجل مدني" to listOf("service:id-card", "service:post-services"),
        "بطاقه" to listOf("service:id-card", "service:id-lost"),
        // the cards that are not the national ID
        "تموين" to listOf("service:ration-card", "service:ration-card-service", "service:dg-dad3427d"),
        "ضريب" to listOf("service:tax-card", "service:tax-card-extract"),
        // travel documents
        "باسبور" to listOf("service:passport"),
        "جواز" to listOf("service:passport"),
        "فيش" to listOf("service:criminal-record"),
        "تشبيه" to listOf("service:criminal-record"),
        "توكيل" to listOf("service:notary"),
        "شهر عقاري" to listOf("service:notary"),
        "تحركات" to listOf("service:travel-movements-cert"),
        "اقامه" to listOf("service:address-change"),
        // colloquial / typo variants (Instinct 2026-12-13)
        "رخصة" to listOf("service:lost-driving-license"),
        "الرخص" to listOf("service:lost-driving-license"),
        "بطاقة" to listOf("service:id-card", "service:id-lost"),
        "تجديد" to listOf("service:id-card", "service:passport", "service:lost-driving-license"),
        "جديد" to listOf("service:id-card", "service:passport")
    )
}
