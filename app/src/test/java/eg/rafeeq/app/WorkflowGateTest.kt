package eg.rafeeq.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A branch nobody gates is a branch nobody checks, and the repository had one (main, 28 Dec 2026).
 *
 * The Fajr ladder was pushed three times to `feat/dawn-ladder` and no run started, because `compile-check` listed the
 * prefixes it knew - fix, build-check, screens and ci, each with a trailing wildcard - and feat was not among
 * them. Nothing
 * failed; the branch simply had no verdict, which is the worst shape a gap can take.
 *
 * The fix was to stop listing prefixes: a compile costs a minute, so the gate runs on every branch and the question
 * "is this branch gated?" no longer exists. This test keeps it that way, because a whitelist that comes back would
 * come back silently.
 */
class WorkflowGateTest {

    private fun workflow(name: String): String {
        val roots = listOf(".github/workflows", "../.github/workflows")
        val file = roots.map { File(it, name) }.firstOrNull { it.isFile }
            ?: error("no workflow root found from ${File("").absolutePath}")
        return file.readText()
    }

    /**
     * The push trigger of a workflow, up to the next key at the same depth.
     *
     * The first version of this cut at the first line with two leading spaces, which is every comment and every
     * nested key as well - so it returned an empty block and the test failed on a workflow that was correct
     * (build-check #1318). The block is now taken line by line: it starts after `  push:` and ends at the first
     * line that is neither blank nor indented past it.
     */
    private fun pushBlock(yaml: String): String {
        val lines = yaml.lines()
        val start = lines.indexOfFirst { it.trimEnd() == "  push:" }
        if (start < 0) return ""
        val block = StringBuilder()
        for (i in start + 1 until lines.size) {
            val line = lines[i]
            if (line.isBlank()) continue
            val indent = line.takeWhile { it == ' ' }.length
            if (indent <= 2) break
            block.append(line).append('\n')
        }
        return block.toString()
    }

    @Test fun theCompileGateRunsOnEveryBranch() {
        val push = pushBlock(workflow("compile-check.yml"))
        assertTrue("compile-check must keep a push trigger", push.isNotEmpty())
        assertTrue(
            "compile-check must not filter branches: a prefix whitelist is how feat shipped with no verdict",
            push.contains("\"**\"") || push.contains("'**'"),
        )
        assertTrue(
            "and it must not narrow with paths or ignore lists either, which is the same gap in another shape",
            !push.contains("paths:") && !push.contains("branches-ignore:"),
        )
    }

    /** The expensive gate stays deliberate: it builds, so it runs where a build is wanted. */
    @Test fun theBuildGateStillNamesItsBranches() {
        val push = pushBlock(workflow("build-check.yml"))
        assertTrue("build-check keeps its own trigger", push.isNotEmpty())
        assertTrue("main is built", push.contains("main"))
        assertTrue("and the review branches are built", push.contains("build-check/**"))
    }
}
