package eg.rafeeq.app.core

/**
 * Arabic-Indic digits for any number that sits inside Arabic copy.
 *
 * Rafeeq prints numbers in Arabic-Indic digits; a Latin digit in an Arabic sentence is a defect the owner has ruled
 * out more than once. The conversion lives here, in core, because it is a formatting rule for the whole app and not a
 * property of one lane - the worship package had its own copy, which is exactly how the rule stopped at one tab.
 *
 * Anything that builds a sentence with a number in it goes through this: counts, page numbers, ranges, prices.
 */
object ArabicDigits {
    fun of(n: Int): String = of(n.toString())
    fun of(n: Long): String = of(n.toString())

    /** Converts every ASCII digit in [text] and leaves everything else, including separators, alone. */
    fun of(text: String): String = buildString(text.length) {
        for (c in text) append(if (c in '0'..'9') '\u0660' + (c - '0') else c)
    }
}
