package eg.rafeeq.app.services

/**
 * Formats a WhatsApp-ready plain-text summary of a government service from verified catalog fields only
 * (title, required docs, steps, verified fees, official source, review date). Never invents missing fields.
 */
object ServiceShareSummary {
    fun format(
        service: GovernmentService,
        docs: List<String>,
        steps: List<String>,
        fees: List<ServiceFee>,
        variantLabel: String? = null,
    ): String = buildString {
        append(service.name.trim())
        if (!variantLabel.isNullOrBlank()) append(" — ").append(variantLabel.trim())
        append("\n")

        val cleanDocs = docs.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanDocs.isNotEmpty()) {
            append("\nالأوراق المطلوبة:\n")
            cleanDocs.forEach { append("• ").append(it).append("\n") }
        }

        val cleanSteps = steps.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanSteps.isNotEmpty()) {
            append("\nالخطوات:\n")
            cleanSteps.forEachIndexed { idx, step -> append("${idx + 1}. ").append(step).append("\n") }
        }

        val verifiedFees = fees.filter { !it.price.isNullOrBlank() && it.label.isNotBlank() }
        if (verifiedFees.isNotEmpty()) {
            append("\nالرسوم المعلنة:\n")
            verifiedFees.forEach { append("• ").append(it.label.trim()).append(": ").append(it.price!!.trim()).append("\n") }
        }

        val srcName = service.sourceTitle.trim().takeIf { it.isNotEmpty() && !it.startsWith("http") }
        val srcUrl = service.link.ifBlank { service.sourceUrl }.trim().takeIf { it.startsWith("http") }
        if (srcName != null || service.checkedAt.isNotBlank() || srcUrl != null) {
            append("\n")
            if (srcName != null) append("المصدر: ").append(srcName).append("\n")
            if (service.checkedAt.isNotBlank()) append("آخر مراجعة: ").append(service.checkedAt.trim()).append("\n")
            if (srcUrl != null) append(srcUrl).append("\n")
        }
    }.trim()
}
