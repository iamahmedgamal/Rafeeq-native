package eg.rafeeq.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Icons sit on the 4pt grid: 12, 16, 20 or 24 (main, 22 Dec).
 *
 * Ten sizes were in use - 12, 13, 14, 15, 16, 17, 18, 20, 22, 24 - so two icons in the same row could differ by a
 * point and read as a mistake. Each size now snaps to the step its role calls for: an icon inside a button or a chip is
 * 16, a list-row icon 20, a main-card or header icon 24, an inline mark inside text 12.
 *
 * This guard walks every Icon( call and fails if its own size is off that grid. A call that sets no size inherits the
 * Material default (24) and is fine.
 */
class IconSizeGridTest {
    private val grid = setOf(12, 16, 20, 24)

    private fun callBody(src: String, start: Int): String {
        val open = src.indexOf('(', start)
        if (open < 0) return ""
        var depth = 0
        var i = open
        while (i < src.length) {
            when (src[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return src.substring(open, i + 1)
                }
            }
            i++
        }
        return src.substring(open)
    }

    @Test fun everyIconSitsOnTheGrid() {
        val roots = listOf(File("src/main/java"), File("app/src/main/java")).filter { it.isDirectory }
        assertTrue("Kotlin source root not found", roots.isNotEmpty())
        val offenders = mutableListOf<String>()
        val size = Regex("""\.size\((\d+)\.dp\)""")
        roots.forEach { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
                val src = file.readText()
                var at = 0
                while (true) {
                    val i = src.indexOf("Icon(", at)
                    if (i < 0) break
                    val before = src.substring(maxOf(0, i - 12), i)
                    if (before.endsWith("IconButton(") || before.endsWith("_Icon(") || before.endsWith(".Icon(")) {
                        at = i + 5
                        continue
                    }
                    callBody(src, i).let { body ->
                        size.findAll(body).forEach { m ->
                            val v = m.groupValues[1].toInt()
                            if (v !in grid) {
                                val line = src.take(i).count { it == '\n' } + 1
                                offenders += "${file.path}:$line: Icon size ${v}dp"
                            }
                        }
                    }
                    at = i + 5
                }
            }
        }
        assertTrue("an icon is off the 4pt grid (12/16/20/24):\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
