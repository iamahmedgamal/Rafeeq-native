package eg.rafeeq.app.core

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The real handoff: writes the bytes into the app cache and opens the system share sheet, which is also how a
 * user saves to Files or Drive. It reuses the one FileProvider the app already declares for the vault PDF, so
 * there is a single provider and a single chooser.
 */
class AndroidFileExportIo(private val ctx: Context) : FileExportIo {

    /** A share sheet always exists on Android, so every export control that asks can show itself. */
    override fun available(): Boolean = true

    override suspend fun share(fileName: String, mimeType: String, bytes: ByteArray): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
                val file = File(dir, fileName)
                file.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (e: Exception) {
                // A missing handler, a full cache or a revoked provider all land here; the caller shows its own
                // line, and a cancelled share never reaches this point.
                false
            }
        }
}

@Composable
fun rememberFileExportIo(): FileExportIo {
    val ctx = LocalContext.current
    return remember { AndroidFileExportIo(ctx) }
}
