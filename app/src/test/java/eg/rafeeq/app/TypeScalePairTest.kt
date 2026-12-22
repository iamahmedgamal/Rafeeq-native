package eg.rafeeq.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every explicit size carries its paired line height.
 *
 * The night's visual-polish defect: 120 `Text` calls set `fontSize = RafeeqType.caption` (12sp) and then a line
 * height borrowed from another step — 28sp, 24sp, 20sp — so a caption occupied as much vertical space as a
 * heading and the screen read loose everywhere at once. `RafeeqType.lineHeight` already knows the pairs; the
 * call sites did not use it.
 *
 * This is the guard that keeps the sweep swept. It is textual on purpose, like `FontSizeFloorTest`: it reads the
 * literal at the place it is written and needs no compiler, and the failure names the file, the line and the pair.
 */
class TypeScalePairTest {

    private val tokens = mapOf(
        "RafeeqType.caption" to 12.0,
        "RafeeqType.label" to 13.0,
        "RafeeqType.body" to 15.0,
        "RafeeqType.title" to 17.0,
        "RafeeqType.heading" to 20.0,
        "RafeeqType.display" to 28.0,
    )
    private val pairs = mapOf(12.0 to 18.0, 13.0 to 20.0, 15.0 to 24.0, 17.0 to 24.0, 20.0 to 28.0, 28.0 to 36.0)

    /** The height the scale pairs with a size: the six steps, then 1.5x for anything else (Arabic room). */
    private fun want(size: Double): Double = pairs[size] ?: size * 1.5

    private fun size(expr: String): Double? {
        val e = expr.trim()
        tokens[e]?.let { return it }
        Regex("""(\d+(?:\.\d+)?)\.sp""").matchEntire(e)?.let { return it.groupValues[1].toDoubleOrNull() }
        return null
    }

    private fun skipString(src: String, at: Int): Int {
        var i = at + 1
        while (i < src.length && src[i] != '"') {
            if (src[i] == '\\') i++
            i++
        }
        return i + 1
    }

    private fun depthAt(src: String, upto: Int): Int {
        var d = 0
        var i = 0
        while (i < upto) {
            val c = src[i]
            if (c == '(' || c == '[' || c == '{') d++
            else if (c == ')' || c == ']' || c == '}') d--
            else if (c == '"') { i = skipString(src, i); continue }
            i++
        }
        return d
    }

    /** Every `Text(` / `BasicText(` call, as its source text, with the line it starts on. */
    private fun calls(src: String): List<Pair<Int, String>> {
        val out = mutableListOf<Pair<Int, String>>()
        for (m in Regex("""\b(?:Text|BasicText)\s*\(""").findAll(src)) {
            var i = m.range.last
            var depth = 0
            while (i < src.length) {
                val c = src[i]
                if (c == '(') depth++
                else if (c == ')') {
                    depth--
                    if (depth == 0) break
                } else if (c == '"') {
                    i = skipString(src, i)
                    continue
                }
                i++
            }
            val line = src.substring(0, m.range.first).count { it == '\n' } + 1
            out += line to src.substring(m.range.first, minOf(i + 1, src.length))
        }
        return out
    }

    /** The value of a named argument at the call's own level (not one nested in another call). */
    private fun arg(call: String, name: String): String? {
        for (m in Regex("""\b$name\s*=\s*""").findAll(call)) {
            if (depthAt(call, m.range.first) != 1) continue
            var i = m.range.last + 1
            val start = i
            var d = 0
            while (i < call.length) {
                val c = call[i]
                if (c == '(' || c == '[' || c == '{') d++
                else if (c == ')' || c == ']' || c == '}') {
                    if (d == 0) break else d--
                } else if (c == ',') {
                    if (d == 0) break
                } else if (c == '"') {
                    i = skipString(call, i)
                    continue
                }
                i++
            }
            return call.substring(start, i).trim()
        }
        return null
    }

    private fun lineHeight(expr: String): Double? {
        val e = expr.trim()
        val wrapped = Regex("""RafeeqType\.lineHeight\(\s*(.+?)\s*\)""").matchEntire(e)
        if (wrapped != null) return size(wrapped.groupValues[1])?.let { want(it) }
        return size(e)
    }

    @Test
    fun everyExplicitSizeCarriesItsPairedLineHeight() {
        val roots = listOf(File("src/main/java"), File("app/src/main/java")).filter { it.isDirectory }
        assertTrue("no source root found; the test would pass without reading anything", roots.isNotEmpty())
        val offenders = mutableListOf<String>()
        var checked = 0
        roots.forEach { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
                val src = f.readText()
                calls(src).forEach { (line, call) ->
                    val fontSize = arg(call, "fontSize") ?: return@forEach
                    val lineHeightArg = arg(call, "lineHeight") ?: return@forEach
                    val fs = size(fontSize) ?: return@forEach
                    val lh = lineHeight(lineHeightArg) ?: return@forEach
                    checked++
                    if (Math.abs(lh - want(fs)) > 0.01) {
                        offenders += "${f.path}:$line  ${fontSize.trim()} with lineHeight = ${lineHeightArg.trim()}" +
                            "  (the scale pairs ${fs}sp with ${want(fs)}sp)"
                    }
                }
            }
        }
        assertTrue("no sized text call was read; the scan is broken, not the code", checked > 300)
        assertTrue(
            "explicit fontSize and lineHeight disagree in ${offenders.size} place(s); use RafeeqType.lineHeight(fontSize):\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    /** The scale's own arithmetic, so a new step cannot be added with a height that does not belong to it. */
    @Test
    fun theScalePairsOneLineHeightPerSize() {
        listOf(
            eg.rafeeq.app.ui.theme.RafeeqType.caption to 18.0,
            eg.rafeeq.app.ui.theme.RafeeqType.label to 20.0,
            eg.rafeeq.app.ui.theme.RafeeqType.body to 24.0,
            eg.rafeeq.app.ui.theme.RafeeqType.title to 24.0,
            eg.rafeeq.app.ui.theme.RafeeqType.heading to 28.0,
            eg.rafeeq.app.ui.theme.RafeeqType.display to 36.0,
        ).forEach { (size, expected) ->
            val got = eg.rafeeq.app.ui.theme.RafeeqType.lineHeight(size).value.toDouble()
            assertTrue("RafeeqType.lineHeight(${size.value}sp) = ${got}sp, expected ${expected}sp", Math.abs(got - expected) < 0.01)
        }
    }
}
