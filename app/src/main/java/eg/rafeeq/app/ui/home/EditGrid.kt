package eg.rafeeq.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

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
    var to by remember { mutableStateOf<Int?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    val ids = cards.map { it.id }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        cards.chunked(2).forEachIndexed { rowIdx, row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEachIndexed { colIdx, c ->
                    val idx = rowIdx * 2 + colIdx
                    val big = idx < 4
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
                        if (big) Column(Modifier.padding(12.dp).heightIn(min = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(if (dark) p.brand.copy(alpha = .30f) else p.mint.copy(alpha = .70f)), contentAlignment = Alignment.Center) {
                                    Icon(painterResource(c.icon), null, tint = if (dark) p.mint else p.nile, modifier = Modifier.size(28.dp))
                                }
                                CheckBadge()
                            }
                            CardText(c)
                        } else Row(Modifier.padding(10.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.Top) { // legacy: icon and badge share one shrink-0 span, so the badge sits next to the icon
                                Box(Modifier.size(32.dp).clip(RoundedCornerShape(12.dp)).background(if (dark) p.brand.copy(alpha = .15f) else p.mintWash), contentAlignment = Alignment.Center) {
                                    Icon(painterResource(c.icon), null, tint = if (dark) p.mint else p.brand, modifier = Modifier.size(15.dp))
                                }
                                CheckBadge()
                            }
                            Box(Modifier.weight(1f)) { CardText(c) }
                        }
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
        Text(c.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile, lineHeight = 19.sp)
        if (c.desc.isNotEmpty()) Text(c.desc, fontSize = 12.sp, color = if (dark) Color(0xFF94A3B8) else Color(0xFF64748B), lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
    }
}
