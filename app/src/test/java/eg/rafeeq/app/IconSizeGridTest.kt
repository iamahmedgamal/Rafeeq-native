package eg.rafeeq.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Icons and icon-sized images sit on the 4pt grid: 12, 16, 20 or 24 (main, 22 Dec).
 *
 * Ten sizes were in use - 12, 13, 14, 15, 16, 17, 18, 20, 22, 24 - so two icons in one row could differ by a point and
 * read as a mistake. Each size now snaps to the step its role calls for: an icon inside a button or a chip is 16, a
 * list-row icon 20, a main-card or header icon 24, an inline mark inside text 12.
 *
 * Two blind spots the review found, both closed here: a QUALIFIED call (`Foo.Icon(`) used to be skipped by a
 * twelve-characters-before test, and Image() was not looked at at all - the logo and the avatars carry sizes too.
 *
 * What is deliberately outside the grid, as component decisions rather than icon steps:
 *  - the app logo at 34dp and the first-run illustration at 64dp - a mark, not an icon;
 *  - the 44dp touch target of the R button and the 6dp dot beside a label - sizes that come from the touch minimum
 *    and from the drawing, not from the icon scale.
 * So an Image above 24dp is an illustration and is not checked; an Icon of any size is.
 */
class IconSizeGridTest {
    private val grid = setOf(12, 16, 20, 24)
    private val call = Regex("""(?<![\w])(?:[A-Za-z_][\w]*\.)?(Icon|Image)\(""")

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
                call.findAll(src).forEach { m ->
                    val kind = m.groupValues[1]
                    // IconButton( matches the Icon prefix; it is a button, not an icon.
                    if (src.substring(m.groups[1]!!.range.first + kind.length).startsWith("B")) return@forEach
                    callBody(src, m.range.first).let { body ->
                        size.findAll(body).forEach { s ->
                            val v = s.groupValues[1].toInt()
                            val checked = kind == "Icon" || v <= 24
                            if (checked && v !in grid) {
                                val line = src.take(m.range.first).count { it == '\n' } + 1
                                offenders += "${file.path}:$line: $kind size ${v}dp"
                            }
                        }
                    }
                }
            }
        }
        assertTrue("an icon is off the 4pt grid (12/16/20/24):\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
