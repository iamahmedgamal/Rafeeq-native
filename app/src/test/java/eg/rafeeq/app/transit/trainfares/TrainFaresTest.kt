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
           {"pricing_file_code":"P1","pricing_file":"ثانية–مكيفة اسباني",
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

    /**
     * Exact context of the stored CAI->ALX row, for ALX->CAI reverse use.
     * No class: the pricing file IS the class (verified pack shape).
     */
    private val exactContext = TrainFareContext(
        pricingFileCode = "P1",
        distanceKm = 208.0,
    )

    private fun tableOf(vararg rows: String): TrainFareTable =
        TrainFaresParser.parse("""{"fares":[${rows.joinToString(",")}]}""")

    @Test
    fun `row present gives price with data date beside it`() {
        val hit = TrainFaresParser.parse(pack).lookupByCodes("CAI", "ALX")
        assertEquals(65.0, hit!!.priceEgp, 0.0)
        assertEquals("65 جنيه\nبيانات 2026-12-10", hit.labelAr())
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
    fun `reverse row answers with exact pricing file code and distance, no class field needed, labelled beside price`() {
        val hit = TrainFaresParser.parse(pack).lookupByCodes("ALX", "CAI", exactContext)
        assertEquals(65.0, hit!!.priceEgp, 0.0)
        assertTrue(hit.reversed)
        assertEquals("65 جنيه · أجرة الاتجاه العكسي\nبيانات 2026-12-10", hit.labelAr())
    }

    @Test
    fun `reverse without context is uncertain and removed, not guessed`() {
        val table = TrainFaresParser.parse(pack)
        assertNull(table.lookupByCodes("ALX", "CAI"))
        assertNull(table.lookupByCodes("ALX", "CAI", TrainFareContext()))
        assertNull(
            table.lookupByCodes(
                "ALX", "CAI",
                TrainFareContext(pricingFileCode = "P1"),
            ),
        )
        assertNull(
            table.lookupByCodes(
                "ALX", "CAI",
                TrainFareContext(distanceKm = 208.0),
            ),
        )
        // Pricing-file name alone is not enough: the rule keys on
        // pricing_file_code.
        assertNull(
            table.lookupByCodes(
                "ALX", "CAI",
                TrainFareContext(
                    pricingFile = "ثانية–مكيفة اسباني",
                    distanceKm = 208.0,
                ),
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
                    pricingFileCode = "P1",
                    pricingFile = "أولى–مكيفة اسباني",
                    distanceKm = 208.0,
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
                TrainFareContext(pricingFileCode = "P1", distanceKm = 90.0),
            ),
        )
    }

    @Test
    fun `degrees on a row are train data, never a fare class gate`() {
        // degrees/degree_groups belong to trains, not fare rows: a stray
        // degree value must neither block nor enable a reverse price.
        val table = tableOf(
            """{"pricing_file_code":"P1","pricing_file":"ثانية–مكيفة اسباني",
                "station_a_code":"CAI","station_b_code":"ALX",
                "distance_km":208,"price_egp":65,"degree":"first"}""",
        )
        val hit = table.lookupByCodes("ALX", "CAI", exactContext)
        assertEquals(65.0, hit!!.priceEgp, 0.0)
        assertTrue(hit.reversed)
    }

    @Test
    fun `opposing row with different price in same pricing file blocks reverse`() {
        // Direct ALX->CAI exists in P1 at a different price but with a
        // distance that does not match the asked journey, so it cannot
        // be shown itself — and it still blocks the reverse price.
        val table = tableOf(
            """{"pricing_file_code":"P1","station_a_code":"CAI","station_b_code":"ALX",
                "distance_km":208,"price_egp":65}""",
            """{"pricing_file_code":"P1","station_a_code":"ALX","station_b_code":"CAI",
                "distance_km":999,"price_egp":70}""",
        )
        assertNull(table.lookupByCodes("ALX", "CAI", exactContext))
    }

    @Test
    fun `opposing row in a different pricing file does not block reverse`() {
        val table = tableOf(
            """{"pricing_file_code":"P1","station_a_code":"CAI","station_b_code":"ALX",
                "distance_km":208,"price_egp":65}""",
            """{"pricing_file_code":"P2","station_a_code":"ALX","station_b_code":"CAI",
                "distance_km":208,"price_egp":110}""",
        )
        val hit = table.lookupByCodes("ALX", "CAI", exactContext)
        assertEquals(65.0, hit!!.priceEgp, 0.0)
        assertTrue(hit.reversed)
    }

    @Test
    fun `both directions priced differently shows ours only, reverse removed`() {
        val table = tableOf(
            """{"pricing_file_code":"P1","station_a_code":"CAI","station_b_code":"ALX",
                "distance_km":208,"price_egp":65}""",
            """{"pricing_file_code":"P1","station_a_code":"ALX","station_b_code":"CAI",
                "distance_km":208,"price_egp":70}""",
        )
        val ours = table.lookupByCodes("CAI", "ALX", exactContext)
        assertEquals(65.0, ours!!.priceEgp, 0.0)
        assertFalse(ours.reversed)
        assertEquals("65 جنيه\nبيانات 2026-12-10", ours.labelAr())
        val theirs = table.lookupByCodes("ALX", "CAI", exactContext)
        assertEquals(70.0, theirs!!.priceEgp, 0.0)
        assertFalse(theirs.reversed)
    }

    @Test
    fun `ambiguous direct prices are removed unless pricing file narrows to one`() {
        // Two pricing files = two classes (e.g. second vs first AC).
        val table = tableOf(
            """{"pricing_file_code":"P1","pricing_file":"ثانية–مكيفة اسباني",
                "station_a_code":"CAI","station_b_code":"ALX",
                "distance_km":208,"price_egp":65}""",
            """{"pricing_file_code":"P2","pricing_file":"أولى–مكيفة اسباني",
                "station_a_code":"CAI","station_b_code":"ALX",
                "distance_km":208,"price_egp":110}""",
        )
        assertNull(table.lookupByCodes("CAI", "ALX"))
        assertEquals(
            110.0,
            table.lookupByCodes(
                "CAI", "ALX",
                TrainFareContext(pricingFileCode = "P2", distanceKm = 208.0),
            )!!.priceEgp,
            0.0,
        )
        // Same file, same distance, two prices: nothing can narrow it.
        val sameFile = tableOf(
            """{"pricing_file_code":"P1","station_a_code":"CAI","station_b_code":"ALX",
                "distance_km":208,"price_egp":65}""",
            """{"pricing_file_code":"P1","station_a_code":"CAI","station_b_code":"ALX",
                "distance_km":208,"price_egp":70}""",
        )
        assertNull(sameFile.lookupByCodes("CAI", "ALX", exactContext))
        assertNull(sameFile.lookupByCodes("ALX", "CAI", exactContext))
    }

    @Test
    fun `crowded row never hides the price or its reverse label`() {
        val hit = TrainFaresParser.parse(pack).lookupByCodes("ALX", "CAI", exactContext)!!
        // Even a zero character budget keeps price + label + date.
        assertEquals(hit.labelAr(), hit.labelArOrNull(0))
        assertEquals("65 جنيه · أجرة الاتجاه العكسي\nبيانات 2026-12-10", hit.labelArOrNull(0))
        val direct = TrainFaresParser.parse(pack).lookupByCodes("CAI", "ALX")!!
        assertEquals(direct.labelAr(), direct.labelArOrNull(0))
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
        assertEquals("12.5 جنيه\nبيانات 2026-12-10", table.lookupByCodes("A", "B")!!.labelAr())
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
