package eg.rafeeq.app.ui.fusion

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.rafeeqCard

/**
 * Rafeeq Fusion (Ahmed-approved design package, 2026-12-18), adapted to the
 * living app instead of copied over it.
 *
 * What Fusion fixes, measured from style.css / polish.css / native/Fusion.kt:
 * page margin 16dp, gaps 12dp, panel radius 18dp with a 1dp hairline and
 * 16dp inner padding, ticket radius 16dp, list rows at least 65dp, trip
 * rail 2dp between the two times, primary action 50dp at radius 13dp, and
 * every touch target at least 48dp. Bottom clearance has ONE source: the
 * ScreenScaffold's own bottom padding (or a full-height list's
 * contentPadding when it opts out with bottomClearance = false) — screens
 * must not stack a second spacer on top of it.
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
    /** The 8dp radius 21 places already used by hand: a chip, a small tile, an inline badge. A deliberate shape,
     * not a drifting one, so it earns a name instead of being rounded to 13 or 16. */
    val smallRadius = 8.dp
    val actionHeight = 50.dp
    val rowMinHeight = 65.dp
    val logoSize = 48.dp
    val logoRadius = 12.dp
    val minTarget = 48.dp
}

/** The Fusion panel: card surface, hairline, radius 18, 16dp inside. */
@Composable
fun FusionPanel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentDescription: String? = null,
    contentSpacing: Dp = RafeeqSpacing.sm,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(FusionTokens.panelRadius)
    val border = BorderStroke(1.dp, (if (dark) p.nightLine else p.line).copy(alpha = .60f))
    val body: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.md),
            verticalArrangement = Arrangement.spacedBy(contentSpacing),
            content = content,
        )
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().heightIn(min = FusionTokens.minTarget)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    if (contentDescription != null) this.contentDescription = contentDescription
                },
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
        .then(if (onClick != null) Modifier.clickable(onClick = onClick).semantics(mergeDescendants = true) { role = Role.Button } else Modifier)
        .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm)
    Row(rowModifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
        if (leading != null) leading()
        Column(Modifier.weight(1f)) {
            // The operator's own line stays available to the reader and to TalkBack, but the eye lands on the times:
            // the card is a departure board first (spec: «خط الرحلة»).
            Text(
                title, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                fontWeight = FontWeight.SemiBold, color = p.onCardText,
            )
            if (!subtitle.isNullOrBlank()) Text(
                subtitle, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                color = p.mutedText, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) trailing()
    }
}

/**
 * The one trip card. Every vehicle renders it: a large departure and a large arrival with the travel time over the
 * line between them, then the operator beside the icon of its vehicle type, the seats and the price (Ahmed, 19 Dec —
 * «خط الرحلة»). The icon follows the MODE, not the company: Super Jet, Go Bus, Blue Bus and High Jet all draw the
 * coach icon, because the person is comparing how they travel, not who drives it.
 */
enum class TripMode { TRAIN, COACH, METRO, CITY_BUS }

@Composable
fun FusionTripCard(
    title: String,
    startTime: String,
    endTime: String,
    fromPlace: String,
    toPlace: String,
    priceLabel: String,
    statusLabel: String,
    /** «2س 25د» over the line. Null leaves the line bare rather than printing a guess. */
    durationLabel: String? = null,
    /** The vehicle the icon follows; the operator's own name stays in [title]. */
    mode: TripMode = TripMode.CITY_BUS,
    // Null when the source carried no booking link: the ticket is then a
    // plain surface, never a dead button that swallows the tap.
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(FusionTokens.ticketRadius)
    val border = BorderStroke(1.dp, (if (dark) p.nightLine else p.line).copy(alpha = .60f))
    val body: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxWidth().padding(RafeeqSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
        ) {
            Text(
                title, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                fontWeight = FontWeight.Bold, color = p.onCardText, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            // On narrow screens the route becomes a timetable, so both clock values
            // and long station names stay readable even at large system text sizes.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
                if (maxWidth.value < 324f * scale || startTime.length > 7 || endTime.length > 7) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                        Text(startTime, color = p.onCardText, fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold)
                        Text(fromPlace, color = p.mutedText, fontSize = RafeeqType.body)
                        if (!durationLabel.isNullOrBlank()) {
                            Text(durationLabel, color = p.brandText, fontSize = RafeeqType.caption)
                        }
                        Text(endTime, color = p.onCardText, fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold)
                        Text(toPlace, color = p.mutedText, fontSize = RafeeqType.body)
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f).widthIn(min = 72.dp)) {
                            Text(
                                startTime, fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold, color = p.onCardText,
                            )
                            Text(fromPlace, fontSize = RafeeqType.caption, color = p.mutedText)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (!durationLabel.isNullOrBlank()) {
                                Text(
                                    durationLabel, fontSize = RafeeqType.caption,
                                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                    color = p.mutedText,
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(p.brand))
                                Box(Modifier.weight(1f).height(2.dp).background(p.brand))
                                Box(Modifier.size(6.dp).clip(CircleShape).background(p.brand))
                            }
                        }
                        Column(Modifier.weight(1f).widthIn(min = 72.dp)) {
                            Text(
                                endTime, fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold, color = p.onCardText,
                            )
                            Text(toPlace, fontSize = RafeeqType.caption, color = p.mutedText)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(modeIcon(mode)),
                    contentDescription = null,
                    tint = p.mutedText,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(RafeeqSpacing.xs))
                Text(
                    statusLabel, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    color = p.mutedText, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.size(RafeeqSpacing.sm))
                Text(priceLabel, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = p.onCardText, modifier = Modifier.weight(0.8f, fill = false))
            }
        }
    }
    // One merged node either way: TalkBack reads title, times, places,
    // status and price as one ticket, not five stops. No hand-written
    // contentDescription duplicating the texts inside.
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { role = Role.Button },
            color = rafeeqCard(), border = border, shape = shape,
        ) { body() }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            color = rafeeqCard(), border = border, shape = shape,
        ) { body() }
    }
}

/** The icon of the vehicle, never of the company: one coach icon covers every coach operator. */
internal fun modeIcon(mode: TripMode): Int = when (mode) {
    TripMode.TRAIN -> eg.rafeeq.app.R.drawable.lucide_train
    // A coach and a city bus are two different vehicles to a person choosing one (main, 19 Dec): the coach keeps
    // Lucide's side-on bus, the city bus takes the front-on one, so the four modes are four shapes.
    TripMode.COACH -> eg.rafeeq.app.R.drawable.lucide_bus
    TripMode.CITY_BUS -> eg.rafeeq.app.R.drawable.lucide_bus_front
    TripMode.METRO -> eg.rafeeq.app.R.drawable.lucide_tram_front
}

/** Open directory row. Keeps touch and TalkBack semantics without nesting another card. */
@Composable
fun DirectoryEntry(onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalRafeeq.current
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = FusionTokens.minTarget)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.sm),
            content = content,
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(
            (if (LocalIsDark.current) p.nightLine else p.line).copy(alpha = .64f)
        ))
    }
}
