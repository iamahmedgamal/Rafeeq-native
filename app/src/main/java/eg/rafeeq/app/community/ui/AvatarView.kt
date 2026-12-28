package eg.rafeeq.app.community.ui

import eg.rafeeq.app.ui.theme.RafeeqType
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.community.AvatarFaceLogic
import eg.rafeeq.app.community.AvatarGlyphs
import eg.rafeeq.app.community.CommunityProfile
import eg.rafeeq.app.community.GlyphPrim
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.i18n.CommunityChrome
import eg.rafeeq.app.profile.LocalProfileCatalog

private fun parseColor(s: String?, fg: Color, accent: Color): Color? = when {
    s == null || s == "none" -> null
    s == "@fg" -> fg; s == "@accent" -> accent
    // A malformed hex in glyph data is a missing fill, not a crash.
    s.startsWith("#") && s.length == 4 ->
        s.substring(1).map { "$it$it" }.joinToString("").toLongOrNull(16)?.let { Color(it or 0xFF000000) }
    s.startsWith("#") -> s.substring(1).toLongOrNull(16)?.let { Color(it or 0xFF000000) }
    s == "white" -> Color.White
    else -> null
}

private fun polygonPath(points: String): Path = Path().apply {
    val n = points.trim().split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }
    if (n.size < 2) return@apply
    moveTo(n[0], n[1]); var i = 2; while (i + 1 < n.size) { lineTo(n[i], n[i + 1]); i += 2 }; close()
}

private fun primPath(p: GlyphPrim): Path {
    val a = p.a; fun f(k: String, d: Float = 0f) = a[k]?.toFloatOrNull() ?: d
    return when (p.tag) {
        "circle" -> Path().apply { addOval(Rect(Offset(f("cx") - f("r"), f("cy") - f("r")), Size(2 * f("r"), 2 * f("r")))) }
        "ellipse" -> Path().apply { addOval(Rect(Offset(f("cx") - f("rx"), f("cy") - f("ry")), Size(2 * f("rx"), 2 * f("ry")))) }
        "rect" -> Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(f("x"), f("y"), f("x") + f("width"), f("y") + f("height"), f("rx"), f("rx"))) }
        "polygon" -> polygonPath(a["points"].orEmpty())
        else -> runCatching { PathParser().parsePathString(a["d"].orEmpty()).toPath() }.getOrElse { Path() }
    }
}

private val ROTATE = Regex("rotate\\(\\s*([-\\d.]+)[ ,]+([-\\d.]+)[ ,]+([-\\d.]+)\\s*\\)")

private fun DrawScope.drawPrim(p: GlyphPrim, fg: Color, accent: Color) {
    val a = p.a; fun f(k: String, d: Float = 0f) = a[k]?.toFloatOrNull() ?: d
    val path = primPath(p)
    val op = f("opacity", 1f)
    val fillC = if (a.containsKey("fill")) parseColor(a["fill"], fg, accent) else if (a.containsKey("stroke")) null else Color.Black
    val draw: DrawScope.() -> Unit = {
        fillC?.let { drawPath(path, it.copy(alpha = it.alpha * f("fillOpacity", 1f) * op)) }
        parseColor(a["stroke"], fg, accent)?.let { c ->
            drawPath(path, c.copy(alpha = c.alpha * f("strokeOpacity", 1f) * op), style = Stroke(f("strokeWidth", 1f), cap = if (a["strokeLinecap"] == "round") StrokeCap.Round else StrokeCap.Butt, join = if (a["strokeLinejoin"] == "round") StrokeJoin.Round else StrokeJoin.Miter))
        }
    }
    val rot = a["transform"]?.let { ROTATE.find(it) }
    if (rot != null) withTransform({ rotate(rot.groupValues[1].toFloat(), Offset(rot.groupValues[2].toFloat(), rot.groupValues[3].toFloat())) }) { draw() } else draw()
}

/** Draws one glyph in the legacy 40x40 viewBox (still frame). */
internal fun DrawScope.drawGlyph(shape: String, fg: Color, accent: Color) {
    val key = if (AvatarGlyphs.has(shape)) shape else "__default"
    val clips = AvatarGlyphs.CLIPS[key]
    (AvatarGlyphs.SHAPES[key] ?: AvatarGlyphs.SHAPES["__default"].orEmpty()).forEach { p ->
        val ci = p.a["clip"]?.toIntOrNull()
        if (ci != null && clips != null && ci in clips.indices) {
            val cp = Path().apply { clips[ci].forEach { addPath(primPath(it)) } }
            clipPath(cp) { drawPrim(p, fg, accent) }
        } else drawPrim(p, fg, accent)
    }
}

/** Frame ring from legacy FRAMES[].ring. Returns width and color; offset = achievement frame gap. */
@Composable private fun ringFor(frameId: String?, vip: Boolean, isPro: Boolean): Triple<Dp, Color, Boolean> {
    val p = LocalRafeeq.current
    if (vip) return Triple(2.dp, Color(0xFFE879F9), false)
    val id = if (!frameId.isNullOrEmpty() && frameId != "default") frameId else if (isPro) "gold" else "default"
    return when (id) {
        "emerald" -> Triple(2.dp, p.brand, false)
        "achievement" -> Triple(2.dp, Color(0xFF0D9488), true)
        "gold" -> Triple(2.dp, p.brass, false)
        "flame" -> Triple(2.dp, Color(0xFFF59E0B), false)
        "vip_royal" -> Triple(2.dp, Color(0xFF8B5CF6), false)
        else -> Triple(1.dp, if (LocalIsDark.current) p.nightLine else p.hairlineSoft, false)
    }
}

/** Port of AvatarSvg.jsx. Animated Pro avatars (anim float/pulse) move calmly — a slow bob or a
 * breathing ring, never a spin — and only for Pro; everyone else sees the still frame. */
@Composable fun AvatarView(avatarId: String?, frameId: String? = "default", isOfficial: Boolean = false, isPro: Boolean = false, size: String = "md") {
    val dim = when (size) { "sm" -> 36.dp; "lg" -> 56.dp; else -> 44.dp }
    val p = LocalRafeeq.current
    if (isOfficial || avatarId == "rafeeq_official" || avatarId == "official" || avatarId == "rafeeq_logo") {
        // The official avatar is the app's own mark, not a letter that stands for it (main, 24 Dec, from Ahmed:
        // «شارة الـR في الهيدر لسه حرف R في مربع»). Same size, same place, same brass ring: only the drawing
        // changes, and the vector scales to every avatar size without losing the R, the leg or the gold dot.
        Box(Modifier.size(dim).clip(CircleShape).background(p.nile).border(2.dp, p.brass, CircleShape), contentAlignment = Alignment.Center) {
            Image(painterResource(if (eg.rafeeq.app.ui.theme.LocalIsDark.current) R.drawable.ic_rafeeq_logo_dark else R.drawable.ic_rafeeq_logo_light), contentDescription = null, modifier = Modifier.fillMaxSize().clip(CircleShape))
        }
        return
    }
    // Nullable on purpose: a value that is not a built-in avatar (a studio asset id, a custom avatar's data URI,
    // an id from a newer build) is NOT the first built-in avatar. `getAvatarById` falls back to av_1 — a cat —
    // so a member whose own picture had not arrived was drawn as somebody else's animal (Ahmed, 22 Dec:
    // «الأفاتار لسه بايظ»). Here the lookup is allowed to miss, and the miss has its own face below.
    val av = CommunityProfile.avatarOrNull(avatarId)
    // Studio assets and custom avatars are images, not glyphs: when the profile carries one, the image is the
    // avatar and the ring gives way to the published frame image. A built-in id resolves to null and nothing
    // about the drawing below changes.
    val catalog = LocalProfileCatalog.current
    val avatarImage = catalog.image(avatarId, "avatar")
    val frameImage = catalog.image(frameId, "frame")
    val face = AvatarFaceLogic.face(avatarImage != null, av)
    val (w, c, offset) = ringFor(frameId, av?.vipOnly == true, isPro)
    val gap = if (offset) 2.dp else 0.dp
    val animated = isPro && av?.anim != null && !eg.rafeeq.app.ui.kit.RafeeqMotion.reduced()
    // Only an avatar that actually animates starts a transition (build review, 25 Dec): every avatar on the
    // screen used to run one forever, VIP or not, which is a running animation per row for nothing.
    val phase = if (animated) {
        val transition = rememberInfiniteTransition(label = "avatar-motion")
        val animatedPhase by transition.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "avatar-phase",
        )
        animatedPhase
    } else 0f
    val bob = if (animated && av?.anim == "float") (phase - 0.5f) * 3f else 0f
    val ringAlpha = if (animated && av?.anim == "pulse") 0.45f + 0.55f * phase else 1f
    // A member with no picture gets the card's own quiet surface, not a coloured animal background.
    val placeholderBg = if (LocalIsDark.current) p.night2 else p.mintWash
    Box(Modifier.padding(gap).size(dim).then(if (frameImage == null) Modifier.border(BorderStroke(w, c.copy(alpha = ringAlpha)), CircleShape) else Modifier).clip(CircleShape).background(if (av != null) Color(av.bg) else placeholderBg)
        .then(if (av != null) Modifier.semantics { contentDescription = CommunityChrome.tr(av.label) } else Modifier)) {
        when (face) {
            AvatarFaceLogic.Face.Image -> Image(avatarImage!!, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            AvatarFaceLogic.Face.Glyph -> {
                // face is Glyph only when the value is a built-in avatar, so this is the one non-null read.
                val builtin = av!!
                Canvas(Modifier.size(dim)) {
                    val k = minOf(this.size.width, this.size.height) / 40f
                    withTransform({ translate(0f, bob * k); scale(k, k, Offset.Zero) }) { drawGlyph(builtin.shape, Color(builtin.fg), Color(builtin.accent)) }
                }
            }
            // The image this member picked is not on this device yet (the pack never arrived) and the value is
            // not a built-in: a neutral person mark on the card's own wash says "no picture", instead of the
            // cat, the panda or whichever animal av_1 happens to be.
            AvatarFaceLogic.Face.Placeholder -> Icon(
                painterResource(R.drawable.rf_account_user), contentDescription = null,
                modifier = Modifier.fillMaxSize().padding(dim * 0.24f), tint = p.mutedText,
            )
        }
        if (frameImage != null) {
            Image(frameImage, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}
