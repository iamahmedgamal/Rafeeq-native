package eg.rafeeq.app.sync

import eg.rafeeq.app.expenses.ExpensesStore
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.storage.seal.LocalSeal
import eg.rafeeq.app.storage.seal.SealHealth
import eg.rafeeq.app.storage.seal.SealedKeyValueStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The seal and the sync, together: what leaves the device, what stays on it, and what a device that lost
 * its key is allowed to send.
 *
 * The promise the seal made was that sync keeps working. That means three things, and each one is a test
 * here: the payload built for upload is the plain text it always was (so hashes are stable and nothing
 * re-uploads forever), a downloaded payload is written back through the seal (so a restore lands sealed),
 * and a device whose values do not open uploads nothing rather than an empty group — an empty upload is
 * how a locked-out phone would erase the person's cloud backup.
 */
class SealSyncPayloadsTest {

    private val seal = LocalSeal(LocalSeal.randomKey())
    private val expensesDoc = """{"rows":[{"label":"عيش","amount":12.5}]}"""

    @After fun clearHealth() = SealHealth.reset()

    private fun payloadFrom(store: SealedKeyValueStore): String? =
        SyncPayloads.build(SyncDocs.EXPENSES, store, null)

    @Test fun uploadCarriesPlainTextWhileTheDiskKeepsCiphertext() {
        val disk = MemoryStore()
        val store = SealedKeyValueStore(disk, seal)
        store.set(ExpensesStore.KEY, expensesDoc)

        val payload = payloadFrom(store)
        assertNotNull(payload)
        assertTrue("the upload is the document itself", payload!!.contains("عيش"))

        val raw = disk.map.getValue(ExpensesStore.KEY)
        assertTrue("on disk it is sealed", raw.startsWith(LocalSeal.TEXT_PREFIX))
        assertFalse("and the person's spending is not readable there", raw.contains("عيش"))
    }

    @Test fun theSameDataBuildsTheSamePayloadTwice() {
        // Sealing uses a fresh IV every write, so anything hashing the stored bytes would see a new hash on
        // every launch and re-upload forever. The payload is built from what the store returns, not from the file.
        val store = SealedKeyValueStore(MemoryStore(), seal)
        store.set(ExpensesStore.KEY, expensesDoc)
        assertEquals(payloadFrom(store), payloadFrom(store))
    }

    @Test fun aDownloadIsWrittenThroughTheSeal() {
        val source = SealedKeyValueStore(MemoryStore(), seal)
        source.set(ExpensesStore.KEY, expensesDoc)
        val payload = payloadFrom(source)!!

        val disk = MemoryStore()
        val restored = SealedKeyValueStore(disk, seal)
        assertTrue(SyncPayloads.apply(SyncDocs.EXPENSES, payload, restored, null))

        assertEquals("the restore reads back as the document", expensesDoc, restored.get(ExpensesStore.KEY))
        assertTrue("and it landed sealed", disk.map.getValue(ExpensesStore.KEY).startsWith(LocalSeal.TEXT_PREFIX))
    }

    @Test fun aDeviceWithoutTheKeyUploadsNothingInsteadOfAnEmptyGroup() {
        val disk = MemoryStore()
        SealedKeyValueStore(disk, seal).set(ExpensesStore.KEY, expensesDoc)

        val lockedOut = SealedKeyValueStore(disk, null)
        assertNull("no key means no payload, never an empty one", payloadFrom(lockedOut))
    }

    @Test fun aDownloadOnTheLockedOutDeviceKeepsTheOldCiphertextAside() {
        val disk = MemoryStore()
        SealedKeyValueStore(disk, seal).set(ExpensesStore.KEY, expensesDoc)
        val before = disk.map.getValue(ExpensesStore.KEY)

        val lockedOut = SealedKeyValueStore(disk, null)
        val payload = """{"keys":{"${ExpensesStore.KEY}":${org.json.JSONObject.quote(expensesDoc)}}}"""
        assertTrue(SyncPayloads.apply(SyncDocs.EXPENSES, payload, lockedOut, null))

        assertEquals("the bytes that could not be opened are kept", before, disk.map[SealedKeyValueStore.LOST_PREFIX + ExpensesStore.KEY])
        assertEquals(expensesDoc, lockedOut.get(ExpensesStore.KEY))
    }
}
