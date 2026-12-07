package eg.rafeeq.app

import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.storage.Stored
import eg.rafeeq.app.storage.StoredRead
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Absent is not broken: the one distinction the old readers collapsed into an empty list. */
class StoredTest {
    private fun parse(s: String): List<String>? =
        if (s.trimStart().startsWith("[")) s.trim('[', ']').split(",").filter { it.isNotBlank() } else null

    @Test fun aMissingKeyIsAbsent() {
        val r = StoredRead.read(MemoryStore(), "k", ::parse)
        assertTrue(r is Stored.Absent)
    }

    @Test fun aBlankValueIsAbsent() {
        val r = StoredRead.read(MemoryStore(mapOf("k" to "   ")), "k", ::parse)
        assertTrue(r is Stored.Absent)
    }

    @Test fun aGoodDocumentIsOk() {
        val r = StoredRead.read(MemoryStore(mapOf("k" to "[a,b]")), "k", ::parse)
        assertEquals(listOf("a", "b"), (r as Stored.Ok).value)
    }

    @Test fun theWrongShapeIsBroken() {
        val r = StoredRead.read(MemoryStore(mapOf("k" to "{\"not\":\"a list\"}")), "k", ::parse)
        assertTrue(r is Stored.Broken)
    }

    @Test fun aThrowingParserIsBrokenAndKeepsTheReason() {
        val r = StoredRead.read(MemoryStore(mapOf("k" to "boom")), "k") { throw IllegalStateException("bad") }
        assertEquals("IllegalStateException", (r as Stored.Broken).detail)
    }

    @Test fun onlyOkHasAValue() {
        assertEquals(emptyList<String>(), StoredRead.valueOrEmpty<String>(Stored.Absent))
        assertEquals(emptyList<String>(), StoredRead.valueOrEmpty<String>(Stored.Broken("x")))
        assertEquals(listOf("a"), StoredRead.valueOrEmpty(Stored.Ok(listOf("a"))))
    }
}
