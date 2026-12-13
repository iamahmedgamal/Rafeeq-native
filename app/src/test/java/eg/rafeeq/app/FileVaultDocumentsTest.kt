package eg.rafeeq.app
import eg.rafeeq.app.vault.FileVaultDocuments
import org.junit.Assert.*
import org.junit.Test
import java.io.File
class FileVaultDocumentsTest {
    private fun f() = File.createTempFile("vault", ".json").also { it.delete() }
    @Test fun persistsAcrossInstancesNewestFirst() {
        val file = f()
        FileVaultDocuments(file).apply { put(mapOf("id" to "a", "title" to "جواز")); put(mapOf("id" to "b", "title" to "x", "tags" to listOf("1", "2"))) }
        val rows = FileVaultDocuments(file).list()
        assertEquals(listOf("b", "a"), rows.map { it["id"] })
        assertEquals(listOf("1", "2"), rows[0]["tags"])
        assertEquals("جواز", rows[1]["title"])
    }
    @Test fun putReplacesSameIdAndMovesToFront() {
        val d = FileVaultDocuments(f())
        d.put(mapOf("id" to "a", "v" to "1")); d.put(mapOf("id" to "b")); d.put(mapOf("id" to "a", "v" to "2"))
        assertEquals(listOf("a", "b"), d.list().map { it["id"] }); assertEquals("2", d.list()[0]["v"])
    }
    @Test fun deleteClearAndGarbage() {
        val file = f(); val d = FileVaultDocuments(file)
        d.put(mapOf("id" to "a")); d.put(mapOf("id" to "b")); d.delete("a")
        assertEquals(listOf("b"), d.list().map { it["id"] })
        d.clear(); assertTrue(d.list().isEmpty())
        file.writeText("not json"); assertTrue(d.list().isEmpty())
        d.put(mapOf("id" to "z")); assertEquals(1, d.list().size)
    }
    @Test fun docWithoutIdIgnored() { val d = FileVaultDocuments(f()); d.put(mapOf("title" to "x")); assertTrue(d.list().isEmpty()) }
}
