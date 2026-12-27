package eg.rafeeq.app.sync

import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.vault.MemoryVaultDocuments
import eg.rafeeq.app.vault.VaultCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A deleted account must not leave its sealed documents on the phone for the next account to upload (main, 27 Dec),
 * and a phone that simply lost the network must not lose anything at all.
 */
class DeadAccountTest {

    private class MemoryStore(initial: Map<String, String> = emptyMap()) : KeyValueStore {
        private val values = LinkedHashMap(initial)
        override fun get(key: String): String? = values[key]
        override fun set(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
        override fun keys(): Set<String> = values.keys.toSet()
    }

    private fun seededStore() = MemoryStore(
        mapOf(
            VaultCrypto.VAULT_META_KEY to "{\"v\":2}",
            VaultCrypto.ATTEMPTS_KEY to "0",
            "rfq_expenses_v1" to "[]",
        )
    )

    private fun seededDocs() = MemoryVaultDocuments(
        listOf(mapOf("id" to "doc-1", "createdAt" to 1L, "enc" to mapOf("iv" to "a", "ct" to "b")))
    )

    @Test
    fun onlyTheServersUserNotFoundCounts() {
        assertTrue(DeadAccount.isDeadAccount(DeadAccount.ERROR_USER_NOT_FOUND))
        // Everything else is "we do not know", and a network that comes and goes must never delete documents.
        for (other in listOf(null, "", "ERROR_NETWORK_REQUEST_FAILED", "ERROR_INVALID_CREDENTIAL", "ERROR_INTERNAL_ERROR", "ERROR_USER_DISABLED", "USER_NOT_FOUND")) {
            assertFalse("must not wipe on $other", DeadAccount.isDeadAccount(other))
        }
    }

    @Test
    fun aDeadAccountsDocumentsAreGoneSoTheNextAccountUploadsNothing() {
        val store = seededStore()
        val docs = seededDocs()
        var said = ""
        val removed = DeadAccount.handle(store, docs, { said = it })

        assertTrue("the person is told what happened", said.contains("اتمسح من السيرفر"))
        assertTrue("the lock and the documents went", removed >= 2)
        assertNull(store.get(VaultCrypto.VAULT_META_KEY))
        assertNull(store.get(VaultCrypto.ATTEMPTS_KEY))
        assertTrue("no documents left", docs.list().isEmpty())
        // The leak, closed: with no lock and no rows there is nothing for the next sign-in to upload.
        assertNull("nothing to sync into the next account", VaultSync.snapshotPayload(store, docs))
        assertEquals("the rest of the phone is not touched", "[]", store.get("rfq_expenses_v1"))
    }

    @Test
    fun aNetworkFailureLeavesEverythingWhereItIs() {
        val store = seededStore()
        val docs = seededDocs()
        // A read that failed is not the server saying the account is gone, so the handler never runs.
        val failedRead = "ERROR_NETWORK_REQUEST_FAILED"
        assertFalse(DeadAccount.isDeadAccount(failedRead))
        assertEquals(1, docs.list().size)
        assertEquals("{\"v\":2}", store.get(VaultCrypto.VAULT_META_KEY))
        assertEquals("0", store.get(VaultCrypto.ATTEMPTS_KEY))
    }

    @Test
    fun theAuthSeamRoutesOnlyTheInvalidUserExceptionThroughTheGate() {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        val auth = File(root, "eg/rafeeq/app/core/FirebaseAuth.kt").readText()
        assertTrue("the token refresh catches the SDK's own exception type",
            auth.contains("catch (e: com.google.firebase.auth.FirebaseAuthInvalidUserException)"))
        val catchBlock = auth.substringAfter("catch (e: com.google.firebase.auth.FirebaseAuthInvalidUserException)")
            .substringBefore("catch (e: Exception)")
        assertTrue("and asks the gate before doing anything", catchBlock.contains("DeadAccount.isDeadAccount(e.errorCode)"))
        assertTrue("the callback only runs inside that check", catchBlock.indexOf("onDeadAccount?.invoke()") > catchBlock.indexOf("DeadAccount.isDeadAccount"))
        assertEquals("one place in the auth seam can reach the wipe", 1, Regex("onDeadAccount\\?\\.invoke\\(\\)").findAll(auth).count())
    }
}
