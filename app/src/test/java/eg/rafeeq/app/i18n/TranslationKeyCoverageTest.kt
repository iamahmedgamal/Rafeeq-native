package eg.rafeeq.app.i18n

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every string the app asks to be translated has an English entry, and the test finds the missing ones by name.
 *
 * This exists because of how the dictionaries work: the Arabic string IS the key (`"النص العربي" to "English"`), so a
 * new `tr("…")` with no entry does not fail to compile, does not fail any other test, and does not even look wrong in
 * Arabic mode — it shows Arabic. The failure only appears to an English reader, on that one screen, and by then it has
 * shipped. Seven of them were sitting in the offices directory when this test was written, all from one afternoon's
 * work: «تصنيف», «محافظة», «الخدمات والرسوم», and four fee lines.
 *
 * The scan is deliberately source-level rather than reflective. A dictionary object cannot tell you which strings the
 * app actually asks for; only the call sites can.
 *
 * Scope, stated so nobody reads more into a pass than it says: this checks that a key EXISTS. It does not check that
 * the English is good, and it does not check the other direction (a dictionary key nothing uses), because the app
 * carries thousands of entries whose lookups are built from data rather than written as literals, and a test that
 * called all of them dead would be wrong more often than right.
 */
class TranslationKeyCoverageTest {

    private val root: File = listOf("src/main/java", "app/src/main/java")
        .map { File(it) }
        .firstOrNull { it.isDirectory }
        ?: throw AssertionError(
            "could not find the source tree from ${File(".").absolutePath}; " +
                "looked for src/main/java and app/src/main/java"
        )

    /** Keys the dictionaries define: the Arabic side of every `"…" to "…"` pair in the i18n package. */
    private fun dictionaryKeys(): Set<String> {
        val i18n = File(root, "eg/rafeeq/app/i18n")
        assertTrue("the i18n package is not at ${i18n.absolutePath}", i18n.isDirectory)
        val pair = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"\\s+to\\s+\"")
        return i18n.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .flatMap { file -> pair.findAll(file.readText()).map { it.groupValues[1] } }
            .toSet()
    }

    /** Every literal passed as the first argument of `tr(`, outside comments. */
    private fun literalsAskedFor(): Map<String, String> {
        val call = Regex("\\btr\\(\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        val found = mutableMapOf<String, String>()
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            file.readLines().forEachIndexed { index, line ->
                val trimmed = line.trimStart()
                // A comment that mentions tr("…") is documentation, not a call: the dictionary itself carries one.
                if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) return@forEachIndexed
                call.find(line)?.let { match ->
                    found.putIfAbsent(match.groupValues[1], "${file.name}:${index + 1}")
                }
            }
        }
        return found
    }

    /**
     * A dictionary is a `mapOf`, and a repeated key silently keeps the last value. Nothing warns: the file compiles,
     * both lines are readable, and the loser disappears at runtime.
     *
     * That is how a strings commit made the same Arabic sentence twice with two different English values and shipped
     * the wrong one - the entry we meant to delete was the one that survived. It also flattened «تخطّي» to a single
     * entry whose English had been «Skip for now» in one place and «Skip» in the other, and left «مكتب» defined as
     * both «office» and «Office» so a mid-sentence badge could pick up a capital.
     *
     * DictData is excluded and named rather than silently skipped: it holds two maps in one file (Arabic labels and
     * English labels, both keyed by an id), so the same id appearing twice there is the structure, not a collision.
     */
    @Test
    fun noDictionaryDefinesTheSameKeyTwice() {
        val pair = Regex("^\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s+to\\s+\"")
        val offenders = mutableListOf<String>()
        File(root, "eg/rafeeq/app/i18n").walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "DictData.kt" }
            .forEach { file ->
                val seen = mutableMapOf<String, Int>()
                file.readLines().forEachIndexed { index, line ->
                    val key = pair.find(line)?.groupValues?.get(1) ?: return@forEachIndexed
                    val first = seen.putIfAbsent(key, index + 1)
                    if (first != null) offenders += "  «$key» at ${file.name}:$first and again at line ${index + 1}"
                }
            }
        assertTrue(
            "these keys are defined twice in one dictionary, so the second value silently wins:\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    /**
     * The one dictionary where a key can exist in Arabic and be missing from English.
     *
     * Every chrome dictionary is a single `mapOf("عربي" to "English")`, so a key and its translation are the same
     * line and the state cannot exist. DictData is the exception: it carries two maps, `ar` and `en`, keyed by the
     * same ids, so an id added to one and not the other is silent - the app shows Arabic to an English reader, which
     * is the one outcome the English requirement calls zero.
     *
     * Both directions are asserted. An id only in `en` is a translation of nothing, and that is a mistake too.
     */
    @Test
    fun dictDataHasTheSameIdsInBothLanguages() {
        val source = File(root, "eg/rafeeq/app/i18n/DictData.kt").readText()
        fun ids(mapName: String): Set<String> {
            val start = source.indexOf("val $mapName: Map<String, String> = mapOf(")
            assertTrue("DictData has no \"$mapName\" map", start >= 0)
            val end = source.indexOf("\n    )", start)
            assertTrue("could not find the end of the \"$mapName\" map", end > start)
            return Regex("\"([^\"]+)\" to \"").findAll(source.substring(start, end))
                .map { it.groupValues[1] }.toSet()
        }
        val ar = ids("ar")
        val en = ids("en")
        assertTrue("these ids are in the Arabic map with no English label: ${(ar - en).sorted()}", ar - en == emptySet<String>())
        assertTrue("these ids are in the English map with no Arabic label: ${(en - ar).sorted()}", en - ar == emptySet<String>())
    }

    @Test
    fun everyStringTheAppAsksToTranslateHasAnEnglishEntry() {
        val keys = dictionaryKeys()
        val missing = literalsAskedFor().filterKeys { it !in keys }
        assertTrue(
            "these strings are passed to tr() with no entry in any dictionary, so English readers see Arabic. " +
                "Add each one to the dictionary of the chrome object it is called on:\n" +
                missing.entries.joinToString("\n") { "  «${it.key}»  first used at ${it.value}" },
            missing.isEmpty(),
        )
    }
}
