package eg.rafeeq.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.mutedText

/**
 * The home's one grid system (Instinct item 3): view mode (HomeScreen) and edit mode (below) render the
 * same tiles from the same sizes in HomeModel.HomeGrid — 2 columns, the first 4 cards big, the rest small.
 * A card's tile never changes shape between the two modes; edit mode only adds the check badge and dragging.
 */

/** View-mode grid: the same tiles as edit mode, tappable, no badge, no drag. */
@Composable
fun HomeCardGrid(cards: List<HomeCard>, big: Boolean, onOpen: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(HomeModel.HomeGrid.spacing)) {
        cards.chunked(HomeModel.HomeGrid.COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(HomeModel.HomeGrid.spacing)) {
                row.forEach { c ->
                    HomeGridTile(c, big, onOpen, Modifier.weight(1f).fillMaxHeight())
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HomeGridTile(c: HomeCard, big: Boolean, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    Surface(
        onClick = { onOpen(c.id) }, shape = RoundedCornerShape(18.dp),
        color = if (dark) p.night2 else Color.White,
        border = BorderStroke(1.dp, if (dark) p.nightLine else p.line), modifier = modifier
    ) {
        HomeGridTileContent(c, big, showCheck = false)
    }
}

/** One tile body, shared by view and edit mode. Big: icon tile on top, then title + desc. Small: icon at the side, then title + desc. */
@Composable
fun HomeGridTileContent(c: HomeCard, big: Boolean, showCheck: Boolean) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val g = HomeModel.HomeGrid
    if (big) Column(Modifier.padding(12.dp).heightIn(min = g.bigMinHeight), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Box(Modifier.size(g.bigIconTile).clip(RoundedCornerShape(12.dp)).background(if (dark) p.brand.copy(alpha = .30f) else p.mint.copy(alpha = .70f)), contentAlignment = Alignment.Center) {
                Icon(painterResource(c.icon), null, tint = if (dark) p.mint else p.nile, modifier = Modifier.size(g.bigIcon))
            }
            if (showCheck) CheckBadge()
        }
        CardText(c)
    } else Row(Modifier.padding(10.dp).heightIn(min = g.smallMinHeight), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Top) { // legacy: icon and badge share one shrink-0 span, so the badge sits next to the icon
            Box(Modifier.size(g.smallIconTile).clip(RoundedCornerShape(12.dp)).background(if (dark) p.brand.copy(alpha = .15f) else p.mintWash), contentAlignment = Alignment.Center) {
                Icon(painterResource(c.icon), null, tint = if (dark) p.mint else p.brand, modifier = Modifier.size(g.smallIcon))
            }
            if (showCheck) CheckBadge()
        }
        Box(Modifier.weight(1f)) { CardText(c) }
    }
}

/**
 * HomeHub.jsx:310-325 edit-mode grid: 2 columns, first 4 are big (min 96dp, icon tile 44/28), the rest small rows (min 56dp, tile 32/15).
 * Every card has a brand border + ring and a check badge. Long press then drag; drop at the nearest card centre (OrderEditor).
 * The drag gesture is NOT verified on a device yet (no emulator here); the layout and the reorder logic are tested.
 */
@Composable
fun EditGrid(cards: List<HomeCard>, onReorder: (List<String>) -> Unit, previewDragId: String? = null) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val haptic = LocalHapticFeedback.current
    val centers = remember { mutableStateMapOf<String, Offset>() }
    var dragId by remember { mutableStateOf(previewDragId) }
    var to by rememberSaveable { mutableStateOf<Int?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    val ids = cards.map { it.id }
    val g = HomeModel.HomeGrid
    Column(verticalArrangement = Arrangement.spacedBy(g.spacing)) {
        cards.chunked(g.COLUMNS).forEachIndexed { rowIdx, row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(g.spacing)) {
                row.forEachIndexed { colIdx, c ->
                    val idx = rowIdx * g.COLUMNS + colIdx
                    val big = idx < g.BIG_COUNT
                    val isTarget = dragId != null && to == idx && dragId != c.id
                    val shape = RoundedCornerShape(18.dp)
                    Box(
                        Modifier.weight(1f).fillMaxHeight()
                            .onGloballyPositioned { val b = it.boundsInRoot(); centers[c.id] = Offset((b.left + b.right) / 2, (b.top + b.bottom) / 2) }
                            .alpha(if (dragId == c.id) .4f else 1f)
                            .clip(shape).background(if (dark) p.night2 else Color.White)
                            .border(BorderStroke(if (isTarget) 2.dp else 1.dp, if (isTarget) p.brand else p.brand), shape)
                            .pointerInput(ids) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { off -> dragId = c.id; to = idx; haptic.performHapticFeedback(HapticFeedbackType.LongPress); pointer = centers[c.id]!! + off - Offset(size.width / 2f, size.height / 2f) },
                                    onDrag = { change, delta ->
                                        change.consume(); pointer += delta
                                        to = OrderEditor.nearest(ids.map { centers[it]?.let { o -> o.x to o.y } }, pointer.x, pointer.y, to ?: idx)
                                    },
                                    onDragEnd = { OrderEditor.drop(ids, c.id, to)?.let(onReorder); dragId = null; to = null },
                                    onDragCancel = { dragId = null; to = null },
                                )
                            }
                    ) {
                        HomeGridTileContent(c, big, showCheck = true)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable private fun CheckBadge() {
    val p = LocalRafeeq.current
    Box(Modifier.size(28.dp).clip(CircleShape).background(p.brand), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.lucide_check), null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

@Composable private fun CardText(c: HomeCard) {
    val dark = LocalIsDark.current
    val p = LocalRafeeq.current
    Column {
        Text(c.title, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
        if (c.desc.isNotEmpty()) Text(c.desc, fontSize = RafeeqType.caption, color = p.mutedText, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), modifier = Modifier.padding(top = 2.dp))
    }
}
