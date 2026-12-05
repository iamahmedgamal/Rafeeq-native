package parity.family

import eg.rafeeq.app.family.MedicalCard
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import parity.resourceText
import java.time.ZoneId

/**
 * The emergency card rules against utils/medicalCard.js (2.10.53): the fields and their limits, the cleaning,
 * the QR text and the expiry stamp inside it. The fixture is generated in Africa/Cairo so the formatted expiry
 * is comparable.
 */
class MedicalCardTest {

    private val zone = ZoneId.of("Africa/Cairo")

    private fun fixture(): JSONObject = JSONObject(resourceText("family/medical.json"))

    private fun mapOf(obj: JSONObject): Map<String, String?> {
        val out = mutableMapOf<String, String?>()
        obj.keys().forEach { key -> out[key] = if (obj.isNull(key)) null else obj.get(key).toString() }
        return out
    }

    @Test
    fun theFieldsAndDurationsAreTheLegacyOnes() {
        val fixture = fixture()
        val fields = fixture.getJSONArray("fields")
        assertEquals(fields.length(), MedicalCard.FIELDS.size)
        for (i in 0 until fields.length()) {
            val expected = fields.getJSONObject(i)
            assertEquals(expected.getString("id"), MedicalCard.FIELDS[i].id)
            assertEquals(expected.getString("label"), MedicalCard.FIELDS[i].label)
            assertEquals(expected.getInt("max"), MedicalCard.FIELDS[i].max)
        }
        val durations = fixture.getJSONArray("durations")
        assertEquals(durations.length(), MedicalCard.DURATIONS.size)
        for (i in 0 until durations.length()) {
            assertEquals(durations.getJSONObject(i).getInt("hours"), MedicalCard.DURATIONS[i].first)
            assertEquals(durations.getJSONObject(i).getString("label"), MedicalCard.DURATIONS[i].second)
        }
    }

    @Test
    fun cleaningMatchesLegacyCaseForCase() {
        val cases = fixture().getJSONArray("normInputs")
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val expected = case.getJSONObject("expected")
            val actual = MedicalCard.normalize(mapOf(case.getJSONObject("raw")))
            assertEquals(case.getString("name"), expected.length(), actual.size)
            expected.keys().forEach { key -> assertEquals(case.getString("name") + " " + key, expected.getString(key), actual[key]) }
        }
    }

    @Test
    fun aCardWithOnlySpacesHasNoData() {
        val cases = fixture().getJSONArray("hasData")
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            assertEquals(case.getString("name"), case.getBoolean("expected"), MedicalCard.hasData(mapOf(case.getJSONObject("card"))))
        }
    }

    @Test
    fun theQrTextAndItsExpiryMatchLegacy() {
        val now = fixture().getLong("now")
        val cases = fixture().getJSONArray("qr")
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val actual = MedicalCard.buildQr(
                case.getString("nameArg"), mapOf(case.getJSONObject("card")), case.getInt("hours"), now, zone
            )
            if (case.isNull("expected")) {
                assertNull(case.getString("name"), actual)
                continue
            }
            val expected = case.getJSONObject("expected")
            assertEquals(case.getString("name"), expected.getString("text"), actual!!.text)
            assertEquals(case.getString("name"), expected.getLong("expiresAt"), actual.expiresAt)
        }
    }

    @Test
    fun theTextCarriesOnlyTheFilledLinesAndTheExpiryStamp() {
        val now = 1_796_000_000_000L
        val qr = MedicalCard.buildQr("يوسف", mapOf("bloodType" to "O+", "allergies" to "بنسلين"), 1, now, zone)!!
        val lines = qr.text.split("\n")
        assertEquals("بطاقة طوارئ طبية - رفيق", lines[0])
        assertEquals("الاسم: يوسف", lines[1])
        assertEquals("فصيلة الدم: O+", lines[2])
        assertEquals("الحساسية: بنسلين", lines[3])
        assertEquals(4, lines.size - 1)
        assertTrue(lines.last().startsWith("صالحة حتى: "))
        // The stamp is a full hour after the moment the code was made.
        assertEquals(now + 3_600_000L, qr.expiresAt)
        // An empty card cannot make a code at all.
        assertNull(MedicalCard.buildQr("يوسف", emptyMap(), 1, now, zone))
    }

    @Test
    fun theCodeExpiresExactlyAtItsStamp() {
        val cases = fixture().getJSONArray("expired")
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            assertEquals(case.getString("name"), case.getBoolean("expected"), MedicalCard.isExpired(case.getLong("expiresAt"), case.getLong("now")))
        }
        assertTrue(MedicalCard.isExpired(1_000L, 1_000L))
    }
}
