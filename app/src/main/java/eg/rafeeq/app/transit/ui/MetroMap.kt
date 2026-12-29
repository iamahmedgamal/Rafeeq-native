package eg.rafeeq.app.transit.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.transit.MetroMapPixels
import eg.rafeeq.app.transit.T
import eg.rafeeq.app.transit.TransitRepo
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.util.HamzaFix
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * Official-style Cairo metro + Capital Train map (2676x4000, Arabic/English
 * station names on the artwork itself). It sat unused in drawable-nodpi;
 * Ahmed's call (17 Dec 2026): use it as a real screen or delete it. The
 * low-resolution duplicate (cairo_metro_map_2024.jpg, 685x1024, same
 * artwork) was deleted instead — at phone width its station names are
 * unreadable, and keeping both cost 221KB for nothing.
 *
 * Zoom is pinch + pan + double-tap. Station search marks the station on
 * the artwork and centres it, using the documented station-to-pixel
 * positions transferred from the web overlay (MetroMapPixels — hand-placed
 * on this same byte-identical drawing, never guessed). A station the
 * drawing does not mark (line 4) gets no marker and says so plainly.
 * Search also sets the station as boarding/alighting so the route
 * calculator above does the rest.
 */

/**
 * Search folding for station names: people type «امبابة» and «الاوبرا»
 * without hamza and «حدايق» with ي, while the data carries «إمبابة»,
 * «الأوبرا» and «حدائق». Folding both sides the same way (hamza forms to
 * bare alef, ة/ه, ى/ي, ؤ/و, ئ/ي, diacritics and tatweel dropped) makes
 * the plain contains() below match what was actually typed.
 */
internal fun foldStationName(s: String): String {
    val out = StringBuilder(s.length)
    for (c in s) {
        when (c) {
            'إ', 'أ', 'آ', 'ٱ' -> out.append('ا')
            'ة' -> out.append('ه')
            'ى', 'ئ' -> out.append('ي')
            'ؤ' -> out.append('و')
            'ـ' -> Unit // tatweel
            in 'ً'..'ٟ', 'ٰ' -> Unit // diacritics
            else -> out.append(c.lowercaseChar())
        }
    }
    return out.toString()
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun MetroMapDialog(
    repo: TransitRepo,
    onPickFrom: (String) -> Unit,
    onPickTo: (String) -> Unit,
    onClose: () -> Unit,
) {
    var q by rememberSaveable { mutableStateOf("") }
    // Station marked on the artwork; null = nothing marked yet.
    var marked by rememberSaveable { mutableStateOf<String?>(null) }
    // Tapping "mark" again on the same station recentres it after a pan.
    var markRequest by rememberSaveable { mutableIntStateOf(0) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(ctx) { ctx.getSharedPreferences("rfq_metro_prefs", android.content.Context.MODE_PRIVATE) }
    var savedTrips by remember { mutableStateOf(eg.rafeeq.app.transit.MetroSavedTripsStore.parse(prefs.getString(eg.rafeeq.app.transit.MetroSavedTripsStore.KEY, null))) }
    var draftFrom by rememberSaveable { mutableStateOf<String?>(null) }
    fun persistTrips(next: List<eg.rafeeq.app.transit.MetroSavedTripsStore.Trip>) {
        savedTrips = next
        prefs.edit().putString(eg.rafeeq.app.transit.MetroSavedTripsStore.KEY, eg.rafeeq.app.transit.MetroSavedTripsStore.encode(next)).apply()
    }
    // repo is stable for the dialog's life; keying on repo.metroStations
    // rebuilt the list (and re-ran the filter) on every recomposition,
    // because the accessor constructs a fresh list per call.
    val results = remember(q, repo) {
        val needle = foldStationName(T.trim(q))
        if (needle.isEmpty()) emptyList()
        else repo.metroStations.filter {
            foldStationName(T.strOr(it["name"])).contains(needle) ||
                eg.rafeeq.app.search.SearchAliases.latinName(T.strOr(it["name"])).lowercase().contains(needle)
        }.take(8)
    }
    val pal = LocalRafeeq.current
    Dialog(onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(pal.cardSurface)
                .statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Bold(TransitServicesChrome.tr("خريطة المترو"), 16, modifier = Modifier.weight(1f), maxLines = 2)
                Spacer(Modifier.width(8.dp))
                SmallButton(TransitServicesChrome.tr("إغلاق"), onClose)
            }
            // No station data in this build means no search box promising
            // one; the artwork itself is still fully usable.
            if (savedTrips.isNotEmpty() || draftFrom != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (savedTrips.isNotEmpty()) {
                        Muted(TransitServicesChrome.tr("مشاويري المتكررة"))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            savedTrips.forEach { trip ->
                                val title = if (trip.label.isNotEmpty()) "${trip.label}: ${trip.from} ← ${trip.to}" else "${trip.from} ← ${trip.to}"
                                eg.rafeeq.app.ui.kit.RfChip(text = title, selected = false) {
                                    onPickFrom(trip.from); onPickTo(trip.to); onClose()
                                }
                            }
                        }
                    }
                    draftFrom?.let { start ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Muted(TransitServicesChrome.tr("نقطة البداية: {s} — اختر محطة الوصول لحفظ المشوار", mapOf("s" to start)))
                            SmallButton(TransitServicesChrome.tr("إلغاء"), onClick = { draftFrom = null })
                        }
                    }
                }
            }
            if (repo.metroStations.isNotEmpty()) {
                SearchField(q, { q = it }, TransitServicesChrome.tr("ابحث عن محطة في الخريطة..."))
                if (q.isNotBlank()) {
                    if (results.isEmpty()) Muted(TransitServicesChrome.tr("مفيش محطة بالاسم ده."))
                    LazyColumn(Modifier.heightIn(max = 220.dp)) {
                        items(results, key = { T.strOr(it["name"]) }) { s ->
                            val name = T.strOr(s["name"])
                            // Name on its own row, actions under it: side by
                            // side, the two 44dp buttons squeezed the name
                            // into a sliver at 320dp / enlarged font.
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    T.jlist(s["lines"]).forEach { Dot(lineColorOf(it as? String)) }
                                    Bold(HamzaFix.fixHamza(name) ?: name, 12, modifier = Modifier.weight(1f), maxLines = 2)
                                    if (T.jlist(s["lines"]).size > 1) SoftPill(TransitServicesChrome.tr("محطة تبادلية"))
                                }
                                // FlowRow: three 44dp buttons wrap instead of
                                // squeezing at 320dp / enlarged font.
                                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    SmallButton(TransitServicesChrome.tr("ركوب من هنا"), { draftFrom = name; onPickFrom(name) })
                                    SmallButton(TransitServicesChrome.tr("نزول هنا"), { draftFrom?.let { f -> if (f != name) persistTrips(eg.rafeeq.app.transit.MetroSavedTripsStore.add(savedTrips, f, name)) }; onPickTo(name) }, filled = true)
                                    // Only a station the drawing actually marks
                                    // can be marked; line 4 says so instead of
                                    // getting an invented point.
                                    if (MetroMapPixels.stationPixel(name) != null) {
                                        SmallButton(TransitServicesChrome.tr("علّمها على الخريطة"), { marked = name; markRequest++ })
                                    }
                                }
                                if (MetroMapPixels.stationPixel(name) == null) {
                                    Muted(TransitServicesChrome.tr("الرسمة دي مش بتحدد المحطة دي."))
                                }
                            }
                        }
                    }
                }
            }
            Muted(TransitServicesChrome.tr("الخريطة اللي تحت مرسومة ومرفوعة من المستخدم، مش صادرة من مشغّل المترو."))
            ZoomableMetroMap(Modifier.fillMaxWidth().weight(1f), marked, markRequest)
            Muted(TransitServicesChrome.tr("كبّر بإصبعين وحرّك الخريطة، أو اضغط مرتين للتكبير والتصغير."))
        }
    }
}

@Composable
private fun ZoomableMetroMap(modifier: Modifier = Modifier, marked: String? = null, markRequest: Int = 0) {
    var scale by rememberSaveable { mutableFloatStateOf(1f) }
    // Offset saved alongside scale: scale alone survived closing the
    // dialog, so it reopened zoomed to 6x on the map's centre.
    var offsetX by rememberSaveable { mutableFloatStateOf(0f) }
    var offsetY by rememberSaveable { mutableFloatStateOf(0f) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    fun clamp(next: Offset, atScale: Float): Offset {
        // The artwork is taller than wide and fitted inside the box, so the
        // pan range grows with (scale - 1) on both axes. Clamping to half
        // the box times that keeps the map from being flung off-screen.
        val maxX = boxSize.width * (atScale - 1f) / 2f
        val maxY = boxSize.height * (atScale - 1f) / 2f
        return Offset(next.x.coerceIn(-maxX, maxX), next.y.coerceIn(-maxY, maxY))
    }
    fun setOffset(next: Offset) { offsetX = next.x; offsetY = next.y }

    // Marking a station centres it at a readable zoom, once per marking:
    // keying on boxSize alone would snap the map back whenever the search
    // results change the box height after the user has panned away.
    var focusedRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(marked, markRequest, boxSize) {
        if (marked != null && markRequest != focusedRequest && boxSize != IntSize.Zero) {
            val fit = minOf(
                boxSize.width.toFloat() / MetroMapPixels.WIDTH,
                boxSize.height.toFloat() / MetroMapPixels.HEIGHT,
            )
            val focus = MetroMapPixels.focusOffset(
                marked,
                MetroMapPixels.WIDTH * fit,
                MetroMapPixels.HEIGHT * fit,
                2.5f,
            )
            if (focus != null) {
                scale = 2.5f
                setOffset(clamp(Offset(focus.first, focus.second), scale))
                focusedRequest = markRequest
            }
        }
    }

    // Full resolution is the point (station names must stay readable when
    // zoomed), but a 2676x4000 ARGB bitmap is ~42MB. RGB_565 halves that
    // with no visible loss on flat map artwork.
    val map = rememberMetroBitmap(sampleSize = 1)
    // Where the finger is, while it is down. Null the rest of the time.
    var pressAt by remember { mutableStateOf<Offset?>(null) }
    val pressRing = LocalRafeeq.current.brand

    Box(
        modifier
            .clip(RoundedCornerShape(RafeeqRadius.row))
            .background(Color.White)
            .border(1.dp, LocalRafeeq.current.dividerLine, RoundedCornerShape(RafeeqRadius.row))
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 6f)
                    // Re-clamp on zoom-out too: keeping the old offset left
                    // the shrunken map parked off-centre over white.
                    setOffset(clamp(Offset(offsetX, offsetY) + pan, scale))
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    // A tap on the map used to answer only if it was the second one (main, 29 Dec 2026):
                    // the single tap had no handler at all, so a person pressing the map saw nothing and
                    // could not tell a dead map from a slow one. The ring is drawn on the press itself,
                    // inside one frame, so the response never waits for the double-tap timeout.
                    onPress = { at ->
                        pressAt = at
                        tryAwaitRelease()
                        pressAt = null
                    },
                    onTap = { tap ->
                        // A single tap does the one thing a map can do at that point: zoom in toward it,
                        // and never past the ceiling pinch already enforces.
                        if (scale < 2.5f) {
                            scale = 2.5f
                            val p = Offset(tap.x - boxSize.width / 2f, tap.y - boxSize.height / 2f)
                            setOffset(clamp(p * (1f - scale), scale))
                        }
                    },
                    onDoubleTap = { tap ->
                        if (scale > 1f) { scale = 1f; setOffset(Offset.Zero) }
                        else {
                            // Zoom toward the tapped point, not the centre:
                            // the tap sits at p from centre unscaled, and
                            // centre + p*scale + offset must stay at the tap.
                            scale = 2.5f
                            val p = Offset(tap.x - boxSize.width / 2f, tap.y - boxSize.height / 2f)
                            setOffset(clamp(p * (1f - scale), scale))
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val layer = Modifier.fillMaxSize().graphicsLayer(
            scaleX = scale, scaleY = scale,
            translationX = offsetX, translationY = offsetY,
        )
        MetroBitmapContent(map, layer)
        // The press ring lives outside the transformed layer: it marks the point on the glass the finger
        // touched, not a point on the artwork, so it must not scale or pan with the map.
        pressAt?.let { at ->
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(pressRing.copy(alpha = 0.18f), radius = 22.dp.toPx(), center = at)
                drawCircle(pressRing, radius = 22.dp.toPx(), center = at, style = Stroke(width = 2.dp.toPx()))
            }
        }
        // Marker on the marked station's documented point, in the same
        // transformed layer as the artwork so pinch/pan carry it along.
        // Coordinates are image pixels scaled by the fit factor that
        // ContentScale.Fit applies, centred in the box — the same point
        // the web overlay circles (r=30, stroke=12 image pixels).
        val pixel = marked?.let { MetroMapPixels.stationPixel(it) }
        if (pixel != null && boxSize != IntSize.Zero) {
            Canvas(layer) {
                val fit = minOf(
                    size.width / MetroMapPixels.WIDTH,
                    size.height / MetroMapPixels.HEIGHT,
                )
                val centre = Offset(
                    (size.width - MetroMapPixels.WIDTH * fit) / 2f + pixel.x * fit,
                    (size.height - MetroMapPixels.HEIGHT * fit) / 2f + pixel.y * fit,
                )
                drawCircle(Color.White, radius = 30f * fit, center = centre)
                drawCircle(
                    Color(0xFF0A7D4F), radius = 30f * fit, center = centre,
                    style = Stroke(width = 12f * fit),
                )
            }
        }
    }
}

/** Preview card inside the metro tab: the map itself, tappable to open full-screen. */
@Composable
internal fun MetroMapPreview(onOpen: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Bold(TransitServicesChrome.tr("خريطة المترو"), 12)
        Box(
            Modifier.fillMaxWidth().height(320.dp)
                .clip(RoundedCornerShape(RafeeqRadius.row))
                .background(Color.White)
                .border(1.dp, LocalRafeeq.current.dividerLine, RoundedCornerShape(RafeeqRadius.row))
                .clickable(
                    onClickLabel = TransitServicesChrome.tr("اضغط على الخريطة لتكبيرها والبحث عن محطة."),
                    role = Role.Button,
                    onClick = onOpen,
                ),
            contentAlignment = Alignment.Center,
        ) {
            // Decorative here: the clickable box carries the label, so the
            // image must not announce itself a second time.
            MetroBitmapContent(rememberMetroBitmap(sampleSize = 4), Modifier.fillMaxSize(), decorative = true)
        }
        Muted(TransitServicesChrome.tr("اضغط على الخريطة لتكبيرها والبحث عن محطة."))
    }
}

private class MetroBitmapState(val bitmap: androidx.compose.ui.graphics.ImageBitmap?, val failed: Boolean)

@Composable
private fun MetroBitmapContent(state: MetroBitmapState, modifier: Modifier, decorative: Boolean = false) {
    when {
        state.bitmap != null -> Image(
            state.bitmap,
            contentDescription = if (decorative) null else TransitServicesChrome.tr("خريطة المترو"),
            modifier = modifier,
            contentScale = ContentScale.Fit,
        )
        state.failed -> Muted(TransitServicesChrome.tr("حصلت مشكلة في تحميل القسم ده. جرّب قسم تاني أو ارجع بعد شوية."))
        else -> Muted(TransitServicesChrome.tr("جارٍ التحميل…"))
    }
}

@Composable
private fun rememberMetroBitmap(sampleSize: Int): MetroBitmapState {
    val context = LocalContext.current
    var bitmap by remember(sampleSize) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var failed by remember(sampleSize) { mutableStateOf(false) }
    // Decoding 2676x4000 on the UI thread froze the tab/dialog open; the
    // old painterResource fallback was worse (full ARGB, also on-thread).
    LaunchedEffect(sampleSize) {
        bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                    inSampleSize = sampleSize
                }
                BitmapFactory.decodeResource(context.resources, R.drawable.cairo_metro_map_hires, opts)?.asImageBitmap()
            }.getOrNull()
        }
        if (bitmap == null) failed = true
    }
    return MetroBitmapState(bitmap, failed)
}
