package eg.rafeeq.app.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** utils/tickets.js and the form rules at App.jsx:837-852, checked against the legacy expressions. */
class TicketRulesTest {

    @Test fun statusVocabularyIsLegacy() {
        assertEquals("قيد المراجعة", TicketRules.statusMeta("open").label)
        assertEquals(TicketTone.GOLD, TicketRules.statusMeta("open").tone)
        assertEquals("تم الرد", TicketRules.statusMeta("answered").label)
        assertEquals(TicketTone.EMERALD, TicketRules.statusMeta("answered").tone)
        assertEquals("مقفولة", TicketRules.statusMeta("closed").label)
        assertEquals(TicketTone.NEUTRAL, TicketRules.statusMeta("closed").tone)
        // getTicketStatusMeta falls back to open for anything it does not know, including a missing value.
        assertEquals("open", TicketRules.statusMeta("weird").key)
        assertEquals("open", TicketRules.statusMeta(null).key)
    }

    @Test fun kindsAreTheSelectOptions() {
        assertEquals(
            listOf("اقتراح خدمة", "مشكلة في التطبيق", "معلومة غلط", "استفسار", "أخرى"),
            TicketRules.KINDS
        )
        assertEquals(TicketRules.DEFAULT_KIND, TicketRules.KINDS.first())
    }

    @Test fun closedTicketsTakeNoReply() {
        assertTrue(TicketRules.canReply("open"))
        assertTrue(TicketRules.canReply("answered"))
        assertFalse(TicketRules.canReply("closed"))
        // Legacy's guard is `ticket.status !== 'closed'`; a ticket object without a status still replies.
        assertTrue(TicketRules.canReply(null))
    }

    @Test fun formNeedsNameAddressAndMessage() {
        assertEquals(TicketRules.FORM_ERROR, TicketRules.validate("", "a@b.c", "نص"))
        assertEquals(TicketRules.FORM_ERROR, TicketRules.validate("   ", "a@b.c", "نص"))
        assertEquals(TicketRules.FORM_ERROR, TicketRules.validate("أحمد", "ahmed.example.com", "نص"))
        assertEquals(TicketRules.FORM_ERROR, TicketRules.validate("أحمد", "a@b.c", ""))
        assertEquals(TicketRules.FORM_ERROR, TicketRules.validate("أحمد", "a@b.c", "  "))
        assertNull(TicketRules.validate("أحمد", "a@b.c", "نص"))
        // An @ anywhere is enough for legacy, so an address it would accept must not be rejected here.
        assertNull(TicketRules.validate("أحمد", "a@", "نص"))
    }

    @Test fun emailIsStoredLowercasedAndTrimmed() {
        assertEquals("ahmed@example.com", TicketRules.normaliseEmail("  Ahmed@Example.COM "))
    }

    @Test fun receiptKeyOnlyForAnUnreadReplyOnYourOwnTicket() {
        val key = TicketRules.receiptKey("uid1", "t1", "uid1", true, "1700000000,0")
        assertEquals("[\"uid1\",\"t1\",\"1700000000,0\",0]", key)
        assertNull("no owner", TicketRules.receiptKey(null, "t1", "uid1", true, "1"))
        assertNull("no ticket id", TicketRules.receiptKey("uid1", null, "uid1", true, "1"))
        assertNull("someone else's ticket", TicketRules.receiptKey("uid1", "t1", "uid2", true, "1"))
        assertNull("already read", TicketRules.receiptKey("uid1", "t1", "uid1", false, "1"))
        // A retry after a failed write gets its own key, which is what lets legacy retry exactly once.
        assertTrue(
            TicketRules.receiptKey("uid1", "t1", "uid1", true, "1700000000,0", 1) != key
        )
    }

    @Test fun headingNamesTheServiceOnlyForAReport() {
        assertEquals("بلاغ: الكهربا", TicketRules.heading("electricity", "الكهربا", "مشكلة في التطبيق"))
        // The new-ticket form sends serviceId 'suggestion', so it is titled by its kind.
        assertEquals("اقتراح خدمة", TicketRules.heading("suggestion", "اقتراح خدمة", "اقتراح خدمة"))
        assertEquals("رسالة", TicketRules.heading(null, null, null))
        assertEquals("رسالة", TicketRules.heading("suggestion", "", "  "))
    }
}
