package eg.rafeeq.app.vault

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.vault.ui.VaultBackupIo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Live backup IO: system "create document" to save and "open document" to pick. Device-only, not unit-verifiable. */
class AndroidVaultBackupIo(
    private val ctx: Context,
    private val launchCreate: (String) -> Unit,
    private val launchOpen: () -> Unit,
) : VaultBackupIo {
    var createResult: CompletableDeferred<Uri?>? = null
    var openResult: CompletableDeferred<Uri?>? = null
    private var pendingJson = ""

    private companion object {
        /** The ceiling on a picked backup file. Anything bigger is not one of ours, and reading it is not worth an OOM. */
        const val MAX_BACKUP_BYTES = 8 * 1024 * 1024
    }

    override suspend fun export(fileName: String, json: String): Boolean {
        pendingJson = json
        // One system dialog at a time (build review, 25 Dec), the same guard GooglePicker uses: a second tap
        // overwrote `createResult`, and the first caller waited on a deferred nothing could complete - a coroutine
        // parked for the life of the process. The earlier caller is answered with null instead.
        val d = CompletableDeferred<Uri?>()
        val previous = createResult
        createResult = d
        previous?.complete(null)
        try {
            launchCreate(fileName)
        } catch (e: Exception) {
            if (createResult === d) createResult = null
            d.complete(null)
        }
        val uri = d.await() ?: return false
        if (createResult === d) createResult = null
        return withContext(Dispatchers.IO) {
            try { val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: return@withContext false; out.use { it.write(pendingJson.toByteArray(Charsets.UTF_8)) }; true }
            catch (e: Exception) { false }
        }
    }

    override suspend fun pick(): Pair<String, String>? {
        // The same one-dialog guard on the read side.
        val d = CompletableDeferred<Uri?>()
        val previous = openResult
        openResult = d
        previous?.complete(null)
        try {
            launchOpen()
        } catch (e: Exception) {
            if (openResult === d) openResult = null
            d.complete(null)
        }
        val uri = d.await() ?: return null
        if (openResult === d) openResult = null
        return withContext(Dispatchers.IO) {
            try {
                val input = ctx.contentResolver.openInputStream(uri) ?: return@withContext null
                // A cap before reading (build review, 25 Dec): readBytes() on a picked file had no ceiling, so a
                // large or wrong file took the whole process down with an OutOfMemoryError instead of saying no.
                // A vault backup is a few kilobytes; [MAX_BACKUP_BYTES] is a hundred times the largest one we make.
                val text = input.use { stream ->
                    val buffer = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(8 * 1024)
                    while (true) {
                        val read = stream.read(chunk)
                        if (read <= 0) break
                        buffer.write(chunk, 0, read)
                        if (buffer.size() > MAX_BACKUP_BYTES) return@withContext null
                    }
                    String(buffer.toByteArray(), Charsets.UTF_8)
                }
                val name = ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "backup.json"
                name to text
            } catch (e: Exception) { null }
        }
    }
}

@Composable
fun rememberVaultBackupIo(): VaultBackupIo {
    val ctx = LocalContext.current
    val holder = remember { arrayOfNulls<AndroidVaultBackupIo>(1) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { holder[0]?.createResult?.complete(it) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { holder[0]?.openResult?.complete(it) }
    return remember {
        AndroidVaultBackupIo(ctx, { create.launch(it) }, { open.launch(arrayOf("application/json", "text/plain", "*/*")) }).also { holder[0] = it }
    }
}
