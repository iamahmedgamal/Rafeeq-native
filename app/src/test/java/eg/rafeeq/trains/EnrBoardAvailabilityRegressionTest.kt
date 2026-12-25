package eg.rafeeq.trains

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import org.json.JSONObject
import org.json.JSONArray
import kotlinx.coroutines.runBlocking

class EnrBoardAvailabilityRegressionTest {
    private val from = EnrStations.findById("606534187276566625")!!
    private val to = EnrStations.findById("606535384603557938")!!
    private val date = LocalDate.of(2026, 12, 26)
    private val read = Instant.parse("2026-12-25T17:08:00Z")
    private fun coach(code: String, seats: Any): JSONObject = JSONObject()
        .put("coachClass", JSONObject().put("shortName", code))
        .put("params", JSONObject().put("seatCount", seats))

    private fun route(coaches: List<JSONObject>?, total: Any?, sold: Boolean = false): JSONObject {
        val train = JSONObject().put("name", "1")
        if (coaches != null) train.put("servicePoints", JSONArray(coaches))
        val step = JSONObject()
            .put("from", JSONObject().put("id", from.id))
            .put("to", JSONObject().put("id", to.id))
            .put("fromDate", "2026-12-26T08:00:00.000+02:00")
            .put("finishDate", "2026-12-26T10:30:00.000+02:00")
            .put("train", train).put("noSeats", sold)
        if (total != null) step.put("availableSeats", total)
        return JSONObject().put("steps", JSONArray().put(step))
    }
    private fun readRow(coaches: List<JSONObject>?, total: Any?, sold: Boolean = false): Train =
        EnrApi().readTrain(route(coaches, total, sold), from, to, date, read)!!

    @Test fun officialObservedAggregateAndClassesAreRead() {
        val train = readRow(listOf(coach("AC 1","27"),coach("AC 2","25"),coach("AC 2","44"),coach("AC 1","1"),coach("AC 2","38")),135)
        assertEquals(135, train.totalSeats)
        assertEquals(listOf(28,107), train.classes.map { it.seatsRemaining })
        assertNull(train.aggregateSeats)
        assertEquals(135, boardSeats(train, "", true).count)
    }
    @Test fun missingOrPartialCoachBreakdownRetainsOfficialTotal() {
        val noCoaches = readRow(null, 135)
        val partial = readRow(listOf(coach("AC 1",27), coach("AC 2","no count")),135)
        for (train in listOf(noCoaches,partial)) {
            assertTrue(train.classes.isEmpty())
            assertEquals(135,train.aggregateSeats)
            assertEquals(TrainBoardSeatKind.AVAILABLE,boardSeats(train,"",true).kind)
            assertFalse(matchesBoardAvailability(train,"AC 1",true,true))
        }
    }
    @Test fun disagreementIsUnknownAndNeverNumeric() {
        val train = readRow(listOf(coach("AC 1",5)),6)
        val contradictory = readRow(listOf(coach("AC 1",5)),5,sold = true)
        for (row in listOf(train,contradictory)) {
            assertTrue(row.classes.isEmpty())
            assertNull(row.aggregateSeats)
            assertEquals(TrainBoardSeatKind.UNKNOWN,boardSeats(row,"",true).kind)
        }
    }
    @Test fun zeroAndExplicitSoldoutAreDistinct() {
        assertEquals(TrainBoardSeatKind.COUNTER_ZERO,boardSeats(readRow(null,0),"",true).kind)
        assertEquals(TrainBoardSeatKind.SOLD_OUT,boardSeats(readRow(null,0,true),"",true).kind)
        assertEquals(TrainBoardSeatKind.UNKNOWN,boardSeats(readRow(null,0.5),"",true).kind)
    }
    @Test fun exactSearchUrlAndVerifiedDate() = runBlocking {
        var url = ""
        val payload = JSONArray().put(route(null,135)).toString()
        val api = EnrApi(object : EnrHttp {
            override suspend fun get(urlIn: String): String? { url = urlIn; return payload }
        })
        val result = api.fetchDayBoard(from,to,date) as DayResult.Ok
        assertTrue(url.contains("from="+from.id))
        assertTrue(url.contains("to="+to.id))
        assertTrue(url.contains("departureDate=2026-12-26"))
        assertTrue(url.contains("skip_places_information=true"))
        assertEquals(135, result.trains.single().aggregateSeats)
        assertNull(api.readTrain(route(null,135),from,to,date.plusDays(1),read))
    }
}
