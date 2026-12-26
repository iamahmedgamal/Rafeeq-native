package eg.rafeeq.app.vault

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.vault.ui.VaultImagePicker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * The vault's photo picker: the system photo picker, then each chosen image comes back as a data URL, which is
 * the shape the vault screen already stores. Only images are offered, at most [MAX_IMAGES] at a time, and an
 * image larger than [MAX_BYTES] is skipped rather than pushed into the stored document.
 */
class AndroidVaultImagePicker(
    private val ctx: Context,
    private val launch: (CompletableDeferred<List<Uri>>) -> Unit
) : VaultImagePicker {

    override suspend fun pick(): List<String> {
        val answer = CompletableDeferred<List<Uri>>()
        launch(answer)
        val uris = answer.await()
        return withContext(Dispatchers.IO) {
            uris.mapNotNull { uri -> runCatching { dataUrl(uri) }.getOrNull() }
        }
    }

    private fun dataUrl(uri: Uri): String? {
        val mime = ctx.contentResolver.getType(uri) ?: "image/jpeg"
        if (!mime.startsWith("image/")) return null
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_BYTES) return null
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        } ?: return null
        if (bytes.isEmpty()) return null
        return "data:" + mime + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    companion object {
        const val MAX_IMAGES = 10
        const val MAX_BYTES = 6 * 1024 * 1024
    }
}

@Composable
fun rememberVaultImagePicker(): VaultImagePicker {
    val ctx = LocalContext.current
    val pending = androidx.compose.runtime.remember { mutableStateOf<CompletableDeferred<List<Uri>>?>(null) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(AndroidVaultImagePicker.MAX_IMAGES)
    ) { uris ->
        pending.value?.complete(uris)
        pending.value = null
    }
    return remember(launcher) {
        AndroidVaultImagePicker(ctx) { answer ->
            // One picker at a time (build review, 25 Dec): a second tap replaced `pending` and the first caller
            // waited on a deferred that could never complete. Same guard as GooglePicker: answer the earlier one.
            val previous = pending.value
            pending.value = answer
            previous?.complete(emptyList())
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
}
