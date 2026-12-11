package eg.rafeeq.app.transit.busdata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BusDataTest {
    private val pack = """
        {"cta_lines":[
          {"id":"cta-1","line":"1","line_label":"1","operator":"CTA","fare_egp":13,
           "route_ar":"رمسيس - الجيزة","gtfs_route_ids":["g1"],
           "gtfs_first_stop":"رمسيس","gtfs_last_stop":"الجيزة","gtfs_stop_count":20},
          {"id":"cta-2","line":"2","operator":"CTA","fare_egp":25}
        ],
         "collective_minibus_lines":[{"line":"M1","route_ar":"المنيب - حلوان"}],
         "stops":[{"stop_id":"s1","stop_name":"رمسيس","lat":30.06,"lon":31.24,
                   "official_cta_lines":["1"]}],
         "sources":[{"id":"press1","name":"صحيفة","official":false},
                    {"id":"cta","name":"هيئة النقل العام","official":true}],
         "servis_fares_dec2026":[
           {"category":"سرفيس","line_desc_ar":"المنيب - حلوان","fare_before_egp":10,
            "fare_now_egp":12,"source_id":"press1","source_date":"2026-12-10"}],
         "gaps":{"official_stop_coordinates":false,"minibus_new_fares_unpublished":true}}
    """.trimIndent()

    @Test fun ctaLineParsesWithGapFlags() {
        val parsed = BusDataParser.parse(pack)
        val full = parsed.lines.first { it.line == "1" }
        assertTrue(full.gaps.hasRouteText)
        assertTrue(full.gaps.hasStops)
        assertTrue(full.gaps.inOfficial2026List)
        val bare = parsed.lines.first { it.line == "2" }
        assertFalse(bare.gaps.hasRouteText)
        assertFalse(bare.gaps.hasStops)
        assertNull(bare.routeAr)
    }

    @Test fun ctaFareOfficialBareLabel() {
        val parsed = BusDataParser.parse(pack)
        val fare = parsed.lines.first { it.line == "1" }.fare!!
        assertTrue(fare.official)
        assertEquals("13 جنيه", fare.labelAr(null))
    }

    @Test fun minibusLineHasNoInventedFare() {
        val parsed = BusDataParser.parse(pack)
        val mini = parsed.lines.first { it.kind == BusKind.COLLECTIVE_MINIBUS }
        assertNull(mini.fare)
        assertFalse(mini.gaps.inOfficial2026List)
    }

    @Test fun pressServisFareMarkedUnofficialWithSourceDate() {
        val parsed = BusDataParser.parse(pack)
        val fares = BusDataParser.parseServisFares(pack, parsed.sources)
        assertEquals(1, fares.size)
        val fare = fares[0].second
        assertFalse(fare.official)
        val label = fare.labelAr(parsed.sourceName(fare.sourceId))
        assertTrue(label.contains("غير رسمي"))
        assertTrue(label.contains("صحيفة"))
        assertTrue(label.contains("2026-12-10"))
    }

    @Test fun stopCoordsApproximateLabel() {
        val parsed = BusDataParser.parse(pack)
        assertFalse(parsed.officialStopCoordinates)
        assertTrue(parsed.minibusNewFaresUnpublished)
        assertEquals("الموقع تقريبي", parsed.stops[0].coordsLabelAr())
    }

    @Test fun emptyPackHonestState() {
        val parsed = BusDataParser.parse("{}")
        assertTrue(parsed.isEmpty)
        assertEquals("بيانات خطوط الأتوبيس لسه بتتجمع", parsed.emptyLabelAr())
        assertTrue(BusDataParser.parse("not json").isEmpty)
    }
}
