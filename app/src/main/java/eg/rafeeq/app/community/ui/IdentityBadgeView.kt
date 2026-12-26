package eg.rafeeq.app.community.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.community.IdentityBadge
import eg.rafeeq.app.i18n.CommunityChrome
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText

/** Visible localized meaning; the decorative icon is silent to avoid a duplicate TalkBack label. */
@Composable internal fun IdentityBadgeView(kind: IdentityBadge?) {
    if (kind == null) return
    val color = LocalRafeeq.current.brandText
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(if (kind == IdentityBadge.OFFICIAL) R.drawable.rf_services_shield_check else R.drawable.rf_account_badge_check),
            contentDescription = null, modifier = Modifier.size(16.dp), tint = color)
        Text(CommunityChrome.tr(kind.labelAr), fontSize = RafeeqType.caption,
            color = color, fontWeight = FontWeight.SemiBold)
    }
}
