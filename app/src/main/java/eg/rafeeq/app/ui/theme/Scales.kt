package eg.rafeeq.app.ui.theme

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
    val caption = 12.sp
    val body = 14.sp
    val title = 16.sp
    val heading = 20.sp
    val display = 28.sp

    /** Arabic line height for a size: 1.5x, so descenders and diacritics never collide. */
    fun lineHeight(size: TextUnit): TextUnit = (size.value * 1.5f).sp
}

object RafeeqSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
}
