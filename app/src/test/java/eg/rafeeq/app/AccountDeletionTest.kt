package eg.rafeeq.app

import eg.rafeeq.app.profile.AccountDeletion
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.vault.VaultCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The local half of a deletion request: what goes, what stays, and that saying it twice does not double-count. */
class AccountDeletionTest {
    private fun store() = MemoryStore(
        mapOf(
            "rfq_expenses_v1" to "{}",
            "rafeeq_life_goals_v1" to "[]",
            "rafeeq_support_tickets" to "[]",
            "rfq_inbox" to "[]",
            "rfq_ai_chats_v1" to "[]",
            VaultCrypto.VAULT_META_KEY to "{\"v\":2}",
            VaultCrypto.ATTEMPTS_KEY to "0",
            "rfq_perms_done" to "1",
            "tour_done" to "1",
        )
    )

    @Test fun wipesTheUsersData() {
        val s = store()
        assertEquals(5, AccountDeletion.wipe(s))
        assertNull(s.get("rfq_expenses_v1"))
        assertNull(s.get("rafeeq_life_goals_v1"))
        assertNull(s.get("rafeeq_support_tickets"))
        assertNull(s.get("rfq_inbox"))
        assertNull(s.get("rfq_ai_chats_v1"))
    }

    @Test fun keepsTheVaultAndTheFirstRunFlags() {
        val s = store()
        AccountDeletion.wipe(s)
        assertEquals("{\"v\":2}", s.get(VaultCrypto.VAULT_META_KEY))
        assertEquals("0", s.get(VaultCrypto.ATTEMPTS_KEY))
        assertEquals("1", s.get("rfq_perms_done"))
        assertEquals("1", s.get("tour_done"))
    }

    @Test fun aSecondWipeFindsNothing() {
        val s = store()
        AccountDeletion.wipe(s)
        assertEquals(0, AccountDeletion.wipe(s))
    }

    @Test fun anEmptyStoreIsZeroNotAnError() {
        assertEquals(0, AccountDeletion.wipe(MemoryStore()))
    }

    @Test fun theMailRouteIsPrefilledAndEncoded() {
        val uri = AccountDeletion.mailto()
        assertTrue(uri.startsWith("mailto:" + AccountDeletion.EMAIL + "?subject="))
        assertTrue(uri.endsWith("%D8%B1%D9%81%D9%8A%D9%82"))
    }
}
