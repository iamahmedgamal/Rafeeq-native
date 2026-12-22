package eg.rafeeq.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes

/**
 * Material's shape slots, filled from the app's radii (main, 22 Dec).
 *
 * 68 text fields and every button, chip and card that lets Material pick a shape drew Material's 4dp default while the
 * rest of the app used its own radii - two corner languages on one screen. Material's text fields and chips read
 * extraSmall/small, cards and buttons read medium/large, and sheets read extraLarge, so each slot is filled with the
 * role it is used for: a field is a control inside a card, so it takes the control radius, not the chip radius.
 *
 * It lives here, not inside Theme.kt, so a plain JVM test can read the resolved shape without a Compose runtime.
 */
val rafeeqShapes = Shapes(
    extraSmall = RoundedCornerShape(RafeeqRadius.control),
    small = RoundedCornerShape(RafeeqRadius.control),
    medium = RoundedCornerShape(RafeeqRadius.card),
    large = RoundedCornerShape(RafeeqRadius.card),
    extraLarge = RoundedCornerShape(RafeeqRadius.sheet),
)
