package eg.rafeeq.app.transit

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A snapshot's seat count must never reach a screen (Ahmed, 22 Dec): a number is live or it is not printed.
 *
 * The bundled price rows still carry `seatsAvailable`, because they are the web's published files copied verbatim by
 * scripts/sync-prices-files.py — the field is an original, not a promise, and stripping it would break that copy
 * contract. What keeps it harmless is that nothing calls the reader. This guard is that "nothing": in the app sources
 * `seatsAvailable(` may appear only in its own definition. A screen that wants a count reads a live source instead.
 */
class SnapshotSeatCountGuardTest {
    @Test fun noScreenReadsTheSnapshotSeatCount() {
        val roots = listOf(File("src/main/java"), File("app/src/main/java")).filter { it.isDirectory }
        assertTrue("Kotlin source root not found from ${File(".").absolutePath}", roots.isNotEmpty())
        val offenders = mutableListOf<String>()
        roots.forEach { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
                file.readLines().forEachIndexed { i, line ->
                    val code = line.substringBefore("//")
                    if (code.contains("seatsAvailable(") && !code.contains("fun seatsAvailable(")) {
                        offenders += "${file.path}:${i + 1}: ${line.trim()}"
                    }
                }
            }
        }
        assertTrue(
            "the snapshot seat count is read outside its definition:\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }
}
