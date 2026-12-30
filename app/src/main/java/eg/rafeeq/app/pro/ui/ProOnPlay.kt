package eg.rafeeq.app.pro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.ProTravelChrome
import eg.rafeeq.app.pro.PromoRedeemer
import eg.rafeeq.app.profile.MoveToPlay
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText

/** True while a checkout screen is open, so AppHost can drop the tab bar. Same shape as MushafReaderVisibility. */
object ProCheckoutVisibility {
    var open by mutableStateOf(false)
}

/**
 * Pro is sold on Google Play and nowhere else (Ahmed, 29 Dec 2026). The site build cannot bill, so where the plans
 * would be it says so and opens the listing. Codes still work there: redeeming one is not a sale.
 */
@Composable
fun ProOnPlayBlock() {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
        MutedText(ProTravelChrome.tr("الاشتراك في رفيق Pro بقى من Google Play بس. نزّل نسخة Google Play فوق النسخة دي، وبياناتك هتفضل زي ما هي."))
        RfButton(ProTravelChrome.tr("افتح Google Play"), onClick = { MoveToPlay.open(ctx) }, modifier = Modifier.fillMaxWidth())
    }
}

/** The site build's «الباقات» route. The Play build has [ProPaywallScreen] there. */
@Composable
fun ProOnPlayScreen(promo: PromoRedeemer, onBack: () -> Unit) {
    DisposableEffect(Unit) {
        ProCheckoutVisibility.open = true
        onDispose { ProCheckoutVisibility.open = false }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = RafeeqSpacing.lg, end = RafeeqSpacing.lg, top = RafeeqSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                ProTravelChrome.tr("رجوع"), fontSize = RafeeqType.label, fontWeight = FontWeight.SemiBold,
                color = LocalRafeeq.current.brandText,
                modifier = Modifier.heightIn(min = 48.dp).clickable { onBack() }.padding(horizontal = 8.dp)
                    .wrapContentHeight(Alignment.CenterVertically),
            )
            Text(
                ProTravelChrome.tr("رفيق Pro"), Modifier.weight(1f), fontSize = RafeeqType.title,
                lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold,
                color = LocalRafeeq.current.onCard, maxLines = 1,
            )
        }
        SubscriptionCard(status = null, loading = false, viaFamily = false, startExpanded = true, promo = promo)
        Spacer(Modifier.height(84.dp)) // + the 12dp gap above = 96dp clear of the floating R button
    }
}
