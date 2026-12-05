package parity.family

import eg.rafeeq.app.family.FamilyJson
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyRecords
import eg.rafeeq.app.family.FamilyWho
import eg.rafeeq.app.family.GrowthEntry
import eg.rafeeq.app.family.LabEntry
import eg.rafeeq.app.family.ui.FamilyUi
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import parity.resourceText
import java.nio.file.Files
import java.nio.file.Paths

/** Growth and lab records against Family.jsx:276-286, plus the WHO table against the legacy data. */
class FamilyRecordsTest {

    @Test
    fun aMeasurementNeedsAWeightOrAHeight() {
        assertNull(FamilyRecords.addGrowth("c1", "2026-12-05", "", "  ", "", "g1"))
        val weightOnly = FamilyRecords.addGrowth("c1", "2026-12-05", "8.4", "", "", "g1")!!
        assertEquals(8.4, weightOnly.w, 0.001)
        assertEquals(0.0, weightOnly.h, 0.001)
        val both = FamilyRecords.addGrowth("c1", "2026-12-05", "8.4", "70.5", "44", "g2")!!
        assertEquals(70.5, both.h, 0.001)
        assertEquals(44.0, both.head, 0.001)
    }

    @Test
    fun aLabRowNeedsANameAndAValue() {
        assertNull(FamilyRecords.addLab("c1", " ", "12", "", "", "", "", "", "", "l1"))
        assertNull(FamilyRecords.addLab("c1", "Hb", "", "", "", "", "", "", "", "l1"))
        val lab = FamilyRecords.addLab("c1", " Hb ", " 11.2 ", " 12 ", " 16 ", "2026-12-01", " معمل ", " ملاحظة ", "", "l2")!!
        assertEquals("Hb", lab.name)
        assertEquals("11.2", lab.value)
        assertEquals("معمل", lab.center)
    }

    @Test
    fun theLabFlagOnlyComparesWithThePrintedRange() {
        fun lab(value: String, min: String, max: String) = LabEntry("l", "c1", "Hb", value, min, max)
        assertEquals(FamilyRecords.BELOW, FamilyRecords.labFlag(lab("10", "12", "16")))
        assertEquals(FamilyRecords.ABOVE, FamilyRecords.labFlag(lab("17", "12", "16")))
        assertEquals("", FamilyRecords.labFlag(lab("14", "12", "16")))
        assertEquals("", FamilyRecords.labFlag(lab("سلبي", "", "")))
        assertEquals("", FamilyRecords.labFlag(lab("14", "", "")))
    }

    @Test
    fun theSeriesIsTheNewestEightOldestFirst() {
        val entries = List(10) { GrowthEntry("g$it", "c1", "2026-12-01", 8.0 + it) }
        val series = FamilyRecords.growthSeries(entries)
        assertEquals(8, series.size)
        assertEquals("g0", series.last().id)
        assertEquals("g7", series.first().id)
    }

    @Test
    fun theWhoRowIsTheClosestAgeAndTiesKeepTheEarlierRow() {
        assertEquals(0, FamilyRecords.whoRef(0)!!.m)
        assertEquals(0, FamilyRecords.whoRef(1)!!.m)
        assertEquals(2, FamilyRecords.whoRef(3)!!.m)
        assertEquals(36, FamilyRecords.whoRef(48)!!.m)
        assertEquals(9, FamilyRecords.whoRef(9)!!.m)
    }

    @Test
    fun theWhoTableMatchesTheLegacyData() {
        val fixture = JSONArray(
            resourceText("family/who.json")
        )
        assertEquals(fixture.length(), FamilyWho.ROWS.size)
        for (i in 0 until fixture.length()) {
            val row = fixture.getJSONObject(i)
            val got = FamilyWho.ROWS[i]
            assertEquals(row.getInt("m"), got.m)
            assertEquals(row.getJSONArray("w").getDouble(0), got.wMin, 0.001)
            assertEquals(row.getJSONArray("w").getDouble(1), got.wMax, 0.001)
            assertEquals(row.getJSONArray("h").getDouble(0), got.hMin, 0.001)
            assertEquals(row.getJSONArray("h").getDouble(1), got.hMax, 0.001)
        }
    }

    @Test
    fun growthAndLabsRoundTripThroughTheStoredShape() {
        val growth = listOf(GrowthEntry("g1", "c1", "2026-12-05", 8.4, 70.5, 44.0))
        assertEquals(growth, FamilyJson.readGrowth(FamilyJson.writeGrowth(growth)))
        val labs = listOf(LabEntry("l1", "c1", "Hb", "11.2", "12", "16", "2026-12-01", "معمل", "ملاحظة", ""))
        assertEquals(labs, FamilyJson.readLabs(FamilyJson.writeLabs(labs)))
    }

    @Test
    fun aReadOnlyMemberCannotRecordOrDelete() {
        val child = FamilyMember("c1", "طفل", "طفل", birthDate = "2026-10-01")
        val other = FamilyMember("c2", "طفلة", "طفلة", birthDate = "2024-05-01")
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(child, other)), selId = "c2")
        assertTrue(ui.addGrowth("2026-12-05", "8", "70", "", "g1").growth.isEmpty())
        assertTrue(ui.addLab("Hb", "12", "", "", "", "", "", "", "l1").labs.isEmpty())
        val stored = ui.copy(growth = listOf(GrowthEntry("g1", "c2")), labs = listOf(LabEntry("l1", "c2", "Hb", "12")))
        assertEquals(1, stored.removeGrowth("g1").growth.size)
        assertEquals(1, stored.removeLab("l1").labs.size)
    }

    @Test
    fun recordsAreScopedToTheActiveMember() {
        val child = FamilyMember("c1", "طفل", "طفل", birthDate = "2026-10-01")
        val other = FamilyMember("c2", "طفلة", "طفلة", birthDate = "2024-05-01")
        val ui = FamilyUi(
            members = FamilyUi.ensureSelf(listOf(child, other)), selId = "c1",
            growth = listOf(GrowthEntry("g1", "c2"), GrowthEntry("g2", "c1")),
            labs = listOf(LabEntry("l1", "c2", "Hb", "12"))
        )
        assertEquals(listOf("g2"), ui.memberGrowth.map { it.id })
        assertTrue(ui.memberLabs.isEmpty())
    }
}
