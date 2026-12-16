package eg.rafeeq.app.lanes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The native emergency list is the web's documented EMERGENCY list, verbatim. */
class EmergencyLaneTest {
    @Test fun lifeSafetyNumbersLead() {
        assertEquals(listOf("122", "123", "180"), EmergencyLane.ROWS.take(3).map { it.number })
    }

    @Test fun fullDocumentedListInWebOrder() {
        assertEquals(16, EmergencyLane.ROWS.size)
        assertEquals(
            listOf("122", "123", "180", "137", "129", "121", "125", "16000", "15115",
                "16023", "01221110000", "126", "19588", "16217", "16528", "19468"),
            EmergencyLane.ROWS.map { it.number },
        )
        assertTrue(EmergencyLane.ROWS.all { it.name.isNotBlank() && it.desc.isNotBlank() })
        assertTrue(EmergencyLane.ROWS.all { row -> row.number.all { it.isDigit() } })
    }

    @Test fun emergencyIsAnAllowedNavTarget() {
        assertTrue(eg.rafeeq.app.nav.NavTargets.isAllowed("emergency"))
        assertTrue("emergency" in eg.rafeeq.app.nav.NavTargets.banner)
    }
}
