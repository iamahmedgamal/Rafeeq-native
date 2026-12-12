package eg.rafeeq.app.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * WHAT IT CHECKS: every field in the vault screen that takes the person's secret code hides what is typed.
 *
 * Why a source gate: the defect was an absent modifier, not a wrong value - the code was typed as plain text on a
 * screen other people can see, and a screenshot of it is a screenshot of the code. A unit test cannot render Compose
 * here (Paparazzi cannot start on this module), so the pattern is checked where it is written, the same way
 * FrameEdgeGateTest checks the frame-edge rule. The visual proof is a screenshot of the running app, taken with the
 * permission flow: this test is the pattern check, not the render.
 *
 * WHAT IT DOES NOT DO: it does not prove the masked field is unreadable everywhere (an accessibility service or a
 * screen recorder is outside this), and it does not cover a field added in another file.
 */
class VaultPinMaskingTest {

    private val roots = listOf("src/main/java", "app/src/main/java")

    private fun vaultScreen(): File {
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return File(root, "eg/rafeeq/app/vault/ui/VaultScreen.kt")
    }

    @Test
    fun everySecretCodeFieldMasksWhatIsTyped() {
        val lines = vaultScreen().readLines()
        val secretFields = lines.indices.filter { i ->
            val line = lines[i].trim()
            line == "value = pin," || line == "value = backupPin,"
        }
        assertTrue("no secret-code field found - did the screen move?", secretFields.isNotEmpty())

        val unmasked = mutableListOf<String>()
        for (i in secretFields) {
            // The modifiers that follow the value line in the same call. Ten lines is the whole field in every
            // shape this screen uses; a field that grows past that would fail here and be looked at by hand.
            val window = lines.subList(i, minOf(i + 10, lines.size)).joinToString("\n")
            if (!window.contains("PasswordVisualTransformation()")) unmasked += "line ${i + 1}"
        }
        assertEquals("a secret code typed as plain text: " + unmasked.joinToString(", "), 0, unmasked.size)
    }

    @Test
    fun theBackupRestoreCodeIsCoveredToo() {
        val text = vaultScreen().readText()
        val backup = text.indexOf("value = backupPin,")
        assertTrue("the backup restore field is gone", backup > 0)
        val window = text.substring(backup, minOf(backup + 400, text.length))
        assertTrue("the backup restore code must be masked as well", window.contains("PasswordVisualTransformation()"))
    }
}
