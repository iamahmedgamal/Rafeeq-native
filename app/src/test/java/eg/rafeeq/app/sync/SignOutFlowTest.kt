package eg.rafeeq.app.sync

import eg.rafeeq.app.core.SessionWipe
import eg.rafeeq.app.core.SignOutWipe
import eg.rafeeq.app.storage.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The two behaviours the sign-out review (ChatGPT packet 41) found untested, pinned on the flow rather than on the
 * pieces that were already covered:
 *
 *  - N01: the warning stands between the tap and the wipe, and going ahead wipes the session.
 *  - N03: a close that reported failure neither wipes nor ends the flow - it says so and keeps the local copy.
 *
 * The gate's truth table and [SignOutWipe]'s rule already have their own tests (SyncSafetyTest, SignOutWipeTest). What
 * is new here is the order: the pass asks the gate before anything is deleted, and the one place that deletes is the
 * branch that only runs when the close succeeded.
 */
class SignOutFlowTest {

    private class MemoryStore(initial: Map<String, String> = emptyMap()) : KeyValueStore {
        private val values = LinkedHashMap(initial)
        override fun get(key: String): String? = values[key]
        override fun set(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
        override fun keys(): Set<String> = values.keys.toSet()
    }

    private fun laneSource(): String {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return File(root, "eg/rafeeq/app/lanes/ProfileLane.kt").readText()
    }

    // ── N01 ─────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun n01TheWarningStandsBetweenTheTapAndTheWipe() {
        val lane = laneSource()
        val asksTheGate = lane.indexOf("SignOutGate.answer(report)")
        val warnBranch = lane.indexOf("if (answer == eg.rafeeq.app.sync.SignOutGate.Answer.WARN) {")
        val finishDeclared = lane.indexOf("val finishSignOut: suspend () -> Unit = {")
        assertTrue("the first tap must ask the gate", asksTheGate > 0)
        assertTrue("the answer is read before anything else happens", warnBranch > asksTheGate)
        assertTrue("the wipe lives in finishSignOut, declared once", finishDeclared > 0)

        // The warn branch ends the tap: it says what will be lost and returns, so the wipe below is not reached.
        val warnBlock = lane.substring(warnBranch, lane.indexOf("finishSignOut()", warnBranch))
        assertTrue("the warning must be recorded", warnBlock.contains("signOutWarn = true"))
        assertTrue("the tap must stop at the warning, not fall through", warnBlock.contains("return@launch"))
        assertFalse("the warning branch must not call the wipe", warnBlock.contains("SessionWipe"))

        // The only way past it is the person's own second button.
        val anyway = lane.substringAfter("override fun signOutAnyway()")
        assertTrue("«اخرج برضه» is the deliberate second tap", anyway.substringBefore("}").contains("finishSignOut()"))
    }

    @Test
    fun n01SigningOutWipesTheSessionAndKeepsTheVaultAndTheDevicesOwnFlags() {
        val store = MemoryStore(
            mapOf(
                "rfq_expenses_v1" to "[]",
                "rfq_goals_v1" to "[]",
                "rfq_ai_chats_v1" to "[]",
                "rfq_vault_doc_1" to "sealed-with-the-pin",
                "theme" to "dark",
                "rfq_perms_done" to "1",
            )
        )
        val removed = SessionWipe.signOut(store)
        assertEquals("the three session keys go", 3, removed)
        assertNull(store.get("rfq_expenses_v1"))
        assertNull(store.get("rfq_goals_v1"))
        assertNull(store.get("rfq_ai_chats_v1"))
        assertEquals("a sealed document is unrecoverable without its PIN, so sign-out keeps it", "sealed-with-the-pin", store.get("rfq_vault_doc_1"))
        assertEquals("the next person keeps the display choice", "dark", store.get("theme"))
        assertEquals("and is not walked through onboarding again", "1", store.get("rfq_perms_done"))
    }

    // ── N03 ─────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun n03AFailedCloseKeepsTheCopyAndTheFlowSaysSo() {
        assertFalse("a close that failed must keep the local copy", SignOutWipe.wipesAfterClose(closed = false, uidAfter = null))
        assertFalse("a close that left an identity behind must keep it too", SignOutWipe.wipesAfterClose(closed = true, uidAfter = "uid-1"))

        val lane = laneSource()
        assertEquals(
            "there is exactly one place that deletes anything",
            1,
            Regex("SessionWipe\\.signOut\\(").findAll(lane).count(),
        )
        val guarded = lane.substringAfter("if (eg.rafeeq.app.core.SignOutWipe.wipesAfterClose(closed, au?.uid)) {")
        val thenBlock = guarded.substringBefore("} else {")
        val elseBlock = guarded.substringAfter("} else {").substringBefore("}")
        assertTrue("the wipe is inside the branch that only runs after a successful close", thenBlock.contains("SessionWipe.signOut("))
        assertFalse("a failed close must not delete anything", elseBlock.contains("SessionWipe"))
        assertTrue("and the flow continues with a message instead of ending silently", elseBlock.contains("الجلسة ما اتقفلتش"))
    }
}
