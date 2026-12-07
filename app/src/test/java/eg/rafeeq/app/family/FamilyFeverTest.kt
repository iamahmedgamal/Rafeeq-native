package eg.rafeeq.app.family

import eg.rafeeq.app.family.ui.FamilyUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** The fever log and the unified timeline, against the rules Family.jsx:260-272 and :309-313 apply. */
class FamilyFeverTest {

    private val now = Instant.parse("2026-12-05T08:00:00Z")

    @Test
    fun aReadingCarriesAReminderOnlyWhenAsked() {
        val withReminder = FamilyFever.addFever("c1", " 38.2 ", " كمادات ", 4, now, "fv1")
        assertEquals("fv1", withReminder.id)
        assertEquals("38.2", withReminder.temp)
        assertEquals("كمادات", withReminder.note)
        assertEquals("2026-12-05T08:00:00Z", withReminder.at)
        assertEquals("2026-12-05T12:00:00Z", withReminder.remindAt)
        val noReminder = FamilyFever.addFever("c1", "37.0", "", 0, now, "fv2")
        assertEquals("", noReminder.remindAt)
    }

    @Test
    fun temperatureSeriesUsesOnlyRealNumericDatedRowsAndSortsOldestFirst() {
        val rows = listOf(
            FeverEntry("new", "c1", at = "2026-12-05T09:00:00Z", temp = "٣٨٫٢"),
            FeverEntry("old", "c1", at = "2026-12-05T06:00:00Z", temp = "37,5"),
            FeverEntry("bad-value", "c1", at = "2026-12-05T07:00:00Z", temp = "--"),
            FeverEntry("bad-time", "c1", at = "not-a-date", temp = "38.0")
        )
        val series = FamilyFever.temperatureSeries(rows)
        assertEquals(listOf("old", "new"), series.map { it.id })
        assertEquals(listOf(37.5, 38.2), series.map { it.celsius })
    }

    @Test
    fun temperatureSeriesDoesNotCreatePointsWhenThereIsLessThanTwoReadings() {
        assertTrue(FamilyFever.temperatureSeries(emptyList()).isEmpty())
        val one = FeverEntry("one", "c1", at = now.toString(), temp = "38.1")
        assertEquals(1, FamilyFever.temperatureSeries(listOf(one)).size)
    }

    @Test
    fun theTimelineIsNewestFirstAndCarriesBothKinds() {
        val fevers = listOf(
            FeverEntry("f1", "c1", at = "2026-12-05T06:00:00Z", temp = "38.5", note = "خمول"),
            FeverEntry("f2", "c1", at = "2026-12-05T09:00:00Z", temp = "37.2", note = "")
        )
        val meds = listOf(
            FamilyMed("m1", "c1", "شراب", "5 مل", hrs = 8, total = 3, doctor = "سامي",
                doseHistory = listOf("2026-12-05T07:00:00Z", "2026-12-05T10:00:00Z")),
            FamilyMed("m2", "c1", "قطرة", "2 نقط", hrs = 12, total = 2, doseHistory = listOf("2026-12-05T05:00:00Z"))
        )
        val timeline = FamilyFever.timeline(fevers, meds)
        assertEquals(5, timeline.size)
        assertEquals(listOf("2026-12-05T10:00:00Z", "2026-12-05T09:00:00Z", "2026-12-05T07:00:00Z",
            "2026-12-05T06:00:00Z", "2026-12-05T05:00:00Z"), timeline.map { it.at.toString() })
        assertEquals("قياس حرارة: 38.5°C", timeline[3].title)
        assertEquals("خمول", timeline[3].sub)
        assertEquals("جرعة دواء: شراب", timeline[0].title)
        assertEquals("5 مل · د. سامي", timeline[0].sub)
        assertEquals("جرعة دواء: قطرة", timeline[4].title)
        assertEquals("2 نقط", timeline[4].sub)
    }

    @Test
    fun theTimelineKeepsTheNewestTwentyFive() {
        val fevers = List(40) { index ->
            FeverEntry("f$index", "c1", at = Instant.parse("2026-12-05T00:00:00Z").plusSeconds(index * 60L).toString(), temp = "37.0")
        }
        val timeline = FamilyFever.timeline(fevers, emptyList())
        assertEquals(25, timeline.size)
        assertEquals("f39", timeline.first().id)
        assertEquals("f15", timeline.last().id)
    }

    @Test
    fun registeringADoseCapsAtTheTotalAndKeepsTheLastTwenty() {
        val med = FamilyMed("m1", "c1", "شراب", "5 مل", hrs = 8, total = 2, taken = 1)
        val once = FamilyFever.registerDose(med, now)
        assertEquals(2, once.taken)
        val again = FamilyFever.registerDose(once, now.plusSeconds(3600))
        assertEquals(2, again.taken)
        assertEquals(2, again.doseHistory.size)
        val long = FamilyMed("m2", "c1", "فيتامين", "قرص", hrs = 24, total = 365, ongoing = true,
            doseHistory = List(20) { "2026-12-01T09:00:00Z" })
        assertEquals(20, FamilyFever.registerDose(long, now).doseHistory.size)
        assertEquals(now.toString(), FamilyFever.registerDose(long, now).doseHistory.last())
        assertTrue(FamilyFever.registerDose(long.copy(stopped = true), now).doseHistory.size == 20)
    }

    @Test
    fun aReadOnlyMemberCannotLogOrClear() {
        val child = FamilyMember("c1", "طفل", "طفل", birthDate = "2026-10-01")
        val other = FamilyMember("c2", "طفلة", "طفلة", birthDate = "2024-05-01")
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(child, other)), selId = "c2")
        assertTrue(ui.addFever("38.0", "", 0, now, "fv9").fevers.isEmpty())
        val stored = ui.copy(fevers = listOf(FeverEntry("f1", "c2", at = now.toString(), temp = "38")))
        assertTrue(stored.clearFevers().fevers.size == 1)
    }

    @Test
    fun feversAndDoseHistoryRoundTripThroughTheStoredShape() {
        val fevers = listOf(FeverEntry("f1", "c1", "2026-12-05T12:00:00Z", "38.2", "خمول", "2026-12-05T08:00:00Z"))
        assertEquals(fevers, FamilyJson.readFevers(FamilyJson.writeFevers(fevers)))
        val meds = listOf(FamilyMed("m1", "c1", "شراب", "5 مل", hrs = 8, total = 3,
            doseHistory = listOf("2026-12-05T07:00:00Z")))
        assertEquals(meds, FamilyJson.readMeds(FamilyJson.writeMeds(meds)))
    }
}
