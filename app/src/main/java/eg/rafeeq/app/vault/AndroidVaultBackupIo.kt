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

    override suspend fun export(fileName: String, json: String): Boolean {
        pendingJson = json
        val d = CompletableDeferred<Uri?>(); createResult = d
        launchCreate(fileName)
        val uri = d.await() ?: return false
        return withContext(Dispatchers.IO) {
            try { val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: return@withContext false; out.use { it.write(pendingJson.toByteArray(Charsets.UTF_8)) }; true }
            catch (e: Exception) { false }
        }
    }

    override suspend fun pick(): Pair<String, String>? {
        val d = CompletableDeferred<Uri?>(); openResult = d
        launchOpen()
        val uri = d.await() ?: return null
        return withContext(Dispatchers.IO) {
            try {
                val input = ctx.contentResolver.openInputStream(uri) ?: return@withContext null
                val text = input.use { String(it.readBytes(), Charsets.UTF_8) }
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
