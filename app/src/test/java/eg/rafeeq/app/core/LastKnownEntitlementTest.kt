package eg.rafeeq.app.core

import eg.rafeeq.app.pro.ProLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A garbled `expiresAt` is an unknown subscription, not an expired one (Ahmed, 24 Dec): the device answers with the
 * last state it read cleanly and asks the server again, so a paying subscriber never loses Pro to one bad write.
 */
class LastKnownEntitlementTest {

    private val now = 1_796_419_800_000L
    private val day = 86_400_000L

    @Test fun unparsableExpiryIsUnknownNotFree() {
        val doc = SubscriptionDocs.from(
            mapOf("tier" to "pro", "status" to "active", "expiresAt" to "not-a-date"),
        )
        assertTrue("field present but unreadable must say so", doc.expiresUnreadable)
        assertFalse("and must not claim there is no expiry field", doc.hasExpiresAt)
        // Without anything remembered the status cannot be computed as Pro - but it is also not the answer:
        // the reader leaves `resolved` false instead of storing this as "free".
        assertFalse(ProLogic.computeSubscriptionStatus(doc, now).isPro)
    }

    @Test fun unreadableExpiryKeepsTheLastKnownState() {
        val lastKnown = SubscriptionDocs.from(mapOf("tier" to "pro", "status" to "active", "expiresAt" to now + 10 * day))
        val garbled = SubscriptionDocs.from(mapOf("tier" to "pro", "status" to "active", "expiresAt" to "not-a-date"))
        val merged = LastKnownEntitlement.effective(garbled, lastKnown)
        assertEquals(now + 10 * day, merged.expiresAtMs)
        assertTrue("the remembered expiry counts as an expiry", merged.hasExpiresAt)
        assertFalse(merged.expiresUnreadable)
        assertTrue("a subscriber inside their paid window stays Pro", ProLogic.computeSubscriptionStatus(merged, now).isPro)
    }

    @Test fun aCleanReadIsNeverOverwrittenByTheFallback() {
        val clean = SubscriptionDocs.from(mapOf("tier" to "pro", "status" to "active", "expiresAt" to now + 2 * day))
        val lastKnown = SubscriptionDocs.from(mapOf("tier" to "pro", "status" to "active", "expiresAt" to now + 30 * day))
        val merged = LastKnownEntitlement.effective(clean, lastKnown)
        assertEquals("a readable expiry wins over the remembered one", now + 2 * day, merged.expiresAtMs)
        assertFalse(clean.expiresUnreadable)
    }

    @Test fun nothingRememberedLeavesTheDocumentAlone() {
        val garbled = SubscriptionDocs.from(mapOf("tier" to "pro", "status" to "active", "expiresAt" to 12345))
        assertEquals(garbled, LastKnownEntitlement.effective(garbled, null))
    }
    @Test fun anotherAccountsLateAnswerNeverBelongsToTheCurrentUser() {
        assertTrue(EntitlementOwner.matches("owner-a", "owner-a"))
        assertFalse(EntitlementOwner.matches("owner-a", "owner-b"))
        assertFalse(EntitlementOwner.matches("owner-a", null))
        assertFalse(EntitlementOwner.matches(null, null))
    }
}
