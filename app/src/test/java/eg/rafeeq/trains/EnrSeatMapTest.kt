package eg.rafeeq.trains

import org.json.JSONObject
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking

class EnrSeatMapTest {
    private val now = Instant.parse("2026-12-25T17:08:00Z")
    private val train = Train("2006",null,EnrStation("القاهرة","CAIRO","606534187276566625","1"),
        EnrStation("الأقصر","LUXOR","606535391914229829","2"),LocalDate.of(2026,12,26),
        "2026-12-26T17:15:00+02:00","2026-12-27T02:00:00+02:00",525,emptyList(),1,true,
        source=SourceAttribution("official",null,now))
    private fun seat(number: String, x: Int, free: Boolean, sold: Boolean = false) = JSONObject()
        .put("number",number).put("params",JSONObject().put("kind","seat"))
        .put("topLeft",JSONObject().put("x",x).put("y",140))
        .put("available",free).put("locked",false).put("sold",sold)
    private fun payload(count: Int=1, wrongTo: Boolean=false, contradictory: Boolean=false): String {
        val coach=JSONObject().put("id","123").put("name","4").put("coachClass",JSONObject().put("shortName","AC 2"))
            .put("params",JSONObject().put("seatCount",count))
            .put("places",JSONArray().put(seat("1",100,true,contradictory)).put(seat("2",140,false)).put(seat("3",180,false,true)))
        val step=JSONObject()
            .put("from",JSONObject().put("id",train.from.id))
            .put("to",JSONObject().put("id",if(wrongTo) "wrong" else train.to.id))
            .put("fromDate",train.departIso).put("finishDate",train.arriveIso)
            .put("availableSeats",count).put("train",JSONObject().put("name",train.number).put("servicePoints",JSONArray().put(coach)))
        return JSONArray().put(JSONObject().put("steps",JSONArray().put(step))).toString()
    }
    @Test fun exactCoordinatesAndUnavailableNotAutomaticallySold() {
        val map=EnrSeatMapClient().parse(payload(),train,now)!!
        val coach=map.coaches.single()
        assertEquals(listOf(EnrPlaceState.AVAILABLE,EnrPlaceState.UNAVAILABLE,EnrPlaceState.SOLD),coach.seats.map{it.state})
        assertEquals(100.0,coach.seats[0].x,0.0)
        assertEquals(140.0,coach.seats[0].y,0.0)
    }
    @Test fun mismatchesAndContradictionsRefused() {
        val api=EnrSeatMapClient()
        assertNull(api.parse(payload(2),train,now))
        assertNull(api.parse(payload(wrongTo=true),train,now))
        assertNull(api.parse(payload(contradictory=true),train,now))
    }
    @Test fun onlyExplicitTrainQueryRequestsPlaces() = runBlocking {
        var requested=""
        val api=EnrSeatMapClient(object:EnrHttp{
            override suspend fun get(url: String): String? { requested=url; return payload() }
        })
        assertNotNull(api.fetch(train))
        assertTrue(requested.contains("trainNumber=2006"))
        assertTrue(requested.contains("skip_places_information=false"))
    }
}
