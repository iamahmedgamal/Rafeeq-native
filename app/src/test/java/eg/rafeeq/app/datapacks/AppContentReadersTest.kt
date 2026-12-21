package eg.rafeeq.app.datapacks

import eg.rafeeq.app.schools.ui.SchoolsFlows
import eg.rafeeq.app.services.ServiceFee
import eg.rafeeq.app.services.ServiceVariant
import eg.rafeeq.app.transit.MiniJson
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class AppContentReadersTest {
    private val today = LocalDate.of(2026, 12, 21)
    private fun item(kind: String, ids: Map<String, String>, patch: Map<String, Any?>) =
        mapOf("kind" to kind, "sourceUrl" to "https://example.gov.eg/reference", "sourceDate" to today.toString(), "patch" to patch) + ids
    private fun read(vararg items: Map<String, Any?>): AppContent? = AppContent.parse(
        MiniJson.write(mapOf("schemaVersion" to 1, "class" to "appContent",
            "document" to mapOf("schemaVersion" to 1, "items" to items.toList()))), today)

    @Test fun serviceFieldsOverlayWithoutReplacingBaseAndUnknownFeesDoNotFallBack() {
        val ids = mapOf("serviceId" to "id-card", "variantId" to "renew")
        val base = ServiceVariant("renew", "base", docs = listOf("base doc"), steps = listOf("base step"),
            fees = listOf(ServiceFee("old", "50", "current")))
        val content = read(item("variants", ids, mapOf("name" to "new")),
            item("variantLogistics", ids, mapOf("duration" to "2 days", "fees" to listOf(
                mapOf("label" to "fee", "state" to "unconfirmed", "price" to "100")))))!!
        val result = AppContentReaders.variant(base, "id-card", content)!!
        assertEquals("new", result.name)
        assertEquals(base.docs, result.docs)
        assertEquals(base.steps, result.steps)
        assertEquals("2 days", result.duration)
        assertTrue(result.publishedFees)
        assertNull(result.fees.single().price)
        assertEquals(today.toString(), result.fees.single().sourceDate)
        assertEquals(base, AppContentReaders.variant(base, "id-card", read()!!))
        assertEquals(base.copy(goto = "other"), AppContentReaders.variant(base.copy(goto = "other"), "id-card", content))
    }

    @Test fun officialCurrentFeeAndSchoolDocumentPatch() {
        val base = SchoolsFlows.all.first()
        val doc = base.docs.first()
        val docId = AppContent.schoolDocumentId(doc.label, doc.serviceId, 0)
        val content = read(item("schoolFlow", mapOf("itemId" to base.id), mapOf("age" to "updated age")),
            item("schoolDocument", mapOf("itemId" to base.id, "rowId" to docId),
                mapOf("text" to "updated guidance", "classification" to "guidance")),
            item("variantLogistics", mapOf("serviceId" to "id-card", "variantId" to "renew"),
                mapOf("fees" to listOf(mapOf("label" to "fee", "price" to "34.99", "state" to "current")))))!!
        val school = AppContentReaders.schoolFlow(base, content)
        assertEquals("updated age", school.age)
        assertEquals(base.steps, school.steps)
        assertEquals("updated guidance", school.docs.first().label)
        assertEquals("guidance", school.docs.first().classification)
        assertNull(school.docs.first().serviceId)
        assertEquals(base.docs.drop(1), school.docs.drop(1))
        assertEquals("34.99", AppContentReaders.variant(ServiceVariant("renew", "base"), "id-card", content)!!.fees.single().price)
    }

    @Test fun emergencyNumberImmutableAndMetroPartialFieldsPreserved() {
        val group = "الجمهور — اشتراك شهري (60 رحلة)"
        val label = "منطقة واحدة (حتى 8 محطات)"
        assertEquals("ms-34e4444b", AppContent.metroSubscriptionId(group, label))
        val id = AppContent.metroSubscriptionId(group, label)
        val content = read(item("emergencyNumbers", mapOf("itemId" to "em-123"), mapOf("note" to "updated note")),
            item("metroSubscription", mapOf("itemId" to id), mapOf("price" to "100 ج")))!!
        val e = AppContentReaders.emergency(AppContentReaders.EmergencyText("base", "123", "old"), content)
        assertEquals("123", e.number)
        assertEquals("base", e.name)
        assertEquals("updated note", e.description)
        val result = AppContentReaders.metroSubscriptions(listOf(mapOf("group" to group,
            "items" to listOf(mapOf("label" to label, "price" to "50 ج", "note" to "old note")))), content)
        val row = (result.single()["items"] as List<*>).single() as Map<*, *>
        assertEquals("100 ج", row["price"])
        assertEquals("old note", row["note"])
        assertNull(read(item("emergencyNumbers", mapOf("itemId" to "em-123"), mapOf("note" to "call 999"))))
    }

    @Test fun invalidSupportedRowsRejectPackAndFutureKindsDoNotReplaceAnything() {
        assertNull(read(item("variants", mapOf("serviceId" to "id-card", "variantId" to "renew"), mapOf("amount" to "10"))))
        assertNull(read(item("metroSubscription", mapOf("itemId" to "ms-123"), mapOf("price" to "unknown"))))
        assertNotNull(read(mapOf("kind" to "visaCreate", "patch" to mapOf("future" to "ignored"))))
        assertNull(AppContent.parse("""{"schemaVersion":2,"items":[]}""", today))
    }
}
