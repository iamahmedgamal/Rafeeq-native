package eg.rafeeq.app.transit

import org.junit.Assert.*
import org.junit.Test

class LocalLegPlannerTest {
    private fun bus(no: String, route: String, confirmed: Boolean = true): JMap =
        mapOf("no" to no, "route" to route, "source" to "https://example.test/data",
            "sourceTier" to "official", "currentOperationConfirmed" to confirmed)

    @Test fun mixedSeparatorsDoNotInventStopsInsideQualifiers() {
        assertEquals(listOf("شارع الهرم", "ميدان الجيزة", "جامعة القاهرة (باب 1 – باب 2)", "الدقي"),
            PublicTransitLogic.routeStops("شارع الهرم ← ميدان الجيزة -جامعة القاهرة (باب 1 – باب 2) – الدقي"))
    }

    @Test fun exactDirectionAndNoFabricatedStationAlias() {
        val data = listOf(bus("M21", "شارع الهرم – ميدان الجيزة – جامعة القاهرة"))
        val option = LocalLegPlanner.options(data, "شارع الهرم", "ميدان الجيزة").single()
        assertEquals("M21", option.legs.single().row["no"])
        assertTrue(LocalLegPlanner.options(data, "ميدان الجيزة", "شارع الهرم").isEmpty())
        assertTrue(LocalLegPlanner.options(data, "شارع الهرم", "محطة قطار الجيزة").isEmpty())
        assertTrue(LocalLegPlanner.options(data, "الهرم", "ميدان الجيزة").isEmpty())
    }

    @Test fun exactCommonStopOnlyForOneChangeAndDirectFirst() {
        val data = listOf(bus("A", "البداية – نقطة تبديل"), bus("B", "نقطة تبديل – النهاية"),
            bus("C", "البداية – النهاية", false), bus("X", "النهاية – نقطة تبديل"))
        val options = LocalLegPlanner.options(data, "البداية", "النهاية")
        assertEquals(1, options[0].legs.size)
        assertFalse(options[0].confirmed)
        assertEquals(listOf("A", "B"), options[1].legs.map { it.row["no"] })
        assertEquals("نقطة تبديل", options[1].legs[0].alight)
    }

    @Test fun closedUnsourcedAndRepeatedStopDoNotBecomeAPlan() {
        val row = bus("A", "البداية – النهاية")
        val candidates = listOf(row + ("status" to "closed"), row - "source", bus("B", "البداية – وسط – البداية – النهاية"))
        assertTrue(LocalLegPlanner.options(candidates, "البداية", "النهاية").isEmpty())
    }
}
