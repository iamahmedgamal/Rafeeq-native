package eg.rafeeq.app.vault

import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import eg.rafeeq.app.vault.ui.VaultPdfIo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Writes the built PDF into the cache and hands it to the system share sheet. */
class AndroidVaultPdfIo(private val ctx: Context) : VaultPdfIo {
    override suspend fun share(fileName: String, base64Pdf: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeBytes(Base64.decode(base64Pdf, Base64.DEFAULT))
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) { false }
    }
}

@Composable
fun rememberVaultPdfIo(): VaultPdfIo {
    val ctx = LocalContext.current
    return remember { AndroidVaultPdfIo(ctx) }
}
