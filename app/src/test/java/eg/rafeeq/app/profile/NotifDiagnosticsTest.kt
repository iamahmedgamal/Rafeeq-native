package eg.rafeeq.app.profile

import org.junit.Assert.*
import org.junit.Test

class NotifDiagnosticsTest {
    @Test fun evaluatesHealthAndChecks() {
        val healthy = NotifDiagnostics.Snapshot(true, true, true, "Google")
        assertTrue(healthy.allHealthy)
        assertTrue(NotifDiagnostics.checks(healthy).all { it.ok })

        val restricted = NotifDiagnostics.Snapshot(true, false, false, "Samsung")
        assertFalse(restricted.allHealthy)
        val checks = NotifDiagnostics.checks(restricted)
        assertEquals(3, checks.size)
        assertTrue(checks[0].ok)
        assertFalse(checks[1].ok)
        assertFalse(checks[2].ok)
    }

    @Test fun matchesMajorOemGuidance() {
        assertTrue(NotifDiagnostics.oemGuidanceKey("SAMSUNG").contains("سامسونج"))
        assertTrue(NotifDiagnostics.oemGuidanceKey("Xiaomi").contains("شاومي"))
        assertTrue(NotifDiagnostics.oemGuidanceKey("HUAWEI").contains("هواوي"))
        assertTrue(NotifDiagnostics.oemGuidanceKey("realme").contains("ريلمي"))
        assertTrue(NotifDiagnostics.oemGuidanceKey("Google").contains("غير مقيّد"))
    }
}
