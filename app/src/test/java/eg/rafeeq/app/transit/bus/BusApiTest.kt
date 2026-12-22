package eg.rafeeq.app.transit.bus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests for the endpoint builders + validation guards. No network is touched. */
class BusApiTest {

    @Test fun goBusTripsUrl() {
        assertEquals(
            "https://go-bus.com/api/getTrips?from=8&to=18&tripDate=11/12/2026",
            BusEndpoints.gobusTripsUrl("8", "18", "2026-12-11"),
        )
        // An empty `to` answers 500 HTML — it is never sent.
        assertEquals("", BusEndpoints.gobusTripsUrl("8", "", "2026-12-11"))
        assertEquals("", BusEndpoints.gobusTripsUrl("8", "18", "11/12/2026"))
        assertEquals("", BusEndpoints.gobusTripsUrl("8", "1234567", "2026-12-11"))
    }

    @Test fun goBusSeatsUrl() {
        assertEquals(
            "https://go-bus.com/api/getSeats?TripData_Id=1234567&TripSubData_Id=89",
            BusEndpoints.gobusSeatsUrl("1234567", "89"),
        )
        assertEquals("", BusEndpoints.gobusSeatsUrl("", "89"))
        assertEquals("", BusEndpoints.gobusSeatsUrl("1234567", "abc"))
    }

    @Test fun goBusBookUrl() {
        assertEquals(
            "https://go-bus.com/search?from=8&to=18&typeTrip=1",
            BusEndpoints.gobusBookUrl("8", "18"),
        )
        // With a date the link repeats the exact shape GoBus writes into its own address bar after the traveller
        // picks a day: firstDate=2026-12-23T00:00:00.000Z (read from the browser, 22 Dec).
        assertEquals(
            "https://go-bus.com/search?from=8&to=18&typeTrip=1&firstDate=2026-12-23T00:00:00.000Z",
            BusEndpoints.gobusBookUrl("8", "18", "2026-12-23"),
        )
        // A malformed date never reaches the link.
        assertTrue(!BusEndpoints.gobusBookUrl("8", "18", "23/12/2026").contains("firstDate"))
        assertEquals("https://go-bus.com", BusEndpoints.gobusBookUrl("", "18"))
    }

    @Test fun highJetTripsUrl() {
        assertEquals(
            "https://www.new.highjet-eg.com/api/trips.php?date=2026-12-11&boarding_stop_id=101&alighting_stop_id=102",
            BusEndpoints.highJetTripsUrl("2026-12-11", "101", "102"),
        )
        assertEquals(
            "https://www.new.highjet-eg.com/api/trips.php?date=2026-12-11",
            BusEndpoints.highJetTripsUrl("2026-12-11"),
        )
        assertEquals("", BusEndpoints.highJetTripsUrl("11/12/2026", "101", "102"))
    }

    @Test fun distribusionConnectionsUrl() {
        assertEquals(
            "https://book.api.distribusion.com/api/connections?departureCity=EGCAI&arrivalCity=EGHRG&departureDate=2026-12-11&pax=1&locale=en&currency=EGP&retailerPartnerNumber=755737",
            DistribusionEndpoints.connectionsUrl("superjet", "EGCAI", "EGHRG", "2026-12-11"),
        )
        assertEquals(
            "https://book.api.distribusion.com/api/connections?departureCity=EGCAI&arrivalCity=EGHRG&departureDate=2026-12-11&pax=1&locale=en&currency=EGP&retailerPartnerNumber=928648",
            DistribusionEndpoints.connectionsUrl("bluebus", "EGCAI", "EGHRG", "2026-12-11"),
        )
        assertEquals("", DistribusionEndpoints.connectionsUrl("superjet", "EGCAI", "EGCAI", "2026-12-11"))
        assertEquals("", DistribusionEndpoints.connectionsUrl("superjet", "CAI", "EGHRG", "2026-12-11"))
        assertEquals("", DistribusionEndpoints.connectionsUrl("gobus", "EGCAI", "EGHRG", "2026-12-11"))
        assertEquals("", DistribusionEndpoints.connectionsUrl("superjet", "EGCAI", "EGHRG", "11/12/2026"))
    }

    @Test fun distribusionCityUrl() {
        assertEquals(
            "https://book.api.distribusion.com/api/locations/EGCAI?type=city&locale=en",
            DistribusionEndpoints.cityUrl("EGCAI"),
        )
        assertEquals("", DistribusionEndpoints.cityUrl("8"))
        assertEquals("", DistribusionEndpoints.cityUrl(""))
    }

    @Test fun validationGuards() {
        assertEquals("8", stationCodeOf(8.0))
        assertEquals("", stationCodeOf("1234567"))
        assertEquals("", stationCodeOf(null))
        assertEquals("1234567", tripIdOf("1234567"))
        assertEquals("", tripIdOf("1234567890123"))
        assertTrue(isIsoDate("2026-12-11"))
        assertTrue(!isIsoDate("2026-02-30"))
        assertTrue(!isIsoDate("11/12/2026"))
        assertEquals("11/12/2026", dmyOf("2026-12-11"))
        assertEquals("", dmyOf("11/12/2026"))
    }
}
