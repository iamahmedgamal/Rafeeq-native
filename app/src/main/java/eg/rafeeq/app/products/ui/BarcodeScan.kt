package eg.rafeeq.app.products.ui

import eg.rafeeq.app.products.BarcodeDecoder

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
import androidx.compose.runtime.rememberUpdatedState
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
import eg.rafeeq.app.products.BarcodeLogic
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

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
fun BarcodeScanner(onCode: (String) -> Unit, onClose: () -> Unit, onManualEntry: (() -> Unit)? = null) {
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
    // A catch is felt (29 Dec, studio pass): the camera gives no other sign that it read the code before the result
    // screen replaces it, and a phone held at arm's length is not being looked at closely.
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        if (granted && scannedText != null) {
            ScannedTextCard(raw = scannedText!!, onDismiss = { scannedText = null })
        } else if (granted && !cameraFailed) {
            CameraPreview(
                onScan = { outcome ->
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    when (outcome) {
                        is ScanOutcome.Gtin -> onCode(outcome.code)
                        is ScanOutcome.Text -> scannedText = outcome.raw
                    }
                },
                onError = { cameraFailed = true },
            )
            MutedText(ProductsSearchAssistantChrome.tr("وجّه الكاميرا على الباركود أو الـQR وهيلقطه لوحده."))
        } else if (granted) {
            // A black preview with «وجّه الكاميرا» is a dead control; say it failed and give the way out
            // (21 Dec): the message used to point at a manual field that was collapsed.
            MutedText(ProductsSearchAssistantChrome.tr("الكاميرا ما اشتغلتش على الجهاز ده."))
            if (onManualEntry != null) {
                RfChip(ProductsSearchAssistantChrome.tr("اكتب الباركود يدويًا"), selected = false) { onManualEntry() }
            }
        } else {
            MutedText(
                if (asked) BarcodeLogic.CAMERA_DENIED
                else BarcodeLogic.CAMERA_RATIONALE,
            )
            RfChip(ProductsSearchAssistantChrome.tr("فعّل الكاميرا"), selected = false) {
                launcher.launch(Manifest.permission.CAMERA)
            }
            if (onManualEntry != null) {
                RfChip(ProductsSearchAssistantChrome.tr("اكتب الباركود يدويًا"), selected = false) { onManualEntry() }
            }
        }
        RfChip(ProductsSearchAssistantChrome.tr("إغلاق المسح"), selected = false) { onClose() }
    }
}

@Composable
private fun CameraPreview(onScan: (ScanOutcome) -> Unit, onError: () -> Unit = {}) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnScan by rememberUpdatedState(onScan)
    val currentOnError by rememberUpdatedState(onError)
    val executor = remember { Executors.newSingleThreadExecutor() }
    val delivered = remember { AtomicBoolean(false) }
    val disposed = remember { AtomicBoolean(false) }
    // Only release our own use cases; ProcessCameraProvider is shared by the app.
    val providerRef = remember { arrayOfNulls<ProcessCameraProvider>(1) }
    val useCases = remember { arrayOfNulls<androidx.camera.core.UseCase>(2) }

    fun releaseCamera() {
        (useCases[1] as? ImageAnalysis)?.clearAnalyzer()
        val owned = useCases.filterNotNull().toTypedArray()
        if (owned.isNotEmpty()) runCatching { providerRef[0]?.unbind(*owned) }
        providerRef[0] = null
        useCases.fill(null)
    }

    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            releaseCamera()
            executor.shutdown()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxWidth().height(260.dp),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val main = ContextCompat.getMainExecutor(ctx)
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                if (disposed.get()) return@addListener
                val provider = runCatching { providerFuture.get() }.getOrNull()
                if (provider == null) {
                    currentOnError()
                    return@addListener
                }
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { image ->
                    try {
                        if (!disposed.get() && !delivered.get()) {
                            val outcome = decode(image)
                            if (outcome != null && delivered.compareAndSet(false, true)) {
                                main.execute {
                                    if (!disposed.get()) {
                                        releaseCamera()
                                        currentOnScan(outcome)
                                    }
                                }
                            }
                        }
                    } finally {
                        image.close()
                    }
                }
                providerRef[0] = provider
                useCases[0] = preview
                useCases[1] = analysis
                runCatching {
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }.onFailure {
                    releaseCamera()
                    currentOnError()
                }
            }, main)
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

private fun decodeFrame(image: ImageProxy): ScanOutcome? {
    val plane = image.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val text = BarcodeDecoder.decodeLuma(
        bytes = bytes,
        width = image.width,
        height = image.height,
        rowStride = plane.rowStride,
        rotationDegrees = image.imageInfo.rotationDegrees,
        pixelStride = plane.pixelStride,
    ) ?: return null
    // A product barcode is a GTIN and keeps the product path; everything else is the person's own payload.
    val gtin = BarcodeLogic.gtinOrNull(text)
    return if (gtin != null) ScanOutcome.Gtin(gtin) else ScanOutcome.Text(text)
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
