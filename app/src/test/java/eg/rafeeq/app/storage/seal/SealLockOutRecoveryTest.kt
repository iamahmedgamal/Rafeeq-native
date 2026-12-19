package eg.rafeeq.app.storage.seal

import eg.rafeeq.app.storage.MemoryStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What happens to a device that lost its Keystore key.
 *
 * The device is locked out: no key is made while live sealed data is on disk, every sealed value reads as
 * unreadable, and a write never destroys what it could not read. The bug this file exists for is what came
 * next: the copy kept aside under `rfq_lost:` is itself a sealed string, so the presence check counted it,
 * the device stayed "locked out" for good, and every value the person saved from then on was plain text.
 * A lost key had become a permanently unencrypted app.
 */
class SealLockOutRecoveryTest {

    @After fun clearHealth() = SealHealth.reset()

    @Test fun aLostCopyIsNotLiveSealedData() {
        // Explicitly by name: a future prefix is live data until someone says otherwise.
        assertFalse(SealPresence.anySealedValue(mapOf("rfq_lost:rfq_expenses_v1" to "rfq1:aaaa:bbbb")))
        assertTrue(SealPresence.anySealedValue(mapOf("rfq_expenses_v1" to "rfq1:aaaa:bbbb")))
        assertTrue(
            "one live value is enough, copies beside it change nothing",
            SealPresence.anySealedValue(mapOf("rfq_lost:theme" to "rfq1:a:b", "theme" to "rfq1:c:d")),
        )
    }

    @Test fun theDecisionIsLockedOutOnlyWhileLiveSealedDataRemains() {
        assertEquals(LocalSealProvider.STATUS_READY, LocalSealProvider.decision(hasWrappedKey = true, hasLiveSealedData = true))
        assertEquals(LocalSealProvider.STATUS_LOCKED_OUT, LocalSealProvider.decision(hasWrappedKey = false, hasLiveSealedData = true))
        assertEquals(LocalSealProvider.STATUS_NEW, LocalSealProvider.decision(hasWrappedKey = false, hasLiveSealedData = false))
    }

    @Test fun theSealStartsAgainOnceTheUnreadableValuesAreReplaced() {
        val oldKey = LocalSeal(LocalSeal.randomKey())
        val disk = MemoryStore()
        SealedKeyValueStore(disk, oldKey).set("rfq_expenses_v1", """{"rows":[]}""")
        val ciphertext = disk.map.getValue("rfq_expenses_v1")

        // Locked out: no key, and the value cannot be read.
        val lockedOut = SealedKeyValueStore(disk, null)
        assertNull(lockedOut.get("rfq_expenses_v1"))
        assertTrue("live sealed data is still on disk, so the device is locked out", SealPresence.anySealedValue(disk.map))

        // The person saves anyway; the bytes that would not open are kept, and the new value is plain text.
        lockedOut.set("rfq_expenses_v1", """{"rows":[{"label":"عيش","amount":12.5}]}""")
        assertEquals("nothing was written over what could not be opened", ciphertext, disk.map[SealedKeyValueStore.LOST_PREFIX + "rfq_expenses_v1"])

        // Now only the copy is sealed: the device is new again, and a fresh key seals what comes next.
        assertFalse("the copy no longer counts as live data", SealPresence.anySealedValue(disk.map))
        assertEquals(LocalSealProvider.STATUS_NEW, LocalSealProvider.decision(hasWrappedKey = false, hasLiveSealedData = SealPresence.anySealedValue(disk.map)))

        val freshKey = LocalSeal(LocalSeal.randomKey())
        val resealed = SealedKeyValueStore(disk, freshKey)
        resealed.set("rfq_expenses_v1", """{"rows":[{"label":"عيش","amount":12.5}]}""")
        assertTrue("the new value is sealed under the new key", disk.map.getValue("rfq_expenses_v1").startsWith(LocalSeal.TEXT_PREFIX))
        assertEquals("""{"rows":[{"label":"عيش","amount":12.5}]}""", resealed.get("rfq_expenses_v1"))
    }
}
