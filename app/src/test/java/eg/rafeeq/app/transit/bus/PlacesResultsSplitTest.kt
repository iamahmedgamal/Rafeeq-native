package eg.rafeeq.app.transit.bus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * An empty station list is not a company without stations. On the runner GoBus and High Jet answered 200 with
 * nothing, the picker showed only the two Distribusion cities, and the screen said nothing at all — a partial
 * list that looked complete. This holds the rule: empty is reported as missing, never merged in as "all of it".
 */
class PlacesResultsSplitTest {

    private fun ok(operator: String, places: List<BusPlace>) =
        operator to BusPlacesResult.Ok(operator, places, emptyList(), Instant.EPOCH, "https://example.invalid")

    private fun place(id: String, name: String, operator: String) = BusPlace(
        id = id, name = name, region = null, operator = operator,
        sells = true, sellsFrom = true, sellsTo = true,
    )

    @Test
    fun anEmptyAnswerIsMissingNotSuccess() {
        val split = partitionPlacesResults(
            listOf(
                ok(BusOperatorIds.GOBUS, emptyList()),
                ok(BusOperatorIds.SUPERJET, listOf(place("EGCAI", "القاهرة", BusOperatorIds.SUPERJET))),
            ),
        )
        assertEquals(listOf(BusOperatorIds.GOBUS), split.empty)
        assertTrue(split.failed.isEmpty())
        assertEquals(setOf(BusOperatorIds.SUPERJET), split.byOperator.keys)
    }

    @Test
    fun aFailureAndAnEmptyAnswerStayApart() {
        val split = partitionPlacesResults(
            listOf(
                ok(BusOperatorIds.GOBUS, emptyList()),
                BusOperatorIds.HIGHJET to BusPlacesResult.Failed(
                    BusOperatorIds.HIGHJET, BusError.UpstreamUnreachable, Instant.EPOCH, "https://example.invalid",
                ),
            ),
        )
        assertEquals(listOf(BusOperatorIds.GOBUS), split.empty)
        assertEquals(listOf(BusOperatorIds.HIGHJET), split.failed)
        assertTrue(split.byOperator.isEmpty())
    }
}
