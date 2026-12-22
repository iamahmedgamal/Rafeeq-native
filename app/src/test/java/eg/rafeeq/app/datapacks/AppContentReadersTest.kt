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
        // A number that disagrees with the row's own id costs that row, not the document (21 Dec 2026).
        assertNull(read(item("emergencyNumbers", mapOf("itemId" to "em-123"), mapOf("note" to "call 999")))!!
            .row("emergencyNumbers", "em-123"))
    }

    @Test fun aBadSupportedRowCostsItsRowAndTheDocumentStillInstalls() {
        // 21 Dec 2026: one row the validator refuses used to null the whole document, so a publish the site accepted
        // (it drops the row on its own) installed nothing here and every override vanished with no signal.
        val badPatch = read(item("variants", mapOf("serviceId" to "id-card", "variantId" to "renew"), mapOf("amount" to "10")))!!
        assertNull(badPatch.row("variants", "id-card", "renew"))
        val badPrice = read(item("metroSubscription", mapOf("itemId" to "ms-123"), mapOf("price" to "unknown")))!!
        assertNull(badPrice.row("metroSubscription", "ms-123"))
        assertNotNull(read(mapOf("kind" to "visaCreate", "patch" to mapOf("future" to "ignored"))))
    }

    @Test fun oneRowWithCredentialsIsDroppedAndTheRestOfTheDocumentInstalls() {
        val withCredentials = item("variants", mapOf("serviceId" to "id-card", "variantId" to "renew"),
            mapOf("name" to "from a source carrying credentials")) + ("sourceUrl" to "https://user:pass@example.gov.eg/reference")
        val good = item("schoolFlow", mapOf("itemId" to "school-1"), mapOf("age" to "updated age"))
        val content = read(withCredentials, good)!!
        // The row whose source carries user:pass@ is gone on its own...
        assertNull(content.row("variants", "id-card", "renew"))
        // ...and the row next to it still installed, so the document was not refused whole.
        assertEquals("updated age", content.row("schoolFlow", "school-1")?.text("age"))
    }

    @Test fun aDocumentWhoseEveryRowIsRefusedDoesNotReplaceTheInstalledOne() {
        // Two supported rows and both wrong: installing this would blank every override on the device, which is
        // worse than refusing the publish. Same rule as the web's appContentRefused.
        fun doc(vararg items: Map<String, Any?>) = MiniJson.write(mapOf("schemaVersion" to 1, "class" to "appContent",
            "document" to mapOf("schemaVersion" to 1, "items" to items.toList())))
        val allBad = doc(
            item("variants", mapOf("serviceId" to "id-card", "variantId" to "renew"), mapOf("amount" to "10")),
            item("metroSubscription", mapOf("itemId" to "ms-123"), mapOf("price" to "unknown")))
        val refused = AppContent.parse(allBad, today)!!
        assertEquals(2, refused.rejected)
        assertTrue(refused.refused())
        assertFalse(PackValidators.isValid("appContent", org.json.JSONObject(allBad)))
        // One good row in the same document and the publish installs again.
        val mixed = doc(
            item("variants", mapOf("serviceId" to "id-card", "variantId" to "renew"), mapOf("amount" to "10")),
            item("schoolFlow", mapOf("itemId" to "school-1"), mapOf("age" to "updated age")))
        assertFalse(AppContent.parse(mixed, today)!!.refused())
        assertTrue(PackValidators.isValid("appContent", org.json.JSONObject(mixed)))
        // An explicitly empty document is a real publication, not a damaged one.
        val empty = doc()
        assertEquals(0, AppContent.parse(empty, today)!!.rejected)
        assertFalse(AppContent.parse(empty, today)!!.refused())
        assertTrue(PackValidators.isValid("appContent", org.json.JSONObject(empty)))
    }

    @Test fun aWrongSchemaVersionStillRefusesTheWholeDocument() {
        // Skipping rows must not have loosened the document-level gate.
        assertNull(AppContent.parse("""{"schemaVersion":2,"items":[]}""", today))
        val oneGoodRow = MiniJson.write(mapOf("schemaVersion" to 2, "items" to listOf(
            item("variants", mapOf("serviceId" to "id-card", "variantId" to "renew"), mapOf("name" to "new")))))
        assertNull(AppContent.parse(oneGoodRow, today))
    }

    @Test fun schoolPortalUsesWebIdentityAndKeepsUntouchedRows() {
        val base = SchoolsFlows.portals
        val first = base.first()
        val id = AppContent.schoolPortalId(first.url)
        assertEquals("sp-e27bfc1d", id)
        val content = read(item("schoolPortal", mapOf("itemId" to id),
            mapOf("name" to "updated portal", "url" to "https://emis.gov.eg/example")))!!
        val corrected = AppContentReaders.schoolPortals(base, content)
        assertEquals("updated portal", corrected.first().name)
        assertEquals("https://emis.gov.eg/example", corrected.first().url)
        assertEquals(today.toString(), corrected.first().contentSource?.date)
        assertEquals(base.drop(1), corrected.drop(1))
        assertEquals(base, AppContentReaders.schoolPortals(base, read()!!))
    }

    @Test fun schoolPortalRejectsUnrelatedHostEvenWithHttps() {
        val base = SchoolsFlows.portals
        val content = read(item("schoolPortal", mapOf("itemId" to AppContent.schoolPortalId(base.first().url)),
            mapOf("url" to "https://unrelated.example/")))!!
        assertEquals(base, AppContentReaders.schoolPortals(base, content))
    }
}
