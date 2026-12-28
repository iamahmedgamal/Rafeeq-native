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

    /** The push trigger of a workflow, up to the next top-level key. */
    private fun pushBlock(yaml: String): String {
        val start = yaml.indexOf("  push:")
        if (start < 0) return ""
        val rest = yaml.substring(start + "  push:".length)
        val end = rest.indexOf("\n  ", 1).let { if (it < 0) rest.length else it }
        return rest.substring(0, end)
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
