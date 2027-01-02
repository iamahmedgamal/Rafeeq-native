package eg.rafeeq.app.share

import eg.rafeeq.app.ui.theme.RafeeqType

import eg.rafeeq.app.i18n.ExpensesChrome
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextDirectionHeuristics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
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
 * Renders a [ShareCards.Spec] using the official deep-teal brand and measured RTL/LTR content
 * (1080 wide, restrained canonical-site footer) and hands
 * it to the system share sheet as PNG + text carrying the download link.
 * One FileProvider, the one the app already declares; the file lands in the
 * cache/shared folder its paths already expose.
 */
object ShareCardImage {
    private const val W = ShareCardLayout.WIDTH
    private const val PAD = ShareCardLayout.PAD.toFloat()
    private val DEEP = Color.parseColor("#123F46")
    private val MINT = Color.parseColor("#BDE5D9")
    private val PAPER = Color.parseColor("#F7F8F4")

    private fun font(ctx: Context, res: Int, fallbackStyle: Int): Typeface =
        runCatching { ResourcesCompat.getFont(ctx, res) }.getOrNull()
            ?: Typeface.create(Typeface.DEFAULT, fallbackStyle)

    private fun layout(text: String, paint: TextPaint, width: Int, english: Boolean): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(if (english) TextDirectionHeuristics.FIRSTSTRONG_LTR else TextDirectionHeuristics.FIRSTSTRONG_RTL)
            .setLineSpacing(0f, 1.13f)
            .build()

    fun render(ctx: Context, spec: ShareCards.Spec): Bitmap? {
        if (!spec.renderable) return null
        val bold = font(ctx, R.font.alexandria_ar_700, Typeface.BOLD)
        val semi = font(ctx, R.font.alexandria_ar_600, Typeface.NORMAL)
        val innerW = (W - PAD * 2).toInt()
        fun paint(size: Float, color: Int, face: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = size; typeface = face
        }
        val title = layout(spec.title, paint(51f, PAPER, bold), innerW, spec.english)
        val subtitle = spec.subtitle.takeIf { it.isNotBlank() }?.let { layout(it, paint(30f, MINT, semi), innerW, spec.english) }
        val footnote = spec.footnote.takeIf { it.isNotBlank() }?.let { layout(it, paint(27f, MINT, semi), innerW, spec.english) }
        val trunc = if (spec.truncated) layout(if (spec.english) "More details in Rafeeq" else "والباقي جوه رفيق",
            paint(26f, MINT, semi), innerW, spec.english) else null
        val labelPaint = paint(34f, PAPER, semi)
        val valuePaint = paint(39f, MINT, bold)
        val numberPaint = paint(31f, MINT, bold)
        data class MeasuredRow(val columns: ShareCardLayout.Columns, val label: StaticLayout, val value: StaticLayout?, val height: Int)
        val measured = spec.rows.map { row ->
            val vp = if (row.numbered) numberPaint else valuePaint
            val col = ShareCardLayout.columns(vp.measureText(row.value), row.value.isNotBlank(), row.numbered, spec.english)
            val label = layout(row.label, labelPaint, col.labelWidth, spec.english)
            val value = row.value.takeIf { it.isNotBlank() }?.let { layout(it, vp, col.valueWidth, spec.english) }
            MeasuredRow(col, label, value, ShareCardLayout.rowHeight(label.height, value?.height ?: 0))
        }
        val tag = layout(spec.tag, paint(27f, MINT, semi), innerW / 2 - 20, spec.english)
        val headerH = maxOf(158f, 52f + tag.height + 36f)
        val bodyTop = headerH + title.height + (subtitle?.height?.plus(12) ?: 0) + 28f
        val afterRows = bodyTop + measured.sumOf { it.height + 12 }
        val footTop = afterRows + (trunc?.height?.plus(14) ?: 0) + 14f
        val footer = footTop + (footnote?.height ?: 0) + 30f
        val qr = ShareCardQr.pixels()
        val height = (footer + maxOf(130f, (qr?.size ?: 0) + 44f)).toInt()
        if (!ShareCardLayout.renderableHeight(height)) return null

        val bmp = Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(DEEP)
        fun draw(l: StaticLayout, x: Float, y: Float) {
            c.save(); c.translate(x, y); l.draw(c); c.restore()
        }
        // Use the actual approved vector, not a typed R approximation.
        val logo = ResourcesCompat.getDrawable(ctx.resources, R.drawable.ic_rafeeq_logo_dark, ctx.theme)
        val logoX = if (spec.english) PAD else W - PAD - 76f
        logo?.let { it.setBounds(logoX.toInt(), 48, (logoX + 76).toInt(), 124); it.draw(c) }
        val wordmark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PAPER; textSize = 38f; typeface = bold
            textAlign = if (spec.english) Paint.Align.LEFT else Paint.Align.RIGHT
        }
        c.drawText(if (spec.english) "Rafeeq" else "رفيق", if (spec.english) PAD + 96f else W - PAD - 96f, 100f, wordmark)
        draw(tag, if (spec.english) W - PAD - (innerW / 2 - 20) else PAD, 58f)
        draw(title, PAD, headerH)
        subtitle?.let { draw(it, PAD, headerH + title.height + 12f) }
        var y = bodyTop
        val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(17, 255, 255, 255) }
        measured.forEach { row ->
            val h = row.height.toFloat()
            // Section-specific hierarchy arises from contents: numbered papers, paired prayer/transit times,
            // and product verdicts. No red/green verdict is inferred from text.
            c.drawRoundRect(RectF(PAD, y, W - PAD, y + h), 18f, 18f, rowPaint)
            draw(row.label, row.columns.labelX.toFloat(), y + (h - row.label.height) / 2f)
            row.value?.let { draw(it, row.columns.valueX.toFloat(), y + (h - it.height) / 2f) }
            y += h + 12f
        }
        trunc?.let { draw(it, PAD, afterRows) }
        footnote?.let { draw(it, PAD, footTop) }
        val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MINT; alpha = 110; strokeWidth = 2f }
        c.drawLine(PAD, footer, W-PAD, footer, rule)
        val qrSize = qr?.size ?: 0
        val copyW = innerW - if (qr != null) qrSize + 38 else 0
        val copyX = if (!spec.english && qr != null) PAD + qrSize + 38f else PAD
        val cta = paint(30f, PAPER, bold)
        val footerTitle = layout(if (spec.english) "Rafeeq · Google Play" else "رفيق • Google Play", cta, copyW, spec.english)
        draw(footerTitle, copyX, footer + 20f)
        // A prayer-time card carries no availability, so it must not promise any.
        val footerNote = if (spec.followAvailability)
            layout(if (spec.english) "Check availability" else "تابع التوفر", paint(25f, MINT, semi), copyW, spec.english) else null
        footerNote?.let { draw(it, copyX, footer + 24f + footerTitle.height) }
        val host = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MINT; textSize = 24f; typeface = semi; textAlign = Paint.Align.LEFT }
        c.drawText(ShareCards.DOWNLOAD_HOST, copyX, footer + 28f + footerTitle.height + (footerNote?.height ?: 0) + 24f, host)
        qr?.let {
            val qrBitmap = Bitmap.createBitmap(it.argb, it.size, it.size, Bitmap.Config.ARGB_8888)
            val qrX = if (spec.english) W - PAD - it.size else PAD
            try { c.drawBitmap(qrBitmap, qrX, footer + 18f, null) } finally { qrBitmap.recycle() }
        }

        return bmp
    }

    /** Render + open the share sheet. False when there is nothing honest to share. */
    suspend fun share(ctx: Context, kind: String, spec: ShareCards.Spec, asImage: Boolean = true): Boolean {
        if (!spec.renderable) return false
        return runCatching {
            val send = if (asImage) withContext(Dispatchers.IO) {
                val bmp = render(ctx, spec) ?: return@withContext null
                val bytes = try {
                    ByteArrayOutputStream().use { out ->
                        check(bmp.compress(Bitmap.CompressFormat.PNG, 100, out))
                        out.toByteArray()
                    }
                } finally { bmp.recycle() }
                val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
                // Distinct URI per share: a second card cannot replace bytes a recipient has not yet read.
                val file = File.createTempFile(ShareCards.fileName(kind).removeSuffix(".png") + "-", ".png", dir)
                file.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
                Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TITLE, spec.title)
                    putExtra(Intent.EXTRA_TEXT, ShareCards.shareText(spec))
                    clipData = ClipData.newUri(ctx.contentResolver, spec.title, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, ShareCards.textOnly(spec))
                putExtra(Intent.EXTRA_TITLE, spec.title)
            }
            if (send == null) return@runCatching false
            withContext(Dispatchers.Main) {
                ctx.startActivity(Intent.createChooser(send, spec.title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            true
        }.getOrDefault(false)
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
    val english = eg.rafeeq.app.i18n.Strings.lang == "en"
    fun start(asImage: Boolean) {
        if (busy) return
        busy = true; failed = false
        scope.launch {
            try { failed = !ShareCardImage.share(ctx, kind, spec(), asImage) }
            finally { busy = false }
        }
    }
    // One clear action and a quiet second choice (31 Dec, «الأفق»): two equal filled bars stacked read as a form;
    // the image is what people share, so it carries the weight and the text copy is a small link under it.
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val imageText = label + if (english) " · image" else " · صورة"
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clip(RoundedCornerShape(RafeeqRadius.control))
                .background(p.actionSoft)
                .clickable(enabled = !busy) { start(true) }
                .semantics { role = Role.Button; contentDescription = imageText }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (busy) ExpensesChrome.tr("جارٍ تجهيز الكارت…") else imageText,
                fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                fontWeight = FontWeight.Bold, color = p.actionSoftText)
        }
        val asText = if (english) "Share as text" else "مشاركة كنص"
        Box(
            Modifier.heightIn(min = 48.dp)
                .clip(RoundedCornerShape(RafeeqRadius.control))
                .clickable(enabled = !busy) { start(false) }
                .semantics { role = Role.Button; contentDescription = asText }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(asText, fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                fontWeight = FontWeight.SemiBold, color = p.brandText)
        }
    }
    if (failed) {
        Text(
            ExpensesChrome.tr("الكارت ما اتجهزش. جرّب تاني."),
            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.brandText,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
