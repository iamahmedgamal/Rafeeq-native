package eg.rafeeq.app.ui.theme

// Generated from index.css by gen_theme.mjs, then hand-tuned where the design review measured a value (19 Dec): the
// light side of «classic» and the secondary text tone carry the review's own numbers, recorded beside them below.
import androidx.compose.ui.graphics.Color

data class RafeeqPalette(val brand: Color, val brandLight: Color, val nile: Color, val paper: Color, val line: Color, val mint: Color, val mintWash: Color, val ink: Color, val night: Color, val night2: Color, val nightLine: Color, val brass: Color,
    /** Light-surface text tokens; [forDark] swaps in the dark ones. */
    val danger: Color = Color(0xFFB91C1C), val dangerSoft: Color = Color(0xFFDC2626),
    /**
     * The fill under white text on a destructive button. It is the one danger colour that does not flip with the
     * theme: [danger] and [dangerSoft] are ink (red-300 on the night so the text reads), and using either of them as
     * a background put white on #FCA5A5 — 1.90:1, a light pink button with white type, worse than the literal it
     * replaced. Red-600 keeps white at 4.83:1 on light and dark alike, so a filled delete confirm looks the same in
     * every theme and the contrast test has one number to hold.
     */
    val dangerFill: Color = Color(0xFFDC2626), val warning: Color = Color(0xFFB45309),
    /**
     * The offline/amber and muted-surface roles the screens had written by hand (22 Dec migration): a warning wash,
     * the ink on it, the fill under white type, the "you are offline" ink, a deeper brand, a hairline that is not a
     * divider, a muted surface and a muted ink. Each has a dark value in [forDark], so no call site needs an
     * `if (dark)`. [dangerWash] and [dangerInk] are deliberately not new names: they are [failureWash] and
     * [failureDeep] under the name the migration table uses, and a second name for one value is how a palette rots.
     */
    val warningSurface: Color = Color(0xFFFEF3C7), val warningInk: Color = Color(0xFF78350F),
    val warningFill: Color = Color(0xFFB45309), val offlineInk: Color = Color(0xFF064E3B),
    val brandDeep: Color = Color(0xFF0F766E), val hairlineSoft: Color = Color(0xFFDFE9E6),
    val surfaceMuted: Color = Color(0xFFEFF4F2), val inkMuted: Color = Color(0xFF2E434A),
    /**
     * Dark-correct neutrals (Instinct items 4–5). Every one of these has a
     * light value and a [forDark] value, so a role built on them reads on
     * both themes without an `if (dark)` at the call site:
     *  - [muted] / [subtle]  secondary and tertiary text (brand greenish grey at the slate-600/500 light, slate-400/300 dark luminance tiers).
     *  - [card] / [onCard]   a card surface and the text on it (white/ink light, night2/paper dark).
     *  - [divider]           hairlines (line light, nightLine dark).
     *  - [goldDeep] / [goldWash]  the gold status tone (amber-700/amber-50 light, amber-300/deep-brown dark).
     *  - [accentText]        the brand as text (brand light, mint dark — brand alone is too dark on night).
     */
    val muted: Color = Color(0xFF40565B), val subtle: Color = Color(0xFF5E787D),
    val card: Color = Color.White, val onCard: Color = ink, val divider: Color = line,
    val goldDeep: Color = Color(0xFFB45309), val goldWash: Color = Color(0xFFFEF3C7),
    /** The rose scale for error surfaces (Ask Rafeeq's failed-answer bubble): wash / deep text / hairline. */
    val failureWash: Color = Color(0xFFFFF1F2), val failureDeep: Color = Color(0xFF881337), val failureLine: Color = Color(0xFFFECDD3),
    /** The emergency-call fill (Family's dial pill, legacy rose-600). One colour in every theme, like brass:
     * white text on it is 4.73:1 on light and dark alike, so [forDark] does not swap it. It is not the
     * failure role — a call is an urgent action, not a failure — and not [dangerSoft] either. */
    val emergency: Color = Color(0xFFE11D48),
    val accentText: Color = brand
) {
    /**
     * The same palette with the dark-surface text tokens. The legacy carried one Tailwind value each with no dark
     * variant, and both measured under 4.5:1 somewhere: amber-500 about 2:1 on the light paper, rose-600 about 3.7:1
     * on the classic night. ThemeContrastTest measures every one of them against its own palette's surface.
     */
    fun forDark(): RafeeqPalette = copy(
        danger = Color(0xFFFCA5A5),   // red-300
        dangerSoft = Color(0xFFFCA5A5),
        dangerFill = Color(0xFFDC2626),   // red-600: the fill under white, the same in every theme
        warningSurface = Color(0xFF2A1F0B),
        warningInk = Color(0xFFFDE68A),
        warningFill = Color(0xFFB45309),
        offlineInk = Color(0xFFA7F3D0),
        brandDeep = Color(0xFF168B78),
        // A dark hairline, not the light one (review, 29 Dec 2026): #DFE9E6 is the light theme's value and drew a
        // bright rule inside a night card. It is a hairline on a card, not on the page, so it follows the card.
        hairlineSoft = Color(0xFF24454B),
        surfaceMuted = Color(0xFF0F292D),
        inkMuted = Color(0xFFC4D6D2),
        warning = Color(0xFFFCD34D),   // amber-300
        // The hierarchy, not just the values (review, 29 Dec 2026): on light [muted] is DARKER than [subtle] because
        // the secondary tone is the stronger one; on dark the stronger tone has to be the LIGHTER one, and the two
        // were the wrong way round, so «subtle» outranked «muted» on every dark card.
        muted = Color(0xFFC4D6D2),   // brand grey, slate-300 tier: the stronger secondary ink on night2
        subtle = Color(0xFFB0C7CA),   // brand grey, the weaker tertiary ink (~8.4:1 on night2)
        card = night2,
        onCard = paper,
        divider = nightLine,
        goldDeep = Color(0xFFFCD34D),   // amber-300
        goldWash = Color(0xFF2A1F0B),
        failureWash = Color(0xFF4C0519),   // rose-950
        failureDeep = Color(0xFFFECDD3),   // rose-100
        failureLine = Color(0xFF881337),   // rose-900
        // The mint wash the light palettes carry (review, 29 Dec 2026): it was the one surface role with no dark
        // value, so a night card took the pale #E4F2EE and the text on it disappeared.
        mintWash = Color(0xFF123B37),
        accentText = mint
    )
}

object RafeeqThemes {
  val all: Map<String, RafeeqPalette> = mapOf(
    // The light side of the default theme (Muse, 21 Dec): paper #F4F7F6, cards #FFFFFF,
    // primary text #123F46, secondary #526A68, primary action #08756A. The dark side is unchanged.
    "classic" to RafeeqPalette(Color(0xFF08756A), Color(0xFF7EDAC7), Color(0xFF123F46), Color(0xFFF4F7F6), Color(0xFFDCE6E3), Color(0xFFBDE5D9), Color(0xFFE4F2EE), Color(0xFF123F46), Color(0xFF091D20), Color(0xFF0F292D), Color(0xFF2C4E54), Color(0xFFF4B942)),
    "royal_gold" to RafeeqPalette(Color(0xFF8B5E13), Color(0xFFF0C46E), Color(0xFF202A36), Color(0xFFF8F5EE), Color(0xFFDCE6E3), Color(0xFFECD8AC), Color(0xFFF6ECD6), Color(0xFF172A2E), Color(0xFF12161C), Color(0xFF1C222B), Color(0xFF323A46), Color(0xFFF4B942)),
    "emerald_night" to RafeeqPalette(Color(0xFF047857), Color(0xFF6EDCAA), Color(0xFF064E3B), Color(0xFFF0F8F4), Color(0xFFDCE6E3), Color(0xFFB4E6CD), Color(0xFFDCF4E9), Color(0xFF172A2E), Color(0xFF041A14), Color(0xFF092A21), Color(0xFF164638), Color(0xFFF4B942)),
    "midnight_indigo" to RafeeqPalette(Color(0xFF0369A1), Color(0xFF7DC8F5), Color(0xFF1E3A8A), Color(0xFFF2F6FC), Color(0xFFDCE6E3), Color(0xFFBED6F5), Color(0xFFE0ECFC), Color(0xFF172A2E), Color(0xFF0A142C), Color(0xFF112042), Color(0xFF243864), Color(0xFFF4B942)),
    "burgundy_velvet" to RafeeqPalette(Color(0xFFBE123C), Color(0xFFFA96AA), Color(0xFF4C0519), Color(0xFFFAF4F5), Color(0xFFDCE6E3), Color(0xFFF5C4CE), Color(0xFFFCE4E9), Color(0xFF172A2E), Color(0xFF1E080F), Color(0xFF300D1A), Color(0xFF501C2D), Color(0xFFF4B942)),
    "royal_violet" to RafeeqPalette(Color(0xFF6D28D9), Color(0xFFC4AAFA), Color(0xFF3B0764), Color(0xFFF6F4FC), Color(0xFFDCE6E3), Color(0xFFD6CAFA), Color(0xFFECE6FD), Color(0xFF172A2E), Color(0xFF160926), Color(0xFF240F3E), Color(0xFF3E2262), Color(0xFFF4B942)),
    "papyrus_sand" to RafeeqPalette(Color(0xFF985617), Color(0xFFF6C480), Color(0xFF5C3412), Color(0xFFFAF6EE), Color(0xFFE8DECC), Color(0xFFEBD6B0), Color(0xFFF5EBD7), Color(0xFF172A2E), Color(0xFF1C120A), Color(0xFF2A1C10), Color(0xFF4A3420), Color(0xFFF4B942)),
    "mediterranean_breeze" to RafeeqPalette(Color(0xFF0070A9), Color(0xFF7DD3FC), Color(0xFF0C4A6E), Color(0xFFF2F8FC), Color(0xFFD8E8F4), Color(0xFFBAE6FD), Color(0xFFE0F2FE), Color(0xFF172A2E), Color(0xFF081C2C), Color(0xFF0E2A42), Color(0xFF1E4466), Color(0xFFF4B942)),
    "nubian_terracotta" to RafeeqPalette(Color(0xFFBC3F0B), Color(0xFFFDBA74), Color(0xFF7C2D12), Color(0xFFFCF6F2), Color(0xFFEEDCD2), Color(0xFFFED7AA), Color(0xFFFEEBE0), Color(0xFF172A2E), Color(0xFF200E08), Color(0xFF30160E), Color(0xFF54281A), Color(0xFFF4B942)),
    "emerald_calm" to RafeeqPalette(Color(0xFF0F766E), Color(0xFF5EEAD4), Color(0xFF0B4F4A), Color(0xFFF4FBF9), Color(0xFFD6E8E2), Color(0xFF99F6E4), Color(0xFFE1F7F2), Color(0xFF183633), Color(0xFF051F1E), Color(0xFF0A2D2B), Color(0xFF204C48), Color(0xFFF4B942)),
    "nile_mist" to RafeeqPalette(Color(0xFF1D4ED8), Color(0xFF93C5FD), Color(0xFF1E3A8A), Color(0xFFF4F7FF), Color(0xFFDCE4F5), Color(0xFFBFDBFE), Color(0xFFE8F0FF), Color(0xFF1E293B), Color(0xFF0A142C), Color(0xFF112042), Color(0xFF243864), Color(0xFFF4B942)),
    "graphite_slate" to RafeeqPalette(Color(0xFF475569), Color(0xFFCBD5E1), Color(0xFF1E293B), Color(0xFFF5F6F8), Color(0xFFDFE3E9), Color(0xFFCBD5E1), Color(0xFFE8ECF1), Color(0xFF181E28), Color(0xFF0C0E12), Color(0xFF14171D), Color(0xFF2A2F3A), Color(0xFFF4B942)),
    "warm_night" to RafeeqPalette(Color(0xFFAE5008), Color(0xFFFDBA74), Color(0xFF78350F), Color(0xFFFFFBF2), Color(0xFFEEE2CF), Color(0xFFFDE68A), Color(0xFFFAF0DA), Color(0xFF432D1C), Color(0xFF23160D), Color(0xFF342114), Color(0xFF5B3C24), Color(0xFFF4B942))
  )
}
