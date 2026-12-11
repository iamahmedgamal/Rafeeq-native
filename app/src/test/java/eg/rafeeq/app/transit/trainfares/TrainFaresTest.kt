package eg.rafeeq.app.transit.trainfares

import eg.rafeeq.app.transit.busdata.BusDataPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainFaresTest {

    private val pack = """
        {"data_date":"2026-12-10",
         "fares":[
           {"pricing_file_code":"P1","pricing_file":"cairo-alex",
            "station_a_code":"CAI","station_a":"القاهرة",
            "station_b_code":"ALX","station_b":"الإسكندرية",
            "distance_km":208,"price_egp":65},
           {"pricing_file_code":"P1","station_a_code":"CAI","station_b_code":"TNT","price_egp":30},
           {"station_a_code":"CAI","price_egp":10},
           {"station_a_code":"CAI","station_b_code":"BAD","price_egp":0},
           {"station_a_code":"CAI","station_b_code":"NUL","price_egp":null}
         ],
         "station_join":[
           {"station_code":"CAI","station_name":"القاهرة","confidence":"high"},
           {"station_code":"TNT","station_name":"طنطا","confidence":"medium"}
         ]}
    """.trimIndent()

    @Test
    fun `row present gives price with data date beside it`() {
        val hit = TrainFaresParser.parse(pack).lookupByCodes("CAI", "ALX")
        assertEquals(65.0, hit!!.priceEgp, 0.0)
        assertEquals("65 جنيه · بيانات 2026-12-10", hit.labelAr())
        assertFalse(hit.reversed)
    }

    @Test
    fun `no row in either direction means no price, never computed`() {
        val table = TrainFaresParser.parse(pack)
        assertNull(table.lookupByCodes("CAI", "ASW"))
        assertNull(table.lookupByCodes("ALX", "TNT"))
        assertNull(table.lookupByNames("القاهرة", "أسوان"))
    }

    @Test
    fun `reverse direction answers only through the existing row, flagged`() {
        val hit = TrainFaresParser.parse(pack).lookupByCodes("ALX", "CAI")
        assertEquals(65.0, hit!!.priceEgp, 0.0)
        assertTrue(hit.reversed)
    }

    @Test
    fun `malformed and zero-price rows are dropped, not repaired`() {
        val table = TrainFaresParser.parse(pack)
        assertEquals(2, table.rows.size)
        assertNull(table.lookupByCodes("CAI", "BAD"))
        assertNull(table.lookupByCodes("CAI", "NUL"))
    }

    @Test
    fun `medium confidence join is flagged, high is not`() {
        val table = TrainFaresParser.parse(pack)
        assertTrue(table.lookupByNames("القاهرة", "طنطا")!!.mediumConfidenceJoin)
        assertFalse(table.lookupByCodes("CAI", "ALX")!!.mediumConfidenceJoin)
    }

    @Test
    fun `bare array shape parses with verified default date`() {
        val table = TrainFaresParser.parse(
            """[{"station_a_code":"A","station_b_code":"B","price_egp":12.5}]""",
        )
        assertEquals("12.5 جنيه · بيانات 2026-12-10", table.lookupByCodes("A", "B")!!.labelAr())
    }

    @Test
    fun `empty and garbage packs degrade to honest empty`() {
        assertTrue(TrainFaresParser.parse("").isEmpty)
        assertTrue(TrainFaresParser.parse("not json").isEmpty)
        assertNull(TrainFaresParser.parse("{}").lookupByCodes("CAI", "ALX"))
    }

    @Test
    fun `bus pack asset path matches landed file`() {
        assertEquals("data/bus-data.json", BusDataPack.ASSET)
    }
}
