package parity.expenses

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The gate for lane E money logic: legacy JS results (app/src/test/resources/expenses/js.json) must
 * equal the Kotlin port for every case.
 */
class ExpensesParityTest {
    private fun legacy(): JSONObject =
        JSONObject(javaClass.getResourceAsStream("/expenses/js.json")!!.bufferedReader().readText())

    @Test
    fun everyLegacyCaseIsCompared() {
        val legacy = legacy()
        assertEquals("case count drifted from the legacy fixture", legacy.length(), buildResults().size)
    }

    @Test
    fun kotlinPortMatchesLegacyJs() {
        val legacy = legacy()
        val actual = buildResults()
        val mismatches = ArrayList<String>()
        for (key in legacy.keys()) {
            val expected = legacy.optString(key)
            val got = actual[key] ?: "<missing>"
            if (got != expected) mismatches += "$key\n  legacy: $expected\n  kotlin: $got"
        }
        assertEquals(mismatches.joinToString("\n"), 0, mismatches.size)
    }
}
