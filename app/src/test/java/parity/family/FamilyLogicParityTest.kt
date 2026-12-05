package parity.family

import eg.rafeeq.app.family.FamilyDates
import eg.rafeeq.app.family.FamilyLogic
import eg.rafeeq.app.family.FamilyMed
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyPolicy
import eg.rafeeq.app.family.FamilyPro
import eg.rafeeq.app.family.FamilyVaccines
import eg.rafeeq.app.family.FamilyReminders
import eg.rafeeq.app.family.FamilyText
import eg.rafeeq.app.family.FeverEntry
import eg.rafeeq.app.family.ReminderItem
import eg.rafeeq.app.family.VaccineRow
import eg.rafeeq.app.family.VaccineStage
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
    fun nextVaccineStageMatchesLegacy() {
        val stages = cases.getJSONArray("stages")
        val parsed = (0 until stages.length()).map { index ->
            val row = stages.getJSONObject(index)
            VaccineStage(row.getString("stage"), row.getInt("months"), row.getString("label"), emptyList())
        }
        val rows = cases.getJSONArray("nextStage")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val incomplete = row.getJSONArray("incomplete").toStringList()
            val got = FamilyDates.nextVaccineStage(parsed, row.getString("birth"), { incomplete.contains(it.stage) }, now, zone)
            if (row.isNull("expect")) {
                assertTrue("expected null for ${row.getString("birth")} $incomplete", got == null)
            } else {
                val expect = row.getJSONObject("expect")
                assertTrue("expected a stage for ${row.getString("birth")} $incomplete", got != null)
                assertEquals(expect.getString("stage"), got!!.stage.stage)
                assertEquals(expect.getInt("days"), got.days)
                assertEquals(expect.getBoolean("overdue"), got.overdue)
                assertEquals(expect.getInt("missed"), got.missed)
                val missedStage = if (expect.isNull("missedStage")) null else expect.getString("missedStage")
                assertEquals(missedStage, got.missedStage?.stage)
            }
        }
    }

    @Test
    fun manualMedicationScheduleMatchesLegacy() {
        val rows = cases.getJSONArray("manualMedication")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val input = row.getJSONObject("input")
            val hours = if (input.isNull("hours")) null else input.get("hours").toString()
            val days = if (input.isNull("days")) null else input.get("days").toString()
            val startAt = input.getString("startAt")
            val ongoing = input.getBoolean("ongoing")
            if (row.getBoolean("ok")) {
                val expect = row.getJSONObject("expect")
                val got = FamilyLogic.manualMedicationSchedule(hours, days, ongoing, startAt)
                assertEquals(expect.getInt("hrs"), got.hrs)
                assertEquals(expect.getInt("days"), got.days)
                assertEquals(expect.getInt("total"), got.total)
                assertEquals(Instant.parse(expect.getString("startAt")), Instant.parse(got.startAt))
            } else {
                val message = runCatching { FamilyLogic.manualMedicationSchedule(hours, days, ongoing, startAt) }
                    .exceptionOrNull()?.message
                assertEquals(row.getString("error"), message)
            }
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

    @Test
    fun builtReminderItemsMatchLegacy() {
        val got = buildItems()
        val rows = cases.getJSONArray("items")
        assertEquals("item count", rows.length(), got.size)
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val item = got[i]
            assertEquals(row.getString("key"), item.key)
            assertEquals(row.getString("memberId"), item.memberId)
            assertEquals(row.getString("title"), item.title)
            assertEquals(row.getString("body"), item.body)
            assertEquals(Instant.parse(row.getString("at")), item.at)
            val medId = if (row.isNull("medId")) null else row.getString("medId")
            assertEquals(medId, item.medId)
        }
    }

    @Test
    fun reminderEntitlementsMatchLegacy() {
        val items = buildItems()
        val members = membersFrom(cases.getJSONArray("members"))
        val meds = medsFrom(cases.getJSONArray("meds"))
        val rows = cases.getJSONArray("entitlements")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val kept = FamilyPolicy.reminderEntitlements(
                items = items,
                members = members,
                meds = meds,
                selected = row.getJSONArray("selected").toStringList(),
                pro = row.getBoolean("pro"),
                expiresAt = if (row.isNull("expiresAt")) null else row.getString("expiresAt"),
                graceEndsAt = row.getLong("graceEndsAt"),
                policy = FamilyPolicy.DEFAULTS,
                now = now
            )
            assertEquals("case $i", row.getJSONArray("expectKeys").toStringList(), kept.map { it.key })
        }
    }

    @Test
    fun vaccineStagesMatchLegacyData() {
        val fixture = JSONArray(
            resourceText("family/vaccines.json")
        )
        assertEquals("stage count", fixture.length(), FamilyVaccines.STAGES.size)
        for (i in 0 until fixture.length()) {
            val row = fixture.getJSONObject(i)
            val stage = FamilyVaccines.STAGES[i]
            assertEquals(row.getString("stage"), stage.stage)
            assertEquals(row.getInt("months"), stage.months)
            assertEquals(row.getString("label"), stage.label)
            val mandatory = row.getJSONArray("mandatory")
            assertEquals("mandatory count for ${stage.stage}", mandatory.length(), stage.mandatory.size)
            for (j in 0 until mandatory.length()) {
                val expected = mandatory.getJSONObject(j)
                val got = stage.mandatory[j]
                assertEquals(expected.getString("id"), got.id)
                assertEquals(expected.getString("name"), got.name)
                assertEquals(expected.getString("method"), got.method)
                assertEquals(expected.getString("place"), got.place)
                assertEquals(expected.getBoolean("supplement"), got.supplement)
            }
            val optional = row.getJSONArray("optional")
            assertEquals("optional count for ${stage.stage}", optional.length(), stage.optional.size)
            for (j in 0 until optional.length()) {
                val expected = optional.getJSONObject(j)
                val got = stage.optional[j]
                assertEquals(expected.getString("id"), got.id)
                assertEquals(expected.getString("name"), got.name)
                assertEquals(expected.getString("place"), got.place)
            }
        }
    }

    @Test
    fun proExpiryNoticesMatchLegacy() {
        val rows = cases.getJSONArray("proNotices")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val got = FamilyPro.expiryReminders(
                expiresAt = if (row.isNull("expiresAt")) null else row.getString("expiresAt"),
                policy = FamilyPolicy.DEFAULTS,
                affected = row.getBoolean("affected"),
                optIn = row.getBoolean("optIn")
            )
            val expect = row.getJSONArray("expect")
            assertEquals("case $i size", expect.length(), got.size)
            for (j in 0 until expect.length()) {
                val notice = expect.getJSONObject(j)
                assertEquals(notice.getString("key"), got[j].key)
                assertEquals(Instant.parse(notice.getString("at")), got[j].at)
                assertEquals(notice.getString("title"), got[j].title)
                // Body text is the one deliberate departure from legacy here (see FamilyPro): legacy named a
                // reminders schedule this build cannot produce. The lead stays legacy's, and the app must not
                // promise a schedule it cannot keep.
                val legacyBody = notice.getString("body")
                if (legacyBody.contains("جدول تذكيرات الأدوية")) {
                    assertTrue("lead", got[j].body.startsWith(legacyBody.substringBefore(" راجع ")))
                    assertTrue("names the export that exists", got[j].body.contains("صدّر جدول الجرعات"))
                    assertTrue("promises no schedule", !got[j].body.contains("جدول تذكيرات"))
                } else {
                    assertEquals(legacyBody, got[j].body)
                }
                assertEquals(notice.getString("targetTab"), got[j].targetTab)
            }
        }
    }

    @Test
    fun affectedSchedulesMatchLegacy() {
        val rows = cases.getJSONArray("affected")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val members = membersFrom(row.getJSONArray("members"))
            val meds = medsFrom(row.getJSONArray("meds"))
            val got = FamilyPro.hasAffectedSchedules(members, meds, FamilyPolicy.DEFAULTS)
            assertEquals("case $i", row.getBoolean("expect"), got)
        }
    }

    private fun buildItems(): List<ReminderItem> {
        val stage = VaccineStage("s2", 2, "شهرين", listOf(VaccineRow("v1"), VaccineRow("v2", supplement = true)))
        return FamilyReminders.buildFamilyItems(
            members = membersFrom(cases.getJSONArray("members")),
            meds = medsFrom(cases.getJSONArray("meds")),
            fevers = listOf(FeverEntry("f1", "c1", Instant.ofEpochMilli(now.toEpochMilli() + 3 * 3_600_000L).toString())),
            showNames = true,
            stages = listOf(stage),
            now = now,
            zone = zone
        )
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

    private fun medsFrom(array: JSONArray): List<FamilyMed> = (0 until array.length()).map { index ->
        val row = array.getJSONObject(index)
        FamilyMed(
            id = row.getString("id"),
            memberId = row.getString("memberId"),
            name = row.optString("name"),
            dose = row.optString("dose"),
            hrs = row.optInt("hrs"),
            total = row.optInt("total"),
            taken = row.optInt("taken"),
            startAt = if (row.has("startAt")) row.getString("startAt") else null,
            ongoing = row.optBoolean("ongoing"),
            stopped = row.optBoolean("stopped")
        )
    }

    private fun JSONArray.toStringList(): List<String> = (0 until length()).map { getString(it) }

    private fun jsonToMap(obj: JSONObject): Map<String, Any?> =
        obj.keys().asSequence().associateWith { key -> obj.get(key) }
}
