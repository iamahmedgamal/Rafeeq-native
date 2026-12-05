package eg.rafeeq.app.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Firestore shapes must match what the deployed rules expect, so the field names are asserted literally. */
class TicketDocTest {

    private val ticket = LocalTicket(
        id = "local-1", kind = "مشكلة في التطبيق", name = "أحمد", email = "ahmed@example.com",
        text = "الإشعارات مش بتوصل.", tsMs = 1_764_900_000_000, updatedMs = 1_764_900_100_000
    )

    @Test fun ticketDocumentCarriesLegacyFieldNames() {
        val d = TicketDoc.from(ticket, uid = "uid1")
        assertEquals("الإشعارات مش بتوصل.", d["text"])
        assertEquals("مشكلة في التطبيق", d["kind"])
        // The form's own tickets are all 'suggestion', as legacy sends them.
        assertEquals("suggestion", d["serviceId"])
        assertEquals("مشكلة في التطبيق", d["serviceName"])
        assertEquals("uid1", d["uid"])
        assertEquals("ahmed@example.com", d["email"])
        assertEquals("open", d["status"])
        assertEquals("user", d["lastBy"])
        assertEquals(1_764_900_000_000L, d["ts"])
        assertEquals(1_764_900_100_000L, d["updatedAt"])
        // No device block unless one was passed: an empty map of device fields would read as a device we know.
        assertFalse(d.containsKey("deviceModel"))
    }

    @Test fun deviceFieldsJoinTheDocumentWhenPresent() {
        val meta = DeviceMeta.from("14", "Pixel 5", "Africa/Cairo", 1080, 2340, "3.0.0-native-dev", "1")
        val d = TicketDoc.from(ticket, uid = "uid1", meta = meta)
        assertEquals("Africa/Cairo", d["timezone"])
        assertEquals("تطبيق أندرويد (APK)", d["appType"])
        assertEquals("v3.0.0-native-dev (Build 1)", d["appVersion"])
        assertEquals("Android 14 · Pixel 5", d["deviceModel"])
        assertEquals("1080x2340", d["screenRes"])
        assertEquals("", d["ip"])
    }

    @Test fun documentReadsBackIntoTheAppType() {
        val meta = DeviceMeta.from("14", "Pixel 5", "Africa/Cairo", 1080, 2340, "1", "1")
        val back = TicketDoc.toTicket("doc1", TicketDoc.from(ticket, "uid1", meta))
        assertEquals("doc1", back.id)
        assertEquals(ticket.text, back.text)
        assertEquals(ticket.kind, back.kind)
        assertEquals(ticket.email, back.email)
        assertEquals(ticket.tsMs, back.tsMs)
        assertEquals(ticket.updatedMs, back.updatedMs)
        // A ticket from the server is not a local draft, so it shows its real status badge.
        assertFalse(back.localOnly)
    }

    @Test fun missingFieldsFallBackTheWayTheListDoes() {
        val back = TicketDoc.toTicket("doc2", mapOf("text" to "نص"))
        assertEquals("open", back.status)
        assertEquals("user", back.lastBy)
        assertEquals(0L, back.tsMs)
        assertEquals("", back.kind)
    }

    @Test fun threadMessageIsByTextAndTimestamp() {
        val m = TicketDoc.threadMessage("user", "مستني ردكم", 1_764_900_200_000)
        assertEquals("user", m["by"])
        assertEquals("مستني ردكم", m["text"])
        assertEquals(1_764_900_200_000L, m["ts"])
        val back = TicketDoc.threadFrom(m)
        assertEquals("user", back.by)
        assertFalse(back.localOnly)
        assertTrue(back.tsMs > 0)
    }
}
