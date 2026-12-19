package eg.rafeeq.app.storage.seal

import eg.rafeeq.app.storage.MemoryStore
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

    @Test fun aMissingKeyStaysMissing() {
        val store = SealedKeyValueStore(MemoryStore(), seal)
        assertNull(store.get("nothing"))
        assertEquals(0, store.unreadable)
    }
}
