package eg.rafeeq.app.services

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ServiceEligibilityTest {
    @Test fun onlyRetiredIdCaseIsUnavailable() {
        assertTrue(ServiceEligibility.isRetiredCase("id-card", "first-under-15"))
        assertNull(ServiceEligibility.savedCase("id-card", "first-under-15"))
        assertEquals("first-15-plus", ServiceEligibility.savedCase("id-card", "first-15-plus"))
        assertEquals("renew", ServiceEligibility.savedCase("id-card", "renew"))
        assertFalse(ServiceEligibility.isRetiredCase("passport", "child"))
        assertEquals("child", ServiceEligibility.savedCase("passport", "child"))
        assertEquals("بطاقة لأول مرة — 15 سنة فأكثر", ServiceEligibility.FIRST_ID_LABEL)
    }

    @Test fun bothCaseOwnersAndOldPaperLinkUseTheEligibilityRule() {
        val base = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        fun src(name: String) = File(base, "eg/rafeeq/app/services/$name").readText()
        val flows = src("ServiceCaseFlows.kt")
        assertFalse(flows.contains("ServiceCase(id = \"first-under-15\""))
        assertTrue(flows.contains("ServiceCase(id = ServiceEligibility.FIRST_ID_CASE"))
        assertTrue(flows.contains("variant?.copy(name = ServiceEligibility.FIRST_ID_LABEL)"))
        assertTrue(flows.contains("ServiceCase(id = \"child\", label = \"جواز لمن أقل من 15 سنة\""))
        val screens = src("ui/ServicesScreen.kt")
        assertEquals(2, Regex("ServiceEligibility.ID_NOTICE").findAll(screens).count())
        assertTrue(screens.contains("!eg.rafeeq.app.services.ServiceEligibility.isRetiredCase(serviceId, caseId)"))
        assertTrue(src("ui/PaperScreen.kt").indexOf("ServiceEligibility.isRetiredCase") <
            src("ui/PaperScreen.kt").indexOf("val docs ="))
    }
}
