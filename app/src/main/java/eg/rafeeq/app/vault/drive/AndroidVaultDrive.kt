package eg.rafeeq.app.vault.drive

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import eg.rafeeq.app.expenses.Json
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The real Drive, over REST, with the `drive.file` scope only: the app sees the files it created itself and
 * nothing else in the account.
 *
 * The scope is asked for when the vault is opened, not at launch, so a person who never opens the vault never
 * sees a Drive prompt. The first ask comes back as a recoverable intent ([pendingConsent]); the screen launches
 * it and calls again.
 */
class AndroidVaultDrive(private val ctx: Context) : VaultDrive {

    /** Set when Google wants the person to approve the scope: the screen launches this and retries. */
    @Volatile var pendingConsent: Intent? = null

    private val scope = "oauth2:https://www.googleapis.com/auth/drive.file"
    private var cachedToken: String? = null

    override suspend fun token(): String? = withContext(Dispatchers.IO) {
        cachedToken?.let { return@withContext it }
        val account = try { GoogleSignIn.getLastSignedInAccount(ctx)?.account } catch (e: Exception) { null }
            ?: return@withContext null
        try {
            GoogleAuthUtil.getToken(ctx, account, scope).also { cachedToken = it }
        } catch (e: UserRecoverableAuthException) {
            pendingConsent = e.intent
            null
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun ensureFolder(): String? = withContext(Dispatchers.IO) {
        val tok = cachedToken ?: return@withContext null
        findId(tok, "mimeType = 'application/vnd.google-apps.folder' and name = '${VaultDriveBackup.FOLDER_NAME}' and trashed = false")
            ?: createFolder(tok)
    }

    override suspend fun findBackup(): Pair<String, String>? = withContext(Dispatchers.IO) {
        val tok = cachedToken ?: return@withContext null
        val folder = ensureFolder() ?: return@withContext null
        val q = "'$folder' in parents and name = '${VaultDriveBackup.FILE_NAME}' and trashed = false"
        val url = "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(q, "UTF-8")}" +
            "&fields=files(id,modifiedTime)&orderBy=modifiedTime%20desc&pageSize=1"
        val body = get(tok, url) ?: return@withContext null
        val first = Json.asArray(Json.asObject(Json.parse(body))?.get("files"))?.firstOrNull()
        val id = Json.string(Json.asObject(first)?.get("id")) ?: return@withContext null
        val modified = Json.string(Json.asObject(first)?.get("modifiedTime")) ?: ""
        id to modified
    }

    override suspend fun upload(fileId: String?, json: String): String? = withContext(Dispatchers.IO) {
        val tok = cachedToken ?: return@withContext null
        val folder = ensureFolder() ?: return@withContext null
        if (fileId != null) {
            // POST with X-HTTP-Method-Override, not PATCH (main, 24 Dec, P0): HttpURLConnection on Android rejects
            // PATCH outright, so every update after the first backup failed silently and the Drive copy stayed at
            // version one. Drive accepts the override header on the same endpoint.
            val url = "https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media"
            val bytes = json.toByteArray(Charsets.UTF_8)
            var (body, code) = call(tok, url, "POST", bytes, "application/json", overrideMethod = "PATCH")
                ?: ("" to -1)
            if (code == 401) {
                // The cached token expired: clear it and try once with a fresh one, instead of dropping the backup.
                val fresh = refreshToken()
                if (fresh != null) {
                    val again = call(fresh, url, "POST", bytes, "application/json", overrideMethod = "PATCH")
                    if (again != null) { body = again.first; code = again.second }
                }
            }
            return@withContext if (code in 200..299) fileId else null
        }
        val meta = Json.write(mapOf("name" to VaultDriveBackup.FILE_NAME, "parents" to listOf(folder)))
        val boundary = "rafiq" + System.nanoTime()
        val head = ("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n" +
            "--$boundary\r\nContent-Type: application/json\r\n\r\n").toByteArray(Charsets.UTF_8)
        val tail = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val body = head + json.toByteArray(Charsets.UTF_8) + tail
        val response = send(
            tok, "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id",
            "POST", body, "multipart/related; boundary=$boundary"
        ) ?: return@withContext null
        Json.string(Json.asObject(Json.parse(response))?.get("id"))
    }

    override suspend fun download(fileId: String): String? = withContext(Dispatchers.IO) {
        val tok = cachedToken ?: return@withContext null
        get(tok, "https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
    }

    override suspend fun deleteBackup(): Boolean = withContext(Dispatchers.IO) {
        val tok = cachedToken ?: return@withContext false
        // No ensureFolder here (build review, 25 Dec): deleting a backup that does not exist used to create the
        // app's folder first, so "remove my backup" left a new empty folder in the person's Drive. A missing folder
        // is not an error for a delete - there is nothing there to remove, which is the outcome asked for.
        val folder = findId(tok, "mimeType = 'application/vnd.google-apps.folder' and name = '${VaultDriveBackup.FOLDER_NAME}' and trashed = false")
            ?: return@withContext true
        // findBackup() also calls ensureFolder(), so the backup is looked up here without it.
        val q = "'$folder' in parents and name = '${VaultDriveBackup.FILE_NAME}' and trashed = false"
        val url = "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(q, "UTF-8")}" +
            "&fields=files(id)&orderBy=modifiedTime%20desc&pageSize=1"
        val body = get(tok, url)
        val file = body?.let { b -> Json.asArray(Json.asObject(Json.parse(b))?.get("files"))?.firstOrNull() }
            ?.let { first -> Json.string(Json.asObject(first)?.get("id")) }
        var ok = true
        if (file != null) ok = call(tok, "https://www.googleapis.com/drive/v3/files/$file", "DELETE", null, null) != null
        if (ok) ok = call(tok, "https://www.googleapis.com/drive/v3/files/$folder", "DELETE", null, null) != null
        ok
    }

    private fun findId(tok: String, q: String): String? {
        val url = "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(q, "UTF-8")}&fields=files(id)&pageSize=1"
        val body = get(tok, url) ?: return null
        val first = Json.asArray(Json.asObject(Json.parse(body))?.get("files"))?.firstOrNull()
        return Json.string(Json.asObject(first)?.get("id"))
    }

    private fun createFolder(tok: String): String? {
        val meta = Json.write(mapOf("name" to VaultDriveBackup.FOLDER_NAME, "mimeType" to "application/vnd.google-apps.folder"))
        val response = send(
            tok, "https://www.googleapis.com/drive/v3/files?fields=id",
            "POST", meta.toByteArray(Charsets.UTF_8), "application/json"
        ) ?: return null
        return Json.string(Json.asObject(Json.parse(response))?.get("id"))
    }

    /** Clears the cached token and asks for a new one: the 401 path, not a retry loop. */
    private fun refreshToken(): String? {
        val account = try { GoogleSignIn.getLastSignedInAccount(ctx)?.account } catch (e: Exception) { null } ?: return null
        // clearToken takes the token itself in this Play Services version, not (context, account, scope).
        cachedToken?.let { old -> runCatching { GoogleAuthUtil.clearToken(ctx, old) } }
        cachedToken = null
        return runCatching { GoogleAuthUtil.getToken(ctx, account, scope) }.getOrNull()?.also { cachedToken = it }
    }

    private fun get(tok: String, url: String): String? = call(tok, url, "GET", null, null)
        ?.takeIf { it.second in 200..299 }?.first

    /** Returns the body on 2xx and null on anything else: a failure is never read as an empty answer. */
    private fun send(tok: String, url: String, method: String, body: ByteArray, contentType: String): String? =
        call(tok, url, method, body, contentType)?.takeIf { it.second in 200..299 }?.first

    /**
     * One request. The status code comes back with the body, success or not (main, 24 Dec, P0): the caller has to
     * tell 401 from 500 to know whether a fresh token would save the write, and the old shape threw the code away.
     */
    private fun call(
        tok: String,
        url: String,
        method: String,
        body: ByteArray?,
        contentType: String?,
        overrideMethod: String? = null,
    ): Pair<String, Int>? {
        val conn = try { URL(url).openConnection() as HttpURLConnection } catch (e: Exception) { return null }
        return try {
            conn.requestMethod = method
            if (overrideMethod != null) conn.setRequestProperty("X-HTTP-Method-Override", overrideMethod)
            conn.connectTimeout = 10_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("Authorization", "Bearer $tok")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", contentType ?: "application/json")
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.use { String(it.readBytes(), Charsets.UTF_8) } ?: ""
            text to code
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }
}
