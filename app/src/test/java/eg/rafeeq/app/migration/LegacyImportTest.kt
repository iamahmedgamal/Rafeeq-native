package eg.rafeeq.app.migration
import org.junit.Assert.*
import org.junit.Test
class LegacyImportTest {
    private val strict = { s: String -> try { org.json.JSONTokener(s).nextValue(); true } catch (e: Exception) { false } }
    @Test fun `bad dump reported`() { assertEquals(listOf("bad_dump"), LegacyImport.parse("nope", strict).problems) }
}
