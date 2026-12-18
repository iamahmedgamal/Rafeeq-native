package eg.rafeeq.app.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The one checklist (Ahmed, 19 Dec). The screen only draws what these functions decide, so the
 * counting, the storage key and the "finished" set are held here on the JVM.
 */
class ServiceChecklistTest {

    private fun svc(id: String, docs: List<String>, steps: List<String> = emptyList()) = GovernmentService(
        id = id, name = "خدمة $id", source = "مصدر", sourceTitle = "المصدر", sourceUrl = "https://example.invalid",
        checkedAt = "2026-12-18", online = "", office = "", documents = docs, steps = steps,
        fees = emptyList(), note = "",
    )

    @Test fun onlyServicesWithPapersAreChecklists() {
        val catalog = listOf(svc("a", listOf("بطاقة")), svc("b", emptyList()))
        assertEquals(listOf("a"), ServiceChecklist.withDocs(catalog).map { it.id })
    }

    @Test fun docKeyMatchesTheDetailScreenFormat() {
        // The detail screen stores `serviceId||caseId||hash`; with no case chosen that is `id||hash`,
        // so a paper ticked on the checklist screen reads ticked on the service screen.
        assertEquals("passport||" + "جواز السفر".hashCode(), ServiceChecklist.docKey("passport", "جواز السفر"))
    }

    @Test fun doneCountCountsOnlyPapersOfThisService() {
        val s = svc("a", listOf("بطاقة", "جواز", "صورة"))
        val have = mapOf(
            ServiceChecklist.docKey("a", "بطاقة") to true,
            ServiceChecklist.docKey("a", "جواز") to true,
            ServiceChecklist.docKey("a", "صورة") to false,
            ServiceChecklist.docKey("b", "بطاقة") to true,
        )
        assertEquals(2, ServiceChecklist.doneCount(s, have))
    }

    @Test fun percentFloorsAndNeverPassesAHundred() {
        assertEquals(0, ServiceChecklist.percent(0, 0))
        assertEquals(0, ServiceChecklist.percent(0, 3))
        assertEquals(33, ServiceChecklist.percent(1, 3))
        assertEquals(66, ServiceChecklist.percent(2, 3))
        assertEquals(100, ServiceChecklist.percent(3, 3))
        assertEquals(100, ServiceChecklist.percent(4, 3))
        assertEquals(0, ServiceChecklist.percent(-1, 3))
    }

    @Test fun finishedIsOnlyTheServicesWhosePapersAreAllTicked() {
        val catalog = listOf(
            svc("a", listOf("بطاقة", "جواز")),
            svc("b", listOf("بطاقة", "جواز")),
            svc("c", emptyList()),
        )
        val have = mapOf(
            ServiceChecklist.docKey("a", "بطاقة") to true,
            ServiceChecklist.docKey("a", "جواز") to true,
            ServiceChecklist.docKey("b", "بطاقة") to true,
        )
        assertEquals(listOf("a"), ServiceChecklist.finished(catalog, have).map { it.id })
        assertTrue(ServiceChecklist.finished(catalog, emptyMap()).isEmpty())
    }

    @Test fun anEmptyServiceIsNeverFinished() {
        // A reference row with no papers must not read as "done": nothing was ticked.
        assertEquals(emptyList<String>(), ServiceChecklist.finished(listOf(svc("c", emptyList())), emptyMap()).map { it.id })
    }
}
