package eg.rafeeq.app.share

import eg.rafeeq.app.ui.theme.RafeeqType

import eg.rafeeq.app.i18n.ExpensesChrome
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.actionSoft
import eg.rafeeq.app.ui.theme.actionSoftText
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.LocalRafeeq
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * Renders a [ShareCards.Spec] as the same clean dark card the web draws
 * (1080 wide, Nile gradient, gold download strip with the site host) and hands
 * it to the system share sheet as PNG + text carrying the download link.
 * One FileProvider, the one the app already declares; the file lands in the
 * cache/shared folder its paths already expose.
 */
object ShareCardImage {
    private const val W = 1080
    private const val PAD = 72f
    private val NILE = Color.parseColor("#123F46")
    private val DEEP = Color.parseColor("#0B2529")
    private val TEAL = Color.parseColor("#0F766E")
    private val MINT = Color.parseColor("#BDE5D9")
    private val SUN = Color.parseColor("#F4B942")
    private val PAPER = Color.parseColor("#F7F8F4")

    private fun font(ctx: Context, res: Int, fallbackStyle: Int): Typeface =
        runCatching { ResourcesCompat.getFont(ctx, res) }.getOrNull()
            ?: Typeface.create(Typeface.DEFAULT, fallbackStyle)

    private fun layout(text: String, paint: TextPaint, width: Int, maxLines: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.15f)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

    fun render(ctx: Context, spec: ShareCards.Spec): Bitmap? {
        if (!spec.renderable) return null
        val bold = font(ctx, R.font.alexandria_ar_700, Typeface.BOLD)
        val semi = font(ctx, R.font.alexandria_ar_600, Typeface.NORMAL)
        val innerW = (W - PAD * 2).toInt()

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 52f; typeface = bold
        }
        val title = layout(spec.title, titlePaint, innerW, 2)
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MINT; textSize = 30f; typeface = semi
        }
        val subtitle = spec.subtitle.takeIf { it.isNotBlank() }?.let { layout(it, subPaint, innerW, 1) }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PAPER; textSize = 34f; typeface = bold
        }
        val footPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9FC9BC"); textSize = 26f; typeface = semi
        }
        val footnote = spec.footnote.takeIf { it.isNotBlank() }?.let { layout(it, footPaint, innerW, 2) }

        // Numbered rows (service papers) wrap; plain rows stay one line each.
        val rowLayouts = spec.rows.map { row ->
            if (row.numbered) layout(row.label, labelPaint, innerW - 120, 3) else null
        }
        val rowHeights = spec.rows.mapIndexed { i, row ->
            val l = rowLayouts[i]
            if (row.numbered && l != null) maxOf(92f, l.height + 44f) else 96f
        }
        val headerH = 190f
        val bodyTop = headerH + title.height + (subtitle?.height?.plus(14) ?: 0) + 28f
        val afterRows = bodyTop + rowHeights.sum() + 16f * spec.rows.size
        val afterTrunc = afterRows + if (spec.truncated) 44f else 0f
        val footTop = afterTrunc + if (footnote != null) 18f else 0f
        val stripTop = footTop + (footnote?.height ?: 0) + 40f
        val height = (stripTop + 100f + 44f).toInt()

        val bmp = Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val gradPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, W.toFloat(), height.toFloat(),
                intArrayOf(DEEP, NILE, Color.parseColor("#0F5C52")),
                floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, 0f, W.toFloat(), height.toFloat(), gradPaint)

        // Brand row: R tile + «رفيق» on the RTL start (right), tag pill on the left.
        drawLogoTile(c, W - PAD - 76f, 60f, 76f, bold)
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PAPER; textSize = 38f; typeface = bold; textAlign = Paint.Align.RIGHT
        }
        c.drawText(if (spec.english) "Rafeeq" else "رفيق", W - PAD - 96f, 112f, brandPaint)
        if (spec.tag.isNotBlank()) {
            val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = SUN; textSize = 27f; typeface = bold; textAlign = Paint.Align.CENTER
            }
            val tw = tagPaint.measureText(spec.tag) + 52f
            val pill = RectF(PAD, 66f, PAD + tw, 124f)
            c.drawRoundRect(pill, 29f, 29f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(41, 244, 185, 66)
            })
            c.drawRoundRect(pill, 29f, 29f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = SUN; style = Paint.Style.STROKE; strokeWidth = 2f
            })
            c.drawText(spec.tag, PAD + tw / 2, 106f, tagPaint)
        }

        c.save(); c.translate(PAD, headerH); title.draw(c); c.restore()
        if (subtitle != null) {
            c.save(); c.translate(PAD, headerH + title.height + 14f); subtitle.draw(c); c.restore()
        }

        var y = bodyTop
        val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(20, 255, 255, 255) }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SUN; textSize = 38f; typeface = bold; textAlign = Paint.Align.LEFT
        }
        spec.rows.forEachIndexed { i, row ->
            val h = rowHeights[i]
            c.drawRoundRect(RectF(PAD, y, W - PAD, y + h), 26f, 26f, rowPaint)
            if (row.numbered) {
                val cx = W - PAD - 54f
                val cy = y + h / 2
                c.drawCircle(cx, cy, 27f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN })
                val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = DEEP; textSize = 29f; typeface = bold; textAlign = Paint.Align.CENTER
                }
                c.drawText(row.value, cx, cy + 11f, numPaint)
                val l = rowLayouts[i]
                if (l != null) {
                    c.save(); c.translate(PAD, y + (h - l.height) / 2); l.draw(c); c.restore()
                }
            } else {
                val valueW = if (row.value.isNotBlank()) valuePaint.measureText(row.value) + 56f else 0f
                val labelMax = innerW - 64f - valueW
                val label = TextUtils.ellipsize(row.label, labelPaint, labelMax, TextUtils.TruncateAt.END).toString()
                val lp = Paint(labelPaint).apply { textAlign = Paint.Align.RIGHT }
                c.drawText(label, W - PAD - 32f, y + 62f, lp)
                if (row.value.isNotBlank()) c.drawText(row.value, PAD + 32f, y + 64f, valuePaint)
            }
            y += h + 16f
        }
        if (spec.truncated) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = MINT; textSize = 26f; typeface = semi; textAlign = Paint.Align.RIGHT
            }
            c.drawText(if (spec.english) "and the rest is in the app" else "والباقي جوه التطبيق", W - PAD, afterRows + 34f, p)
        }
        if (footnote != null) {
            c.save(); c.translate(PAD, footTop); footnote.draw(c); c.restore()
        }

        // Gold download strip: the link is on the image itself, not only in the text.
        c.drawRoundRect(RectF(PAD, stripTop, W - PAD, stripTop + 100f), 26f, 26f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN })
        drawLogoTile(c, W - PAD - 92f, stripTop + 14f, 72f, bold)
        val ctaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = DEEP; textSize = 30f; typeface = bold; textAlign = Paint.Align.RIGHT
        }
        c.drawText(if (spec.english) "Download Rafeeq free" else "حمّل رفيق مجانًا", W - PAD - 110f, stripTop + 64f, ctaPaint)
        val hostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = DEEP; textSize = 27f; typeface = bold; textAlign = Paint.Align.LEFT
        }
        c.drawText(ShareCards.DOWNLOAD_HOST, PAD + 30f, stripTop + 64f, hostPaint)
        return bmp
    }

    /** The official R tile, simplified to what reads at card size: dark tile, white R, mint leg dot. */
    private fun drawLogoTile(c: Canvas, x: Float, y: Float, size: Float, bold: Typeface) {
        c.drawRoundRect(RectF(x, y, x + size, y + size), size * 0.22f, size * 0.22f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DEEP })
        c.drawRoundRect(RectF(x, y, x + size, y + size), size * 0.22f, size * 0.22f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E4D54"); style = Paint.Style.STROKE; strokeWidth = 2f
            })
        val rPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PAPER; textSize = size * 0.62f; typeface = bold; textAlign = Paint.Align.CENTER
        }
        c.drawText("R", x + size / 2, y + size * 0.72f, rPaint)
        c.drawCircle(x + size * 0.8f, y + size * 0.8f, size * 0.07f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN })
    }

    /** Render + open the share sheet. False when there is nothing honest to share. */
    suspend fun share(ctx: Context, kind: String, spec: ShareCards.Spec): Boolean {
        if (!spec.renderable) return false
        return withContext(Dispatchers.IO) {
            runCatching {
                val bmp = render(ctx, spec) ?: return@runCatching false
                val bytes = ByteArrayOutputStream().use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out); out.toByteArray()
                }
                val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
                val file = File(dir, ShareCards.fileName(kind))
                file.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TITLE, spec.title)
                    putExtra(Intent.EXTRA_TEXT, ShareCards.shareText(spec))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(
                    Intent.createChooser(send, spec.title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
        }
    }
}

/**
 * One share control for every result screen: 44dp minimum, brand tint, busy
 * state while the card renders, and an honest line if sharing could not start.
 * [spec] is read on tap so the card always shows the current result.
 */
@Composable
fun ShareResultButton(
    label: String,
    kind: String,
    modifier: Modifier = Modifier,
    spec: () -> ShareCards.Spec,
) {
    val p = LocalRafeeq.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(RafeeqRadius.control))
            // A 10% brand wash on the dark surface measured 1.09:1 against the card - a button nobody can see
            // as a button (review, 20 Dec). actionSoft/actionSoftText is the pair the app already uses for a
            // secondary action (the «الخريطة» button), so the fill comes from the palette, not from a new colour.
            .background(p.actionSoft)
            .clickable(enabled = !busy) {
                if (busy) return@clickable
                busy = true; failed = false
                scope.launch {
                    val ok = ShareCardImage.share(ctx, kind, spec())
                    busy = false
                    if (!ok) failed = true
                }
            }
            .semantics { role = Role.Button; contentDescription = label }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (busy) ExpensesChrome.tr("جارٍ تجهيز الكارت…") else label,
            fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.Bold, color = p.actionSoftText,
        )
    }
    if (failed) {
        Text(
            ExpensesChrome.tr("الكارت ما اتجهزش. جرّب تاني."),
            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.brandText,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
