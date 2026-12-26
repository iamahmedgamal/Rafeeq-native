package eg.rafeeq.app.products

/** User's request for human review, never a product classification. */
object ProductReviewIntent {
    val labels = linkedMapOf(
        "boycott_review" to "مراجعة المقاطعة",
        "alternative" to "اقتراح بديل",
        "unsure" to "مش متأكد",
    )
    const val ALTERNATIVE_MAX = 120

    fun problem(intent: String?, alternativeTo: String): String? = when {
        intent == null -> if (alternativeTo.isNotBlank()) "اختار نوع مراجعة المنتج" else null
        intent !in labels -> "اختار نوع مراجعة المنتج"
        intent == "alternative" && alternativeTo.trim().length !in 2..ALTERNATIVE_MAX -> "اكتب اسم المنتج اللي البديل مقترح ليه"
        else -> null
    }

    fun note(intent: String, alternativeTo: String): String {
        val label = labels.getValue(intent)
        return "طلب المستخدم للمراجعة: $label" +
            if (intent == "alternative") " — بديل عن: " + alternativeTo.trim() else ""
    }
}
