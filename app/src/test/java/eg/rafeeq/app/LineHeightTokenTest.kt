package eg.rafeeq.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Plan item 4.9: a line height is a token, not a number typed at the call site.
 *
 * Two files still carry a literal, and both are named with their reason rather than quietly skipped — a rule with an
 * invisible exception is not a rule:
 *
 * - `tutorial/FirstRunPermissions.kt` is the first-run gate, which main froze until its design arrives.
 * - `trains/TrainsDesign.kt` uses 13sp/18sp, and the token for 13sp is 20sp. Converting it would change what the row
 *   looks like, so it waits for a decision instead of being changed in a "code cleanliness" pass.
 *
 * The scan reads source text, so it strips comments first: a rule that fires on an example inside a comment teaches
 * people to delete comments.
 */
class LineHeightTokenTest {

    private val allowedSuffixes = listOf(
        "tutorial/FirstRunPermissions.kt",
        "trains/TrainsDesign.kt",
    )

    private fun sourceRoots(): List<File> {
        val candidates = listOf(
            File("src/main/java/eg/rafeeq"),
            File("app/src/main/java/eg/rafeeq"),
        )
        return candidates.filter { it.exists() }
    }

    private fun code(line: String): String {
        val cut = line.indexOf("//")
        return if (cut >= 0) line.substring(0, cut) else line
    }

    @Test fun noRawLineHeightOutsideTheAllowList() {
        val roots = sourceRoots()
        assertTrue("source tree not found from ${File(".").absolutePath}", roots.isNotEmpty())
        val offenders = ArrayList<String>()
        for (root in roots) {
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
                val rel = f.relativeTo(root).invariantSeparatorsPath
                if (allowedSuffixes.any { rel.endsWith(it) }) return@forEach
                f.readLines().forEachIndexed { i, raw ->
                    if (Regex("""lineHeight\s*=\s*\d+\.sp""").containsMatchIn(code(raw))) {
                        offenders.add("$rel:${i + 1}")
                    }
                }
            }
        }
        assertEquals("raw line heights outside the allow list: $offenders", 0, offenders.size)
    }

    @Test fun theAllowListDoesNotRot() {
        val roots = sourceRoots()
        for (suffix in allowedSuffixes) {
            val hit = roots.asSequence().flatMap { it.walkTopDown() }
                .firstOrNull { it.isFile && it.path.replace('\\', '/').endsWith(suffix) }
            assertTrue("$suffix is in the allow list but not in the tree", hit != null)
            assertTrue(
                "$suffix no longer carries a raw line height — remove it from the allow list",
                hit!!.readLines().any { Regex("""lineHeight\s*=\s*\d+\.sp""").containsMatchIn(code(it)) },
            )
        }
    }
}
