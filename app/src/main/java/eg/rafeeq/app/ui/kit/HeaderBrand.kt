package eg.rafeeq.app.ui.kit

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqRadius
import eg.rafeeq.app.ui.theme.RafeeqSpacing

/** The same 16dp page axis and 56dp header band on Home and the section headers. */
internal fun Modifier.headerBrandInsets(): Modifier =
    padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.xs)

/** The authentic brand-kit tile, not the generic always-dark app icon. No artwork is recoloured. */
@Composable
internal fun HeaderBrandGlyph() {
    val dark = LocalIsDark.current
    val p = LocalRafeeq.current
    val shape = RoundedCornerShape(28)
    Image(
        painterResource(if (dark) R.drawable.ic_rafeeq_logo_dark else R.drawable.ic_rafeeq_logo_light),
        contentDescription = null,
        modifier = Modifier.size(34.dp).clip(shape)
            .border(1.dp, if (dark) p.nightLine else p.line, shape),
    )
}

/** A consistent 48dp touch target, with a smaller 34dp mark. No Nav means a decorative badge only. */
@Composable
internal fun HeaderBrandMark(onHome: (() -> Unit)? = null) {
    val label = HomeProfileChrome.tr("الرئيسية")
    Box(
        Modifier.size(FusionTokens.logoSize).clip(RoundedCornerShape(RafeeqRadius.control))
            .then(
                if (onHome != null) Modifier
                    .clickable(role = Role.Button, onClickLabel = label, onClick = onHome)
                    .semantics(mergeDescendants = true) { contentDescription = label }
                else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        HeaderBrandGlyph()
    }
}
