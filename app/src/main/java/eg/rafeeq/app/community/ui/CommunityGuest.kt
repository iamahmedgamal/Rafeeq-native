package eg.rafeeq.app.community.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.community.CommunityGate
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.rafeeqCard
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * The community's guest state (Muse, 2026-12-19): a community mark rather than an inbox, one sentence and its
 * continuation instead of «سجّل دخولك» written three times, a full-width action, and a block that holds the
 * screen instead of leaving its lower half dead.
 *
 * The scaffold already pads 16dp, so the card is not padded a second time — it sat at 32dp from the edge.
 */
@Composable
fun CommunityGuest(signInBusy: Boolean, onSignIn: () -> Unit) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    Column(
        // At least the visible height, so the card centres in the screen it is the only content of; inside a
        // scrolling column a plain fillMaxSize would collapse to the content's own height.
        // 280dp, not the 520 that centred it alone (29 Dec): the guest's read-only feed sits under it now, and a card
        // floating in half a screen would push the posts below the fold.
        Modifier.fillMaxWidth().heightIn(min = 280.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(RafeeqRadius.card),
            color = rafeeqCard(),
            border = BorderStroke(1.dp, if (dark) p.nightLine else p.line),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(RafeeqSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
            ) {
                // Two people talking, not a mail tray: the community is people answering people.
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(p.selectedFill),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.rf_community_message_circle), null,
                        tint = p.selectedText, modifier = Modifier.size(24.dp),
                    )
                }
                Text(
                    CommunityGate.SIGN_IN_TITLE,
                    fontSize = RafeeqType.body, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, color = p.onCardText,
                )
                RfButton(
                    CommunityGate.SIGN_IN_BUTTON,
                    { if (!signInBusy) onSignIn() },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    enabled = !signInBusy,
                )
            }
        }
    }
}
