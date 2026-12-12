package eg.rafeeq.app.pro.billing

/**
 * One subscription offer as Play reports it, reduced to what choosing needs. `basePlanId` is Play's identifier for the
 * term inside the product; `offerToken` is what a purchase has to be launched with.
 */
data class OfferInfo(
    val basePlanId: String,
    val offerToken: String,
    val billingPeriodIso: String?,
    val formattedPrice: String,
    val autoRenewing: Boolean,
)

object PlayOfferPick {
    /**
     * The offer to show and to launch for a product.
     *
     * The base plan is the term, and the term is the thing a person is buying, so it is matched exactly against what
     * the Play Console says the product has (`wantedBasePlanId`, never guessed in code). There is deliberately no
     * "only one offer, take it" fallback: a product Play reports with a single offer today can gain an intro or a
     * second base plan in the Console tomorrow, and a fallback would quietly sell that instead. No confirmed base plan
     * means the product is not offerable, and the screen says so instead of guessing.
     */
    fun pick(offers: List<OfferInfo>, wantedBasePlanId: String?): OfferInfo? {
        val wanted = wantedBasePlanId?.trim().orEmpty()
        if (wanted.isEmpty() || offers.isEmpty()) return null
        val named = offers.firstOrNull { it.basePlanId == wanted } ?: return null
        return named.takeIf { it.autoRenewing }
    }
}
