package eg.rafeeq.app.sync.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.sync.SyncStatus
import eg.rafeeq.app.sync.SyncStatusHolder
import eg.rafeeq.app.sync.VaultPinWarning
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.failureSurface
import eg.rafeeq.app.ui.theme.failureText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText

/**
 * Sync attention card for Profile: renders only when [SyncStatus.message]
 * exists (oversize refusal or merge conflict). Silence is the normal state —
 * but a refused upload is never silent (Instinct review 2026-12-10).
 */
@Composable
fun SyncStatusCard(modifier: Modifier = Modifier) {
    val status by SyncStatusHolder.status.collectAsState()
    SyncStatusCardContent(status, modifier)
}

@Composable
fun SyncStatusCardContent(status: SyncStatus, modifier: Modifier = Modifier) {
    val message = status.message?.let(HomeProfileChrome::tr) ?: return
    val palette = LocalRafeeq.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.failureSurface)
            .padding(RafeeqSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)
    ) {
        Text(
            HomeProfileChrome.tr("المزامنة محتاجة انتباهك"),
            fontSize = RafeeqType.title,
            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
            fontWeight = FontWeight.ExtraBold,
            color = palette.failureText
        )
        Text(
            message,
            fontSize = RafeeqType.body,
            lineHeight = RafeeqType.lineHeight(RafeeqType.body),
            color = palette.onCardText
        )
    }
}

/**
 * One-time PIN-loss warning, shown before the first vault PIN is set.
 * [onAcknowledge] persists [VaultPinWarning.acknowledge] and continues to
 * PIN setup. There is deliberately no skip and no reset path here.
 */
@Composable
fun VaultPinWarningCard(onAcknowledge: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalRafeeq.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.cardSurface)
            .padding(RafeeqSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)
    ) {
        Text(
            HomeProfileChrome.tr(VaultPinWarning.TITLE),
            fontSize = RafeeqType.title,
            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
            fontWeight = FontWeight.ExtraBold,
            color = palette.onCardText
        )
        Text(
            HomeProfileChrome.tr(VaultPinWarning.BODY),
            fontSize = RafeeqType.body,
            lineHeight = RafeeqType.lineHeight(RafeeqType.body),
            color = palette.mutedText
        )
        TextButton(onClick = onAcknowledge) {
            Text(
                HomeProfileChrome.tr("فهمت، هحفظ الرقم في مكان آمن"),
                fontSize = RafeeqType.body,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
