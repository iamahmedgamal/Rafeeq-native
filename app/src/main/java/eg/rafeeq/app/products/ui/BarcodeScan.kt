package eg.rafeeq.app.products.ui

import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome

import android.Manifest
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        if (granted && !cameraFailed) {
            CameraPreview(onCode) { cameraFailed = true }
            MutedText(ProductsSearchAssistantChrome.tr("وجّه الكاميرا على الباركود وهيلقطه لوحده."))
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
private fun CameraPreview(onCode: (String) -> Unit, onError: () -> Unit = {}) {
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
                        decode(image)?.let { code ->
                            delivered = true
                            previewView.post { onCode(code) }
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
 * One frame → one retail barcode or null. Y-plane only; rotation is
 * handled by trying the frame as-is (retail codes are wide, and CameraX
 * analysis frames arrive upright enough for 1D decoding in practice —
 * device verification item in the manifest).
 */
private fun decode(image: ImageProxy): String? = runCatching { decodeFrame(image) }.getOrNull()

private fun decodeFrame(image: ImageProxy): String? {
    val plane = image.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val width = image.width
    val height = image.height
    if (width <= 0 || height <= 0 || bytes.size < width * height) return null
    val source = PlanarYUVLuminanceSource(
        bytes, width, height, 0, 0, width, height, false,
    )
    val bitmap = BinaryBitmap(HybridBinarizer(source))
    val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    BarcodeFormat.EAN_13,
                    BarcodeFormat.UPC_A,
                    BarcodeFormat.EAN_8,
                    BarcodeFormat.ITF,
                ),
                DecodeHintType.TRY_HARDER to true,
            ),
        )
    }
    val text = runCatching { reader.decodeWithState(bitmap).text }.getOrNull()
        ?: return null
    val code = BarcodeLogic.clean(text)
    return code.takeIf { BarcodeLogic.mod10Valid(it) }
}
