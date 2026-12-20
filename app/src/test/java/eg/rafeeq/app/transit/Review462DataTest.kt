package eg.rafeeq.app.transit

import org.junit.Assert.*
import org.junit.Test

class Review462DataTest {
    private val rows = listOf(9, 16, 23, 39).mapIndexed { i, n ->
        mapOf("maxStations" to n, "publicEgp" to 11 + i, "reducedEgp" to 6, "accessibleEgp" to 5)
    }

    private fun evidence(bands: List<JMap>) = TransitEvidence(mapOf(
        "METRO_FARES" to mapOf("source" to "https://www.cairo.gov.eg/metro",
            "currency" to "EGP", "checkedAt" to "2026-12-20", "bands" to bands),
        "METRO_SERVICE" to mapOf("line2" to mapOf("firstTrain" to "05:15",
            "serviceEnd" to "24:00", "source" to "https://www.cairometro.gov.eg/operations/2",
            "checkedAt" to "2026-12-20"))
    ))

    @Test fun usesPublishedBandsAndNeverGuessesLineThree() {
        val data = evidence(rows)
        assertEquals(11, data.band(9)?.regular)
        assertEquals(12, data.band(10)?.regular)
        assertEquals(14, data.band(39)?.regular)
        assertNull(data.band(40))
        assertNull(data.hours("line3"))
        assertEquals("24:00", data.hours("line2")?.end)
    }

    @Test fun rejectsPartialOrBrokenTable() {
        assertNull(evidence(rows.dropLast(1)).band(1))
        assertNull(evidence(rows + rows.first()).band(10))
        assertNull(evidence(rows.reversed()).band(12))
    }
}
