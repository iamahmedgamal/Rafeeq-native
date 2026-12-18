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
    fun of(text: String): String = latinDigits(text)

    /**
     * The one exception to the Western rule: an ayah-end marker inside the Quran
     * text itself (﴿١﴾) keeps Arabic-Indic digits, as printed in the Mushaf.
     * Chrome around the text — «آية 152», page numbers, citations — stays Western
     * through [of]; only the marker embedded in the text run uses this.
     */
    fun ayahMarker(n: Int): String = buildString {
        for (c in n.toString()) append(if (c in '0'..'9') '\u0660' + (c - '0') else c)
    }

    /**
     * Display conversion for data text (service notes, product names, office
     * addresses): Arabic-Indic and Persian digits become Western, and the
     * Arabic decimal separator, thousands separator and percent sign that
     * travel with them become . , and %. Applied at load/display time only;
     * generated data files keep their source digits.
     */
    fun latinDigits(text: String): String = buildString(text.length) {
        for (c in text) append(
            when (c) {
                in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                '\u066B' -> '.'
                '\u066C' -> ','
                '\u066A' -> '%'
                else -> c
            }
        )
    }
}
