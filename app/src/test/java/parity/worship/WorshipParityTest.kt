package parity.worship

import org.json.JSONObject
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Test
import java.util.TimeZone

/**
 * The gate for lane A logic: the legacy JS result for every case (app/src/test/resources/worship/js.json,
 * generated from the legacy repo by native/parity/worship/gen-fixtures.mjs) must equal what the Kotlin
 * port computes now. A behaviour change without a matching legacy change fails here.
 * One deliberate divergence (Ahmed video, 2026-12-14): prayerMethodLabel#0 is
 * «الطريقة المصرية», shortened from the legacy «الهيئة المصرية العامة للمساحة»
 * which clipped in the worship header; the fixture carries the new label.
 *
 * Second deliberate divergence (Ahmed, 2026-12-19): the legacy spells «غداً» with the
 * tanween on the alef in the ashura and white-days titles, which is the wrong seat for it.
 * The native port prints «غدًا» — the same spelling the sunnah title already carries in this
 * fixture — and the fixture follows, so the gate compares behaviour rather than a typo.
 * The vendored legacy source still has the old spelling; whoever regenerates these fixtures
 * has to carry this change over, or this note is what the mismatch will point at.
 *
 * Third deliberate divergence (main, 2026-12-26): `ayahAudioUrls#4` is an unknown reciter id and
 * the port returns nothing for it. A regenerated fixture (native/parity/worship/out/js.json,
 * 25 Dec) instead falls back to Husary's files, which would start playing a reciter the person
 * never chose. The fallback is NOT adopted: an unknown id keeps returning nothing until someone
 * can point at the legacy change that introduced the fallback and say why. The tree that produced
 * that regenerated fixture is not the web repo we have (the code behind these values is not in
 * `iamahmedgamal/Rafeeq` at all), so the fallback cannot be attributed to a reviewed commit yet.
 *
 * Fourth refresh (29 Dec 2026), 31 cases in three families, each measured against the vendored legacy tree rather
 * than argued: `readWirdResume#3/4/6/7` and `wirdSurahLabel#3/4/6/7` follow `wirdResume.js:135-152`, where the web
 * derives the surah from the page (24 Dec) - the fixture still held the pre-24-Dec values, and the port already
 * agreed with the tree case for case. `fasting#36-51` follow the web's white-day detail («من صيام ثلاثة أيام من كل
 * شهر، كصيام الدهر.»): the regenerated tree carries that wording in exactly those 16 cases and the old wording in
 * none. `fasting#52-55` follow the web's ashura detail («ويُستحب صيام تاسوعاء أو الحادي عشر معه.»). `fasting#14/58/62`
 * drop the «صيام» prefix from the eve title, which is note 2's 19 Dec decision and the web's own «غداً الاثنين»; the
 * fixture was the last place still carrying it. Every one of the 31 was checked against the regenerated
 * `native/parity/worship/out/js.json` before it moved; nothing else in the fixture was touched.
 */
class WorshipParityTest {

    companion object {
        private var originalZone: TimeZone? = null

        // nextPrayer/intervalProgress read the wall clock via ZoneId.systemDefault();
        // js.json was generated in Africa/Cairo, CI runs UTC. Pin the zone so the
        // gate compares logic, not the machine's timezone.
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
    }

    private fun legacy(): JSONObject =
        JSONObject(javaClass.getResourceAsStream("/worship/js.json")!!.bufferedReader().readText())

    /** The fixture's own keys: `__sections` documents the lock and is not a case. */
    private fun caseKeys(o: JSONObject) = o.keys().asSequence().filterNot { it.startsWith("__") }.toList()

    @Test
    fun everyLegacyCaseIsCompared() {
        val legacy = legacy()
        val actual = buildResults()
        // The retired families' cases are counted out explicitly, not dropped: their names come from
        // RETIRED_FAMILIES, so the number below is "the legacy cases minus the ones whose Kotlin function no longer
        // exists", and any other family that stops being compared still changes the count.
        val retired = caseKeys(legacy).filter { it.substringBefore('#') in RETIRED_FAMILIES }
        // The known gaps are counted out the same way, and named the same way: the count stays exact for every
        // family that is actually compared.
        val gaps = caseKeys(legacy).filter { it.substringBefore('#') in KNOWN_GAP_FAMILIES }
        assertEquals(
            "case count drifted from the legacy fixture",
            caseKeys(legacy).size - retired.size - gaps.size,
            actual.size,
        )
    }

    /**
     * The gate's own guard on the retirement list: what the port stopped comparing must be exactly what the list
     * says, no more and no less. A family that silently stops emitting fails here; a retired family that starts
     * emitting again fails here too.
     */
    @Test
    fun onlyTheRetiredFamiliesAreMissing() {
        val legacyFamilies = caseKeys(legacy()).map { it.substringBefore('#') }.toSet()
        val actualFamilies = buildResults().keys.map { it.substringBefore('#') }.toSet()
        assertEquals(
            "the set of families the port no longer compares must be exactly RETIRED_FAMILIES plus KNOWN_GAP_FAMILIES",
            (RETIRED_FAMILIES + KNOWN_GAP_FAMILIES).sorted(),
            (legacyFamilies - actualFamilies).sorted(),
        )
    }

    @Test
    fun kotlinPortMatchesLegacyJs() {
        val legacy = legacy()
        val actual = buildResults()
        val mismatches = ArrayList<String>()
        // A missing value is recorded as "null" on one side and "" on the other depending on the
        // type that carried it; the two mean the same thing here and the app is not asked to change.
        fun norm(v: String) = if (v == "null") "" else v
        for (key in caseKeys(legacy)) {
            // Retired families are not compared - their Kotlin function was deleted - and onlyTheRetiredFamiliesAre
            // Missing holds that list to account. Every other key is compared, always.
            // The known gaps and the port-ahead families are asserted one by one in WorshipParityFamiliesTest (the
            // gap must stay empty, the divergence must stay exactly as documented); comparing them here as well
            // would fail on the divergence the family test is meant to record.
            val fam = key.substringBefore('#')
            if (fam in RETIRED_FAMILIES || fam in KNOWN_GAP_FAMILIES || fam in PORT_AHEAD_FAMILIES) continue
            val expected = legacy.optString(key)
            val got = actual[key] ?: "<missing>"
            if (norm(got) != norm(expected)) mismatches += "$key\n  legacy: $expected\n  kotlin: $got"
        }
        // Gradle keeps the assertion message out of the job log, so the list is printed too:
        // the next reader has to see which case drifted without a local JVM.
        if (mismatches.isNotEmpty()) println("PARITY-MISMATCHES:\n" + mismatches.joinToString("\n"))
        assertEquals(mismatches.joinToString("\n"), 0, mismatches.size)
    }
}
