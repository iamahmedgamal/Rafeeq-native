package eg.rafeeq.app.products.ui

import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.mutedText
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import eg.rafeeq.app.products.BarcodeLogic
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import java.util.concurrent.Executors

/**
 * Barcode camera scan — batch 3.
 *
 * Library choice: CameraX (preview + analysis) with ZXing core decoding
 * the Y-plane in-process. ZXing is Apache-2.0, ~0.5MB, fully offline, no
 * Play-services dependency and no model download; ML Kit's bundled model
 * adds several MB and the unbundled variant fails first use offline.
 * Retail formats only (EAN-13/UPC-A/EAN-8/ITF for GTIN-14 cartons).
 *
 * Privacy shape: frames are analysed in memory and dropped, nothing is
 * stored or uploaded, the camera binds only while this composable is on
 * screen, and manual entry stays available whether permission is granted
 * or not. The first valid Mod-10 code wins and scanning stops.
 */
/**
 * What one frame decoded to. A product barcode is a GTIN and keeps the product path; anything else — a QR
 * payload, a link, plain text — is shown to the person as it is, with one action, and never acted on by us
 * (main, 21 Dec 2026).
 */
sealed interface ScanOutcome {
    data class Gtin(val code: String) : ScanOutcome
    data class Text(val raw: String) : ScanOutcome
}

@Composable
fun BarcodeScanner(onCode: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var granted by rememberSaveable {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { result ->
        granted = result
        asked = true
    }

    var cameraFailed by rememberSaveable { mutableStateOf(false) }
    // A decoded payload that is not a product barcode. Shown as it is, with one action the person presses.
    var scannedText by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        if (granted && !cameraFailed) {
            CameraPreview(
                onScan = { outcome ->
                    when (outcome) {
                        is ScanOutcome.Gtin -> onCode(outcome.code)
                        is ScanOutcome.Text -> scannedText = outcome.raw
                    }
                },
                onError = { cameraFailed = true },
            )
            MutedText(ProductsSearchAssistantChrome.tr("وجّه الكاميرا على الباركود أو الـQR وهيلقطه لوحده."))
            scannedText?.let { raw -> ScannedTextCard(raw = raw, onDismiss = { scannedText = null }) }
        } else if (granted) {
            // A black preview with «وجّه الكاميرا» is a dead control; say it failed and keep manual entry.
            MutedText(ProductsSearchAssistantChrome.tr("الكاميرا ما اشتغلتش على الجهاز ده. اكتب الباركود يدويًا تحت."))
        } else {
            MutedText(
                if (asked) BarcodeLogic.CAMERA_DENIED
                else BarcodeLogic.CAMERA_RATIONALE,
            )
            RfChip(ProductsSearchAssistantChrome.tr("فعّل الكاميرا"), selected = false) {
                launcher.launch(Manifest.permission.CAMERA)
            }
        }
        RfChip(ProductsSearchAssistantChrome.tr("إغلاق المسح"), selected = false) { onClose() }
    }
}

@Composable
private fun CameraPreview(onScan: (ScanOutcome) -> Unit, onError: () -> Unit = {}) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    var delivered by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { executor.shutdown() }
    }

    AndroidView(
        modifier = Modifier.fillMaxWidth().height(260.dp),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                // get() rethrows a failed camera-provider init (no camera,
                // provider died): that is the cameraFailed state, not a crash.
                val provider = runCatching { providerFuture.get() }.getOrNull()
                if (provider == null) {
                    previewView.post { onError() }
                    return@addListener
                }
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { image ->
                    if (!delivered) {
                        decode(image)?.let { outcome ->
                            delivered = true
                            previewView.post { onScan(outcome) }
                        }
                    }
                    image.close()
                }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                    )
                }.onFailure { previewView.post { onError() } }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        },
    )
}

/**
 * One frame → one code or null.
 *
 * Two things made a QR impossible before (main, 21 Dec 2026 — a camera that opened and never detected anything):
 * the reader was told to look for retail 1D symbols only, so it never tried a QR at all, and every result was then
 * filtered through a GTIN check, which throws away any payload that is not a product number. Both are fixed here:
 * QR_CODE is in the list, and the result is split — a valid GTIN keeps the product path, anything else is returned
 * as [ScanOutcome.Text] for the screen to show.
 *
 * The frame is also rotated by the camera's own `rotationDegrees` before decoding: a QR is square and orientation
 * matters, while a wide retail barcode tolerates an upright-ish frame.
 */
private fun decode(image: ImageProxy): ScanOutcome? = runCatching { decodeFrame(image) }.getOrNull()

/** The Y plane as a packed luminance array, honouring rowStride (some devices pad each row). */
private fun yPlane(image: ImageProxy): Triple<ByteArray, Int, Int>? {
    val plane = image.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val width = image.width
    val height = image.height
    if (width <= 0 || height <= 0) return null
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    val bytes = ByteArray(width * height)
    if (rowStride == width && pixelStride == 1) {
        if (buffer.remaining() < width * height) return null
        buffer.get(bytes)
        return Triple(bytes, width, height)
    }
    val row = ByteArray(rowStride)
    for (y in 0 until height) {
        val need = y * rowStride + rowStride
        if (buffer.limit() < need) break
        buffer.position(y * rowStride)
        buffer.get(row, 0, minOf(rowStride, buffer.remaining()))
        for (x in 0 until width) {
            val at = x * pixelStride
            if (at < rowStride) bytes[y * width + x] = row[at]
        }
    }
    return Triple(bytes, width, height)
}

/** Rotate a packed luminance frame clockwise by 0/90/180/270 degrees. */
private fun rotate(bytes: ByteArray, w: Int, h: Int, degrees: Int): Triple<ByteArray, Int, Int> = when (degrees % 360) {
    90 -> {
        val out = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) out[(h - 1 - y) + x * h] = bytes[x + y * w]
        Triple(out, h, w)
    }
    180 -> {
        val out = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) out[(w - 1 - x) + (h - 1 - y) * w] = bytes[x + y * w]
        Triple(out, w, h)
    }
    270 -> {
        val out = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) out[y + (w - 1 - x) * h] = bytes[x + y * w]
        Triple(out, h, w)
    }
    else -> Triple(bytes, w, h)
}

/**
 * قارئ واحد للفريمات كلها (مراجعة ٢١ ديسمبر): كان بيتبني MultiFormatReader جديد مع ByteArray جديد
 * لكل فريم — ٣٠ مرة في الثانية. القارئ مش بيحتفظ بحالة بين الفريمات، فالواحد ده كفاية.
 */
private val ScanReader: MultiFormatReader = MultiFormatReader().apply {
    setHints(
        mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(
                // A QR first: the payload is what the person pointed the camera at.
                BarcodeFormat.QR_CODE,
                BarcodeFormat.EAN_13,
                BarcodeFormat.UPC_A,
                BarcodeFormat.EAN_8,
                BarcodeFormat.ITF,
                BarcodeFormat.CODE_128,
            ),
            DecodeHintType.TRY_HARDER to true,
        ),
    )
}

private fun decodeFrame(image: ImageProxy): ScanOutcome? {
    val (raw, rw, rh) = yPlane(image) ?: return null
    val rotation = image.imageInfo.rotationDegrees
    // Upright first; a device that reports no rotation still gets the four orientations tried, because a phone held
    // sideways is exactly when a QR stops being readable.
    val attempts = if (rotation == 0) listOf(0, 90, 180, 270) else listOf(rotation)
    for (degrees in attempts) {
        val (bytes, width, height) = rotate(raw, rw, rh, degrees)
        val text = runCatching {
            val source = PlanarYUVLuminanceSource(bytes, width, height, 0, 0, width, height, false)
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            ScanReader.decodeWithState(bitmap).text
        }.getOrNull() ?: continue
        val trimmed = text.trim()
        if (trimmed.isEmpty()) continue
        // A product barcode is a GTIN and keeps the product path; everything else is the person's own payload.
        val gtin = BarcodeLogic.gtinOrNull(trimmed)
        return if (gtin != null) ScanOutcome.Gtin(gtin) else ScanOutcome.Text(trimmed)
    }
    return null
}

/**
 * A decoded payload that is not a product barcode: shown exactly as it came, with the one action that fits it.
 * A link offers «افتح اللينك» — the person presses it, we never open it for them; anything else offers «انسخ»
 * (main, 21 Dec 2026). Nothing is uploaded, stored or acted on.
 */
@Composable
private fun ScannedTextCard(raw: String, onDismiss: () -> Unit) {
    val p = LocalRafeeq.current
    val ctx = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var copied by remember { mutableStateOf(false) }
    val isLink = raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        Text(
            ProductsSearchAssistantChrome.tr("المسح طلع مش باركود منتج"),
            fontWeight = FontWeight.Bold,
            color = p.mutedText,
        )
        Text(raw, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            if (isLink) {
                RfChip(ProductsSearchAssistantChrome.tr("افتح اللينك"), selected = false) {
                    runCatching { uriHandler.openUri(raw) }
                }
            } else {
                RfChip(
                    ProductsSearchAssistantChrome.tr(if (copied) "اتنسخ" else "انسخ"),
                    selected = false,
                ) {
                    val clip = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clip?.setPrimaryClip(ClipData.newPlainText("rafeeq-scan", raw))
                    copied = true
                }
            }
            RfChip(ProductsSearchAssistantChrome.tr("امسح تاني"), selected = false) { onDismiss() }
        }
    }
}
