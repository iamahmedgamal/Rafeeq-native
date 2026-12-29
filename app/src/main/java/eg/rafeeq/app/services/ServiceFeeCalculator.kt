package eg.rafeeq.app.services

/**
 * Pure fee calculator for government services (Item 10):
 * extracts numeric EGP amounts ONLY from verified [ServiceFee] rows already in the catalog
 * and sums the items the user selects. Rows without a clear numeric amount are skipped.
 */
object ServiceFeeCalculator {
    data class PricedFee(val index: Int, val label: String, val amountEgp: Double, val rawPrice: String)

    private val NUMBER = Regex("""(\d[\d,٬]*(?:\.\d+)?)""")

    fun parseAmountEgp(price: String?): Double? {
        if (price.isNullOrBlank()) return null
        val latin = buildString(price.length) {
            for (ch in price) {
                append(
                    when (ch) {
                        in '٠'..'٩' -> (ch - '٠' + '0'.code).toChar()
                        in '۰'..'۹' -> (ch - '۰' + '0'.code).toChar()
                        else -> ch
                    }
                )
            }
        }
        val m = NUMBER.find(latin) ?: return null
        val cleaned = m.groupValues[1].replace(",", "").replace("٬", "")
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    }

    fun extractPriced(fees: List<ServiceFee>): List<PricedFee> = fees.mapIndexedNotNull { idx, fee ->
        val amt = parseAmountEgp(fee.price) ?: return@mapIndexedNotNull null
        val label = fee.label.trim().takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
        PricedFee(idx, label, amt, fee.price!!.trim())
    }

    fun total(priced: List<PricedFee>, selectedIndices: Set<Int>): Double =
        priced.filter { it.index in selectedIndices }.sumOf { it.amountEgp }
}
