package parity.family

import eg.rafeeq.app.family.FamilyJson
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyRecords
import eg.rafeeq.app.family.FamilyWho
import eg.rafeeq.app.family.GrowthEntry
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

}
