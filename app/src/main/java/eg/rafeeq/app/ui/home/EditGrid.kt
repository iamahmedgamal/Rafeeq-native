package eg.rafeeq.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import eg.rafeeq.app.storage.HomeLayout
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.core.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import eg.rafeeq.app.i18n.HomeProfileChrome
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * The home's one grid system: equal tile heights, normally 3 columns, icon + title,
 * no description (Instinct: 2-col with desc = 7 rows; description lives on
 * the section screen). View mode and edit mode render the same tiles from
 * the same sizes in HomeModel.HomeGrid; edit mode adds selection
 * and dragging. Identity tints only; icon never overlaps the label.
 */

/** View-mode grid: equal tiles, tappable, no badge, no drag; a short last row stretches full width. */
@Composable
fun HomeCardGrid(cards: List<HomeCard>, onOpen: (String) -> Unit,
    layout: HomeLayout = HomeLayout(), onOptions: ((String) -> Unit)? = null, optionsLabel: String? = null) {
    val g = HomeModel.HomeGrid
    // The column count follows the width and the font scale (review v4): the view grid needs the same value the
    // edit grid uses, and it was referenced here without being declared.
    val columns = gridColumns()
    val labelSize = rememberGridLabelSize(cards, columns)
    Column(verticalArrangement = Arrangement.spacedBy(g.spacing)) {
        layout.rows(cards, columns) { it.id }.forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(g.spacing)) {
                row.forEach { c -> HomeGridTile(c, onOpen, labelSize, Modifier.weight(1f).fillMaxHeight(), onOptions, optionsLabel, c.id in layout.pinned) }
                // No filler spacers (P3 item 4, 22 Dec): a short last row stretches its tiles across the
                // full width (one tile = one wide tile, two = half width each) instead of leaving empty
                // thirds beside them. Edit mode below keeps its equal cells for dragging.
            }
        }
    }
}


/**
 * The one size every grid tile's label draws at.
 *
 * The room is the screen width minus the grid's own tokens - a number the caller knows before layout - and the size
 * itself comes from the shared rule in [eg.rafeeq.app.ui.kit.rememberFittedLabelSize]. The first attempt measured
 * inside each tile from a BoxWithConstraints width while the row is measured with IntrinsicSize.Max: the app hung
 * its UI thread and never came back after a relaunch (67bfa19f, bisected against 822e9e69 with the same harness).
 */
@Composable
private fun gridColumns(): Int = HomeLayoutRules.columns(
    androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp,
    androidx.compose.ui.platform.LocalDensity.current.fontScale,
)

@Composable
private fun rememberGridLabelSize(cards: List<HomeCard>, columns: Int): Float {
    val g = HomeModel.HomeGrid
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val room = remember(screenWidthDp, density, columns, g.spacing) {
        val outer = with(density) { (RafeeqSpacing.lg * 2 + g.spacing * (columns - 1)).toPx() }
        val tile = (with(density) { screenWidthDp.dp.toPx() } - outer) / columns
        (tile - with(density) { (RafeeqSpacing.sm * 2).toPx() }).coerceAtLeast(1f)
    }
    return eg.rafeeq.app.ui.kit.rememberFittedLabelSize(
        texts = cards.map { it.title },
        roomPx = room,
        style = androidx.compose.material3.LocalTextStyle.current.copy(
            fontWeight = FontWeight.Bold,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        ),
        startSp = RafeeqType.caption.value,
        maxLines = 2,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeGridTile(c: HomeCard, onOpen: (String) -> Unit, labelSize: Float, modifier: Modifier,
                         onOptions: ((String) -> Unit)?, optionsLabel: String?, pinned: Boolean) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(HomeModel.HomeGrid.radius)
    val press = remember(c.id) { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val held by press.collectIsPressedAsState()
    val reducePress = eg.rafeeq.app.ui.kit.RafeeqMotion.reduced()
    val scale by animateFloatAsState(
        if (held && !reducePress) .97f else 1f,
        eg.rafeeq.app.ui.kit.RafeeqMotion.spec(115),
        label = "home press",
    )
    // «الأفق» (30 Dec): the tile is the door, with no card around it. A pinned section keeps its ring, on the tile.
    Box(modifier.graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(shape)
        .then(if (pinned) Modifier.border(1.dp, if (dark) p.mint else p.brand, shape) else Modifier)
        .combinedClickable(
            interactionSource = press,
            indication = androidx.compose.foundation.LocalIndication.current,
            role = androidx.compose.ui.semantics.Role.Button,
            onClick = { onOpen(c.id) },
            onLongClickLabel = optionsLabel,
            onLongClick = onOptions?.let { action -> { action(c.id) } },
        )
    ) {
        HomeGridTileContent(c, showCheck = false, labelSize = labelSize)
    }
}

/** One tile body, shared by view and edit mode: icon tile on top, title under, centred. */
@Composable
fun HomeGridTileContent(c: HomeCard, showCheck: Boolean, labelSize: Float) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val g = HomeModel.HomeGrid
    val urgent = c.id == "emergency"
    Box(Modifier.fillMaxWidth().heightIn(min = g.minHeight).padding(RafeeqSpacing.sm)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            Box(Modifier.size(eg.rafeeq.app.ui.kit.Hz.tile).clip(RoundedCornerShape(eg.rafeeq.app.ui.kit.Hz.tileRadius)).background(if (urgent) p.emergency.copy(alpha = if (dark) .32f else .10f) else eg.rafeeq.app.ui.kit.Hz.surface2), contentAlignment = Alignment.Center) {
                Icon(painterResource(c.icon), null, tint = if (urgent) { if (dark) Color.White else p.emergency } else eg.rafeeq.app.ui.kit.Hz.iconInk, modifier = Modifier.size(24.dp))
            }
            // Two caption lines reserved on every tile, not just allowed (main, 22 Dec, list item 4): with only
            // maxLines = 2 a one-line label made its row shorter than the row above it, so at 1.3x - where more
            // labels wrap - the first row stood taller than the second and the grid lost its alignment. minLines
            // makes every tile the same height whatever its label does, which is the equality the grid is for.
            // The size the grid computed for its widest label: two lines hold every title at it, so the ellipsis
            // below is unreachable and the reserved second line keeps every row the same height.
            Text(c.title, fontSize = labelSize.sp, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile,
                lineHeight = RafeeqType.lineHeight(labelSize.sp), textAlign = TextAlign.Center, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (showCheck) Box(Modifier.align(Alignment.TopEnd)) { CheckBadge() }
    }
}

/**
 * Edit-mode grid: tap the source then its destination, or drag.
 * Long press then drag; drop at the nearest card centre (OrderEditor).
 */
@Composable
fun EditGrid(cards: List<HomeCard>, onReorder: (List<String>) -> Unit, previewDragId: String? = null,
    scroll: ScrollState? = null, viewport: Rect = Rect.Zero, layout: HomeLayout = HomeLayout()) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val haptic = LocalHapticFeedback.current
    val ids = cards.map { it.id }
    var picked by remember(ids) { mutableStateOf<String?>(null) }
    val columns = gridColumns()
    val centers = remember(ids) { mutableStateMapOf<String, Offset>() }
    var dragId by remember(ids, columns, layout.wide) { mutableStateOf(previewDragId) }
    var to by remember(ids) { mutableStateOf<Int?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var width by remember { mutableFloatStateOf(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val save by rememberUpdatedState(onReorder)
    val reduceMotion = eg.rafeeq.app.ui.kit.RafeeqMotion.reduced()
    val tilt = if (reduceMotion) {
        remember { mutableFloatStateOf(0f) }
    } else {
        val wobble = rememberInfiniteTransition(label = "edit sections")
        wobble.animateFloat(-.85f, .85f, infiniteRepeatable(
            tween(185, easing = FastOutSlowInEasing), RepeatMode.Reverse
        ), label = "lift")
    }
    fun target() {
        to = OrderEditor.nearest(ids.map { centers[it]?.let { o -> o.x to o.y } }, pointer.x, pointer.y, to ?: 0)
    }
    // Root coordinates remain stable as the parent scrolls. Offscreen centres must
    // not be clipped to the viewport or several rows would share the same target.
    LaunchedEffect(dragId, scroll, viewport, ids, columns) {
        if (dragId == null || scroll == null || viewport.height <= 0f || previewDragId != null) return@LaunchedEffect
        val band = with(density) { 64.dp.toPx() }
        val speed = with(density) { 540.dp.toPx() }
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = (now - last).coerceAtMost(40_000_000L) / 1_000_000_000f
            last = now
            val direction = HomeLayoutRules.edgeSpeed(pointer.y - viewport.top, viewport.height, band)
            if (direction != 0f) scroll.scrollBy(direction * speed * dt)
            target()
        }
    }
    val g = HomeModel.HomeGrid
    val labelSize = rememberGridLabelSize(cards, columns)
    Text(
        if (picked == null) HomeProfileChrome.tr("اختار قسم، وبعدها اضغط على مكانه الجديد. أو اضغط مطوّل واسحبه.")
        else HomeProfileChrome.tr("اضغط على المكان الجديد، أو على نفس القسم عشان تلغي."),
        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        color = if (dark) p.mint else p.nile,
    )
    Box(Modifier.fillMaxWidth().onGloballyPositioned { origin = it.positionInRoot() }) {
    Column(verticalArrangement = Arrangement.spacedBy(g.spacing)) {
        layout.rows(cards, columns) { it.id }.forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(g.spacing)) {
                row.forEach { c ->
                    val idx = ids.indexOf(c.id)
                    var handle by remember { mutableStateOf(Offset.Zero) }
                    var sizePx by remember { mutableStateOf(Offset.Zero) }
                    fun Modifier.dragSection(immediate: Boolean) = pointerInput(ids, columns, immediate, layout.wide, c.id) {
                        var ownsDrag = false
                        val start: (Offset) -> Unit = { off ->
                            ownsDrag = true
                            picked = null
                            dragId = c.id
                            to = idx
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val top = (centers[c.id] ?: Offset.Zero) - sizePx / 2f
                            pointer = (if (immediate) handle else top) + off
                            grab = pointer - top
                            width = sizePx.x
                        }
                        val move: (androidx.compose.ui.input.pointer.PointerInputChange, Offset) -> Unit = { change, delta ->
                            change.consume()
                            pointer += delta
                            target()
                        }
                        val finish: () -> Unit = {
                            if (ownsDrag && dragId == c.id) {
                                ownsDrag = false
                                OrderEditor.drop(ids, c.id, to)?.let(save)
                                dragId = null
                                to = null
                            }
                        }
                        val cancel: () -> Unit = {
                            if (ownsDrag && dragId == c.id) {
                                ownsDrag = false; dragId = null; to = null }
                        }
                        if (immediate) detectDragGestures(onDragStart = start, onDragEnd = finish, onDragCancel = cancel, onDrag = move)
                        else detectDragGesturesAfterLongPress(onDragStart = start, onDragEnd = finish, onDragCancel = cancel, onDrag = move)
                    }
                    val isTarget = (dragId != null && to == idx && dragId != c.id) || picked == c.id
                    val shape = RoundedCornerShape(g.radius)
                    Box(
                        Modifier.weight(1f).fillMaxHeight()
                            .onGloballyPositioned {
                                sizePx = Offset(it.size.width.toFloat(), it.size.height.toFloat())
                                centers[c.id] = it.positionInRoot() + sizePx / 2f
                            }
                            .graphicsLayer {
                                rotationZ = if (dragId != null || picked != null) 0f
                                    else if (idx % 2 == 0) tilt.value else -tilt.value
                            }
                            .alpha(if (dragId == c.id) .4f else 1f)
                            .clip(shape).background(if (isTarget) {
                                if (dark) p.brand.copy(alpha = .32f) else p.mintWash
                            } else eg.rafeeq.app.ui.theme.rafeeqCard())
                            .border(BorderStroke(if (isTarget) 2.dp else 1.dp,
                                if (isTarget) { if (dark) p.mint else p.brand }
                                else if (dark) p.nightLine else p.line), shape)
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                                val (selection, order) = HomeLayoutRules.tap(ids, picked, c.id)
                                picked = selection
                                order?.let(onReorder)
                            }
                            .semantics(mergeDescendants = true) {
                                selected = picked == c.id
                                customActions = buildList {
                                    if (idx > 0) add(CustomAccessibilityAction(HomeProfileChrome.tr("قدّم القسم في الترتيب")) {
                                        OrderEditor.move(ids, c.id, -1)?.let(onReorder) != null
                                    })
                                    if (idx < ids.lastIndex) add(CustomAccessibilityAction(HomeProfileChrome.tr("أخّر القسم في الترتيب")) {
                                        OrderEditor.move(ids, c.id, 1)?.let(onReorder) != null
                                    })
                                }
                            }
                            .dragSection(false)
                    ) {
                        HomeGridTileContent(c, showCheck = false, labelSize = labelSize)
                        // Visible drag handle: long-press alone was undiscoverable.
                        Box(
                            Modifier.align(Alignment.TopStart).size(48.dp)
                                .onGloballyPositioned { handle = it.positionInRoot() }
                                .dragSection(true)
                                .padding(start = 3.dp, top = 3.dp, end = 25.dp, bottom = 25.dp)
                                .clip(CircleShape).background(if (dark) p.nightLine else p.mintWash)
                                .semantics { contentDescription = HomeProfileChrome.tr("اسحب للترتيب") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(painterResource(if (picked == c.id) R.drawable.rf_check else R.drawable.rf_chevrons_up_down), null, tint = if (dark) p.mint else p.nile, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
    // Paint above all rows without moving the touch receiver under the finger.
    val lifted = cards.firstOrNull { it.id == dragId }
    if (lifted != null && width > 0f && previewDragId == null) {
        Box(Modifier.width(with(density) { width.toDp() })
            .align(androidx.compose.ui.AbsoluteAlignment.TopLeft)
            .graphicsLayer {
                val delta = pointer - grab - origin
                translationX = delta.x
                translationY = delta.y - 8.dp.toPx()
                shadowElevation = 8.dp.toPx()
                shape = RoundedCornerShape(g.radius)
            }
            .clearAndSetSemantics { }
            .clip(RoundedCornerShape(g.radius))
            .background(eg.rafeeq.app.ui.theme.rafeeqCard())
            .border(2.dp, if (dark) p.mint else p.brand, RoundedCornerShape(g.radius))) {
            HomeGridTileContent(lifted, showCheck = false, labelSize = labelSize)
        }
    }
    }
}

@Composable private fun CheckBadge() {
    val p = LocalRafeeq.current
    // Eye + check, named: the badge means «shown on home», not «selected».
    Row(
        Modifier.height(24.dp).clip(RoundedCornerShape(50)).background(p.brand)
            .semantics { contentDescription = HomeProfileChrome.tr("ظاهر في الرئيسية") }
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(painterResource(R.drawable.rf_eye), null, tint = Color.White, modifier = Modifier.size(12.dp))
        Icon(painterResource(R.drawable.rf_check), null, tint = Color.White, modifier = Modifier.size(12.dp))
    }
}
