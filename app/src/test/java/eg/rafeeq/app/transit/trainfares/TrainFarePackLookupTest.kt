package eg.rafeeq.app.transit.trainfares

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/** Known pair from the landed pack (Cairo -> Ashmun, pricing file 3). */
class TrainFarePackLookupTest {
    @Test fun knownPairReturnsRowFromPackShape() {
        val json = """{"prices":[{"pricing_file_code":3,"pricing_file":"ثانية–مكيفة اسباني","station_a_code":19100,"station_a":"القاهره","station_b_code":41300,"station_b":"اشمون","distance_km":44.71,"price_egp":50}],"station_join":[{"station_code":19100,"station_name":"القاهرة","confidence":"high"},{"station_code":41300,"station_name":"أشمون","confidence":"high"}]}"""
        val table = TrainFaresParser.parse(json)
        val hit = table.lookupByCodes("19100", "41300")
        assertNotNull(hit)
        assertEquals(50.0, hit!!.priceEgp, 0.001)
    }
}
