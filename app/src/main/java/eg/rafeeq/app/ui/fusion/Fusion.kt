package eg.rafeeq.app.ui.fusion

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.rafeeqCard
import eg.rafeeq.app.ui.theme.selectedFill

/**
 * Rafeeq Fusion (Ahmed-approved design package, 2026-12-18), adapted to the
 * living app instead of copied over it.
 *
 * What Fusion fixes, measured from style.css / polish.css / native/Fusion.kt:
 * page margin 16dp, gaps 12dp, panel radius 18dp with a 1dp hairline and
 * 16dp inner padding, ticket radius 16dp, tile icon 51dp at radius 16dp on
 * the mint tint, list rows at least 65dp, product logo 48dp on white at
 * radius 12dp, verdict as an outlined pill, trip rail 2dp between the two
 * times, primary action 50dp at radius 13dp, bottom clearance 76dp so the
 * floating R never covers the last row, and every touch target at least
 * 48dp.
 *
 * What Fusion does NOT change here: the brand palette (Nile Night #123F46,
 * Teal #0F766E, Mint #BDE5D9, Sun #F4B942, Porcelain #F4F7F6 already live in
 * Palettes.kt "classic"), Alexandria, the Al-Azhar night prayer card at
 * 2.41:1 with dark Nile text on the Sun capsule, prices, or any data. No
 * label is hardcoded in this file: callers pass already-localised strings,
 * so the English app stays fully LTR with no Arabic in its chrome. Verdict
 * and seat status arrive as values from the real sources; nothing here
 * invents a price, a seat count, or a boycott call.
 */
object FusionTokens {
    val pageMargin = 16.dp
    val gap = 12.dp
    val panelRadius = 18.dp
    val ticketRadius = 16.dp
    val tileRadius = 16.dp
    val tileIcon = 51.dp
    val actionRadius = 13.dp
    val actionHeight = 50.dp
    val rowMinHeight = 65.dp
    val logoSize = 48.dp
    val logoRadius = 12.dp
    val bottomClearance = 76.dp
    val minTarget = 48.dp
}

/** The Fusion panel: card surface, hairline, radius 18, 16dp inside. */
@Composable
fun FusionPanel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentDescription: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(FusionTokens.panelRadius)
    val border = BorderStroke(1.dp, if (dark) p.nightLine else p.line)
    val body: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.md),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
            content = content,
        )
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().heightIn(min = FusionTokens.minTarget)
                .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
            color = rafeeqCard(),
            border = border,
            shape = shape,
        ) { body() }
    } else {
        Surface(modifier = modifier.fillMaxWidth(), color = rafeeqCard(), border = border, shape = shape) { body() }
    }
}

/**
 * One Fusion list row (`.line`): at least 65dp, title over a muted subtitle,
 * an optional leading slot (icon tile or logo) and trailing slot (chevron,
 * value, or switch). The whole row is the target when [onClick] is given.
 */
@Composable
fun FusionLineRow(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = LocalRafeeq.current
    val rowModifier = modifier.fillMaxWidth().heightIn(min = FusionTokens.rowMinHeight)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick).semantics { role = Role.Button } else Modifier)
        .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm)
    Row(rowModifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
        if (leading != null) leading()
        Column(Modifier.weight(1f)) {
            Text(
                title, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                fontWeight = FontWeight.Bold, color = p.onCardText, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) Text(
                subtitle, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                color = p.mutedText, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) trailing()
    }
}

/** The 51dp mint-tint tile icon from the Fusion home grid. Decorative: the tile's label carries the meaning. */
@Composable
fun FusionTileIcon(modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    val p = LocalRafeeq.current
    Box(
        modifier.size(FusionTokens.tileIcon).clip(RoundedCornerShape(FusionTokens.tileRadius)).background(p.selectedFill),
        contentAlignment = Alignment.Center,
    ) { icon() }
}

/** Boycott verdict as Fusion draws it. The caller maps the source value: "yes", "no", anything else. */
enum class FusionVerdict { Boycotted, NotBoycotted, Unconfirmed }

/**
 * One product row: the project's own mark in a 48dp white slot, name over
 * brand, and the verdict as an outlined pill. [verdictLabel] is localised by
 * the caller; the tone follows the verdict (failure red, brand teal, gold
 * for unconfirmed) in both themes through the palette roles.
 */
@Composable
fun FusionProductRow(
    name: String,
    brand: String,
    verdict: FusionVerdict,
    verdictLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    logo: @Composable () -> Unit,
) {
    val p = LocalRafeeq.current
    val tone = when (verdict) {
        FusionVerdict.Boycotted -> p.failure
        FusionVerdict.NotBoycotted -> p.brandText
        FusionVerdict.Unconfirmed -> p.goldText
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = FusionTokens.rowMinHeight)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button; contentDescription = "$name, $verdictLabel" }
            .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(FusionTokens.logoSize).clip(RoundedCornerShape(FusionTokens.logoRadius))
                .background(Color.White).padding(4.dp),
            contentAlignment = Alignment.Center,
        ) { logo() }
        Column(Modifier.weight(1f)) {
            Text(
                name, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                fontWeight = FontWeight.Bold, color = p.onCardText, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (brand.isNotBlank()) Text(
                brand, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                color = p.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            verdictLabel,
            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            fontWeight = FontWeight.Bold, color = tone, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, tone, RoundedCornerShape(50))
                .padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

/**
 * One trip ticket: title, departure and arrival over their places with the
 * 2dp rail between them, then the seat status and the price. [statusLabel]
 * is localised by the caller and must say "unconfirmed" when the source has
 * no seat count (pass the real count only when the source provides one);
 * [priceLabel] is the published price exactly as the source states it.
 */
@Composable
fun FusionTripCard(
    title: String,
    startTime: String,
    endTime: String,
    fromPlace: String,
    toPlace: String,
    priceLabel: String,
    statusLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(FusionTokens.ticketRadius)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().semantics { role = Role.Button; contentDescription = "$title, $statusLabel, $priceLabel" },
        color = rafeeqCard(),
        border = BorderStroke(1.dp, if (dark) p.nightLine else p.line),
        shape = shape,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(RafeeqSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
        ) {
            Text(
                title, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                fontWeight = FontWeight.Bold, color = p.onCardText, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column {
                    Text(
                        startTime, fontSize = RafeeqType.heading, fontWeight = FontWeight.ExtraBold, color = p.onCardText,
                        style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr), maxLines = 1,
                    )
                    Text(fromPlace, fontSize = RafeeqType.caption, color = p.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.weight(1f).height(2.dp).background(p.brand), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(p.brand))
                }
                Column {
                    Text(
                        endTime, fontSize = RafeeqType.heading, fontWeight = FontWeight.ExtraBold, color = p.onCardText,
                        style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr), maxLines = 1,
                    )
                    Text(toPlace, fontSize = RafeeqType.caption, color = p.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    statusLabel, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    color = p.mutedText, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.size(RafeeqSpacing.sm))
                Text(priceLabel, fontSize = RafeeqType.body, fontWeight = FontWeight.ExtraBold, color = p.onCardText, maxLines = 1)
            }
        }
    }
}
