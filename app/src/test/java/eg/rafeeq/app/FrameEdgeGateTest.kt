package eg.rafeeq.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 320dp frame-edge rule gate.
 *
 * WHAT IT CHECKS: that no screen lays out a control strip - chips, tabs, buttons - in a horizontally scrolling
 * row without an explicit written allowance. That pattern is what cut words in half at 320dp: the row runs off the
 * frame, the last item is sliced mid-glyph, and nothing tells the person there is more to the left.
 *
 * WHAT IT DOES NOT DO: it does not prove text is not cut. A fixed row that simply runs out of width cuts the same
 * way, and only looking at a 320dp render catches that. A pass here is not a pass on the render; the render is the
 * human check and this is only the pattern check.
 *
 * An allowance is the comment `// edge-gate: allow <reason>` on the line above the row or on the row's own line.
 */
class FrameEdgeGateTest {

    private val roots = listOf("src/main/java", "app/src/main/java")

    private fun sourceFiles(): List<File> {
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    @Test
    fun noControlStripScrollsOffTheFrameWithoutAnAllowance() {
        val offenders = StringBuilder()
        for (file in sourceFiles()) {
            val lines = file.readLines()
            lines.forEachIndexed { i, line ->
                if (!line.contains("horizontalScroll(")) return@forEachIndexed
                val allowed = line.contains("edge-gate: allow") ||
                    (i > 0 && lines[i - 1].contains("edge-gate: allow"))
                if (!allowed) offenders.append("${file.path}:${i + 1}  ${line.trim()}\n")
            }
        }
        assertTrue(
            "320dp frame-edge gate: a horizontally scrolling row can run off the frame and cut a word in half.\n" +
                "Wrap the strip in a FlowRow, or allow it with a written reason:\n" +
                "  // edge-gate: allow <reason>\n" +
                "This gate does NOT prove text is not cut - a fixed row that runs out of width cuts the same way.\n" +
                "The 320dp render is still the only check for that.\n" +
                offenders,
            offenders.isEmpty()
        )
    }
}
