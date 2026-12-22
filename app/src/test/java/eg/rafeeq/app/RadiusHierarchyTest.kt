package eg.rafeeq.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every corner comes from the radius hierarchy, never from a raw number (main, 22 Dec).
 *
 * The tree had 215 numeric RoundedCornerShape sites - 12dp 70 times in 36 files, 16dp 36, 8dp 20, 10dp 11, and a tail of
 * 24/20/6/4/3 - so two surfaces at the same level could differ by a point and read as a mistake, the same disease the
 * icon grid had. They are all on [eg.rafeeq.app.ui.theme.RafeeqRadius] now, by one written table, and this keeps the
 * next raw number out.
 *
 * What is deliberately allowed, as a drawn shape rather than a corner:
 *  - `RoundedCornerShape(50)` and `RoundedCornerShape(999.dp)` - a circle and a pill. A pill has no corner to round;
 *    its radius is half its height, and no step of the hierarchy can express that.
 *  - a percentage radius (`RoundedCornerShape(28)`) on a mark whose size varies - the logo mask. It scales with the
 *    image, so it is a drawing instruction, not a corner step.
 *  - `RoundedCornerShape(RafeeqRadius.x)` - the only form a corner should take.
 * The hierarchy itself is asserted here too, so deleting a step fails in the same run instead of leaving a token that
 * resolves to nothing.
 */
class RadiusHierarchyTest {
    private val hierarchy = mapOf(
        "small" to 8, "control" to 13, "row" to 16, "card" to 18, "sheet" to 24,
    )
    private val call = Regex("""RoundedCornerShape\(""")

    /** The argument text of the call that starts at [start], parens balanced. */
    private fun body(src: String, start: Int): String {
        val open = src.indexOf('(', start)
        if (open < 0) return ""
        var depth = 0
        var i = open
        while (i < src.length) {
            when (src[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return src.substring(open + 1, i)
                }
            }
            i++
        }
        return src.substring(open + 1)
    }

    @Test fun everyCornerComesFromTheHierarchy() {
        val roots = listOf(File("src/main/java"), File("app/src/main/java")).filter { it.isDirectory }
        assertTrue("Kotlin source root not found", roots.isNotEmpty())
        val rawDp = Regex("""(\d+)\.dp""")
        val bareNumber = Regex("""^\s*(\d+)\s*$""")
        val offenders = mutableListOf<String>()

        roots.forEach { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
                val src = file.readText()
                call.findAll(src).forEach { m ->
                    val arg = body(src, m.range.first)
                    val line = src.substring(0, m.range.first).count { it == '\n' } + 1
                    // A circle or a pill: allowed, and the only numbers allowed.
                    if (arg.trim() == "50") return@forEach
                    if (rawDp.findAll(arg).all { it.groupValues[1] == "999" } && rawDp.containsMatchIn(arg)) return@forEach
                    rawDp.findAll(arg).forEach { d ->
                        if (d.groupValues[1] != "999") {
                            offenders += "${file.path}:$line -> ${d.value}"
                        }
                    }
                    // A percentage radius scales with the element it masks - the app logo is 28% of a 34dp
                    // image - so it is a drawn mark, not a corner step. Every other bare number is a corner.
                    bareNumber.find(arg)?.let {
                        if (it.groupValues[1].toInt() !in 1..100) offenders += "${file.path}:$line -> ${it.value.trim()}"
                    }
                }
            }
        }

        assertTrue(
            "raw corner radii outside the hierarchy (use RafeeqRadius.small/control/row/card/sheet):\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    /**
     * The bar radius is bound to a bar, not to a number: every site that uses it must carry a height of 8dp or less
     * on the same line. That is the context a source scan can actually check - the general rule «a radius of half
     * the height on something that is not a pill» needs the laid-out size, which a source scan cannot see.
     */
    @Test fun theBarRadiusOnlySitsOnABar() {
        val roots = listOf(File("src/main/java"), File("app/src/main/java")).filter { it.isDirectory }
        val height = Regex("""height\((\d+)\.dp\)""")
        val offenders = mutableListOf<String>()
        roots.forEach { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
                file.readLines().forEachIndexed { i, line ->
                    if (!line.contains("RafeeqRadius.bar")) return@forEachIndexed
                    val h = height.find(line)?.groupValues?.get(1)?.toInt()
                    if (h == null || h > 8) offenders += "${file.path}:${i + 1} -> ${line.trim().take(120)}"
                }
            }
        }
        assertTrue(
            "RafeeqRadius.bar on something that is not a bar of 8dp or less: " + offenders.joinToString(" | "),
            offenders.isEmpty(),
        )
    }

    @Test fun theHierarchyStillHasItsFiveSteps() {
        val roots = listOf(File("src/main/java"), File("app/src/main/java")).filter { it.isDirectory }
        val scales = roots.flatMap { root ->
            root.walkTopDown().filter { it.isFile && it.name == "Scales.kt" }.toList()
        }
        assertTrue("Scales.kt not found", scales.isNotEmpty())
        val src = scales.first().readText()
        hierarchy.forEach { (name, dp) ->
            assertTrue(
                "RafeeqRadius.$name must be ${dp}dp",
                Regex("""val\s+$name\s*=\s*$dp\.dp""").containsMatchIn(src),
            )
        }
        // The bar's own radius: half of a 6dp bar, so its ends are rounded ends and not a capsule. It is not a
        // step of the corner scale, and it is the only radius outside it that has a name.
        assertTrue(
            "RafeeqRadius.bar must be 3dp",
            Regex("""val\s+bar\s*=\s*3\.dp""").containsMatchIn(src),
        )
    }
}
