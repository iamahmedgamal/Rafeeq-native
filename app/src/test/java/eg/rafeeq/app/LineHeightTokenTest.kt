package eg.rafeeq.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Plan item 4.9: a line height is a token, not a number typed at the call site.
 *
 * Two files still carry a literal, and both are named here with the reason rather than being quietly skipped — a
 * rule with an invisible exception is not a rule:
 *
 * - `tutorial/FirstRunPermissions.kt` is the first-run gate, which main froze: it is not touched until the design
 *   for that screen arrives.
 * - `trains/TrainsDesign.kt` uses 13sp/18sp, and the token for 13sp is 20sp. Converting it would change what the
 *   row looks like, so it waits for a decision instead of being changed in a "code cleanliness" pass.
 */
class LineHeightTokenTest {

    private val allowed = mapOf(
        "tutorial/FirstRunPermissions.kt" to "the first-run gate is frozen until its design arrives",
        "trains/TrainsDesign.kt" to "13sp/18sp is not the token's ratio; converting would change the row",
    )

    @Test fun noRawLineHeightOutsideTheAllowList() {
        val root = File("src/main/java/eg/rafeeq/app").takeIf { it.exists() }
            ?: File("app/src/main/java/eg/rafeeq/app")
        assertTrue("source tree not found", root.exists())
        val offenders = ArrayList<String>()
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
            f.readLines().forEachIndexed { i, line ->
                if (Regex("""lineHeight\s*=\s*\d+\.sp""").containsMatchIn(line)) {
                    val rel = f.relativeTo(root).path
                    if (rel !in allowed) offenders.add("$rel:${i + 1}")
                }
            }
        }
        assertEquals("raw line heights outside the allow list: $offenders", 0, offenders.size)
    }

    @Test fun theAllowListDoesNotRot() {
        // A file that stops carrying a literal must leave the list, or the list stops describing the tree.
        val root = File("src/main/java/eg/rafeeq/app").takeIf { it.exists() }
            ?: File("app/src/main/java/eg/rafeeq/app")
        for (name in allowed.keys) {
            val f = File(root, name)
            assertTrue("$name is in the allow list but not in the tree", f.exists())
            assertTrue(
                "$name no longer carries a raw line height — remove it from the allow list",
                f.readLines().any { Regex("""lineHeight\s*=\s*\d+\.sp""").containsMatchIn(it) },
            )
        }
    }
}
