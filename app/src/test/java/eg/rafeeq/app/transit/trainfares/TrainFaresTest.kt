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
            "distance_km":208,"price_egp":65,"class":"second"},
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

    /** Exact context of the stored CAI->ALX row, for ALX->CAI reverse use. */
    private val exactContext = TrainFareContext(
        pricingFileCode = "P1",
        distanceKm = 208.0,
        fareClass = "second",
    )

    private fun tableOf(vararg rows: String): TrainFareTable =
        TrainFaresParser.parse("""{"fares":[${rows.joinToString(",")}]}""")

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
    fun `reverse row answers only with exact file distance and class, labelled beside price`() {
        val hit = TrainFaresParser.parse(pack).lookupByCodes("ALX", "CAI", exactContext)
        assertEquals(65.0, hit!!.priceEgp, 0.0)
        assertTrue(hit.reversed)
        assertEquals("65 جنيه · سعر من الاتجاه العكسي · بيانات 2026-12-10", hit.labelAr())
    }

    @Test
    fun `reverse without context is uncertain and removed, not guessed`() {
        val table = TrainFaresParser.parse(pack)
        assertNull(table.lookupByCodes("ALX", "CAI"))
        assertNull(table.lookupByCodes("ALX", "CAI", TrainFareContext()))
        assertNull(
            table.lookupByCodes(
                "ALX", "CAI",
                TrainFareContext(pricingFileCode = "P1", distanceKm = 208.0),
            ),
        )
    }

    @Test
    fun `reverse row in a different pricing file never answers`() {
        val table = TrainFaresParser.parse(pack)
        assertNull(
            table.lookupByCodes("ALX", "CAI", exactContext.copy(pricingFileCode = "P2")),
        )
        assertNull(
            table.lookupByCodes(
                "ALX", "CAI",
                TrainFareContext(
                    pricingFile = "other-file",
                    distanceKm = 208.0,
                    fareClass = "second",
                ),
            ),
        )
    }

    @Test
    fun `reverse row with different or missing distance never answers`() {
        val table = TrainFaresParser.parse(pack)
        assertNull(
            table.lookupByCodes("ALX", "CAI", exactContext.copy(distanceKm = 209.0)),
        )
        assertNull(
            table.lookupByCodes(
                "TNT", "CAI",
                TrainFareContext(pricingFileCode = "P1", distanceKm = 90.0, fareClass = "second"),
            ),
        )
    }

    @Test
    fun `reverse row with different or missing class never answers`() {
        val table = TrainFaresParser.parse(pack)
        assertNull(
            table.lookupByCodes("ALX", "CAI", exactContext.copy(fareClass = "first")),
        )
        assertNull(
            table.lookupByCodes(
                "TNT", "CAI",
                TrainFareContext(pricingFileCode = "P1", distanceKm = 90.0, fareClass = "second"),
            ),
        )
    }

    @Test
    fun `both directions priced differently shows ours only, reverse removed`() {
        val table = tableOf(
            """{"pricing_file_code":"P1","station_a_code":"CAI","station_b_code":"ALX",
                "distance_km":208,"price_egp":65,"class":"second"}""",
            """{"pricing_file_code":"P1","station_a_code":"ALX","station_b_code":"CAI",
                "distance_km":208,"price_egp":70,"class":"second"}""",
        )
        val ours = table.lookupByCodes("CAI", "ALX", exactContext)
        assertEquals(65.0, ours!!.priceEgp, 0.0)
        assertFalse(ours.reversed)
        assertEquals("65 جنيه · بيانات 2026-12-10", ours.labelAr())
        val theirs = table.lookupByCodes("ALX", "CAI", exactContext)
        assertEquals(70.0, theirs!!.priceEgp, 0.0)
        assertFalse(theirs.reversed)
    }

    @Test
    fun `ambiguous direct prices are removed unless context narrows to one`() {
        val table = tableOf(
            """{"pricing_file_code":"P1","station_a_code":"CAI","station_b_code":"ALX",
                "distance_km":208,"price_egp":65,"class":"second"}""",
            """{"pricing_file_code":"P1","station_a_code":"CAI","station_b_code":"ALX",
                "distance_km":208,"price_egp":110,"class":"first"}""",
        )
        assertNull(table.lookupByCodes("CAI", "ALX"))
        assertEquals(
            110.0,
            table.lookupByCodes("CAI", "ALX", exactContext.copy(fareClass = "first"))!!.priceEgp,
            0.0,
        )
    }

    @Test
    fun `crowded row removes the reversed price entirely, label never dropped`() {
        val hit = TrainFaresParser.parse(pack).lookupByCodes("ALX", "CAI", exactContext)!!
        assertEquals(hit.labelAr(), hit.labelArOrNull(hit.labelAr().length))
        assertNull(hit.labelArOrNull(hit.labelAr().length - 1))
        val direct = TrainFaresParser.parse(pack).lookupByCodes("CAI", "ALX")!!
        assertEquals(direct.labelAr(), direct.labelArOrNull(direct.labelAr().length))
        assertTrue(direct.labelAr().length < hit.labelAr().length)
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
