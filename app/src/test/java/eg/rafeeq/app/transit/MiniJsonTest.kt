package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniJsonTest {
    @Test fun shapesMatchLiveSeatsParsers() {
        val v = MiniJson.parse("""{"status":true,"data":[{"available_seats":49,"price":330.5,"name":"المطار","x":null}]}""") as Map<*, *>
        assertEquals(true, v["status"])
        val row = (v["data"] as List<*>)[0] as Map<*, *>
        assertEquals(49.0, row["available_seats"])
        assertEquals(330.5, row["price"])
        assertEquals("المطار", row["name"])
        assertNull(row["x"])
    }

    @Test fun malformedReturnsNull() {
        assertNull(MiniJson.parse("{oops"))
        assertNull(MiniJson.parse(""))
        assertTrue(MiniJson.parse("[1,2]") is List<*>)
    }
}
