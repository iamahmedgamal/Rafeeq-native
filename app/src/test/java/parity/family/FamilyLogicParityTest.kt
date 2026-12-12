package parity.family

import eg.rafeeq.app.family.FamilyDates
import eg.rafeeq.app.family.FamilyLogic
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyPolicy
import eg.rafeeq.app.family.FamilyText
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import parity.resourceText
import java.nio.file.Files
import java.nio.file.Paths
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Family.jsx logic against the legacy JavaScript: node wrote app/src/test/resources/family/cases.json
 * from the vendored legacy modules (native/parity/family/gen.js), and every case is replayed here.
 */
class FamilyLogicParityTest {

    private val zone: ZoneId = ZoneId.of("Africa/Cairo")
    private val cases: JSONObject = JSONObject(
        // Files.readString is Java 11 and the Android unit-test classpath does not expose it, even at
        // jvmTarget 17, so the fixture is read as bytes and decoded explicitly.
        resourceText("family/cases.json")
    )
    private val now: Instant = Instant.parse(cases.getString("now"))

    @Test
    fun calcAgeMatchesLegacy() {
        val ages = cases.getJSONArray("ages")
        for (i in 0 until ages.length()) {
            val row = ages.getJSONObject(i)
            val expect = row.getJSONObject("expect")
            val today = LocalDate.parse(row.getString("now").substring(0, 10))
            val got = FamilyLogic.calcAge(row.getString("birth"), today)
            assertEquals("months for ${row.getString("birth")}", expect.getInt("months"), got.months)
            assertEquals("label for ${row.getString("birth")}", expect.getString("label"), got.label)
        }
    }

    @Test
    fun addMonthsClampedMatchesLegacy() {
        val dates = cases.getJSONArray("dates")
        for (i in 0 until dates.length()) {
            val row = dates.getJSONObject(i)
            val got = FamilyDates.addMonthsClamped(LocalDate.parse(row.getString("date")), row.getInt("months"))
            assertEquals(row.getString("date"), row.getString("expect"), got.toString())
        }
    }

    @Test
    fun arCountMatchesLegacy() {
        val rows = cases.getJSONArray("arCount")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            assertEquals(row.getInt("n").toString(), row.getString("expect"), FamilyText.arCount(row.getInt("n"), FamilyText.MEMBERS_FORMS))
        }
    }

    @Test
    fun memberClassificationMatchesLegacy() {
        val members = membersFrom(cases.getJSONArray("members"))
        val personal = cases.getJSONArray("isPersonal")
        val child = cases.getJSONArray("isChild")
        for (i in 0 until personal.length()) {
            val row = personal.getJSONObject(i)
            val member = members.first { it.id == row.getString("id") }
            assertEquals("personal ${member.id}", row.getBoolean("expect"), FamilyPolicy.isPersonalMember(member))
        }
        for (i in 0 until child.length()) {
            val row = child.getJSONObject(i)
            val member = members.first { it.id == row.getString("id") }
            assertEquals("child ${member.id}", row.getBoolean("expect"), FamilyPolicy.isChildMember(member))
        }
    }

    @Test
    fun selectionWithinLimitMatchesLegacy() {
        val children = membersFrom(cases.getJSONArray("members")).filter { FamilyPolicy.isChildMember(it) }
        val rows = cases.getJSONArray("selection")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val got = FamilyPolicy.selectionWithinLimit(children, row.getJSONArray("selected").toStringList(), row.getInt("limit"))
            assertEquals(row.getJSONArray("expect").toStringList(), got)
        }
    }

    @Test
    fun policyMatchesLegacy() {
        val rows = cases.getJSONArray("policy")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val input = if (row.isNull("input")) null else jsonToMap(row.getJSONObject("input"))
            val expect = row.getJSONObject("expect")
            val got = FamilyPolicy.policyOf(input)
            assertEquals(expect.getInt("freeChildren"), got.freeChildren)
            assertEquals(expect.getInt("freeReminders"), got.freeReminders)
            assertEquals(expect.getInt("reminderGraceDays"), got.reminderGraceDays)
        }
    }

    private fun membersFrom(array: JSONArray): List<FamilyMember> = (0 until array.length()).map { index ->
        val row = array.getJSONObject(index)
        FamilyMember(
            id = row.getString("id"),
            name = row.optString("name"),
            relation = row.optString("relation"),
            role = if (row.has("role") && !row.isNull("role")) row.getString("role") else null,
            birthDate = row.optString("birthDate"),
            vaccines = if (row.has("vaccines")) row.getJSONArray("vaccines").toStringList() else emptyList()
        )
    }

    private fun JSONArray.toStringList(): List<String> = (0 until length()).map { getString(it) }

    private fun jsonToMap(obj: JSONObject): Map<String, Any?> =
        obj.keys().asSequence().associateWith { key -> obj.get(key) }
}
