package eg.rafeeq.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * The card fill for the theme in use (Instinct review item 15: «الخلفية بياض ناصع»).
 *
 * The generated palette carries `card = Color.White` for every light theme, and that one value is what made a light
 * screen read as blank paper: on the home screenshot of build 451, 66% of the pixels were #FFFFFF while the theme's
 * own paper showed only at the margins. A card is now the theme's paper, and it separates from the page by the hairline
 * border every card already draws, so the light app is paper-coloured rather than white. Dark keeps night2, which is
 * the palette's own card surface there.
 *
 * The rule lives here rather than in the generated palette because Palettes.kt is written by the theme generator and
 * must not be edited by hand.
 */
@Composable fun rafeeqCard(): Color = cardFill(LocalRafeeq.current, LocalIsDark.current)

/** The pure rule behind [rafeeqCard], so a test can hold it for every theme without Compose. */
fun cardFill(p: RafeeqPalette, dark: Boolean): Color =
    // A card must part from the page: both used to resolve to the same value (#F6F8F5), so the light theme had no
    // depth at all — the cards were the page (Muse, 21 Dec: paper #F4F7F6, cards white).
    if (dark) p.night2 else Color.White
