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
        "بطاقتي" to listOf("services:id-card", "services:id-lost", "services:address-change"),
        "رقم قومي" to listOf("services:id-card", "services:id-lost"),
        "سجل مدني" to listOf("services:id-card", "services:post-services"),
        "بطاقه" to listOf("services:id-card", "services:id-lost"),
        // the cards that are not the national ID
        "تموين" to listOf("services:ration-card", "services:ration-card-service", "services:dg-dad3427d"),
        "ضريب" to listOf("services:tax-card", "services:tax-card-extract"),
        // travel documents
        "باسبور" to listOf("services:passport"),
        "جواز" to listOf("services:passport"),
        "فيش" to listOf("services:criminal-record"),
        "تشبيه" to listOf("services:criminal-record"),
        "توكيل" to listOf("services:notary"),
        "شهر عقاري" to listOf("services:notary"),
        "تحركات" to listOf("services:travel-movements-cert"),
        "اقامه" to listOf("services:address-change"),
        // colloquial / typo variants (Instinct 2026-12-13)
        "رخصة" to listOf("services:lost-driving-license"),
        "الرخص" to listOf("services:lost-driving-license"),
        "بطاقة" to listOf("services:id-card", "services:id-lost"),
        "تجديد" to listOf("services:id-card", "services:passport", "services:lost-driving-license"),
        "جديد" to listOf("services:id-card", "services:passport")
    )
}
