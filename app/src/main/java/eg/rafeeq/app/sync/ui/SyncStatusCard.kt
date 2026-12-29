package eg.rafeeq.app.sync.ui

import eg.rafeeq.app.ui.kit.RfTextAction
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
import eg.rafeeq.app.ui.theme.RafeeqRadius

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
            .clip(RoundedCornerShape(RafeeqRadius.row))
            .background(palette.failureSurface)
            .padding(RafeeqSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)
    ) {
        Text(
            HomeProfileChrome.tr("المزامنة محتاجة انتباهك"),
            fontSize = RafeeqType.title,
            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
            fontWeight = FontWeight.Bold,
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
            .clip(RoundedCornerShape(RafeeqRadius.row))
            .background(palette.cardSurface)
            .padding(RafeeqSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)
    ) {
        Text(
            HomeProfileChrome.tr(VaultPinWarning.TITLE),
            fontSize = RafeeqType.title,
            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
            fontWeight = FontWeight.Bold,
            color = palette.onCardText
        )
        Text(
            HomeProfileChrome.tr(VaultPinWarning.BODY),
            fontSize = RafeeqType.body,
            lineHeight = RafeeqType.lineHeight(RafeeqType.body),
            color = palette.mutedText
        )
        RfTextAction(HomeProfileChrome.tr("فهمت، هحفظ الرقم في مكان آمن"), onAcknowledge)
    }
}


/**
 * Full sync-health card (Item 33): shows last successful sync, pending unsynced edits,
 * on-device-only items, and a manual "Sync now" action without altering [SyncStatusCard]'s
 * silent-when-healthy behavior.
 */
@Composable
fun SyncHealthOverviewCard(
    report: eg.rafeeq.app.sync.SyncHealthSummary.Report,
    nowMs: Long,
    syncing: Boolean = false,
    onSyncNow: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRafeeq.current
    val (ageKey, ageNum) = eg.rafeeq.app.sync.SyncHealthSummary.lastSyncAge(report.lastSyncedAtMs, nowMs)
    val ageText = if (ageNum == null) HomeProfileChrome.tr(ageKey)
    else HomeProfileChrome.tr(ageKey, mapOf("n" to ageNum.toString()))

    val headlineKey = when (report.state) {
        eg.rafeeq.app.sync.SyncHealthSummary.State.HEALTHY -> "المزامنة محدّثة"
        eg.rafeeq.app.sync.SyncHealthSummary.State.PENDING_CHANGES -> "في تعديلات لسه مترفعتش"
        eg.rafeeq.app.sync.SyncHealthSummary.State.ATTENTION_NEEDED -> "المزامنة محتاجة انتباهك"
        eg.rafeeq.app.sync.SyncHealthSummary.State.NEVER_SYNCED -> "لم تتم مزامنة بعد"
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(RafeeqRadius.row))
            .background(palette.cardSurface)
            .padding(RafeeqSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
    ) {
        Text(
            HomeProfileChrome.tr("صحة المزامنة"),
            fontSize = RafeeqType.title,
            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
            fontWeight = FontWeight.Bold,
            color = palette.onCardText,
        )
        Text(
            HomeProfileChrome.tr(headlineKey),
            fontSize = RafeeqType.body,
            fontWeight = FontWeight.SemiBold,
            color = if (report.state == eg.rafeeq.app.sync.SyncHealthSummary.State.ATTENTION_NEEDED) palette.failureText else palette.onCardText,
        )
        Text(
            HomeProfileChrome.tr("آخر مزامنة ناجحة: {age}", mapOf("age" to ageText)),
            fontSize = RafeeqType.caption,
            color = palette.mutedText,
        )
        if (report.pendingCount > 0) {
            Text(
                HomeProfileChrome.tr("تعديلات بانتظار الرفع: {count}", mapOf("count" to report.pendingCount.toString())),
                fontSize = RafeeqType.caption,
                color = palette.mutedText,
            )
        }
        report.attentionMessage?.let { msg ->
            Text(HomeProfileChrome.tr(msg), fontSize = RafeeqType.caption, color = palette.failureText)
        }
        Text(
            HomeProfileChrome.tr("محفوظ على الجهاز ده فقط:"),
            fontSize = RafeeqType.caption,
            fontWeight = FontWeight.SemiBold,
            color = palette.onCardText,
            modifier = Modifier.padding(top = RafeeqSpacing.xs),
        )
        report.deviceOnlyKeys.forEach { key ->
            Text("• " + HomeProfileChrome.tr(key), fontSize = RafeeqType.caption, color = palette.mutedText)
        }
        if (onSyncNow != null) {
            RfTextAction(
                text = HomeProfileChrome.tr(if (syncing) "جارٍ المزامنة..." else "مزامنة الآن"),
                onClick = { if (!syncing) onSyncNow() },
            )
        }
    }
}
