package eg.rafeeq.app.worship

/**
 * Western digits for numbers in UI copy (Ahmed's rule; Arabic-Indic only inside Mushaf Quran text).
 * Delegates to the one core helper so every screen formats numbers the same way.
 */
object ArabicNumerals {
    fun of(n: Int): String = eg.rafeeq.app.core.ArabicDigits.of(n)

    fun of(text: String): String = eg.rafeeq.app.core.ArabicDigits.of(text)
}
