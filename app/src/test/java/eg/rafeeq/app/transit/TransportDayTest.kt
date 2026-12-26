package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Which day the transport section opens on (main, 22 Dec).
 *
 * The prices are read at midnight and a day rolls over before the nightly read finishes, so the stored scalar
 * `meta.travelDateBuses` can still say 22 while people are living in 23. The screen must open on the Cairo day, and
 * only fall back to the scalar when the file carries no dated sets at all.
 */
class TransportDayTest {

    private fun index(
        today: String?,
        busDates: List<String>,
        complete: Map<String, Boolean>,
        scalar: String,
        // A day the publisher has not judged yet: `complete` absent from its set, which is what a day still being
        // read looks like in the file. Distinct from `false`, which is a day published and known to be partial.
        unknown: Set<String> = emptySet(),
    ): String? {
        val dates = busDates.joinToString(",") { "\"$it\"" }
        // One line per set: MiniJson is strict, and a wrapped object parsed as no set at all would make this test
        // pass for the wrong reason.
        val sets = busDates.joinToString(",") { d ->
            """"$d": {"travelDate": "$d", "fetchedAt": "${d}T23:10:00", "total": 2, "complete": ${if (d in unknown) "null" else (complete[d] ?: true)}, "origins": [{"origin": "ابو قرقاص", "file": "bus-$d.json", "rows": 2}]}"""
        }
        val text = """
        {
          "meta": { "travelDateBuses": "$scalar", "fetchedAtBuses": "${scalar}T23:10:00",
                    "travelDateTrains": "$scalar", "fetchedAtTrains": "${scalar}T23:10:00",
                    "sets": { "buses": { "travelDate": "$scalar", "fetchedAt": "${scalar}T23:10:00" },
                              "trains": { "travelDate": "$scalar", "fetchedAt": "${scalar}T23:10:00" } } },
          "buses": { "dates": [$dates], "total": 2, "sets": { $sets } },
          "trains": { "total": 2, "origins": [ { "origin": "ابوتشت", "file": "train-1.json", "rows": 2 } ] }
        }
        """
        return TransportPriceBatch.parseIndex(text, today)?.travelDate
    }

    @Test
    fun `a day that rolled over opens on the Cairo day, not the stored scalar`() {
        // The scalar says 22 - written before midnight - and both days are in the file.
        assertEquals(
            "the screen opens on 23, the day people are living in",
            "2026-12-23",
            index("2026-12-23", listOf("2026-12-22", "2026-12-23"), mapOf("2026-12-22" to true), "2026-12-22", unknown = setOf("2026-12-23")),
        )
    }

    @Test
    fun `when today is missing the newest complete day wins`() {
        assertEquals(
            "23 is incomplete, so 22 opens",
            "2026-12-22",
            index("2026-12-24", listOf("2026-12-21", "2026-12-22", "2026-12-23"), mapOf("2026-12-22" to true, "2026-12-23" to false), "2026-12-21"),
        )
    }

    @Test
    fun `today wins even while its read is still running`() {
        assertEquals(
            "an incomplete today is still today",
            "2026-12-23",
            index("2026-12-23", listOf("2026-12-22", "2026-12-23"), mapOf("2026-12-22" to true), "2026-12-22", unknown = setOf("2026-12-23")),
        )
    }

    @Test
    fun `a published incomplete today opens on the last complete day`() {
        // 25 Dec is published with complete = false: 670 bus rows against 1424 on the 24th. A partial day is not
        // a default (main, 25 Dec) - the section opens on the last complete day, and the screen says which day it
        // is showing.
        assertEquals(
            "25 is published and incomplete, so 24 opens",
            "2026-12-24",
            index("2026-12-25", listOf("2026-12-24", "2026-12-25"), mapOf("2026-12-24" to true, "2026-12-25" to false), "2026-12-24"),
        )
    }
}
