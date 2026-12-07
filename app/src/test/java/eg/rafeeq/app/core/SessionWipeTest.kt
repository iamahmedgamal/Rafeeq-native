package eg.rafeeq.app.core

import eg.rafeeq.app.storage.MemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Signing out ends a session and must not destroy a vault; the explicit device wipe must destroy everything, vault
 * included. Both directions are tested, because the failure that matters is the quiet one: session data surviving a
 * sign-out, or a person's sealed documents going with it.
 */
class SessionWipeTest {

    private fun store() = MemoryStore(
        mapOf(
            // session data, one key per store that had the bug
            "rfq_ai_chats_v1" to "[]",
            "rfq_support_tickets_v1" to "[]",
            "rfq_fam_members" to "[]",
            "rfq_expenses_v1" to "[]",
            "rafeeq_life_goals_v1" to "[]",
            "rfq_monthly_budget_limit" to "5000",
            "rfq_home_order" to "[]",
            "some_key_added_next_year" to "x",
            // the vault, which sign-out must never touch
            "rfq_vault_v2" to "{}",
            "rfq_vault_pin" to "hash",
            "rfq_vault_attempts" to "0",
            "rfq_vault_restore_v1" to "{}",
            "rfq_vault_something_new" to "x",
            // device flags, not account data
            "rfq_notif_prefs" to "{}",
            "rfq_notif_schedule_state" to "{}",
            "rfq_perms_done" to "1",
            "tour_done" to "1",
        )
    )

    @Test fun signOutClearsTheSessionAndKeepsTheVault() {
        val s = store()
        val removed = SessionWipe.signOut(s)
        for (k in listOf("rfq_ai_chats_v1", "rfq_support_tickets_v1", "rfq_fam_members", "rfq_expenses_v1",
            "rafeeq_life_goals_v1", "rfq_monthly_budget_limit", "rfq_home_order")) {
            assertNull("session key survived sign-out: $k", s.get(k))
        }
        for (k in listOf("rfq_vault_v2", "rfq_vault_pin", "rfq_vault_attempts", "rfq_vault_restore_v1", "rfq_vault_something_new")) {
            assertNotNull("vault key went with sign-out: " + k, s.get(k))
        }
        // Eight: the seven named session keys plus the unlisted one.
        assertEquals(8, removed)
    }

    @Test fun aKeyAddedLaterIsClearedWithoutBeingListed() {
        val s = store()
        SessionWipe.signOut(s)
        assertNull("an unlisted session key must go by default", s.get("some_key_added_next_year"))
    }

    @Test fun deviceFlagsStaySoTheNextPersonIsNotWalkedThroughOnboarding() {
        val s = store()
        SessionWipe.signOut(s)
        for (k in listOf("rfq_notif_prefs", "rfq_notif_schedule_state", "rfq_perms_done", "tour_done")) {
            assertTrue("device flag was cleared: $k", s.get(k) != null)
        }
    }

    @Test fun theExplicitWipeTakesTheVaultToo() {
        val s = store()
        SessionWipe.everything(s)
        assertNull("the explicit wipe must take the vault meta", s.get("rfq_vault_v2"))
        assertTrue("the explicit wipe must leave nothing", s.keys().isEmpty())
    }

    @Test fun aStoreThatCannotEnumerateIsNotReportedAsCleared() {
        // keys() defaults to empty, so the count is honest: nothing listed, nothing claimed.
        val blind = object : eg.rafeeq.app.storage.KeyValueStore {
            override fun get(key: String): String? = "still here"
            override fun set(key: String, value: String) {}
            override fun remove(key: String) {}
        }
        assertEquals(0, SessionWipe.signOut(blind))
        assertFalse(SessionWipe.keeps("rfq_ai_chats_v1"))
    }
}
