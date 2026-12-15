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
val RafeeqPalette.selectedText: Color get() = nile
val RafeeqPalette.selectedBorder: Color get() = nile

/** A segmented control's chosen segment may fill solidly with this and set its label in [selectedOnFill]. */
val RafeeqPalette.selectedOnFill: Color get() = mint

/** The delete or remove confirm's fill. Nothing else. */
val RafeeqPalette.destructive: Color get() = danger

/** Anything that failed: message text, icon, outline, and a retry that follows a failure. */
val RafeeqPalette.failure: Color get() = dangerSoft

/** The emergency-call fill (Family's dial pill). An urgent action, not a failure and not a delete. */
val RafeeqPalette.emergency: Color get() = emergency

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
val RafeeqPalette.subtleText: Color get() = readable(subtle, cardSurface)
val RafeeqPalette.cardSurface: Color get() = if (card == Color.White) paper else card
val RafeeqPalette.onCardText: Color get() = onCard
val RafeeqPalette.dividerLine: Color get() = divider
val RafeeqPalette.goldText: Color get() = goldDeep
val RafeeqPalette.goldSurface: Color get() = goldWash
val RafeeqPalette.brandText: Color get() = accentText
val RafeeqPalette.actionSoft: Color get() = mintWash

/** The rose scale for error surfaces: a failed-answer bubble's wash, its deep text and its hairline. */
val RafeeqPalette.failureSurface: Color get() = failureWash
val RafeeqPalette.failureText: Color get() = failureDeep
val RafeeqPalette.failureBorder: Color get() = failureLine

/**
 * The calm card (daily card, product placeholder): the mint wash in both themes, with
 * dark-on-light text tokens that stay dark in dark mode too — [mutedText]/[brandText]
 * swap to light values for night surfaces and would vanish on the wash. The wash is
 * also what the dark-tile logo needs under it (brand rule: never the dark tile on dark).
 */
val RafeeqPalette.calmCard: Color get() = mintWash
val RafeeqPalette.calmCardText: Color get() = ink
val RafeeqPalette.calmCardMuted: Color get() = readable(muted, mintWash)
val RafeeqPalette.calmCardAccent: Color get() = readable(brand, mintWash)

/**
 * The boycott verdict («مقاطعة»): one solid red pill with white text in both themes,
 * so the verdict reads at a glance. Not [failure] (that is an error) and not the pale
 * failure wash (Ahmed, 2026-12-14: red and clear). [danger] alone cannot carry white
 * text in dark mode — it swaps to red-300 there — so the fill is fixed per theme;
 * the light/dark tell is the same one [cardSurface] uses (light card is white).
 */
val RafeeqPalette.boycottFill: Color get() = if (card == Color.White) Color(0xFFB91C1C) else Color(0xFF991B1B)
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
