package eg.rafeeq.app

import eg.rafeeq.app.offices.Coords
import eg.rafeeq.app.offices.Office
import eg.rafeeq.app.offices.OfficeCats
import eg.rafeeq.app.offices.OfficesLogic
import eg.rafeeq.app.offices.OfficeFixQuality
import eg.rafeeq.app.services.ServiceCaseFlows
import eg.rafeeq.app.services.ServiceFee
import eg.rafeeq.app.services.Offices
import eg.rafeeq.app.services.ServiceSourceMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class ServiceSourcesOfficeCatsTest {

    @Test fun sourceMapParsesPageLinesAndUnsourcedLine() {
        val map = ServiceSourceMap.parse(
            """{"services":{"id-card":{
              "page":{"url":"https://cso.moi.gov.eg/about","title":"دليل","readDate":"2026-12-09"},
              "kept":[
                {"n":1,"text":"استمارة","sources":[{"url":"https://cso.moi.gov.eg/about","title":"دليل"}]},
                {"n":2,"text":"سطر بلا صفحة","sources":[]}
              ],
              "screenKept":"ملحوظة"
            }}}"""
        )
        val entry = map.getValue("id-card")
        assertEquals("cso.moi.gov.eg", ServiceSourceMap.hostOf(entry.page!!.url))
        assertEquals("9 ديسمبر 2026", ServiceSourceMap.arDate(entry.page!!.readDate))
        assertEquals(2, entry.lines.size)
        assertEquals(1, entry.sourcedLines)
        assertTrue(entry.lines[1].sources.isEmpty())
        assertEquals("ملحوظة", entry.screenKept)
    }

    @Test fun catalogueHostsAreNamedNotBodies() {
        assertEquals("بوابة مصر الرقمية", ServiceSourceMap.catalogueName("digital.gov.eg"))
        assertEquals("مركز خدمات مصر", ServiceSourceMap.catalogueName("www.khadamatmisr.gov.eg".removePrefix("www.")))
        assertEquals("", ServiceSourceMap.catalogueName("cso.moi.gov.eg"))
    }

    @Test fun officeCategoryFollowsServiceAndHiddenStaysHidden() {
        assertEquals("civil", OfficeCats.catFor("id-card"))
        assertEquals("traffic", OfficeCats.catFor("traffic-fines"))
        assertEquals("tax", OfficeCats.catFor("tax-card"))
        // Courts are in the web map but hidden until a second dated source exists.
        assertNull(OfficeCats.catFor("civil-case-filing-lawyer"))
        assertNull(OfficeCats.catFor("no-such-service"))
        assertEquals("traffic", OfficeCats.catFromRoute("cat:traffic"))
        assertNull(OfficeCats.catFromRoute("cat:courts"))
        assertNull(OfficeCats.catFromRoute("cat:invented"))
        assertNull(OfficeCats.catFromRoute(null))
    }

    @Test fun nearestWithinCategorySkipsCloserOtherCategoryAndHidden() {
        val rows = listOf(
            Office(id = "civil-near", name = "سجل مدني", cat = "civil", lat = 30.0500, lng = 31.2400,
                official = true, coordinatesVerified = true, sourceUrl = "https://example.test"),
            Office(id = "traffic-far", name = "مرور", cat = "traffic", lat = 30.1000, lng = 31.3000,
                official = true, coordinatesVerified = true, sourceUrl = "https://example.test"),
            Office(id = "traffic-hidden", name = "مرور مخفي", cat = "traffic", hidden = true, lat = 30.0445, lng = 31.2357,
                official = true, coordinatesVerified = true, sourceUrl = "https://example.test"),
            Office(id = "unverified", name = "unverified", cat = "traffic", lat = 30.0444, lng = 31.2357)
        )
        val at = Coords(30.0444, 31.2357)
        val filtered = OfficesLogic.filter(rows, cat = OfficeCats.catFor("driving")!!)
        assertEquals("traffic-far", OfficesLogic.nearest(filtered, at)!!.first.id)
        // Even unfiltered, a hidden row is never nearest.
        assertEquals("civil-near", OfficesLogic.nearest(rows, at)!!.first.id)
    }

    @Test fun explicitCaseUnknownFeeNeverBorrowsGenericTariff() {
        val generic = listOf(ServiceFee("copy", "100", "verified"))
        val newborn = ServiceCaseFlows.variantFor("birth-cert", "new")!!
        assertTrue(newborn.fees.isNotEmpty())
        assertTrue(newborn.fees.all { it.price == null })
        assertEquals(newborn.fees, ServiceCaseFlows.feesFor(generic, newborn))
        assertEquals(generic, ServiceCaseFlows.feesFor(generic, null))
    }

    @Test fun nearestRequiresRecentAccurateLocationAndOfficialServiceOfficePin() {
        val now = 1_000_000L
        assertTrue(OfficeFixQuality.acceptable(30.0, 31.0, 30f, now - 1000, now))
        assertFalse(OfficeFixQuality.acceptable(30.0, 31.0, 300f, now - 1000, now))
        assertFalse(OfficeFixQuality.acceptable(30.0, 31.0, null, now - 1000, now))
        assertFalse(OfficeFixQuality.acceptable(30.0, 31.0, 30f, now - 600001, now))
        assertFalse(OfficeFixQuality.acceptable(30.0, 31.0, 30f, now + 1, now))
        val office = Offices.Office("id", "traffic", "", "", "office", "", "", "", 30.0, 31.0,
            "https://example.test", "official")
        assertTrue(office.hasCoordinate)
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=30.0,31.0", office.directionsUrl())
        assertNull(office.copy(coordinateStatus = "missing").directionsUrl())
        assertNull(office.copy(lat = 100.0).directionsUrl())
        assertNull(office.copy(lat = 0.0, lon = 0.0).directionsUrl())
    }
}
