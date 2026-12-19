package eg.rafeeq.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Nothing under 12sp.
 *
 * The sweep that raised five 11sp labels to the caption size (19 Dec) was a manual pass; nothing stopped
 * the next 11.sp from being written. This is the guard: every `fontSize = <n>.sp` under app/src/main/java
 * must be 12 or more, and the failure names the file and line so the fix is mechanical.
 *
 * The scan is textual on purpose - it catches the literal at the place it is written, which is where the
 * decision is made, and it needs no compiler to run.
 */
class FontSizeFloorTest {

    private val literal = Regex("""fontSize\s*=\s*(\d+(?:\.\d+)?)\.sp""")

    @Test fun noLiteralFontSizeBelowTwelve() {
        val roots = listOf(File("src/main/java"), File("app/src/main/java")).filter { it.isDirectory }
        assertTrue("no source root found; the test would pass without reading anything", roots.isNotEmpty())
        val offenders = mutableListOf<String>()
        roots.forEach { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
                f.readLines().forEachIndexed { i, line ->
                    literal.findAll(line).forEach { m ->
                        val value = m.groupValues[1].toDoubleOrNull() ?: return@forEach
                        if (value < 12.0) offenders += "${f.path}:${i + 1}  ${value}sp  ${line.trim().take(90)}"
                    }
                }
            }
        }
        assertTrue(
            "fontSize below 12sp in ${offenders.size} place(s):\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }
}
