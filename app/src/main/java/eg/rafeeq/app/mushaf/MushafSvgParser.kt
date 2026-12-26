package eg.rafeeq.app.mushaf

import android.util.Xml
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Native SVG parser for the Mushaf ligature pages — no WebView, no new
 * binary dependency. Pure Kotlin + XmlPullParser + Compose [Path].
 *
 * GROUNDED IN THE REAL FILES (not guessed from the SVG spec alone):
 *  - Source: jsDelivr / raw GitHub, pinned commit ae5786ab… (see
 *    [MushafConfig.SVG_CDN_BASE]). Page 1 is 202,859 bytes and starts
 *    `<?xml …?><svg … id="Mushaf_Page_001"` (MUSHAF_PLAN.md §1, probed
 *    2026-12-09).
 *  - Structure (~/workspace/rafeeq-phase1/src/utils/mushafCache.js):
 *    the page is `<svg viewBox="…">` holding `<path d="…">` elements
 *    grouped under `md-page-inner` (the Quran lines) and the ornament
 *    groups `md-non-quranic-header-surah-name`,
 *    `md-non-quranic-header-juz-name`, `md-non-quranic-page-number`;
 *    paths carry `data-surah`. Every path in this dataset is one
 *    "M x,y" followed by relative cubic segments and a close — so the
 *    M/m/L/l/c/C/z core below is the verified hot path.
 *  - The full command set (H/V/S/Q/T/A, absolute + relative) is
 *    implemented anyway, because a future page/edition must not break
 *    the reader — but it is NOT verified against a live sample: the
 *    sample-SVG fetch for this task failed (browser fetch returned no
 *    readable text), so the parser was designed from the React tree's
 *    own path handling plus the SVG spec, and must be checked on a real
 *    device against page 1 before the colours/layout are called final.
 *
 * WHAT IT DOES:
 *  - Walks the XML with XmlPullParser, keeps a stack of group contexts
 *    (inherited `fill`, `fill-opacity`, `opacity`, `transform`, and
 *    `style="fill:…"`), and turns every visible `<path>` (plus the
 *    simple shapes `<rect>/<circle>/<ellipse>/<line>/<polyline>/
 *    <polygon>` as a defensive bonus) into a Compose [Path] with a
 *    resolved ARGB fill.
 *  - Computes the ink bounds (union of the drawn paths' bounds) and a
 *    framed viewBox that mirrors Phase 1's `cropMushafSvg`: the ink box
 *    plus 0.4% padding (the source pages are halves of a printed
 *    spread, so their text block sits ~23 units off centre — framing on
 *    the ink box is what centres the page on a phone); if the ink box
 *    is degenerate or under 10% of the viewBox, it falls back to the
 *    viewBox plus symmetric padding (1.8% / 1.5%). The renderer draws
 *    the framed box, so every page renders at the same scale.
 *
 * LIMITS (honest, by design):
 *  - `<use>` references, `<defs>`/`<clipPath>`/`<mask>` contents and
 *    `<image>` elements are skipped, not resolved. The dataset is
 *    self-contained paths, so this should not bite; if a page ever
 *    arrives that leans on `<use>`, the parser returns the rest of the
 *    page and the gap must be fixed here, not by adding a WebView.
 *  - `stroke` is ignored: the dataset is fill-based. A path with
 *    `fill="none"` and no fill from its ancestors produces no op.
 *  - Fill colours are resolved per path; gradients/patterns
 *    (`fill="url(#…)"`) resolve to null and the path is skipped.
 *  - Arc segments are approximated by cubic Béziers (≤90° each), the
 *    standard SVG approximation — visually identical at page scale.
 */
object MushafSvgParser {

    /** A rectangle in viewBox units. */
    data class SvgRect(val x: Float, val y: Float, val width: Float, val height: Float) {
        val isEmpty: Boolean get() = width <= 0f || height <= 0f
    }

    /** One drawn path with its resolved fill colour (ARGB). */
    data class SvgDrawOp(val path: Path, val fillArgb: Int)

    /** A parsed page: what to draw and which box to frame it in. */
    data class SvgDocument(
        val viewBox: SvgRect,
        val frame: SvgRect,
        val ops: List<SvgDrawOp>
    )

    /**
     * Parses [svgText] into a [SvgDocument], or null when the text is not
     * a usable Mushaf page (no viewBox, no drawable paths, malformed XML).
     * The caller shows its "could not display the page" state on null.
     */
    fun parse(svgText: String): SvgDocument? {
        return try {
            parseInternal(svgText)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseInternal(svgText: String): SvgDocument? {
        if (svgText.length < MushafConfig.MIN_SVG_BYTES) return null
        val parser: XmlPullParser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(svgText))

        var viewBox: SvgRect? = null
        val ops = mutableListOf<SvgDrawOp>()
        var inkMinX = Float.MAX_VALUE
        var inkMinY = Float.MAX_VALUE
        var inkMaxX = -Float.MAX_VALUE
        var inkMaxY = -Float.MAX_VALUE
        var skipDepth = 0

        // Group context stack; the root carries the SVG default (black fill).
        val stack = ArrayDeque<GroupCtx>()
        stack.addLast(GroupCtx(fillArgb = 0xFF000000.toInt(), opacity = 1f, transform = IDENTITY_6))

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name
                    if (skipDepth > 0) {
                        skipDepth++
                    } else if (name == "defs" || name == "clipPath" || name == "mask" ||
                        name == "title" || name == "desc" || name == "metadata" || name == "style"
                    ) {
                        skipDepth = 1
                    } else if (name == "svg") {
                        if (viewBox == null) {
                            viewBox = readViewBox(parser) ?: readSizeBox(parser)
                        }
                        // A nested <svg> behaves like a group for our purposes.
                        stack.addLast(stack.last().copy())
                    } else if (name == "g") {
                        stack.addLast(childCtx(stack.last(), parser))
                    } else if (name == "path" || name == "rect" || name == "circle" ||
                        name == "ellipse" || name == "line" || name == "polyline" ||
                        name == "polygon"
                    ) {
                        val ctx = childCtx(stack.last(), parser)
                        val op = buildOp(parser, name, ctx)
                        if (op != null) {
                            ops.add(op)
                            val b = op.path.getBounds()
                            if (!b.isEmpty) {
                                if (b.left < inkMinX) inkMinX = b.left
                                if (b.top < inkMinY) inkMinY = b.top
                                if (b.right > inkMaxX) inkMaxX = b.right
                                if (b.bottom > inkMaxY) inkMaxY = b.bottom
                            }
                        }
                    }
                    // Anything else (<use>, <image>, …) is ignored: no op.
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name
                    if (skipDepth > 0) {
                        skipDepth--
                    } else if (name == "g" || name == "svg") {
                        if (stack.size > 1) stack.removeLast()
                    }
                }
            }
            event = parser.next()
        }

        val vb = viewBox ?: return null
        if (ops.isEmpty()) return null
        val ink = if (inkMinX <= inkMaxX && inkMinY <= inkMaxY) {
            SvgRect(inkMinX, inkMinY, inkMaxX - inkMinX, inkMaxY - inkMinY)
        } else {
            null
        }
        // CLAMP (2026-12-15, the page left its bottom half empty): a path
        // whose bounds land outside the viewBox - one stray coordinate in a
        // ligature is enough - stretched the ink box past the paper, so the
        // page was fitted into a frame taller than itself and the text ended
        // up in the top half with dead space under it. The ink box is now
        // intersected with the viewBox: no path can frame more than the page
        // it is drawn on.
        val clamped = ink?.let { i ->
            val x1 = maxOf(i.x, vb.x)
            val y1 = maxOf(i.y, vb.y)
            val x2 = minOf(i.x + i.width, vb.x + vb.width)
            val y2 = minOf(i.y + i.height, vb.y + vb.height)
            if (x2 > x1 && y2 > y1) SvgRect(x1, y1, x2 - x1, y2 - y1) else null
        }
        // Frame on the ink box (mirror of Phase 1 cropMushafSvg), with the
        // same fallback when the ink box is not a page.
        val frame = if (clamped != null && clamped.width > vb.width * 0.1f && clamped.height > vb.height * 0.1f) {
            val padX = clamped.width * 0.004f
            val padY = clamped.height * 0.004f
            SvgRect(clamped.x - padX, clamped.y - padY, clamped.width + padX * 2f, clamped.height + padY * 2f)
        } else {
            val padX = vb.width * 0.018f
            val padY = vb.height * 0.015f
            SvgRect(vb.x - padX, vb.y - padY, vb.width + padX * 2f, vb.height + padY * 2f)
        }
        return SvgDocument(viewBox = vb, frame = frame, ops = ops)
    }

    // ---- XML attribute helpers ----------------------------------------------

    private data class GroupCtx(
        val fillArgb: Int?,
        val opacity: Float,
        val transform: FloatArray // 6 values: a b c d e f
    )

    private val IDENTITY_6 = floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f)

    private fun childCtx(parent: GroupCtx, parser: XmlPullParser): GroupCtx {
        val style = parser.getAttributeValue(null, "style")
        val styleMap = parseStyle(style)
        val fillRaw = parser.getAttributeValue(null, "fill") ?: styleMap["fill"]
        var fill = parent.fillArgb
        if (fillRaw != null) {
            fill = parseColor(fillRaw) // "none" / url(#…) -> null: no fill
        }
        val fillOpacity = (parser.getAttributeValue(null, "fill-opacity") ?: styleMap["fill-opacity"])
            ?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f
        val opacity = (parser.getAttributeValue(null, "opacity") ?: styleMap["opacity"])
            ?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f
        val combinedOpacity = parent.opacity * fillOpacity * opacity
        val ownTransform = parseTransform(
            parser.getAttributeValue(null, "transform") ?: styleMap["transform"]
        )
        val transform = if (ownTransform == null) parent.transform
        else multiplyAffine(parent.transform, ownTransform)
        return GroupCtx(fillArgb = fill, opacity = combinedOpacity, transform = transform)
    }

    private fun buildOp(parser: XmlPullParser, name: String, ctx: GroupCtx): SvgDrawOp? {
        val path = when (name) {
            "path" -> {
                val d = parser.getAttributeValue(null, "d") ?: return null
                SvgPathData.parse(d) ?: return null
            }
            "rect" -> shapeRect(parser)
            "circle" -> shapeCircle(parser)
            "ellipse" -> shapeEllipse(parser)
            "line" -> shapeLine(parser)
            "polyline", "polygon" -> shapePoly(parser, closed = name == "polygon")
            else -> return null
        }
        val fill = ctx.fillArgb ?: return null // fill="none" (or url) -> nothing to draw
        val argb = applyOpacity(fill, ctx.opacity)
        if (argb ushr 24 == 0) return null
        val rule = parser.getAttributeValue(null, "fill-rule")
            ?: parser.getAttributeValue(null, "clip-rule")
        path.fillType = if (rule?.trim()?.equals("evenodd", ignoreCase = true) == true) {
            PathFillType.EvenOdd
        } else {
            PathFillType.NonZero
        }
        if (!isIdentity(ctx.transform)) {
            path.transform(Matrix(composeMatrix4x4(ctx.transform)))
        }
        return SvgDrawOp(path = path, fillArgb = argb)
    }

    private fun readViewBox(parser: XmlPullParser): SvgRect? {
        val raw = parser.getAttributeValue(null, "viewBox") ?: return null
        val nums = raw.trim().split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }
        if (nums.size != 4 || nums[2] <= 0f || nums[3] <= 0f) return null
        return SvgRect(nums[0], nums[1], nums[2], nums[3])
    }

    private fun readSizeBox(parser: XmlPullParser): SvgRect? {
        val w = parser.getAttributeValue(null, "width")?.trim()?.removeSuffix("px")?.toFloatOrNull()
        val h = parser.getAttributeValue(null, "height")?.trim()?.removeSuffix("px")?.toFloatOrNull()
        if (w == null || h == null || w <= 0f || h <= 0f) return null
        return SvgRect(0f, 0f, w, h)
    }

    private fun parseStyle(style: String?): Map<String, String> {
        if (style.isNullOrBlank()) return emptyMap()
        val out = mutableMapOf<String, String>()
        for (part in style.split(";")) {
            val kv = part.split(":", limit = 2)
            if (kv.size == 2) out[kv[0].trim().lowercase()] = kv[1].trim()
        }
        return out
    }

    // ---- Colour ---------------------------------------------------------------

    /**
     * Parses an SVG fill colour to ARGB. Returns null for "none",
     * `url(#…)` (gradient/pattern — unsupported) and anything
     * unparseable, so the caller skips the path instead of guessing.
     */
    fun parseColor(raw: String): Int? {
        val s = raw.trim().lowercase()
        if (s.isEmpty() || s == "none" || s.startsWith("url(")) return null
        if (s == "transparent") return 0
        if (s == "currentcolor") return 0xFF000000.toInt()
        if (s.startsWith("#")) {
            val hex = s.substring(1)
            return when (hex.length) {
                3 -> {
                    val r = hex[0].digitToIntOrNull(16) ?: return null
                    val g = hex[1].digitToIntOrNull(16) ?: return null
                    val b = hex[2].digitToIntOrNull(16) ?: return null
                    (0xFF shl 24) or ((r * 17) shl 16) or ((g * 17) shl 8) or (b * 17)
                }
                4 -> {
                    val r = hex[0].digitToIntOrNull(16) ?: return null
                    val g = hex[1].digitToIntOrNull(16) ?: return null
                    val b = hex[2].digitToIntOrNull(16) ?: return null
                    val a = hex[3].digitToIntOrNull(16) ?: return null
                    ((a * 17) shl 24) or ((r * 17) shl 16) or ((g * 17) shl 8) or (b * 17)
                }
                6 -> {
                    val v = hex.toIntOrNull(16) ?: return null
                    (0xFF shl 24) or v
                }
                8 -> {
                    // #rrggbbaa is RGBA; the int the renderer wants is ARGB (build review, 25 Dec). Read as one
                    // long it put the alpha where red belongs, so #ff000080 - half-transparent red - came out blue.
                    val v = hex.toLongOrNull(16) ?: return null
                    (((v and 0xFF) shl 24) or ((v shr 8) and 0xFFFFFF)).toInt()
                }
                else -> null
            }
        }
        if (s.startsWith("rgb")) {
            val inner = s.substringAfter("(").substringBefore(")").split(",")
            if (inner.size < 3) return null
            fun comp(t: String): Int? {
                val v = t.trim()
                return if (v.endsWith("%")) {
                    (v.dropLast(1).toFloatOrNull() ?: return null) * 255f / 100f
                } else {
                    v.toFloatOrNull()
                }?.toInt()?.coerceIn(0, 255)
            }
            val r = comp(inner[0]) ?: return null
            val g = comp(inner[1]) ?: return null
            val b = comp(inner[2]) ?: return null
            val a = if (inner.size >= 4) {
                val av = inner[3].trim()
                if (av.endsWith("%")) {
                    (av.dropLast(1).toFloatOrNull() ?: return null) * 255f / 100f
                } else {
                    (av.toFloatOrNull() ?: return null) * 255f
                }.toInt().coerceIn(0, 255)
            } else 255
            return (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return NAMED_COLORS[s]
    }

    private fun applyOpacity(argb: Int, opacity: Float): Int {
        if (opacity >= 1f) return argb
        val a = ((argb ushr 24) * opacity).toInt().coerceIn(0, 255)
        return (a shl 24) or (argb and 0x00FFFFFF)
    }

    private val NAMED_COLORS: Map<String, Int> = mapOf(
        "black" to 0xFF000000.toInt(),
        "white" to 0xFFFFFFFF.toInt(),
        "red" to 0xFFFF0000.toInt(),
        "green" to 0xFF008000.toInt(),
        "blue" to 0xFF0000FF.toInt(),
        "yellow" to 0xFFFFFF00.toInt(),
        "maroon" to 0xFF800000.toInt(),
        "navy" to 0xFF000080.toInt(),
        "olive" to 0xFF808000.toInt(),
        "purple" to 0xFF800080.toInt(),
        "teal" to 0xFF008080.toInt(),
        "silver" to 0xFFC0C0C0.toInt(),
        "gray" to 0xFF808080.toInt(),
        "grey" to 0xFF808080.toInt(),
        "lime" to 0xFF00FF00.toInt(),
        "aqua" to 0xFF00FFFF.toInt(),
        "fuchsia" to 0xFFFF00FF.toInt(),
        "orange" to 0xFFFFA500.toInt(),
        "brown" to 0xFFA52A2A.toInt(),
        "gold" to 0xFFFFD700.toInt()
    )

    // ---- Transforms (affine, 6 values: x' = a·x + c·y + e; y' = b·x + d·y + f) ----

    private fun isIdentity(m: FloatArray): Boolean =
        m[0] == 1f && m[1] == 0f && m[2] == 0f && m[3] == 1f && m[4] == 0f && m[5] == 0f

    /** Result of applying [b] first, then [a] (SVG transform lists compose left-to-right). */
    private fun multiplyAffine(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
        a[0] * b[0] + a[2] * b[1],
        a[1] * b[0] + a[3] * b[1],
        a[0] * b[2] + a[2] * b[3],
        a[1] * b[2] + a[3] * b[3],
        a[0] * b[4] + a[2] * b[5] + a[4],
        a[1] * b[4] + a[3] * b[5] + a[5]
    )

    private fun composeMatrix4x4(m: FloatArray): FloatArray = floatArrayOf(
        m[0], m[1], 0f, 0f,
        m[2], m[3], 0f, 0f,
        0f, 0f, 1f, 0f,
        m[4], m[5], 0f, 1f
    )

    private fun parseTransform(raw: String?): FloatArray? {
        if (raw.isNullOrBlank()) return null
        var result = IDENTITY_6.copyOf()
        var applied = false
        val fn = Regex("([a-zA-Z]+)\\s*\\(([^)]*)\\)")
        for (match in fn.findAll(raw)) {
            val name = match.groupValues[1]
            val args = match.groupValues[2].trim().split(Regex("[\\s,]+"))
                .filter { it.isNotEmpty() }.mapNotNull { it.toFloatOrNull() }
            val m: FloatArray? = when (name) {
                "translate" -> if (args.isNotEmpty()) {
                    floatArrayOf(1f, 0f, 0f, 1f, args[0], args.getOrNull(1) ?: 0f)
                } else null
                "scale" -> if (args.isNotEmpty()) {
                    val sx = args[0]; val sy = args.getOrNull(1) ?: sx
                    floatArrayOf(sx, 0f, 0f, sy, 0f, 0f)
                } else null
                "rotate" -> if (args.isNotEmpty()) {
                    val rad = Math.toRadians(args[0].toDouble())
                    val cos = cos(rad).toFloat(); val sin = sin(rad).toFloat()
                    val cx = args.getOrNull(1) ?: 0f; val cy = args.getOrNull(2) ?: 0f
                    // rotate about (cx, cy) = T(cx,cy) · R · T(-cx,-cy)
                    val rot = floatArrayOf(cos, sin, -sin, cos, 0f, 0f)
                    val back = floatArrayOf(1f, 0f, 0f, 1f, cx, cy)
                    val fwd = floatArrayOf(1f, 0f, 0f, 1f, -cx, -cy)
                    multiplyAffine(back, multiplyAffine(rot, fwd))
                } else null
                "matrix" -> if (args.size >= 6) {
                    floatArrayOf(args[0], args[1], args[2], args[3], args[4], args[5])
                } else null
                "skewX" -> if (args.isNotEmpty()) {
                    floatArrayOf(1f, 0f, tan(Math.toRadians(args[0].toDouble())).toFloat(), 1f, 0f, 0f)
                } else null
                "skewY" -> if (args.isNotEmpty()) {
                    floatArrayOf(1f, tan(Math.toRadians(args[0].toDouble())).toFloat(), 0f, 1f, 0f, 0f)
                } else null
                else -> null
            }
            if (m != null) {
                result = multiplyAffine(result, m)
                applied = true
            }
        }
        return if (applied) result else null
    }

    // ---- Simple shapes (defensive; the dataset is paths, but a stray rect must not vanish) ----

    private fun num(parser: XmlPullParser, name: String, default: Float = 0f): Float =
        parser.getAttributeValue(null, name)?.trim()?.removeSuffix("px")?.toFloatOrNull() ?: default

    private fun shapeRect(parser: XmlPullParser): Path {
        val x = num(parser, "x"); val y = num(parser, "y")
        val w = num(parser, "width"); val h = num(parser, "height")
        val rx = num(parser, "rx"); val ry = num(parser, "ry", rx)
        val p = Path()
        if (w <= 0f || h <= 0f) return p
        if (rx > 0f || ry > 0f) {
            val rX = minOf(rx, w / 2f); val rY = minOf(ry, h / 2f)
            p.moveTo(x + rX, y)
            p.lineTo(x + w - rX, y)
            p.quadraticBezierTo(x + w, y, x + w, y + rY)
            p.lineTo(x + w, y + h - rY)
            p.quadraticBezierTo(x + w, y + h, x + w - rX, y + h)
            p.lineTo(x + rX, y + h)
            p.quadraticBezierTo(x, y + h, x, y + h - rY)
            p.lineTo(x, y + rY)
            p.quadraticBezierTo(x, y, x + rX, y)
            p.close()
        } else {
            p.moveTo(x, y)
            p.lineTo(x + w, y)
            p.lineTo(x + w, y + h)
            p.lineTo(x, y + h)
            p.close()
        }
        return p
    }

    private fun shapeCircle(parser: XmlPullParser): Path {
        val cx = num(parser, "cx"); val cy = num(parser, "cy"); val r = num(parser, "r")
        return ellipsePath(cx, cy, r, r)
    }

    private fun shapeEllipse(parser: XmlPullParser): Path {
        val cx = num(parser, "cx"); val cy = num(parser, "cy")
        return ellipsePath(cx, cy, num(parser, "rx"), num(parser, "ry"))
    }

    /** Ellipse as four cubic Béziers (kappa approximation). */
    private fun ellipsePath(cx: Float, cy: Float, rx: Float, ry: Float): Path {
        val p = Path()
        if (rx <= 0f || ry <= 0f) return p
        val k = 0.552284749831f
        p.moveTo(cx + rx, cy)
        p.cubicTo(cx + rx, cy + k * ry, cx + k * rx, cy + ry, cx, cy + ry)
        p.cubicTo(cx - k * rx, cy + ry, cx - rx, cy + k * ry, cx - rx, cy)
        p.cubicTo(cx - rx, cy - k * ry, cx - k * rx, cy - ry, cx, cy - ry)
        p.cubicTo(cx + k * rx, cy - ry, cx + rx, cy - k * ry, cx + rx, cy)
        p.close()
        return p
    }

    private fun shapeLine(parser: XmlPullParser): Path {
        val p = Path()
        p.moveTo(num(parser, "x1"), num(parser, "y1"))
        p.lineTo(num(parser, "x2"), num(parser, "y2"))
        return p
    }

    private fun shapePoly(parser: XmlPullParser, closed: Boolean): Path {
        val p = Path()
        val raw = parser.getAttributeValue(null, "points") ?: return p
        val nums = raw.trim().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
            .mapNotNull { it.toFloatOrNull() }
        var i = 0
        var first = true
        while (i + 1 < nums.size) {
            if (first) {
                p.moveTo(nums[i], nums[i + 1]); first = false
            } else {
                p.lineTo(nums[i], nums[i + 1])
            }
            i += 2
        }
        if (closed && !first) p.close()
        return p
    }
}

/**
 * SVG path-data (`d`) parser: M/L/H/V/C/S/Q/T/A/Z, absolute + relative,
 * implicit repetition (a second coordinate pair after M is an implicit L),
 * comma/whitespace/sign-separated numbers.
 *
 * The dataset's real subset is M + relative cubics + close (see
 * mushafCache.js `mushafInkBox`); the rest of the commands exist so a
 * page that uses them still renders instead of failing the whole page.
 * A malformed `d` returns null and the single path is skipped — never
 * the whole page.
 */
internal object SvgPathData {

    fun parse(d: String): Path? {
        if (d.isBlank()) return null
        return try {
            val p = Path()
            val s = Scanner(d)
            var cmd = ' '
            var cx = 0f; var cy = 0f
            var startX = 0f; var startY = 0f
            var prevCubicX2 = 0f; var prevCubicY2 = 0f; var prevWasCubic = false
            var prevQuadX = 0f; var prevQuadY = 0f; var prevWasQuad = false
            var any = false

            while (true) {
                val letter = s.peekLetter()
                if (letter != null) {
                    s.advance()
                    cmd = letter
                    if (cmd == 'Z' || cmd == 'z') {
                        p.close()
                        cx = startX; cy = startY
                        prevWasCubic = false; prevWasQuad = false
                        continue
                    }
                } else if (cmd == ' ') {
                    break
                }
                when (cmd) {
                    'M', 'm' -> {
                        val x = s.number() ?: return null
                        val y = s.number() ?: return null
                        if (cmd == 'm') { cx += x; cy += y } else { cx = x; cy = y }
                        p.moveTo(cx, cy)
                        startX = cx; startY = cy
                        any = true
                        cmd = if (cmd == 'm') 'l' else 'L' // implicit lineto
                        prevWasCubic = false; prevWasQuad = false
                    }
                    'L', 'l' -> {
                        val x = s.number() ?: return null
                        val y = s.number() ?: return null
                        if (cmd == 'l') { cx += x; cy += y } else { cx = x; cy = y }
                        p.lineTo(cx, cy)
                        any = true
                        prevWasCubic = false; prevWasQuad = false
                    }
                    'H', 'h' -> {
                        val x = s.number() ?: return null
                        cx = if (cmd == 'h') cx + x else x
                        p.lineTo(cx, cy)
                        any = true
                        prevWasCubic = false; prevWasQuad = false
                    }
                    'V', 'v' -> {
                        val y = s.number() ?: return null
                        cy = if (cmd == 'v') cy + y else y
                        p.lineTo(cx, cy)
                        any = true
                        prevWasCubic = false; prevWasQuad = false
                    }
                    'C', 'c' -> {
                        val x1 = s.number() ?: return null
                        val y1 = s.number() ?: return null
                        val x2 = s.number() ?: return null
                        val y2 = s.number() ?: return null
                        val x3 = s.number() ?: return null
                        val y3 = s.number() ?: return null
                        val (ax1, ay1, ax2, ay2, ax3, ay3) = if (cmd == 'c') {
                            Sextuple(cx + x1, cy + y1, cx + x2, cy + y2, cx + x3, cy + y3)
                        } else {
                            Sextuple(x1, y1, x2, y2, x3, y3)
                        }
                        p.cubicTo(ax1, ay1, ax2, ay2, ax3, ay3)
                        prevCubicX2 = ax2; prevCubicY2 = ay2; prevWasCubic = true
                        prevWasQuad = false
                        cx = ax3; cy = ay3
                        any = true
                    }
                    'S', 's' -> {
                        val x2 = s.number() ?: return null
                        val y2 = s.number() ?: return null
                        val x3 = s.number() ?: return null
                        val y3 = s.number() ?: return null
                        val c1x = if (prevWasCubic) 2f * cx - prevCubicX2 else cx
                        val c1y = if (prevWasCubic) 2f * cy - prevCubicY2 else cy
                        val (ax2, ay2, ax3, ay3) = if (cmd == 's') {
                            Quadruple(cx + x2, cy + y2, cx + x3, cy + y3)
                        } else {
                            Quadruple(x2, y2, x3, y3)
                        }
                        p.cubicTo(c1x, c1y, ax2, ay2, ax3, ay3)
                        prevCubicX2 = ax2; prevCubicY2 = ay2; prevWasCubic = true
                        prevWasQuad = false
                        cx = ax3; cy = ay3
                        any = true
                    }
                    'Q', 'q' -> {
                        val x1 = s.number() ?: return null
                        val y1 = s.number() ?: return null
                        val x2 = s.number() ?: return null
                        val y2 = s.number() ?: return null
                        val (ax1, ay1, ax2, ay2) = if (cmd == 'q') {
                            Quadruple(cx + x1, cy + y1, cx + x2, cy + y2)
                        } else {
                            Quadruple(x1, y1, x2, y2)
                        }
                        p.quadraticBezierTo(ax1, ay1, ax2, ay2)
                        prevQuadX = ax1; prevQuadY = ay1; prevWasQuad = true
                        prevWasCubic = false
                        cx = ax2; cy = ay2
                        any = true
                    }
                    'T', 't' -> {
                        val x = s.number() ?: return null
                        val y = s.number() ?: return null
                        val c1x = if (prevWasQuad) 2f * cx - prevQuadX else cx
                        val c1y = if (prevWasQuad) 2f * cy - prevQuadY else cy
                        val (ax, ay) = if (cmd == 't') Pair(cx + x, cy + y) else Pair(x, y)
                        p.quadraticBezierTo(c1x, c1y, ax, ay)
                        prevQuadX = c1x; prevQuadY = c1y; prevWasQuad = true
                        prevWasCubic = false
                        cx = ax; cy = ay
                        any = true
                    }
                    'A', 'a' -> {
                        val rx = s.number() ?: return null
                        val ry = s.number() ?: return null
                        val rot = s.number() ?: return null
                        val large = s.number() ?: return null
                        val sweep = s.number() ?: return null
                        val x = s.number() ?: return null
                        val y = s.number() ?: return null
                        val (ax, ay) = if (cmd == 'a') Pair(cx + x, cy + y) else Pair(x, y)
                        addArc(p, cx, cy, rx, ry, rot, large != 0f, sweep != 0f, ax, ay)
                        prevWasCubic = false; prevWasQuad = false
                        cx = ax; cy = ay
                        any = true
                    }
                    else -> return null
                }
            }
            if (!any) null else p
        } catch (_: Exception) {
            null
        }
    }

    private data class Sextuple(
        val a: Float, val b: Float, val c: Float, val d: Float, val e: Float, val f: Float
    )

    private data class Quadruple(val a: Float, val b: Float, val c: Float, val d: Float)

    /** Tokeniser: command letters and SVG numbers (sign adjacency counts as a separator). */
    private class Scanner(private val d: String) {
        var i = 0

        fun advance() {
            i++
        }

        fun peekLetter(): Char? {
            skipSeparators()
            if (i >= d.length) return null
            val c = d[i]
            return if (c.isLetter()) c else null
        }

        fun number(): Float? {
            skipSeparators()
            if (i >= d.length) return null
            val start = i
            if (d[i] == '+' || d[i] == '-') i++
            var seenDigit = false
            var seenDot = false
            while (i < d.length) {
                val c = d[i]
                when {
                    c.isDigit() -> { seenDigit = true; i++ }
                    c == '.' && !seenDot -> { seenDot = true; i++ }
                    (c == 'e' || c == 'E') && seenDigit -> {
                        i++
                        if (i < d.length && (d[i] == '+' || d[i] == '-')) i++
                    }
                    else -> break
                }
            }
            if (!seenDigit) return null
            return d.substring(start, i).toFloatOrNull()
        }

        private fun skipSeparators() {
            while (i < d.length && (d[i].isWhitespace() || d[i] == ',')) i++
        }
    }

    /**
     * Elliptical arc → cubic Béziers (SVG spec endpoint-to-centre
     * conversion, split into ≤90° segments). A zero radius is a line.
     */
    private fun addArc(
        path: Path,
        x1: Float, y1: Float,
        rxIn: Float, ryIn: Float,
        xAxisRotationDeg: Float,
        largeArc: Boolean, sweep: Boolean,
        x2: Float, y2: Float
    ) {
        var rx = abs(rxIn)
        var ry = abs(ryIn)
        if (rx == 0f || ry == 0f || (x1 == x2 && y1 == y2)) {
            path.lineTo(x2, y2)
            return
        }
        val phi = Math.toRadians(xAxisRotationDeg.toDouble())
        val cosPhi = cos(phi)
        val sinPhi = sin(phi)
        val dx2 = (x1 - x2) / 2.0
        val dy2 = (y1 - y2) / 2.0
        val x1p = cosPhi * dx2 + sinPhi * dy2
        val y1p = -sinPhi * dx2 + cosPhi * dy2
        val lambda = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry)
        if (lambda > 1.0) {
            val s = sqrt(lambda)
            rx = (rx * s).toFloat()
            ry = (ry * s).toFloat()
        }
        val rx2 = rx.toDouble() * rx
        val ry2 = ry.toDouble() * ry
        val x1p2 = x1p * x1p
        val y1p2 = y1p * y1p
        val den = rx2 * y1p2 + ry2 * x1p2
        var sq = if (den == 0.0) 0.0 else (rx2 * ry2 - rx2 * y1p2 - ry2 * x1p2) / den
        if (sq < 0.0) sq = 0.0
        var co = sqrt(sq)
        if (largeArc == sweep) co = -co
        val cxp = co * rx * y1p / ry
        val cyp = -co * ry * x1p / rx
        val cx = cosPhi * cxp - sinPhi * cyp + (x1 + x2) / 2.0
        val cy = sinPhi * cxp + cosPhi * cyp + (y1 + y2) / 2.0

        fun angle(ux: Double, uy: Double, vx: Double, vy: Double): Double {
            val dot = ux * vx + uy * vy
            val len = sqrt(ux * ux + uy * uy) * sqrt(vx * vx + vy * vy)
            var a = acos((dot / len).coerceIn(-1.0, 1.0))
            if (ux * vy - uy * vx < 0) a = -a
            return a
        }
        val theta1 = angle(1.0, 0.0, (x1p - cxp) / rx, (y1p - cyp) / ry)
        var dTheta = angle(
            (x1p - cxp) / rx, (y1p - cyp) / ry,
            (-x1p - cxp) / rx, (-y1p - cyp) / ry
        )
        if (!sweep && dTheta > 0) dTheta -= 2 * PI
        if (sweep && dTheta < 0) dTheta += 2 * PI

        val segments = max(1, ceil(abs(dTheta) / (PI / 2)).toInt())
        val delta = dTheta / segments
        val k = (4.0 / 3.0) * tan(delta / 4.0)
        var theta = theta1
        for (n in 0 until segments) {
            val theta2 = theta + delta
            val cos1 = cos(theta); val sin1 = sin(theta)
            val cos2 = cos(theta2); val sin2 = sin(theta2)
            fun point(th: Double): Pair<Double, Double> {
                val c = cos(th); val s = sin(th)
                return Pair(
                    cx + rx * c * cosPhi - ry * s * sinPhi,
                    cy + rx * c * sinPhi + ry * s * cosPhi
                )
            }
            fun tangent(th: Double): Pair<Double, Double> {
                val dx = -rx * sin(th); val dy = ry * cos(th)
                return Pair(dx * cosPhi - dy * sinPhi, dx * sinPhi + dy * cosPhi)
            }
            val (e1x, e1y) = point(theta)
            val (e2x, e2y) = point(theta2)
            val (t1x, t1y) = tangent(theta)
            val (t2x, t2y) = tangent(theta2)
            path.cubicTo(
                (e1x + k * t1x).toFloat(), (e1y + k * t1y).toFloat(),
                (e2x - k * t2x).toFloat(), (e2y - k * t2y).toFloat(),
                e2x.toFloat(), e2y.toFloat()
            )
            theta = theta2
        }
    }
}
