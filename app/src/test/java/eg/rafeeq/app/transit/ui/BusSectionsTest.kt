package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.transit.busdata.BusKind
import eg.rafeeq.app.transit.busdata.BusLine
import eg.rafeeq.app.transit.busdata.BusPack
import eg.rafeeq.app.transit.busdata.BusStop
import eg.rafeeq.app.transit.busdata.FareRecord
import eg.rafeeq.app.transit.busdata.GapFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BusSectionsTest {
    private val pack = BusPack(
        lines = emptyList(), stops = emptyList(), sources = emptyMap(),
        officialStopCoordinates = false, minibusNewFaresUnpublished = true,
    )

    private fun line(kind: BusKind, fare: FareRecord?, gaps: GapFlags) = BusLine(
        id = "x", line = "101", lineLabel = null, operator = null, kind = kind,
        routeAr = null, fare = fare, gtfsRouteIds = emptyList(),
        firstStop = null, lastStop = null, stopCount = null, logo = null,
        gaps = gaps,
    )

    @Test fun ctaLineShowsPublishedFareAndGapsHonestly() {
        val rows = busLineRowAr(
            pack,
            line(BusKind.CTA, FareRecord(13.0, "cta", "2026-12-10", true),
                GapFlags(hasRouteText = false, hasStops = false, inOfficial2026List = true)),
        )
        assertTrue(rows.any { it.contains("13 جنيه") })
        assertTrue(rows.any { it.contains("نص المسار مش متاح") })
        assertTrue(rows.any { it.contains("مواقف الخط مش متاحة") })
    }

    @Test fun microbusRowNeverShowsPrice() {
        val rows = busLineRowAr(
            pack,
            line(BusKind.COLLECTIVE_MINIBUS, FareRecord(9.0, "press", "2026-12-10", false),
                GapFlags(hasRouteText = false, hasStops = false, inOfficial2026List = false)),
        )
        assertTrue(rows.none { it.contains("جنيه") })
    }

    @Test fun stopCoordsLabelledApproximate() {
        val rows = busStopRowAr(BusStop("1", "رمسيس", 30.06, 31.25, listOf("101")))
        assertEquals("الموقع تقريبي", rows.last())
    }
}
