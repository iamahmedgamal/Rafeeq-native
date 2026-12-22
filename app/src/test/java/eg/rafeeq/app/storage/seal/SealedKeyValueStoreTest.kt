package eg.rafeeq.app.storage.seal

import eg.rafeeq.app.storage.MemoryStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The store the whole app reads through: values are sealed on disk, plain to every caller, and a value
 * that does not open is never answered as empty data.
 */
class SealedKeyValueStoreTest {

    private val seal = LocalSeal(LocalSeal.randomKey())

    @After fun clearHealth() = SealHealth.reset()

    @Test fun whatIsOnDiskIsCiphertextAndWhatComesBackIsPlain() {
        val disk = MemoryStore()
        val store = SealedKeyValueStore(disk, seal)

        store.set("rfq_expenses", """{"rows":[{"label":"عيش","amount":12.5}]}""")

        val raw = disk.map["rfq_expenses"]!!
        assertTrue("on disk it is sealed", raw.startsWith(LocalSeal.TEXT_PREFIX))
        assertFalse("and the person's data is not readable there", raw.contains("عيش"))
        assertEquals("""{"rows":[{"label":"عيش","amount":12.5}]}""", store.get("rfq_expenses"))
    }

    @Test fun aValueWrittenBeforeTheSealIsStillReadable() {
        val disk = MemoryStore(mapOf("rfq_goals" to """{"goal":1000}"""))
        val store = SealedKeyValueStore(disk, seal)

        assertEquals("""{"goal":1000}""", store.get("rfq_goals"))
        assertEquals("reading must not rewrite anything", """{"goal":1000}""", disk.map["rfq_goals"])
    }

    @Test fun resealSealsTheBacklogAndIsIdempotent() {
        val disk = MemoryStore(
            mapOf(
                "rfq_goals" to """{"goal":1000}""",
                "rfq_chats" to """[{"q":"إزاي","a":"كذا"}]""",
                "rfq_blank" to "",
            )
        )
        val store = SealedKeyValueStore(disk, seal)

        assertEquals("both non-blank plain values, the blank one left alone", 2, store.resealPlain())
        assertTrue(disk.map["rfq_goals"]!!.startsWith(LocalSeal.TEXT_PREFIX))
        assertTrue(disk.map["rfq_chats"]!!.startsWith(LocalSeal.TEXT_PREFIX))
        assertEquals("", disk.map["rfq_blank"])
        assertEquals("nothing changes for a reader", """{"goal":1000}""", store.get("rfq_goals"))

        assertEquals("a second pass has nothing to do", 0, store.resealPlain())
    }

    @Test fun aValueThatDoesNotOpenIsNullAndCounted() {
        val disk = MemoryStore(mapOf("rfq_expenses" to LocalSeal.TEXT_PREFIX + "AAAA:BBBB"))
        val store = SealedKeyValueStore(disk, seal)

        assertNull("never a guessed value, never an empty string", store.get("rfq_expenses"))
        assertEquals(1, store.unreadable)
        assertEquals("and the unreadable bytes are left where they are", LocalSeal.TEXT_PREFIX + "AAAA:BBBB", disk.map["rfq_expenses"])
    }

    @Test fun keysAndRemoveBehaveLikeTheStoreUnderneath() {
        val disk = MemoryStore()
        val store = SealedKeyValueStore(disk, seal)
        store.set("a", "1"); store.set("b", "2")
        assertEquals(setOf("a", "b"), store.keys())
        store.remove("a")
        assertEquals(setOf("b"), store.keys())
        assertNull(store.get("a"))
    }

    @Test fun withoutASealEverythingPassesThrough() {
        val disk = MemoryStore()
        val store = SealedKeyValueStore(disk, null)
        store.set("rfq_lang", "ar")
        assertEquals("ar", disk.map["rfq_lang"])
        assertEquals("ar", store.get("rfq_lang"))
        assertEquals(0, store.resealPlain())
    }

    @Test fun aSealedValueIsNeverHandedOutAsCiphertextWhenTheKeystoreIsGone() {
        // The device could not build the seal this launch: a plain value still reads, a sealed one must not
        // come back as its own ciphertext (a parser would call that a corrupt document and rewrite it empty).
        val disk = MemoryStore(mapOf("plain" to """{"a":1}""", "sealed" to seal.sealText("""{"b":2}""")))
        val store = SealedKeyValueStore(disk, null)

        assertEquals("""{"a":1}""", store.get("plain"))
        assertNull(store.get("sealed"))
        assertEquals(1, store.unreadable)
    }

    @Test fun writingOverAValueThatCannotBeOpenedKeepsItInsteadOfDroppingIt() {
        // The Keystore key is gone: the old expenses document cannot be read. The person then saves a new
        // entry. The old ciphertext must survive beside the new value - it is the only copy of their data.
        val other = LocalSeal(LocalSeal.randomKey())   // the key that is gone
        val lost = other.sealText("""{"rows":[{"label":"قديم"}]}""")
        val disk = MemoryStore(mapOf("rfq_expenses" to lost))
        val store = SealedKeyValueStore(disk, seal)

        assertNull("it cannot be read", store.get("rfq_expenses"))
        assertTrue(SealHealth.needsAttention())

        store.set("rfq_expenses", """{"rows":[{"label":"جديد"}]}""")

        assertEquals("the new value is saved", """{"rows":[{"label":"جديد"}]}""", store.get("rfq_expenses"))
        assertEquals(
            "the unreadable copy is kept, byte for byte, under the lost prefix",
            lost,
            disk.map[SealedKeyValueStore.LOST_PREFIX + "rfq_expenses"],
        )
        assertTrue("the person is told, so it is not silent", SealHealth.needsAttention())
    }

    @Test fun aSecondWriteDoesNotReplaceTheOldestKeptCopy() {
        val first = LocalSeal(LocalSeal.randomKey()).sealText("""{"v":1}""")
        val disk = MemoryStore(mapOf("k" to first))
        val store = SealedKeyValueStore(disk, seal)
        store.get("k")            // sees it as unreadable
        store.set("k", "second")
        store.set("k", "third")
        assertEquals("the first copy is the most complete one and stays", first, disk.map[SealedKeyValueStore.LOST_PREFIX + "k"])
        assertEquals("third", store.get("k"))
    }

    @Test fun aNormalOverwriteKeepsNoCopyAndCostsNothing() {
        val disk = MemoryStore()
        val store = SealedKeyValueStore(disk, seal)
        store.set("rfq_goals", """{"goal":1}""")
        store.set("rfq_goals", """{"goal":2}""")
        assertEquals("""{"goal":2}""", store.get("rfq_goals"))
        assertEquals("nothing was quarantined", setOf("rfq_goals"), disk.map.keys)
        assertEquals(0, SealHealth.unreadable)
    }

    @Test fun aLockedOutDeviceKeepsItsSealedDataWhenSomethingIsSavedOverIt() {
        // No key at all (the wrapped data key is gone): the app is locked out, not new. A save must not
        // write over the only copy of what is there.
        val other = LocalSeal(LocalSeal.randomKey())
        val lost = other.sealText("""{"rows":[{"label":"قديم"}]}""")
        val disk = MemoryStore(mapOf("rfq_expenses" to lost))
        val store = SealedKeyValueStore(disk, null)

        assertNull(store.get("rfq_expenses"))
        assertTrue(SealHealth.needsAttention())

        store.set("rfq_expenses", """{"rows":[]}""")
        assertEquals("the sealed bytes survive the save", lost, disk.map[SealedKeyValueStore.LOST_PREFIX + "rfq_expenses"])
        assertEquals("""{"rows":[]}""", store.get("rfq_expenses"))
    }

    @Test fun sealPresenceSeesTheSealAndNothingElse() {
        assertTrue(SealPresence.anySealedValue(mapOf("a" to seal.sealText("x"))))
        assertFalse(SealPresence.anySealedValue(mapOf("a" to """{"plain":true}""", "b" to 7)))
        assertFalse(SealPresence.anySealedValue(emptyMap<String, Any>()))
        assertTrue(SealPresence.anySealedBytes(seal.sealBytes("[]".toByteArray())))
        assertFalse(SealPresence.anySealedBytes("[]".toByteArray()))
        assertFalse(SealPresence.anySealedBytes(null))
        // CHANGED 22 Dec: this line used to assert that a header-only file is NOT the seal. That is the defect the
        // review named (item 6): a write cut off by a kill or a full disk leaves the magic and nothing else, and a
        // device that reads it as "no sealed data" mints a fresh key over the only copy of the person's data.
        // The magic alone is sealed data that stopped mid-write.
        assertTrue("a header-only file is sealed data that stopped mid-write", SealPresence.anySealedBytes(LocalSeal.MAGIC))
    }

    @Test fun sealHealthOnlyAsksForAttentionWhenSomethingIsUnreadable() {
        assertEquals(0, SealHealth.unreadable)
        assertFalse(SealHealth.needsAttention())
        SealHealth.note("rfq_expenses")
        assertEquals(1, SealHealth.unreadable)
        assertTrue(SealHealth.needsAttention())
        assertEquals("rfq_expenses", SealHealth.lastKey())
    }

    @Test fun aMissingKeyStaysMissing() {
        val store = SealedKeyValueStore(MemoryStore(), seal)
        assertNull(store.get("nothing"))
        assertEquals(0, store.unreadable)
    }
}
