package eg.rafeeq.app

import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.vault.MemoryVaultDocuments
import eg.rafeeq.app.vault.VaultAdopt
import eg.rafeeq.app.vault.VaultCrypto
import eg.rafeeq.app.vault.VaultLock
import eg.rafeeq.app.vault.VaultMigration
import eg.rafeeq.app.vault.VaultStoreState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The store states and the adoption transaction. What a store with no meta is, is the question this file exists to
 * answer: it is four different situations, and treating them as one is how a locked vault came up as a first-run
 * screen and how sealed documents could have been re-keyed into permanent loss.
 */
class VaultMigrationTest {

    private val iterations = 1000 // 310000 iterations is right in the app and far too slow in a test.

    private fun row(id: String, title: String = "جواز السفر") = linkedMapOf<String, Any?>(
        "id" to id, "createdAt" to 1_700_000_000_000L, "cat" to "جواز السفر", "title" to title,
        "images" to listOf("data:image/jpeg;base64,AAAA"),
    )

    private fun key(pin: String = "123456") = VaultCrypto.createVaultMeta(pin, iterations).first

    @Test fun aStoreWithNothingAtAllIsTheFirstRunCard() {
        assertEquals(VaultStoreState.Fresh, VaultMigration.state(null, null, emptyList()))
    }

    @Test fun anOldPinHashIsItsOwnStateEvenWithNoDocuments() {
        assertEquals(VaultStoreState.LegacyLocked, VaultMigration.state(null, "a3f5", emptyList()))
    }

    @Test fun documentsWithNoLockAreTheirOwnState() {
        assertEquals(VaultStoreState.UnlockedDocuments, VaultMigration.state(null, null, listOf(row("d1"))))
    }

    @Test fun sealedDocumentsWithNoMetaAreOrphanedRatherThanFresh() {
        // The defect this closes: with the meta gone, a sealed vault looked exactly like a brand-new one, and the
        // only thing the screen could do was offer a new PIN over documents it could never open again.
        val sealed = VaultCrypto.sealDoc(key(), row("d1"))
        assertEquals(VaultStoreState.OrphanedSealed, VaultMigration.state(null, null, listOf(sealed)))
        // A legacy hash does not rescue it either: the hash cannot derive a key for rows sealed with another one.
        assertEquals(VaultStoreState.OrphanedSealed, VaultMigration.state(null, "a3f5", listOf(sealed)))
    }

    @Test fun aV2VaultIsLockedWhateverTheRowsLookLike() {
        val meta = VaultCrypto.createVaultMeta("123456", iterations).second
        assertEquals(VaultStoreState.Locked, VaultMigration.state(meta, "a3f5", listOf(row("d1"))))
        assertEquals(VaultStoreState.Locked, VaultMigration.state(meta, null, emptyList()))
    }

    @Test fun theOldPinIsCheckedAgainstItsOwnHash() {
        val hash = VaultCrypto.legacyPinHash("1234")
        assertTrue(VaultMigration.verifyLegacyPin("1234", hash))
        assertTrue("the stored hash is compared case-insensitively", VaultMigration.verifyLegacyPin("1234", hash.uppercase()))
        assertTrue("a PIN typed with a stray space still matches", VaultMigration.verifyLegacyPin(" 1234 ", hash))
        assertFalse(VaultMigration.verifyLegacyPin("1235", hash))
        assertFalse(VaultMigration.verifyLegacyPin("1234", null))
        assertFalse(VaultMigration.verifyLegacyPin("1234", ""))
    }

    @Test fun adoptingALegacyVaultSealsEveryDocumentAndDropsTheOldCheck() {
        val store = MemoryStore()
        val lock = VaultLock(store)
        lock.saveLegacyHash(VaultCrypto.legacyPinHash("1234"))
        val documents = MemoryVaultDocuments(listOf(row("d1", "جواز"), row("d2", "رخصة")))

        val adopted = VaultMigration.adopt("1234", lock, documents, iterations)
        assertTrue(adopted is VaultAdopt.Adopted)
        assertEquals(2, (adopted as VaultAdopt.Adopted).sealed)

        // Nothing readable is left in the store, and what is sealed opens with the adopted key.
        val rows = documents.list()
        assertEquals(2, rows.size)
        assertTrue(rows.all { it["enc"] != null })
        assertTrue(rows.none { it.containsKey("title") })
        val titles = rows.map { VaultCrypto.unsealDoc(adopted.key, it)["title"] }
        assertEquals(listOf("جواز", "رخصة"), titles)

        // One lock, not two: the old check value is gone and the new meta is what opens the vault.
        assertNull(lock.legacyHash())
        assertNotNull(lock.meta())
        assertNotNull(VaultCrypto.openVault("1234", lock.meta()!!))
        assertEquals(VaultStoreState.Locked, VaultMigration.state(lock.meta(), lock.legacyHash(), documents.list()))
    }

    @Test fun theWrongOldPinChangesNothing() {
        val store = MemoryStore()
        val lock = VaultLock(store)
        lock.saveLegacyHash(VaultCrypto.legacyPinHash("1234"))
        val documents = MemoryVaultDocuments(listOf(row("d1")))

        assertEquals(VaultAdopt.WrongLegacyPin, VaultMigration.adopt("9999", lock, documents, iterations))
        assertNull(lock.meta())
        assertNotNull(lock.legacyHash())
        assertNull(documents.list().first()["enc"])
    }

    @Test fun adoptingRefusesToReKeyDocumentsItCannotOpen() {
        val store = MemoryStore()
        val lock = VaultLock(store)
        val documents = MemoryVaultDocuments(listOf(VaultCrypto.sealDoc(key(), row("d1"))))

        assertEquals(VaultAdopt.KeyMaterialMissing, VaultMigration.adopt("123456", lock, documents, iterations))
        assertNull("no lock was written over rows it could never open", lock.meta())
    }

    @Test fun adoptingTwiceIsRefused() {
        val store = MemoryStore()
        val lock = VaultLock(store)
        val documents = MemoryVaultDocuments(listOf(row("d1")))

        assertTrue(VaultMigration.adopt("123456", lock, documents, iterations) is VaultAdopt.Adopted)
        assertEquals(VaultAdopt.AlreadyLocked, VaultMigration.adopt("123456", lock, documents, iterations))
    }

    @Test fun aDocumentSavedBeforeTheLockIsSealedAndNotDoubleSealed() {
        val store = MemoryStore()
        val lock = VaultLock(store)
        val documents = MemoryVaultDocuments(listOf(row("plain"), VaultCrypto.sealDoc(key(), row("already"))))

        // Only the row in the clear is written; the sealed one is left exactly as it is.
        assertEquals(1, VaultMigration.sealPlainRows(key(), documents))
        assertEquals(0, VaultMigration.sealPlainRows(key(), documents))
        assertTrue(documents.list().all { it["enc"] != null })
    }
}
