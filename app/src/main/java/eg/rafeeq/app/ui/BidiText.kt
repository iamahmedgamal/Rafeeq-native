package eg.rafeeq.app.ui

/**
 * Wraps text in an LTR isolate (U+202A ... U+202C).
 *
 * Arabic-first screens run in RTL, and the bidi algorithm reverses a pair of numbers around a separator: a
 * vaccine count of "0 / 18" renders as "18 / 0", a time of 18:05 as 05:18, a range 60 - 75 as 75 - 60. Wrap the
 * numbers, not the sentence, so the Arabic around them keeps its direction and the numbers keep theirs.
 */
fun ltr(text: String): String = "\u2066" + text + "\u2069"
