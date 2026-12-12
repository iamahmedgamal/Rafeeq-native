package eg.rafeeq.app.core

/**
 * Western digits (0-9) for every number in the UI — Ahmed's rule: no Arabic-Indic digits anywhere except the
 * Quran text inside the Mushaf itself (which is page imagery / uthmani text, never routed through here).
 * Callers keep going through this one helper so the rule cannot stop at one tab; it also normalises any
 * Arabic-Indic digit arriving in data back to Western before display.
 */
object ArabicDigits {
    fun of(n: Int): String = n.toString()
    fun of(n: Long): String = n.toString()

    /** Normalises Arabic-Indic digits in [text] to Western; everything else is left alone. */
    fun of(text: String): String = buildString(text.length) {
        for (c in text) append(if (c in '\u0660'..'\u0669') '0' + (c - '\u0660') else c)
    }
}
