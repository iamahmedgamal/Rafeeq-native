package eg.rafeeq.app.worship

/**
 * Arabic-Indic digits for numbers that sit inside Arabic copy. A lone Western digit in an Arabic sentence is the
 * inconsistency main ruled out of the reader, the dhikr card and the tasbih, so one helper owns the conversion and
 * every screen that prints a number next to Arabic words goes through it.
 */
object ArabicNumerals {
    fun of(n: Int): String = eg.rafeeq.app.core.ArabicDigits.of(n)

    fun of(text: String): String = eg.rafeeq.app.core.ArabicDigits.of(text)
}
