package eg.rafeeq.app.transit.bus

import eg.rafeeq.app.transit.MiniJson
import eg.rafeeq.trains.BusAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests for the Distribusion normalizer. The SuperJet
 * fixture is the live response read on 2026-12-10 ~00:40 EET
 * (Cairo→Hurghada, 2026-12-11, retailer 755737), trimmed to two
 * connections; station names and the "5 stars" fare-class name are
 * the operator's own words from that answer. The BlueBus fixture
 * uses synthetic station/fare names — only the connection-level
 * fields (price, total_seats_left, booked_out) were verified live
 * for BlueBus, and those are the real values.
 */
class DistribusionNormalizersTest {

    private val superJetJson = """
        {"data":[
          {"id":"SUJT-EGCAIKAO-EGHRGHUN-2026-12-11T00:40-2026-12-11T06:25","type":"connections",
           "attributes":{"duration":20700,"departure_time":"2026-12-11T00:40","arrival_time":"2026-12-11T06:25",
            "cheapest_total_adult_price":48552,"cheapest_fare_class_code":"FARE-1","booked_out":false,"total_seats_left":null},
           "relationships":{"departure_station":{"data":{"id":"EGCAIKAO","type":"stations"}},
                            "arrival_station":{"data":{"id":"EGHRGHUN","type":"stations"}}}},
          {"id":"SUJT-EGCAICIG-EGHRGHUN-2026-12-11T00:55-2026-12-11T06:25","type":"connections",
           "attributes":{"duration":19800,"departure_time":"2026-12-11T00:55","arrival_time":"2026-12-11T06:25",
            "cheapest_total_adult_price":48552,"cheapest_fare_class_code":"FARE-1","booked_out":true,"total_seats_left":null},
           "relationships":{"departure_station":{"data":{"id":"EGCAICIG","type":"stations"}},
                            "arrival_station":{"data":{"id":"EGHRGHUN","type":"stations"}}}},
          {"id":"SUJT-EGCAIKAO-EGHRGHUN-2026-12-10T00:40-2026-12-10T06:25","type":"connections",
           "attributes":{"duration":20700,"departure_time":"2026-12-10T00:40","arrival_time":"2026-12-10T06:25",
            "cheapest_total_adult_price":48552,"cheapest_fare_class_code":"FARE-1","booked_out":false,"total_seats_left":null},
           "relationships":{"departure_station":{"data":{"id":"EGCAIKAO","type":"stations"}},
                            "arrival_station":{"data":{"id":"EGHRGHUN","type":"stations"}}}}
        ],
        "included":[
          {"id":"EGCAIKAO","type":"stations","attributes":{"code":"EGCAIKAO","name":"Cairo Mourad","street_and_number":"Mourad","latitude":30.01788,"longitude":31.21434}},
          {"id":"EGCAICIG","type":"stations","attributes":{"code":"EGCAICIG","name":"Cairo Abd Al Moneim Riad","street_and_number":"El-Galaa St","latitude":30.04958,"longitude":31.23192}},
          {"id":"EGHRGHUN","type":"stations","attributes":{"code":"EGHRGHUN","name":"Hurghada El-Nasr","street_and_number":"El-Nasr","latitude":27.24291,"longitude":33.82717}},
          {"id":"SUJT-FARE-1","type":"fare_classes","attributes":{"code":"FARE-1","name":"5 stars"}}
        ]}
    """.trimIndent()

    @Test fun superJet_availableHasNoCountAndSoldOutIsBookedOut() {
        val trips = DistribusionNormalizers.normalizeDistribusionTrips(
            MiniJson.parse(superJetJson), BusOperatorIds.SUPERJET, "2026-12-11",
        )
        // The 2026-12-10 connection is dropped: only the asked-for day survives.
        assertEquals(2, trips.size)
        val first = trips[0]
        assertEquals("2026-12-11T00:40:00", first.departAt)
        assertEquals("2026-12-11T06:25:00", first.arriveAt)
        assertEquals(345, first.durationMin)
        assertEquals(485.52, first.fareEgp!!, 0.001) // minor units ÷ 100
        assertEquals("5 stars", first.className)
        assertEquals("Cairo Mourad", first.fromName)
        assertEquals("Hurghada El-Nasr", first.toName)
        assertEquals("FARE-1", first.fareClassCode)
        // SuperJet's connection total is always null: available, with NO count — never invented.
        assertNull(first.seatsLeft)
        assertEquals(BusAvailability.Available(null), first.availability())
        assertTrue(first.bookable)
        val second = trips[1]
        assertEquals(BusAvailability.SoldOut, second.availability())
        assertTrue(!second.bookable)
    }

    private val blueBusJson = """
        {"data":[
          {"id":"BUBS-EGCAICAI-EGHRGHUG-2026-12-11T01:15-2026-12-11T07:45","type":"connections",
           "attributes":{"duration":23400,"departure_time":"2026-12-11T01:15","arrival_time":"2026-12-11T07:45",
            "cheapest_total_adult_price":60000,"cheapest_fare_class_code":"FARE-5","booked_out":false,"total_seats_left":41},
           "relationships":{"departure_station":{"data":{"id":"EGCAICAI","type":"stations"}},
                            "arrival_station":{"data":{"id":"EGHRGHUG","type":"stations"}}}}
        ],
        "included":[
          {"id":"EGCAICAI","type":"stations","attributes":{"code":"EGCAICAI","name":"Station A","street_and_number":"Street A"}},
          {"id":"EGHRGHUG","type":"stations","attributes":{"code":"EGHRGHUG","name":"Station B","street_and_number":"Street B"}}
        ]}
    """.trimIndent()

    @Test fun blueBus_exactSeatCountFromConnectionTotal() {
        val trips = DistribusionNormalizers.normalizeDistribusionTrips(
            MiniJson.parse(blueBusJson), BusOperatorIds.BLUEBUS, "2026-12-11",
        )
        assertEquals(1, trips.size)
        val trip = trips[0]
        assertEquals(600.0, trip.fareEgp!!, 0.001)
        assertEquals(41, trip.seatsLeft) // the exact connection total — never a sum the code computed
        assertEquals(BusAvailability.Available(41), trip.availability())
        assertEquals("Station A", trip.fromName)
        assertEquals("Station B", trip.toName)
        assertNull(trip.className) // no fare_classes record in this answer → no class name, never guessed
    }

    @Test fun emptyAnswerIsEmptyNotAnError() {
        val trips = DistribusionNormalizers.normalizeDistribusionTrips(
            MiniJson.parse("""{"data":[],"included":[]}"""), BusOperatorIds.BLUEBUS, "2026-12-11",
        )
        assertTrue(trips.isEmpty()) // BlueBus Cairo→Alexandria genuinely runs no service
    }

    @Test fun cityResolution() {
        assertEquals(
            "EGCAI" to "Cairo",
            DistribusionNormalizers.normalizeDistribusionCity(
                MiniJson.parse("""{"code":"EGCAI","name":"Cairo","country_code":"EG"}"""), "EGCAI",
            ),
        )
        assertNull(
            DistribusionNormalizers.normalizeDistribusionCity(
                MiniJson.parse("""{"code":"EGALE","name":"Alexandria","country_code":"EG"}"""), "EGCAI",
            ),
        )
    }
}
