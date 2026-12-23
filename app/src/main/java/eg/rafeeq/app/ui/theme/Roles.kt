package eg.rafeeq.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * What a colour means, separated from what it is.
 *
 * `Palettes.kt` is generated from the web app's `index.css`, so its names are colour names: `brand`, `brass`,
 * `dangerSoft`. A colour name invites use anywhere - `brand` ended up meaning "press this", "this is chosen",
 * "this failed" and "this is Pro" at the same time, which is why a failure could wear the primary green.
 *
 * Screens should use these roles instead. Each answers one question and no other:
 *
 *  - [action]      a control that does something when pressed. A filled action surface is the one thing to press.
 *  - [selectedFill] / [selectedText] / [selectedBorder]  a state: a chosen chip, the active tab, the active filter.
 *                  Tint, not fill; it has to read as "this is chosen", never as "press this".
 *  - [destructive] the fill on a delete or remove confirm, and nowhere else.
 *  - [failure]     text, icon or outline for anything that failed, including a retry that follows a failure.
 *  - [warning]     time pressure only (the prayer countdown's last quarter hour), not failure.
 *  - [premium]     Pro identity only: the Pro card edge and the Pro badge. Not general decoration.
 *
 * Success has no colour on purpose: a confirmation is normal ink with a check glyph, so the app has exactly two
 * coloured status families - failure and urgency - and neither competes with a button.
 */
val RafeeqPalette.action: Color get() = brand

/** A chosen chip, tab or filter: the wash, with [selectedText] on it and [selectedBorder] around it. */
val RafeeqPalette.selectedFill: Color get() = mintWash
val RafeeqPalette.selectedText: Color get() = if (isLightPalette) nile else Color.White
// Dark: brand on the dark wash (nile) measures 1.55–2.56:1 across the 13 themes — under the 3:1
// a chosen state's edge needs. brandLight is the same hue at night strength (9:1+ on night).
val RafeeqPalette.selectedBorder: Color get() = if (isLightPalette) nile else brandLight

/** A segmented control's chosen segment may fill solidly with this and set its label in [selectedOnFill]. */
val RafeeqPalette.selectedOnFill: Color get() = mint

/** The delete or remove confirm's fill. Nothing else. */
val RafeeqPalette.destructive: Color get() = dangerFill

/** Anything that failed: message text, icon, outline, and a retry that follows a failure. */
// dangerSoft (#DC2626) as caption text on the light paper measures
// 4.48:1 — just under AA. The light failure text is danger (#B91C1C,
// 6.0:1 on paper); dark keeps the soft red, 8.0:1 on the night card.
val RafeeqPalette.failure: Color get() = if (isLightPalette) danger else dangerSoft

/** Time pressure, not failure. */
val RafeeqPalette.warningTime: Color get() = warning

/** Pro identity: the Pro edge and the Pro badge. The crown is the ambassador rank mark and appears only there. */
val RafeeqPalette.premium: Color get() = brass

/**
 * Dark-correct neutrals (Instinct items 4–5). Each is a palette field with
 * a [RafeeqPalette.forDark] value, so the same call reads on both themes:
 *  - [mutedText] / [subtleText]  secondary / tertiary text. The old code
 *    wrote Color(0xFF475569) / Color(0xFF94A3B8) / Color(0xFF64748B) /
 *    Color(0xFFCBD5E1) inline at every call site, half of them wrong in one theme.
 *  - [cardSurface] / [onCardText]  a card and the text on it.
 *  - [dividerLine]  hairlines (line on paper, nightLine on night).
 *  - [goldText] / [goldSurface]  the gold status tone: ticket badges, the
 *    amber note, the expert tier. Never purple, never a bare hex.
 *  - [brandText]  the brand as text (brand on paper, mint on night).
 *  - [actionSoft]  a quiet wash of the action colour (selected-chip fill is
 *    [selectedFill]; this is for icon tiles and other non-state washes).
 */
/**
 * The card edge, one step darker than the generated [line] (Ahmed, 2026-12-15: «حدود الكروت تتغمق درجة»).
 * Classic [line] #DCE6E3 on paper #F4F7F6 measures 1.18:1 — a card the same colour as the page
 * (see Surfaces.kt) separated by a border that faint reads as no border at all. Ten percent of the
 * way from [line] to the theme's own [nile] is that one step: classic #C8D5D3 = 1.40:1 on paper,
 * and every one of the 13 themes lands between 1.37:1 and 1.45:1 (ThemeContrastTest holds the
 * 1.35–1.50 band). Toward [nile], not black or [brand], so the edge stays the theme's own hue.
 * Dark is untouched: [nightLine] already measures 1.29–1.54:1 on night2. The light/dark tell is
 * the same one [cardSurface] uses (a light card is white). [Palettes.kt] is generated and is not
 * edited; [withDarkerCardBorder] is applied once in RafeeqTheme, so every `p.line` / [dividerLine]
 * border in the app — cards, hairlines, unselected chips, inputs, all the one token — takes the
 * same single step and no other colour moves.
 */
val RafeeqPalette.cardBorder: Color get() = if (card == Color.White) lerp(line, nile, 0.10f) else nightLine

/** This palette with [line] and [divider] stepped to [cardBorder]; a dark palette returns itself. */
fun RafeeqPalette.withDarkerCardBorder(): RafeeqPalette =
    if (card == Color.White) copy(line = cardBorder, divider = cardBorder) else this

val RafeeqPalette.mutedText: Color get() = muted
/**
 * Muse's ruling (22 Dec): subtle text is measured on the light PAPER, not on the white card, and the 4.5 floor
 * stays. White is lighter than the paper, so a value stepped against white cleared the card and landed at
 * 4.32-4.49 on the page it actually sits on - the gate was passing on the easier background. In light the step is
 * taken against [paper]; dark keeps stepping against the card it sits on, which is where dark text lives.
 */
val RafeeqPalette.subtleText: Color get() = readable(subtle, if (card == Color.White) paper else cardSurface)
// One card rule, the same one cardFill (Surfaces.kt) already paints and ThemeChoiceTest already holds:
// Porcelain paper page, white card in light (Muse, 21 Dec), night2 in dark. This role used to return `paper`
// in light, so screens on cardSurface painted the card the page's own colour while screens on rafeeqCard()
// painted it white - two card colours in one light theme, and the first pair had no depth at all. White can
// only raise the CardContrastTest ratios (every grey was measured darker on paper; subtleText's readable()
// step simply has less to do), so the contrast gates stand. The one assertion this breaks on purpose is
// CardContrastTest's "no light card is pure white", which pins the old paper card - it needs inverting to
// "a light card is white and parts from the paper", which is Instinct's file to change.
val RafeeqPalette.cardSurface: Color get() = card
val RafeeqPalette.onCardText: Color get() = onCard
val RafeeqPalette.dividerLine: Color get() = divider
val RafeeqPalette.goldText: Color get() = goldDeep
val RafeeqPalette.goldSurface: Color get() = goldWash
val RafeeqPalette.brandText: Color get() = accentText
val RafeeqPalette.actionSoft: Color get() = mintWash

/** Text on [actionSoft]: dark nile on the light wash, paper on the dark one (the wash is dark there). */
val RafeeqPalette.actionSoftText: Color get() = if (isLightPalette) nile else Color.White

/**
 * A repeated status badge («غير رسمي» and the transit pills that repeat on every row): mint wash,
 * teal edge, nile text. Gold is reserved for the next prayer and its progress bar, so a badge that
 * appears dozens of times on one screen must not wear it (colour research, 2026-12-17). The wash
 * follows the theme like [selectedFill]; the edge steps to brandLight on dark, where brand alone
 * measures under 3:1 on the dark wash.
 */
// In dark mode the wash was mintWash (#E4F2EE, a light colour that forDark does not change) with white text
// on it - white on a pale mint, unreadable - and the edge was nightLine on nile, a 1.3:1 hairline that read as
// no border at all. Dark now takes nile for the wash, mint for the text and brandLight at 60% for the edge
// (~#5F9C93 on #123F46, about 3.6:1), which is the pair the review measured (20 Dec).
val RafeeqPalette.statusBadgeFill: Color get() = if (isLightPalette) mintWash else nile
val RafeeqPalette.statusBadgeText: Color get() = if (isLightPalette) nile else mint
val RafeeqPalette.statusBadgeBorder: Color get() =
    if (isLightPalette) brand else brandLight.copy(alpha = 0.60f)

/** The rose scale for error surfaces: a failed-answer bubble's wash, its deep text and its hairline. */
val RafeeqPalette.failureSurface: Color get() = failureWash
val RafeeqPalette.failureText: Color get() = failureDeep
val RafeeqPalette.failureBorder: Color get() = failureLine

/**
 * The Danger action (shape by function, 2026-12-22): a light red wash, deep red text and a 1dp
 * border. It is the rose scale above under the action's name, so the three parts flip together in
 * dark (rose-950 wash, rose-100 text) and no screen invents its own red. The edge is the midpoint
 * of the rose hairline and the deep text: the hairline alone (rose-200 on paper, 1.31:1; rose-900
 * on night, 1.82:1) does not mark the control's boundary, and the midpoint measures 3.26:1 on the
 * light paper and 4.95:1 on night. Not
 * [destructive], which is the solid fill of a delete confirm, and not [failure], which is an error
 * message: this is a pressable control that destroys something.
 */
val RafeeqPalette.dangerActionFill: Color get() = failureSurface
val RafeeqPalette.dangerActionText: Color get() = failureText
val RafeeqPalette.dangerActionBorder: Color get() = lerp(failureBorder, failureText, 0.5f)

/**
 * The calm card (daily card, product placeholder): the mint wash, with its own text tokens. The wash follows the
 * theme — light mint on the light palettes, Nile Night (#123F46) on the dark ones ([withDarkWash]) — so the card is a tinted
 * surface in both, never a light block on a dark page. Text is dark ink on the light wash and paper on the dark
 * one (10.21:1); the accent is the brand on light and mint on dark (8.06:1), because brand alone is 2.01:1 there.
 */
val RafeeqPalette.calmCard: Color get() = mintWash
val RafeeqPalette.calmCardText: Color get() = if (isLightPalette) ink else Color.White
val RafeeqPalette.calmCardMuted: Color get() = if (isLightPalette) readable(muted, mintWash) else mint
val RafeeqPalette.calmCardAccent: Color get() = if (isLightPalette) readable(brand, mintWash) else mint

/**
 * The boycott verdict («مقاطعة»): one solid red pill with white text in both themes,
 * so the verdict reads at a glance. Not [failure] (that is an error) and not the pale
 * failure wash (Ahmed, 2026-12-14: red and clear). [danger] alone cannot carry white
 * text in dark mode — it swaps to red-300 there — so the fill is fixed per theme;
 * the light/dark tell is the same one [cardSurface] uses (light card is white).
 */
// The light card takes the palette's danger; the dark one keeps red-800, which no role names yet (a fill under white
// on a dark card, darker than danger so the button does not glow).
val RafeeqPalette.boycottFill: Color get() = if (card == Color.White) danger else Color(0xFF991B1B)
val RafeeqPalette.boycottText: Color get() = Color.White

/**
 * WCAG 2.1 contrast, here so a token can be measured where it is defined instead of being eyeballed on a screen.
 *
 * Why it lives in the theme: the light card stopped being #FFFFFF (Instinct item 15), and a paper tone is darker than
 * white, so every grey text that was just passing on white lost margin. The numbers are cheap to compute and the
 * failure is invisible in a screenshot of one screen, so they are computed.
 */
fun relativeLuminance(c: Color): Float {
    fun channel(v: Float): Float = if (v <= 0.03928f) v / 12.92f else Math.pow(((v + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    return 0.2126f * channel(c.red) + 0.7152f * channel(c.green) + 0.0722f * channel(c.blue)
}

fun contrastRatio(a: Color, b: Color): Float {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

/**
 * True for the light palettes: the generated light `card` is white, and [forDark] swaps it for the night card. The
 * same tell [cardSurface] and [boycottFill] already use, so a role can pick its light or dark twin without a
 * `LocalIsDark` at every call site.
 */
val RafeeqPalette.isLightPalette: Boolean get() = card == Color.White

/**
 * The mint wash's dark twin: Nile Night. Muse set the value herself (2026-12-16, through Ahmed): «يتحول لغامق مع
 * الثيم، الكارت والغسلة كلها معاه». It is the palette's own [nile] (#123F46) — the token the identity calls Nile
 * Night — so nothing new is invented and the value lives in one place. Measured: 1.51:1 against the classic night
 * (#091D20) and 1.83:1 against AMOLED black; white text on it is 11.51:1 and mint 8.42:1.
 *
 * It lives here and not in `Palettes.kt`: that file is generated from the web app's index.css by gen_theme.mjs,
 * which is not in this repo, so a hand edit there would be thrown away by the next generation. This is the same
 * hand-written layer as [withDarkerCardBorder].
 */
fun RafeeqPalette.withDarkWash(): RafeeqPalette = copy(mintWash = nile)

/**
 * [text] moved toward [ink] only as far as it must be to reach [min] against [surface]; unchanged when it already
 * passes. Used where a generated palette colour is a Tailwind value that was chosen for a white card.
 */
fun RafeeqPalette.readable(text: Color, surface: Color, min: Float = 4.5f): Color {
    if (contrastRatio(text, surface) >= min) return text
    var step = 0
    while (step < 20) {
        step++
        val mixed = lerp(text, ink, step / 20f)
        if (contrastRatio(mixed, surface) >= min) return mixed
    }
    return ink
}
