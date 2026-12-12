package eg.rafeeq.app.pro

import eg.rafeeq.app.pro.billing.OfferInfo
import eg.rafeeq.app.pro.billing.PlayOfferPick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The base plan is the term, and the term is what a person pays for. These pin the rule that replaced
 * `subscriptionOfferDetails.first()`: the offer is matched against the base plan the Console confirms, never taken
 * because it happened to be listed first, and never taken because it was the only one.
 */
class PlayOfferPickTest {
    private fun offer(basePlanId: String, renewing: Boolean = true, period: String = "P1M") =
        OfferInfo(basePlanId = basePlanId, offerToken = "token-$basePlanId", billingPeriodIso = period,
            formattedPrice = "EGP 39.99", autoRenewing = renewing)

    @Test fun theConfirmedBasePlanIsTheOneChosenEvenWhenAnotherIsListedFirst() {
        val offers = listOf(offer("intro-month"), offer("quarterly-3m", period = "P3M"))
        assertEquals("quarterly-3m", PlayOfferPick.pick(offers, "quarterly-3m")?.basePlanId)
        assertEquals("P3M", PlayOfferPick.pick(offers, "quarterly-3m")?.billingPeriodIso)
    }

    @Test fun aProductWithNoConfirmedBasePlanIsNotOfferedAtAll() {
        assertNull("an unset base plan is not a licence to take the first offer", PlayOfferPick.pick(listOf(offer("monthly")), null))
        assertNull(PlayOfferPick.pick(listOf(offer("monthly")), ""))
        assertNull(PlayOfferPick.pick(listOf(offer("monthly"), offer("yearly", period = "P1Y")), null))
    }

    @Test fun aBasePlanPlayDoesNotListIsNotGuessed() {
        assertNull(PlayOfferPick.pick(listOf(offer("monthly"), offer("yearly")), "quarterly-3m"))
    }

    @Test fun aBasePlanThatDoesNotRenewIsNotSoldAsASubscription() {
        assertNull(PlayOfferPick.pick(listOf(offer("prepaid", renewing = false)), "prepaid"))
    }

    @Test fun nothingIsOfferedWhenPlayReturnsNothing() {
        assertNull(PlayOfferPick.pick(emptyList(), "monthly"))
    }
}
