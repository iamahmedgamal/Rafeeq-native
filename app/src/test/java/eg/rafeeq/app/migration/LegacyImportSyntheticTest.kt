package eg.rafeeq.app.migration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Synthetic dumps only: no real record is read, copied or changed here. The old WebView store is never written by this
 * code, so these cases say what a compatibility import keeps, not what it deletes.
 */
class LegacyImportSyntheticTest {
    // A made-up dump in the shape the hidden one-shot reader produces: localStorage strings plus the vault dump.
    private val dump = """
        {"ls":{
          "rfq_expenses_v1":"[]",
          "rfq_monthly_budget_limit":"\"3000\"",
          "rfq_fam_members":"[{\"id\":\"synthetic-1\"}]",
          "rfq_fam_self_role":"\"شخصي\"",
          "rfq_vault_v2":"{\"synthetic\":true}",
          "rfq_goals_a":"[]",
          "rfq_unknown_key":"1"
        },"vault":{"meta":{"synthetic":true},"docs":[{"id":"doc-a"},{"id":"doc-b"}]}}
    """.trimIndent()

    @Test fun theHouseholdKeysTheNativeScreenReadsSurviveTheImport() {
        val res = LegacyImport.parse(dump)
        assertTrue("a synthetic dump of valid json must not report problems: ${res.problems}", res.ok)
        assertTrue("the members list is what FamilyStore.KEY_MEMBERS reads", res.keys.containsKey("rfq_fam_members"))
        assertTrue("the self role is what FamilyStore.KEY_SELF_ROLE reads", res.keys.containsKey("rfq_fam_self_role"))
    }

    @Test fun theVaultArrivesWithItsDocumentsAndItsPreScopeKey() {
        val res = LegacyImport.parse(dump)
        assertEquals("both synthetic vault documents are counted", 2, res.vaultDocs)
        assertTrue("the pre-scope vault key is kept so the scoped restore can migrate it", res.keys.containsKey("rfq_vault_v2"))
    }

    @Test fun anUnknownKeyIsNotImportedAndNothingElseIsLost() {
        val res = LegacyImport.parse(dump)
        assertFalse("an unknown key is not carried over", res.keys.containsKey("rfq_unknown_key"))
        assertEquals("five known keys plus the goals prefix", 6, res.keys.size)
    }

    @Test fun aValueThatIsNotJsonIsReportedInsteadOfDroppedSilently() {
        // A bare word is valid to org.json's lenient parser (it reads it as a string), so the broken value here is an
        // unterminated object: the only shape the reader really refuses.
        val res = LegacyImport.parse("""{"ls":{"rfq_expenses_v1":"{oops"}}""")
        assertFalse(res.ok)
        assertEquals("the key is named in the problem", listOf("bad_json:rfq_expenses_v1"), res.problems)
    }

    @Test fun readingTheSameDumpTwiceGivesTheSameAnswer() {
        assertEquals("parsing is a pure read", LegacyImport.parse(dump), LegacyImport.parse(dump))
    }
}
