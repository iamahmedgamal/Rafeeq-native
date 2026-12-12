package eg.rafeeq.app.pro

import eg.rafeeq.app.pro.billing.OfferOption
import eg.rafeeq.app.pro.billing.pickOffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The offer the «اشترك» button buys is the named base plan's default offer, never whichever entry Play listed first.
 */
class PlayOfferPickTest {
    private fun offer(basePlanId: String, tags: List<String> = emptyList(), period: String = "P1M") =
        OfferOption(basePlanId = basePlanId, offerToken = "token-$basePlanId", offerTags = tags,
            formattedPrice = "EGP 99.99", billingPeriodIso = period)

    @Test fun theNamedBasePlanIsChosenEvenWhenAnotherIsListedFirst() {
        val picked = pickOffer(listOf(offer("yearly", period = "P1Y"), offer("quarterly", period = "P3M")), "quarterly")
        assertEquals("quarterly", picked?.basePlanId)
        assertEquals("P3M", picked?.billingPeriodIso)
    }

    @Test fun theDefaultOfferWinsOverATaggedOne() {
        val picked = pickOffer(
            listOf(offer("monthly", tags = listOf("intro")), offer("monthly")),
            "monthly",
        )
        assertEquals("the untagged offer is the plan's own", "token-monthly", picked?.offerToken)
    }

    @Test fun aBasePlanPlayDidNotReturnIsNotReplacedByAnother() {
        assertNull("no fallback to another base plan", pickOffer(listOf(offer("monthly")), "quarterly"))
        assertNull("no fallback to an empty list", pickOffer(emptyList(), "monthly"))
    }

    @Test fun twoTaggedOffersAndNoDefaultIsNotAGuess() {
        assertNull(
            "two non-default offers cannot be told apart, so nothing is sold",
            pickOffer(listOf(offer("monthly", tags = listOf("a")), offer("monthly", tags = listOf("b"))), "monthly"),
        )
    }
}
