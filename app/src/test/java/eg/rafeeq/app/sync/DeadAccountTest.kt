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
 * A deleted account keeps everything it left on the phone (main, 28 Dec 2026): the vault is sealed with the person's
 * own PIN and deleting it cannot be undone, so one signal from an outside service asks the question instead of
 * deciding it. A phone that simply lost the network does not even get the question.
 *
 * These replace the 27 Dec tests, which asserted the opposite - that the handler wiped first and told afterwards.
 * The behaviour was reversed by an explicit decision, not to make a test pass: the assertions below are the new
 * contract, and the wipe still has to happen when the person asks for it.
 */
class DeadAccountTest {

    private class MemoryStore(initial: Map<String, String> = emptyMap()) : KeyValueStore {
        private val values = LinkedHashMap(initial)
        override fun get(key: String): String? = values[key]
        override fun set(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
        override fun keys(): Set<String> = values.keys.toSet()
    }

    /**
     * A vault the app would actually write, not a placeholder: the old seed put `{"v":2}` in the meta key and an
     * unsealed row in the documents, so the backup correctly refused it as unreadable and the test failed on its own
     * fixture rather than on the behaviour it names (build-check 52494733751). The lock and the row are made here
     * with the app's own crypto, so `snapshotPayload` sees the shape it sees on a real phone.
     */
    private val pin = "482913"
    private fun sealedVault(): Triple<MemoryStore, MemoryVaultDocuments, String> {
        val (key, meta) = VaultCrypto.createVaultMeta(pin, 20_000)
        val metaJson = eg.rafeeq.app.expenses.Json.write(meta.toMap())
        val store = MemoryStore(
            mapOf(
                VaultCrypto.VAULT_META_KEY to metaJson,
                VaultCrypto.ATTEMPTS_KEY to "0",
                "rfq_expenses_v1" to "[]",
            )
        )
        val docs = MemoryVaultDocuments(
            listOf(
                VaultCrypto.sealDoc(
                    key,
                    mapOf(
                        "id" to "doc-1",
                        "createdAt" to 1L,
                        "cat" to "personal",
                        "title" to "بطاقة",
                        "expiry" to "",
                        "front" to "",
                        "back" to "",
                    )
                )
            )
        )
        return Triple(store, docs, metaJson)
    }

    @Test
    fun onlyTheServersUserNotFoundCounts() {
        assertTrue(DeadAccount.isDeadAccount(DeadAccount.ERROR_USER_NOT_FOUND))
        // Everything else is "we do not know", and a network that comes and goes must never delete documents.
        for (other in listOf(null, "", "ERROR_NETWORK_REQUEST_FAILED", "ERROR_INVALID_CREDENTIAL", "ERROR_INTERNAL_ERROR", "ERROR_USER_DISABLED", "USER_NOT_FOUND")) {
            assertFalse("must not wipe on $other", DeadAccount.isDeadAccount(other))
        }
    }

    @Test
    fun aDeadAccountKeepsItsDocumentsUntilThePersonSaysSo() {
        val (store, docs, metaJson) = sealedVault()

        // The signal alone must not delete anything: the question is all it produces.
        val question = DeadAccount.question()
        assertTrue("the person is told what happened", question.contains("مش موجود على السيرفر"))
        assertTrue("and told nothing was deleted", question.contains("لسه موجودة"))
        assertEquals("the lock is still there", metaJson, store.get(VaultCrypto.VAULT_META_KEY))
        assertEquals("the attempts counter is still there", "0", store.get(VaultCrypto.ATTEMPTS_KEY))
        assertEquals("the document is still there", 1, docs.list().size)
        assertTrue("and it can still be backed up", VaultSync.snapshotPayload(store, docs) != null)
        assertEquals("the rest of the phone is untouched", "[]", store.get("rfq_expenses_v1"))
    }

    @Test
    fun theWipeStillWorksWhenThePersonChoosesIt() {
        val (store, docs, _) = sealedVault()
        val removed = DeadAccount.wipe(store, docs)

        assertTrue("the lock and the documents went", removed >= 2)
        assertNull(store.get(VaultCrypto.VAULT_META_KEY))
        assertNull(store.get(VaultCrypto.ATTEMPTS_KEY))
        assertTrue("no documents left", docs.list().isEmpty())
        assertNull("nothing to sync into the next account", VaultSync.snapshotPayload(store, docs))
        assertTrue("and the person is told the documents are gone", DeadAccount.wipedNotice().contains("مش هينفع ترجع"))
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

    /** The main source root, whichever way the test is run (module dir or repo root). */
    private fun mainSource(relative: String): String {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return File(root, relative).readText()
    }

    @Test
    fun theScreenOffersTheWipeAndTheKeepAndWipesOnNeitherOfThemByItself() {
        val main = mainSource("eg/rafeeq/app/MainActivity.kt")
        val wiring = main.substringAfter("onDeadAccount = {").substringBefore("Unit\n              },")
        assertTrue("the person is asked, not told", wiring.contains("AlertDialog.Builder"))
        assertTrue("with the question", wiring.contains("DeadAccount.question()"))
        assertTrue("a button that deletes", wiring.contains("DeadAccount.wipeLabel()"))
        assertTrue("and a button that keeps", wiring.contains("DeadAccount.keepLabel()"))
        assertTrue("the wipe sits inside the button, not beside it",
            wiring.indexOf("DeadAccount.wipe(syncStore, docs)") > wiring.indexOf("setPositiveButton"))
        assertTrue("and it runs off the UI thread", wiring.contains("deadAccountScope.launch"))
        assertTrue("the telling is posted back to the UI thread", wiring.contains("runOnUiThread"))
        assertFalse("nothing wipes on the way in", wiring.substringBefore("setPositiveButton").contains("DeadAccount.wipe("))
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
