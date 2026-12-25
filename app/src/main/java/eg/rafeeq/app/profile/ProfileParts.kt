package eg.rafeeq.app.profile

import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.selectedOnFill
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/* Ports of PfGroup, PfRow, PfSegment from App.jsx 381-403. */

@Composable fun pfLine() = if (LocalIsDark.current) LocalRafeeq.current.nightLine else LocalRafeeq.current.line
@Composable fun pfInk() = if (LocalIsDark.current) Color.White else LocalRafeeq.current.nile
@Composable fun pfMuted() = eg.rafeeq.app.ui.theme.LocalRafeeq.current.muted
@Composable fun pfCard() = eg.rafeeq.app.ui.theme.rafeeqCard()

@Composable
fun PfGroup(title: String?, modifier: Modifier = Modifier, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        if (title != null) Text(title, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pfMuted())
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(RafeeqRadius.card), color = pfCard(), border = BorderStroke(1.dp, pfLine())) { Column(content = content) }
        if (note != null) Text(note, Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = pfMuted())
    }
}

@Composable
fun PfRow(icon: Int, label: String, onClick: () -> Unit, hint: String? = null, danger: Boolean = false, badge: Int = 0, showChevron: Boolean = true, last: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Column {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(if (danger) (if (dark) Color(0x66881337) else p.failureWash) else if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), null, Modifier.size(20.dp), tint = if (danger) p.danger else if (dark) p.brandLight else p.brand)
            }
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold, color = if (danger) p.danger else pfInk(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                // Three lines, not two (muse, 23 Dec): at 1.3x the two-line cap cut the sentence with «…» - «تنبيهاتك
                // المه…» told the person nothing. A row grows to fit its own words instead.
                if (!hint.isNullOrEmpty()) Text(hint, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = pfMuted(), maxLines = 3)
            }
            if (badge > 0) Text("$badge", Modifier.heightIn(min = 26.dp).clip(RoundedCornerShape(50)).background(p.brand).padding(horizontal = 8.dp).wrapContentHeight(Alignment.CenterVertically), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = Color.White)
            // One row template: icon, title, description, then either the row's own control (a switch) or the
            // chevron that says the row opens something. A row with a switch used to be a different component
            // with no icon and no description, so it did not line up with the rows above and below it.
            if (trailing != null) trailing() else if (showChevron) Icon(
                painterResource(
                    if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl)
                        eg.rafeeq.app.R.drawable.rf_chevron_left
                    else eg.rafeeq.app.R.drawable.rf_chevron_right
                ),
                null, Modifier.size(16.dp), tint = pfInk().copy(alpha = 0.6f)
            )
        }
        if (!last) HorizontalDivider(color = pfLine())
    }
}

/**
 * One permission, one row, one switch (lane A, 22 Dec): the combined
 * «الإشعارات والأذونات» switch read as if notifications were the only
 * permission that mattered, and its state said nothing about location or
 * battery. Tile 48 with a 22 icon, name 15/600, the reason under it at 13,
 * switch at the logical end, 1dp divider between rows — no box in a box.
 * The switch mirrors the system answer the caller read; flipping it (or
 * tapping the row) goes where Android lets the answer change, because the
 * app cannot grant or revoke a permission itself.
 */
@Composable
fun PfPermRow(icon: Int, label: String, reason: String, granted: Boolean, onOpen: () -> Unit, last: Boolean = false) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Column {
        Row(
            // The pill stands over this card and a row cannot scroll out from under it. The reserve sits BEFORE
            // clickable, not after it (main, 23 Dec): padding inside the clickable moved the switch away from the
            // pill but left the tap target running underneath it - the frame still reported two overlapping
            // clickables. Outside, the row ends where the pill starts.
            // `end`, not `absolutePadding(right)`: the reserve belongs to the END side, which is the left one in
            // Arabic, so the absolute form pushed every permission row 72dp to the start and left its icon on a
            // different vertical line from the rows above it (b4-4/b4-6/b4-7).
            // Only the last row keeps the pill's reserve (main, 25 Dec, from the independent review, item 1): the
            // pill stands over the BOTTOM of this card, so reserving 72dp on every row pushed all three switches in
            // from the card's edge while the chevron rows above sat on it - two axes in one screen, and the
            // description squeezed into a narrower column than it needs. The last row still ends where the pill
            // starts; the rows above it now run to the card's own edge like every other row.
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .then(
                    if (last) Modifier.padding(end = eg.rafeeq.app.ui.EdgeClearance.FAB_END_RESERVE_DP.dp)
                    else Modifier,
                )
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(RafeeqRadius.control))
                    .background(if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash),
                contentAlignment = Alignment.Center
            ) { Icon(painterResource(icon), null, Modifier.size(20.dp), tint = if (dark) p.brandLight else p.brand) }
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold, color = pfInk(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(reason, fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), color = pfMuted(), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            // The switch carries the permission's name for TalkBack: the
            // row's texts are separate nodes, so without it the switch
            // announced only its checked state, unnamed.
            // The switch in Rafeeq's own colours (main, 23 Dec: «ازرار ديفولت» was Ahmed's word for these
            // controls). Brand for the on state, the card for the thumb, the muted text and hairline for the off
            // state, so it belongs to the row it sits in instead of to Material.
            Switch(
                checked = granted,
                onCheckedChange = { onOpen() },
                colors = SwitchDefaults.colors(
                    // The thumb is the card's own colour, which is a dark surface in the dark theme — so a checked
                    // switch drew a dark disc inside a green track and read as half-off (Gemini's 48-shot review,
                    // item 17). On dark the thumb is white; light keeps the card.
                    checkedThumbColor = if (dark) androidx.compose.ui.graphics.Color.White else pfCard(),
                    checkedTrackColor = LocalRafeeq.current.brand,
                    checkedBorderColor = LocalRafeeq.current.brand,
                    uncheckedThumbColor = LocalRafeeq.current.mutedText,
                    uncheckedTrackColor = pfCard(),
                    uncheckedBorderColor = pfLine(),
                ),
                modifier = Modifier.semantics { contentDescription = label },
            )
        }
        if (!last) HorizontalDivider(color = pfLine())
    }
}

/** options: (key, label, optional icon). */
@Composable
fun PfSegment(value: String, onChange: (String) -> Unit, options: List<Triple<String, String, Int?>>, trailing: (@Composable () -> Unit)? = null) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.row)).background(if (dark) p.night else p.paper).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (k, l, ic) ->
            val sel = value == k
            // The chosen segment of a segmented control may fill solidly - it is one control, not a row of
            // independent chips - but the fill comes from the selected family, never from the action colour.
            // The segment is the kit button, not a fifth local control (Muse, 22 Dec): 48 floor, radius 13,
            // selected as a state. The track still holds the whole control and its trailing action.
            eg.rafeeq.app.ui.kit.RfAction(
                text = l, onClick = { onChange(k) }, modifier = Modifier.weight(1f),
                family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary, small = true, selected = sel, iconRes = ic,
                // Four equal segments leave a quarter of the width for icon + word, and «تلقائي» was cut there
                // (Ahmed's video, 23 Dec). Stacking gives the word the button's whole width.
                stacked = options.size >= 4,
            )
        }
        // An action that belongs to this control rides inside the track, after a hairline, and never wears the
        // selected fill: it is something to press, not a state you can be in.
        if (trailing != null) {
            Box(Modifier.width(1.dp).height(18.dp).background(if (dark) p.nightLine else p.line))
            trailing()
        }
    }
}

/**
 * How tall a profile sheet may get: a fraction of the screen, not a fixed 640dp (plan 4.2). The fixed number was
 * generous on a 360dp-wide phone and a band of empty panel on a tall one, and the host capped it a second time —
 * two owners of one height. 82% leaves the status bar and a strip of the screen visible above the sheet, which is
 * what makes it read as a sheet rather than a new page.
 */
@Composable
fun pfSheetMaxHeight(): androidx.compose.ui.unit.Dp =
    (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.82f).dp

/** The sheet panel itself (rendered directly in screenshot tests). */
@Composable
fun PfSheetPanel(title: String, onClose: () -> Unit, modifier: Modifier = Modifier, scrollable: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    val scrollState = androidx.compose.foundation.rememberScrollState()
    Surface(modifier.fillMaxWidth().heightIn(max = pfSheetMaxHeight()), shape = RoundedCornerShape(topStart = RafeeqRadius.sheet, topEnd = RafeeqRadius.sheet), color = pfCard()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp).size(width = 40.dp, height = 6.dp).clip(RoundedCornerShape(50)).background(if (dark) p.nightLine else p.hairlineSoft))
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).padding(end = 8.dp), fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = pfInk(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Box(
                    Modifier.size(48.dp)
                        .semantics(mergeDescendants = true) { contentDescription = HomeProfileChrome.tr("إغلاق") }
                        .clickable(role = Role.Button, onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(if (dark) p.night else p.paper),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(painterResource(eg.rafeeq.app.R.drawable.rf_x), null, Modifier.size(16.dp), tint = p.mutedText)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Box {
                Column(
                    Modifier.let { if (scrollable) it.verticalScroll(scrollState) else it }
                        // 24dp of breath under the last row, not 96 (P3 item 18): the 96 was a
                        // FAB clearance inside a dialog the pill never enters, so a short sheet
                        // ended in a ~90dp void under its last row. The fade below still says
                        // more sits under the fold while the sheet can scroll.
                        .padding(bottom = 24.dp),
                    content = content
                )
                // Bottom fade while more content sits below, so the last
                // visible row never looks like the end of the sheet.
                if (scrollable && scrollState.canScrollForward) {
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(40.dp)
                            .background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    listOf(Color.Transparent, pfCard())
                                )
                            )
                    )
                }
            }
        }
    }
}

@Composable
fun PfSheet(open: Boolean, title: String, onClose: () -> Unit, scrollable: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    if (!open) return
    // decorFitsSystemWindows = false (Ahmed, 22 Dec: «وزرار حفظ متقطع تحت حرف الشاشة»): inside a Dialog the
        // window insets read as zero unless the window stops fitting them itself, so statusBarsPadding() and
        // navigationBarsPadding() below were no-ops and the panel's last row sat under the gesture area.
        androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // The sheet window is edge-to-edge: without these two the panel sat against the status
        // bar at the top and its last row (the domain line) slid under the navigation bar
        // (Muse, 2026-12-19: «شيت المصادر لازق بشريط النظام والدومين متغطي»). Insets go on the
        // host box, so a tall panel is measured inside the bars instead of under them, and the
        // panel keeps its own 32dp bottom breathing space above the gesture area.
        // Clickable before the insets, so a tap anywhere outside the panel —
        // including over the status and navigation bars — still closes the
        // sheet. The insets only move the panel; they must not shrink the
        // dismiss area, or the sheet traps the user (main, 2026-12-19).
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onClose).statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.BottomCenter) {
            // The panel owns its own maximum now; a second cap here only fought it.
            PfSheetPanel(title, onClose, Modifier.clickable(enabled = false) {}, scrollable = scrollable, content = content)
        }
    }
}
