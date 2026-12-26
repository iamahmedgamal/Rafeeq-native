package eg.rafeeq.app.vault

/**
 * The security answer that becomes the vault's second key (Ahmed, 24 Dec): the person picks a question, writes
 * an answer, and the recovery key is derived from that answer — not from the account id.
 *
 * The normaliser is the whole point of this file. A person writes «القاهره», «القاهرة » or «القَاهِرَة» and means
 * one thing; if the derivation saw three different strings, a single hamza or a stray space would lock them out of
 * their own papers. So before anything is derived, the answer is put in one shape:
 *
 * - trimmed, and inner whitespace collapsed to single spaces;
 * - tashkeel and Quranic marks removed;
 * - Arabic letter variants unified: أ إ آ ٱ → ا · ى → ي · ة → ه · ؤ → و · ئ → ي;
 * - Arabic-Indic digits (٠-٩ and ۰-۹) turned into ASCII digits;
 * - Latin letters lower-cased;
 * - punctuation and symbols dropped, so «القاهرة!» and «القاهرة» are the same answer.
 *
 * The answer itself is never stored, and neither is a hash of it: the GCM tag on the recovery wrap is the only
 * check there is, and it cannot be reversed into the answer.
 */
object VaultAnswer {

    /** Short enough to type, long enough that guessing it is not the cheapest way into someone's papers. */
    const val MIN_CHARS = 4

    /**
     * The questions, in Egyptian Arabic as people speak it — not translated, not formal. The list is short on
     * purpose: a long list invites a question nobody remembers choosing.
     */
    val QUESTIONS: List<String> = listOf(
        "اسم أول مدرسة دخلتها؟",
        "اسم الشارع اللي اتربيت فيه؟",
        "اسم أقرب صاحب ليك في الطفولة؟",
        "اسم أول وظيفة اشتغلت فيها؟",
        "اسم البلد اللي نفسك تسافرها؟",
        "اسم أول عربية كانت في البيت؟",
        "اسم مدرّس فاكره لحد دلوقتي؟",
        "اسم الحاجة اللي كنت بتحبها في الصغر؟",
    )

    /** True when the answer is long enough to be a key after normalisation, not before it. */
    fun usable(answer: String): Boolean = normalize(answer).replace(" ", "").length >= MIN_CHARS

    /** The one shape every answer is put in before it is derived or compared. */
    fun normalize(answer: String): String {
        val stripped = StringBuilder(answer.length)
        for (ch in answer) {
            // Tashkeel (064B-0652), the superscript alef (0670) and the Quranic annotation marks (06D6-06ED).
            if (ch in '\u064B'..'\u0652' || ch == '\u0670' || ch in '\u06D6'..'\u06ED') continue
            if (ch == '\u0640') continue // tatweel: a stretched letter is the same letter
            val mapped = when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى' -> 'ي'
                'ة' -> 'ه'
                'ؤ' -> 'و'
                'ئ' -> 'ي'
                in '٠'..'٩' -> '0' + (ch - '٠')
                in '۰'..'۹' -> '0' + (ch - '۰')
                else -> ch
            }
            if (mapped.isLetterOrDigit()) stripped.append(mapped) else stripped.append(' ')
        }
        // Lower-case the Latin half only: Arabic has no case, and lowercasing it is a no-op either way.
        return stripped.toString().lowercase().trim().replace(Regex("\\s+"), " ")
    }
}
