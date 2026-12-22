package eg.rafeeq.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The guard on the USE of the field shape, not on the value (main, 22 Dec).
 *
 * FieldShapeTest proves what the theme resolves to. It cannot see a screen that passes its own shape and quietly
 * leaves the hierarchy: four fields did exactly that, two carrying the card radius and two the ticket radius, while
 * the rule says a field is a control inside a card and therefore takes the control radius.
 *
 * So this walks every OutlinedTextField and RfField call in the app sources and fails if the call passes a shape that
 * is not RafeeqRadius.control. A call that passes no shape is fine - it takes the theme's slot, which FieldShapeTest
 * pins to the same token.
 */
class FieldShapeUseTest {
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

    @Test fun everyFieldTakesTheControlRadius() {
        val roots = listOf(File("src/main/java"), File("app/src/main/java")).filter { it.isDirectory }
        assertTrue("Kotlin source root not found", roots.isNotEmpty())
        val offenders = mutableListOf<String>()
        roots.forEach { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
                val src = file.readText()
                var at = 0
                while (true) {
                    val a = src.indexOf("OutlinedTextField(", at)
                    val b = src.indexOf("RfField(", at)
                    val next = listOf(a, b).filter { it >= 0 }.minOrNull() ?: break
                    val isRfField = next == b && b >= 0
                    val body = callBody(src, next)
                    val shapeLine = body.lines().firstOrNull { it.contains("shape =") }
                    if (shapeLine != null && !shapeLine.contains("RafeeqRadius.control")) {
                        val line = src.take(next).count { it == '\n' } + 1
                        offenders += "${file.path}:$line: ${if (isRfField) "RfField" else "OutlinedTextField"} -> ${shapeLine.trim()}"
                    }
                    at = next + 1
                }
            }
        }
        assertTrue(
            "a field passes a shape outside the control radius:\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }
}
