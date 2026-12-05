package parity.family

import eg.rafeeq.app.family.Vitals
import eg.rafeeq.app.family.VitalReading
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import parity.resourceText

/**
 * The vitals rules against utils/vitals.js (2.10.53): the six types with their ranges, normalisation, every
 * classification branch for an adult and for a child, formatting, one member's readings, and the sparkline series.
 * A range that drifts by a point tells a parent the wrong thing, so every branch is pinned by the fixture.
 */
class VitalsParityTest {

    /**
     * utils/vitals.js names «بعد الأكل» while its own chip says «بعد الأكل بساعتين». Ruled 2026-12-05 that the
     * app says it the same way in both places, so this one note departs from legacy; every other note is
     * compared to legacy exactly.
     */
    private fun expectedNote(legacy: String): String =
        legacy.replace("«بعد الأكل»", "«بعد الأكل بساعتين»")

    private fun fixture(): JSONObject = JSONObject(resourceText("family/vitals.json"))

    private fun rawOf(obj: JSONObject): Map<String, String?> {
        val out = mutableMapOf<String, String?>()
        obj.keys().forEach { key -> out[key] = if (obj.isNull(key)) null else obj.get(key).toString() }
        return out
    }

    private fun readingOf(obj: JSONObject): VitalReading {
        val values = mutableMapOf<String, Double>()
        listOf("v", "sys", "dia").forEach { key -> if (obj.has(key) && !obj.isNull(key)) values[key] = obj.getDouble(key) }
        return VitalReading(
            id = obj.optString("id", "r"),
            memberId = obj.optString("memberId", "c1"),
            type = obj.getString("type"),
            at = obj.optLong("at", 0L),
            note = obj.optString("note", ""),
            values = values,
            pulse = if (obj.has("pulse") && !obj.isNull("pulse")) obj.getDouble("pulse") else null,
            ctx = if (obj.has("ctx") && !obj.isNull("ctx")) obj.getString("ctx") else null
        )
    }

    @Test
    fun theSixTypesAreTheLegacyOnes() {
        val types = fixture().getJSONArray("types")
        assertEquals(types.length(), Vitals.TYPES.size)
        for (i in 0 until types.length()) {
            val expected = types.getJSONObject(i)
            val actual = Vitals.TYPES[i]
            assertEquals(expected.getString("id"), actual.id)
            assertEquals(expected.getString("label"), actual.label)
            assertEquals(expected.getString("unit"), actual.unit)
            assertEquals(expected.getBoolean("decimals"), actual.decimals)
            assertEquals(expected.getBoolean("pulse"), actual.pulse)
            val fields = expected.getJSONArray("fields")
            assertEquals(expected.getString("id") + " fields", fields.length(), actual.fields.size)
            for (f in 0 until fields.length()) {
                val field = fields.getJSONObject(f)
                assertEquals(field.getString("id"), actual.fields[f].id)
                assertEquals(field.getString("label"), actual.fields[f].label)
                assertEquals(field.getDouble("min"), actual.fields[f].min, 0.0)
                assertEquals(field.getDouble("max"), actual.fields[f].max, 0.0)
            }
            val contexts = expected.getJSONArray("contexts")
            assertEquals(expected.getString("id") + " contexts", contexts.length(), actual.contexts.size)
            for (c in 0 until contexts.length()) assertEquals(contexts.getJSONObject(c).getString("id"), actual.contexts[c].id)
        }
        assertEquals(fixture().getString("disclaimer"), Vitals.DISCLAIMER)
        assertEquals(fixture().getInt("maxReadings"), Vitals.MAX_READINGS)
    }

    @Test
    fun normalisationMatchesLegacyCaseForCase() {
        val cases = fixture().getJSONArray("normCases")
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val name = case.getString("name")
            val actual = Vitals.normalize(
                rawOf(case.getJSONObject("raw")),
                case.getString("type"),
                case.getString("memberId"),
                "x",
                case.getLong("now")
            )
            if (case.isNull("expected")) {
                assertNull(name, actual)
                continue
            }
            val expected = case.getJSONObject("expected")
            assertNotNull(name, actual)
            assertEquals(name, expected.getString("type"), actual!!.type)
            assertEquals(name, expected.getLong("at"), actual.at)
            assertEquals(name, expectedNote(expected.getString("note")), actual.note)
            val values = expected.getJSONObject("values")
            values.keys().forEach { key -> assertEquals("$name $key", values.getDouble(key), actual.values[key] ?: Double.NaN, 0.0) }
            assertEquals(name, values.length(), actual.values.size)
            val pulse = if (expected.isNull("pulse")) null else expected.getDouble("pulse")
            assertEquals(name, pulse, actual.pulse)
            val ctx = if (expected.isNull("ctx")) null else expected.getString("ctx")
            assertEquals(name, ctx, actual.ctx)
        }
    }

    @Test
    fun everyClassificationBranchMatchesForAdultsAndChildren() {
        val cases = fixture().getJSONArray("classify")
        assertTrue(cases.length() > 20)
        val levels = mutableSetOf<String>()
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val name = case.getString("name")
            val actual = Vitals.classify(readingOf(case.getJSONObject("reading")), case.getBoolean("adult"))
            val expected = case.getJSONObject("expected")
            assertEquals(name, expected.getString("level"), actual.level)
            assertEquals(name, expected.getString("label"), actual.label)
            assertEquals(name, expectedNote(expected.getString("note")), actual.note)
            assertEquals(name, expected.getString("red"), actual.red)
            levels += actual.level
        }
        // The fixture has to reach every tone the screen paints, or a branch is untested.
        assertEquals(setOf("ok", "watch", "high", "red", "none"), levels)
    }

    @Test
    fun aRedReadingAlwaysCarriesTheLineThatSendsTheParentSomewhere() {
        val cases = fixture().getJSONArray("classify")
        var reds = 0
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val verdict = Vitals.classify(readingOf(case.getJSONObject("reading")), case.getBoolean("adult"))
            if (verdict.level == "red") {
                reds++
                assertTrue(case.getString("name") + " has no red line", verdict.red.isNotBlank())
            }
        }
        assertTrue("no red case in the fixture", reds > 0)
    }

    @Test
    fun formattingMatchesLegacy() {
        val cases = fixture().getJSONArray("format")
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val reading = if (case.isNull("reading")) null else readingOf(case.getJSONObject("reading"))
            assertEquals(case.getString("name"), case.getString("expected"), Vitals.format(reading))
        }
        assertEquals("120/80", Vitals.format(VitalReading("r", "c1", "bp", 0L, values = mapOf("sys" to 120.0, "dia" to 80.0))))
        assertEquals("37.5", Vitals.format(VitalReading("r", "c1", "temp", 0L, values = mapOf("v" to 37.5))))
    }

    @Test
    fun oneMembersReadingsAndTheSparklineSeriesMatchLegacy() {
        val fixture = fixture()
        val all = fixture.getJSONArray("memberReadings").let { rows ->
            (0 until rows.length()).map { readingOf(rows.getJSONObject(it)) }
        }
        val cases = fixture.getJSONArray("readingsFor")
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val type = if (case.isNull("type")) null else case.getString("type")
            val ids = case.getJSONArray("ids")
            val actual = Vitals.readingsFor(all, case.getString("memberId"), type)
            assertEquals(case.getString("name"), ids.length(), actual.size)
            for (j in 0 until ids.length()) assertEquals(case.getString("name"), ids.getString(j), actual[j].id)
        }
        val series = fixture.getJSONArray("series")
        for (i in 0 until series.length()) {
            val case = series.getJSONObject(i)
            val rows = Vitals.readingsFor(all, "c1", case.getString("type"))
            val expected = case.getJSONArray("expected")
            val actual = Vitals.seriesOf(rows)
            assertEquals(case.getString("name"), expected.length(), actual.size)
            for (j in 0 until expected.length()) assertEquals(case.getString("name"), expected.getDouble(j), actual[j], 0.0)
        }
    }

    @Test
    fun aReadingIsStoredOnlyWhenItsValuesAreInsideTheRange() {
        val fixture = fixture()
        val good = Vitals.addReading(emptyList(), mapOf("v" to "38.2"), "temp", "c1", "t1", 1_796_000_000_000L)
        assertNotNull(good)
        assertEquals(fixture.getJSONObject("add").getInt("size"), good!!.size)
        assertEquals(38.2, good[0].v, 0.0)
        assertNull(Vitals.addReading(emptyList(), mapOf("v" to "99"), "temp", "c1", "t2", 1_796_000_000_000L))
        // Legacy addReading returns null for a reading outside its range, and so does this one.
        assertTrue(fixture.isNull("addBad"))
    }
}
