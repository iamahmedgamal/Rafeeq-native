package eg.rafeeq.app.ui.theme

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The one type scale and the one spacing scale (Instinct review items 4–5).
 *
 * Type — five steps only, Western digits in the values are just the scale:
 * caption 12, body 14, title 16, heading 20, display 28. Every literal
 * font size in the app maps onto one of these:
 *  - 11sp -> caption (11 was below Ahmed's 12sp minimum; it reads as caption)
 *  - 13sp -> body, 15sp -> title, 18sp -> heading (names, stat numbers)
 *  - 20sp -> heading, 24sp line-height on 12sp text -> [lineHeight] of caption
 *
 * Arabic density — Alexandria needs room: [lineHeight] is 1.5x the size
 * (14sp text -> 21sp line height, 12sp -> 18sp, 16sp -> 24sp). Screens
 * that set an explicit fontSize should set its matching line height too;
 * the shared [Typography] in Theme.kt already does this for the default
 * text styles, so a bare Text() also reads right.
 *
 * Spacing — 4 / 8 / 12 / 16 / 24. The scale is for rhythm only: padding,
 * gaps between items and spacers. Component sizes (icon 20dp, logo 34dp,
 * corner radii, the 44dp tap target) are NOT spacing and stay literal.
 */
object RafeeqType {
    /**
     * The six steps Muse fixed on 19 Dec, and nothing else: Display 28 / Title 20 / Headline 17 / Body 15 /
     * Label 13 / Caption 12. The names the screens already use keep their meaning — [heading] is Title and [title]
     * is Headline — so the scale moves everywhere at once instead of one screen at a time. There is no seventh size:
     * 11, 14, 16, 18 and 22 are not new sizes, they round to the nearest step for their role.
     */
    /** 600 for a title, 700 for a number. 800 was on every heading and every figure (review, 19 Dec) and left
     *  nothing to emphasise with: the scale names the two weights here so a screen picks a role, not a number. */
    val titleWeight = FontWeight.SemiBold
    val numberWeight = FontWeight.Bold

    val caption = 12.sp   // 12/18 · 400 — a date, a source, a note
    val label = 13.sp     // 13/20 · 600 — a button, a chip, a field label
    val body = 15.sp      // 15/24 · 400 — body copy, service names
    val title = 17.sp     // 17/24 · 600 — a card title, a section title
    val heading = 20.sp   // 20/28 · 700 — a screen title, a departure or arrival time
    val display = 28.sp   // 28/36 · 700 — the one hero number on a screen

    /** The line height Muse paired with each step, so Arabic never collides with itself. */
    fun lineHeight(size: TextUnit): TextUnit = when (size.value) {
        12f -> 18.sp
        13f -> 20.sp
        15f -> 24.sp
        17f -> 24.sp
        20f -> 28.sp
        28f -> 36.sp
        else -> (size.value * 1.5f).sp
    }
}

/**
 * The app's corner radii (main, 22 Dec), as the hierarchy the review settled: 24 modal/sheet, 18 main card, 16
 * ticket or list row, 13 control inside a card, 8 chip or badge. The rule that keeps them consistent is geometric:
 * the inner radius is the outer one minus the padding, which is why a control is always a step below its card.
 */
object RafeeqRadius {
    /** A chip or a badge. */
    val small = 8.dp
    /** A control inside a card - a field, a button, a segment. Always one step below the surface holding it. */
    val control = 13.dp
    /** A ticket or a list row: a repeated item, or a card sitting on a main card. */
    val row = 16.dp
    /** A main card. */
    val card = 18.dp
    /** A temporary surface: a modal or a sheet. */
    val sheet = 24.dp
    /** The old name for the control role, kept so existing call sites keep reading. */
    val field = control
    /**
     * A progress bar's own radius (main, 22 Dec). Not a step on the corner scale: a bar 6dp tall is a rectangle with
     * rounded ends, and 3dp is half its height. The scale's smallest step would make it a capsule, which is a
     * different shape - so the bar keeps its own name instead of a raw number nobody can date.
     */
    val bar = 3.dp
}

object RafeeqSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    /** Muse's scale (21 Dec) runs 4/8/12/16/24/32; 32 had no token, so a screen that needed it wrote a raw number. */
    val xxl = 32.dp
}
