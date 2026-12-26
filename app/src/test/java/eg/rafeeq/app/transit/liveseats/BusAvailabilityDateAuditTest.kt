package eg.rafeeq.app.transit.liveseats

import eg.rafeeq.app.transit.MiniJson
import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.DistribusionNormalizers
import eg.rafeeq.app.transit.bus.availability
import eg.rafeeq.trains.BusAvailability
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BusAvailabilityDateAuditTest {
    private val date = LocalDate.of(2026, 12, 26)

    @Test fun goBusFallbackNeverShowsOtherDaysOrUndatedCounts() {
        val payload = listOf(
            mapOf("TripDateTime" to "2026-12-25T08:00:00", "RemainChairs" to 0.0),
            mapOf("TripDateTime" to "2026-12-26T09:00:00", "RemainChairs" to 0.0),
            mapOf("TripDateTime" to "2026-12-26T10:00:00"),
            mapOf("TripDateTime" to "2026-12-27T11:00:00", "RemainChairs" to 20.0),
            mapOf("RemainChairs" to 99.0),
        )
        val trips = GoBusLiveNormalizers.parseTrips(payload, "from", "to", date)
        assertEquals(listOf(0,null), trips.map { it.seatsLeft })
        assertEquals(listOf(SeatsState.SOLD_OUT, SeatsState.UNCERTAIN),trips.map { it.seatsState })
        assertTrue(trips.all { it.departAt!!.startsWith(date.toString()) })
        assertEquals(20, GoBusLiveNormalizers.parseTrips(payload, "from", "to", date.plusDays(1)).single().seatsLeft)
    }

    @Test fun highJetFallbackDoesNotRelabelAnotherDayOrUnknownDate() {
        fun row(id: Double, day: String?, seats: Double?) = mapOf(
            "id" to id, "trip_date" to day, "departure_time" to "09:00:00",
            "status" to "scheduled", "available_seats" to seats
        )
        val payload = mapOf("data" to listOf(row(1.0,"2026-12-25T00:00:00Z",0.0),row(2.0,"2026-12-26",12.0),
            row(3.0,"2026-12-26",null),row(4.0,null,0.0),row(5.0,"2026-12-27",0.0)))
        val trips = HighJetLiveNormalizers.parseTrips(payload,date,"from","to")
        assertEquals(listOf(12,null), trips.map { it.seatsLeft })
        assertEquals(SeatsState.SOLD_OUT,HighJetLiveNormalizers.parseTrips(payload,date.plusDays(1),"from","to").single().seatsState)
    }

    @Test fun blueBusOnlyExplicitStatusOrValidCountIsAvailabilityEvidence() {
        val json = """{"data":[
          {"id":"a","type":"connections","attributes":{"departure_time":"2026-12-26T08:00"}},
          {"id":"b","type":"connections","attributes":{"departure_time":"2026-12-26T09:00","booked_out":false}},
          {"id":"c","type":"connections","attributes":{"departure_time":"2026-12-26T10:00","booked_out":true}},
          {"id":"d","type":"connections","attributes":{"departure_time":"2026-12-26T11:00","total_seats_left":0}},
          {"id":"e","type":"connections","attributes":{"departure_time":"2026-12-26T12:00","total_seats_left":7}}
        ]}"""
        val trips = DistribusionNormalizers.normalizeDistribusionTrips(MiniJson.parse(json),BusOperatorIds.BLUEBUS,date.toString())
        assertEquals(5,trips.size)
        assertTrue(trips[0].availability() is BusAvailability.Uncertain)
        assertNull(trips[0].bookedOut); assertFalse(trips[0].bookable)
        assertEquals(BusAvailability.Available(null),trips[1].availability())
        assertEquals(BusAvailability.SoldOut,trips[2].availability())
        assertEquals(BusAvailability.SoldOut,trips[3].availability())
        assertFalse(trips[3].bookable)
        assertEquals(BusAvailability.Available(7),trips[4].availability())
        assertTrue(trips[4].bookable)
    }

    @Test fun staleWhiteBusSourceCacheIsNeverStampedAsNewSeatReading() = runBlocking {
        val original = Instant.parse("2026-12-25T08:00:00Z")
        var now = original
        val source = object : LiveSeatsSource {
            override val operator = BusOperatorIds.WHITEBUS
            override val bookingUrl = "https://whitebusegypt.com"
            override suspend fun fetch(fromId:String,toId:String,date:LocalDate) = listOf(
                LiveTrip(id="cached", operator=operator, fromName="from", toName="to", seatsLeft=0)
            )
            override fun dataReadAt(fromId:String,toId:String,date:LocalDate) = original
        }
        val engine = LiveSeatsEngine(listOf(source)) { now }
        val first = engine.board(source.operator,"1","2",date)
        assertEquals(LiveFreshness.LIVE, first.freshness)
        assertEquals(original,first.fetchedAt)
        now = original.plusSeconds(20*60)
        val later = engine.board(source.operator,"1","2",date)
        assertEquals(LiveFreshness.STALE,later.effectiveFreshness(now))
        assertEquals(original,later.fetchedAt)
        assertEquals(0,later.trips.single().seatsLeft)
    }
}
