package eg.rafeeq.app.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eg.rafeeq.app.R

/**
 * A filter opener is not a selected option or a primary CTA. Keep it an outlined,
 * brand-tinted control with a meaningful sliders icon and an explicit active count.
 * The underlying Rafeeq action supplies 48dp targets, motion preferences and RTL.
 */
@Composable
fun RfFilterTrigger(
    label: String,
    activeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = activeCount.coerceAtLeast(0)
    RfAction(
        text = if (count > 0) "$label ($count)" else label,
        onClick = onClick,
        modifier = modifier,
        family = RfActionFamily.Secondary,
        small = true,
        selected = count > 0,
        iconRes = R.drawable.rf_account_settings_2,
        labelMaxLines = 2,
    )
}

/** A displayed choice opens/cycles a value, unlike a true on/off selection chip. */
@Composable
fun RfFilterValue(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = RfAction(
    text = text,
    onClick = onClick,
    modifier = modifier,
    family = RfActionFamily.Secondary,
    small = true,
    iconRes = R.drawable.rf_chevron_down,
    labelMaxLines = 2,
)
