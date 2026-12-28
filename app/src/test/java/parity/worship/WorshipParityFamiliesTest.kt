package parity.worship

import org.json.JSONObject
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.util.TimeZone

/**
 * The same comparison as [WorshipParityTest.kotlinPortMatchesLegacyJs], one family per test.
 *
 * Gradle prints a failing test's name but not its assertion message, so a single test that
 * collects every mismatch tells the reader only "parity broke". With one test per family the
 * name says which family drifted: `kotlinPortMatchesLegacyJs[fasting]`.
 */
@RunWith(Parameterized::class)
class WorshipParityFamiliesTest(private val family: String) {

    companion object {
        private var originalZone: TimeZone? = null

        @BeforeClass
        @JvmStatic
        fun pinZone() {
            originalZone = TimeZone.getDefault()
            TimeZone.setDefault(TimeZone.getTimeZone("Africa/Cairo"))
        }

        @AfterClass
        @JvmStatic
        fun restoreZone() {
            originalZone?.let { TimeZone.setDefault(it) }
        }

        private fun legacy(): JSONObject =
            JSONObject(javaClass.getResourceAsStream("/worship/js.json")!!.bufferedReader().readText())

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun families(): List<Array<Any>> {
            val json = legacy()
            return json.keys().asSequence()
                .filterNot { it.startsWith("__") }
                .map { it.substringBefore('#') }
                .distinct()
                .sorted()
                .map { arrayOf<Any>(it) }
                .toList()
        }
    }

    @Test
    fun kotlinPortMatchesLegacyJs() {
        val legacy = legacy()
        val actual = buildResults()
        // A retired family keeps its own test in the list rather than disappearing from it (main, 25 Dec): the name
        // still shows up in the report, and what it asserts is the retirement itself - the port emits nothing for it,
        // because the function it used to exercise is gone from app/src/main.
        if (family in KNOWN_GAP_FAMILIES) {
            // A gap that is named, not skipped: the port must still emit nothing for this family, and the day it
            // does, this fails and says to take the family off the list.
            assertTrue(
                "$family is a known gap, so the port must not emit it yet — if it does, close the gap and take it off KNOWN_GAP_FAMILIES",
                actual.keys.none { it.substringBefore('#') == family },
            )
            return
        }
        if (family in PORT_AHEAD_FAMILIES) {
            // The port is deliberately ahead of the web here. What is asserted is the divergence itself: every case
            // is emitted, and at least one still differs. If the web catches up (or the port regresses to matching
            // it), this fails and asks for the decision again instead of passing quietly.
            val keys = legacy.keys().asSequence().filter { it.substringBefore('#') == family && !it.startsWith("__") }.toList()
            assertTrue("$family: the port must emit every case", keys.all { actual.containsKey(it) })
            assertTrue(
                "$family is listed as port-ahead (${PORT_AHEAD_FAMILIES[family]}) but nothing differs any more — take it off PORT_AHEAD_FAMILIES",
                keys.any { actual[it] != legacy.optString(it) },
            )
            return
        }
        if (family in RETIRED_FAMILIES) {
            assertTrue(
                "$family is retired, so the port must not emit it any more",
                actual.keys.none { it.substringBefore('#') == family },
            )
            return
        }
        fun norm(v: String) = if (v == "null") "" else v
        val mismatches = ArrayList<String>()
        for (key in legacy.keys().asSequence().filter { it.substringBefore('#') == family && !it.startsWith("__") }) {
            val expected = legacy.optString(key)
            val got = actual[key] ?: "<missing>"
            if (norm(got) != norm(expected)) mismatches += "$key legacy: $expected | kotlin: $got"
        }
        assertEquals("$family:\n" + mismatches.joinToString("\n"), 0, mismatches.size)
    }
}
