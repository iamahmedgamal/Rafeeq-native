package eg.rafeeq.app

import eg.rafeeq.app.schools.BundledSchoolsSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The shipped directory asset parses into schools: the lane is wired to something real, not to an empty default. */
class BundledSchoolsSourceTest {

    private fun assetText(): String {
        val roots = listOf("src/main/assets/data/schools.json", "app/src/main/assets/data/schools.json")
        val f = roots.map { File(it) }.firstOrNull { it.isFile } ?: error("schools asset not found")
        return f.readText()
    }

    @Test
    fun theShippedDirectoryParsesAndCarriesTheWholeCountry() = runBlocking {
        val source = BundledSchoolsSource { assetText() }
        assertTrue("the bundled directory must not need a network", source.online())
        val rows = source.loadDirectory(null).getOrThrow()
        assertTrue("expected the whole directory, got " + rows.size, rows.size >= 900)
        assertTrue("every row needs a name", rows.all { it.name.isNotBlank() })
        assertTrue("most rows carry coordinates", rows.count { it.lat != null && it.lng != null } > rows.size / 2)
        val govs = rows.map { it.gov }.filter { it.isNotBlank() }.toSet()
        assertTrue("expected several governorates, got " + govs.size, govs.size >= 5)
    }
}
