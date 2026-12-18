package eg.rafeeq.app.pro

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** What came back from the photo picker, said in a way the screen can act on. */
sealed interface ScreenshotPick {
    data class Ok(val dataUrl: String, val bytes: Int, val digest: String) : ScreenshotPick
    /** A real image that will not fit in the request document however it is compressed. */
    object TooBig : ScreenshotPick
    /** Nothing was chosen, or the file could not be read as an image. */
    object Failed : ScreenshotPick
}

interface PaymentScreenshotPicker {
    suspend fun pick(): ScreenshotPick
}

/**
 * The payment screenshot, resized before it is kept.
 *
 * It travels inside the support ticket document (there is no object storage in this build), and a Firestore document
 * is capped at 1 MiB, so a 4 MB phone screenshot cannot go as it is. The image is sampled down while decoding, scaled
 * to [ManualPaymentRules.MAX_EDGE_PX] on its long edge, and re-encoded as JPEG, trying a lower quality before ever
 * telling the user their screenshot is too big. The bytes are the ones a human will look at, so the digest is taken
 * from exactly what is sent.
 */
class AndroidPaymentScreenshot(
    private val ctx: Context,
    private val launch: (CompletableDeferred<Uri?>) -> Unit,
) : PaymentScreenshotPicker {

    override suspend fun pick(): ScreenshotPick {
        val answer = CompletableDeferred<Uri?>()
        launch(answer)
        val uri = answer.await() ?: return ScreenshotPick.Failed
        return withContext(Dispatchers.IO) { encode(uri) }
    }

    private fun encode(uri: Uri): ScreenshotPick = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            ScreenshotPick.Failed
        } else {
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight) }
            val decoded = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            if (decoded == null) ScreenshotPick.Failed else encodeScaled(decoded)
        }
    } catch (e: Exception) {
        ScreenshotPick.Failed
    }

    private fun encodeScaled(decoded: Bitmap): ScreenshotPick {
        val scaled = scaleDown(decoded)
        for (quality in intArrayOf(ManualPaymentRules.JPEG_QUALITY, 55, 40)) {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val bytes = out.toByteArray()
            if (bytes.isEmpty()) continue
            val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (dataUrl.length <= ManualPaymentRules.MAX_DATA_URL_CHARS) {
                return ScreenshotPick.Ok(dataUrl, bytes.size, ManualPaymentRules.digest(bytes))
            }
        }
        return ScreenshotPick.TooBig
    }

    private fun scaleDown(src: Bitmap): Bitmap {
        val longest = maxOf(src.width, src.height)
        if (longest <= ManualPaymentRules.MAX_EDGE_PX) return src
        val ratio = ManualPaymentRules.MAX_EDGE_PX.toDouble() / longest
        val w = maxOf(1, (src.width * ratio).toInt())
        val h = maxOf(1, (src.height * ratio).toInt())
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    /** Power of two, so the decoder throws pixels away instead of the screen carrying them into memory first. */
    private fun sampleSize(width: Int, height: Int): Int {
        // By the long edge: requiring BOTH edges to stay large decoded a
        // 30000x1000 image at full size into memory before scaling.
        var sample = 1
        while (maxOf(width, height) / (sample * 2) >= ManualPaymentRules.MAX_EDGE_PX) sample *= 2
        return sample
    }
}

@Composable
fun rememberPaymentScreenshotPicker(): PaymentScreenshotPicker {
    val ctx = LocalContext.current
    val pending = remember { mutableStateOf<CompletableDeferred<Uri?>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        pending.value?.complete(uri)
        pending.value = null
    }
    return remember(launcher) {
        AndroidPaymentScreenshot(ctx) { answer ->
            // A second pick while one is open would overwrite `pending` and
            // leave the first caller suspended forever.
            if (pending.value != null) { answer.complete(null); return@AndroidPaymentScreenshot }
            pending.value = answer
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
}
