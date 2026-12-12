package eg.rafeeq.app.profile

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import eg.rafeeq.app.BuildConfig
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.core.Http
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * The one release the phone is allowed to install: `android-release.json`, served by the deployment at
 * `/api/account?action=android_release` (the same manifest the web updater reads, notes/update-chain.md).
 */
data class UpdateManifest(val version: String, val build: Int, val apkUrl: String, val apkSha256: String, val size: Long)

/**
 * Decides whether a newer build exists. The rules are the web updater's, copied rather than loosened: the
 * manifest must name this package, carry a semver version, an integer build above the installed one, a 64-hex
 * fingerprint, and an APK URL pinned to the release that version names. Anything else is not an update.
 *
 * The Play build asks nothing: the store owns updates there, and a sideloaded APK from inside a Play install
 * is exactly the path that breaks a Play-signed app.
 */
object UpdateCheck {
    const val PATH = "/api/account?action=android_release"
    const val PACKAGE = "eg.rafeeq.app"
    private val SEMVER = Regex("^\\d+\\.\\d+\\.\\d+$")
    private val SHA = Regex("^[0-9a-f]{64}$")

    fun apkUrlFor(version: String) = "https://github.com/iamahmedgamal/Rafeeq-eg/releases/download/v$version/rafeeq.apk"

    suspend fun newer(http: Http, currentBuild: Int = BuildConfig.VERSION_CODE): UpdateManifest? {
        if (BuildConfig.PLAY_BUILD) return null
        val o = http.getJson(PATH) ?: return null
        return parse(o, currentBuild)
    }

    fun parse(o: JSONObject, currentBuild: Int): UpdateManifest? {
        if (o.optString("packageName") != PACKAGE) return null
        val version = o.optString("version")
        if (!SEMVER.matches(version)) return null
        if (o.opt("build") !is Number) return null
        val build = o.optInt("build", -1)
        if (build <= currentBuild) return null
        val sha = o.optString("apkSha256").lowercase()
        if (!SHA.matches(sha)) return null
        val url = apkUrlFor(version)
        if (o.optString("apkUrl") != url) return null
        return UpdateManifest(version, build, url, sha, o.optLong("size", 0L))
    }
}

/** Download, fingerprint check, and the hand-off to the system installer. Nothing here installs silently. */
object UpdateInstall {
    /** Which manifest build was already downloaded and handed over, so the card goes quiet afterwards. */
    const val KEY_DOWNLOADED = "rfq_update_downloaded_build"

    fun file(ctx: Context): File {
        val dir = File(ctx.cacheDir, "shared")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "rafeeq-update.apk")
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /**
     * The fingerprint is checked before a single byte reaches the installer: a manifest and an APK that do not
     * match is the one failure that would otherwise install something nobody vouched for.
     */
    suspend fun download(http: Http, m: UpdateManifest, target: File): Result<File> = withContext(Dispatchers.IO) {
        try {
            val bytes = http.getBytes(m.apkUrl) ?: return@withContext Result.failure(IllegalStateException("التحميل ما رجعش حاجة"))
            val got = sha256(bytes)
            if (got != m.apkSha256) {
                target.delete()
                return@withContext Result.failure(IllegalStateException("البصمة مش مطابقة — التثبيت اتوقف"))
            }
            target.writeBytes(bytes)
            Result.success(target)
        } catch (e: Exception) {
            target.delete()
            Result.failure(e)
        }
    }

    fun install(ctx: Context, f: File): Boolean = try {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    } catch (e: Exception) {
        false
    }
}

/**
 * «تحديث جاهز» on «حسابي». Checks once per screen open, and only speaks when a newer build is published and
 * this one has not already been downloaded: after the hand-off it stays quiet until a newer manifest appears.
 * The Play build renders nothing at all.
 */
@Composable
fun UpdateCard(services: AppServices, currentBuild: Int = BuildConfig.VERSION_CODE) {
    if (BuildConfig.PLAY_BUILD) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf<UpdateManifest?>(null) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val m = runCatching { UpdateCheck.newer(services.http, currentBuild) }.getOrNull() ?: return@LaunchedEffect
        if (services.store.get(UpdateInstall.KEY_DOWNLOADED) != m.build.toString()) found = m
    }

    val m = found
    if (m == null && msg.isEmpty()) return

    RfCard {
        SectionTitle("تحديث جاهز")
        if (m != null) {
            val mb = if (m.size > 0) " · ${(m.size / 1048576.0).let { "%.1f".format(it) }} ميجا" else ""
            MutedText("نسخة ${m.version} نزلت على الموقع$mb. التنزيل من جوه التطبيق والتثبيت بموافقتك.")
            RfButton(if (busy) "بنزّل…" else "نزّل وثبّت", enabled = !busy, onClick = {
                busy = true
                msg = "بنزّل النسخة… استنى شوية."
                scope.launch {
                    val r = UpdateInstall.download(services.http, m, UpdateInstall.file(ctx))
                    r.onSuccess { f ->
                        services.store.set(UpdateInstall.KEY_DOWNLOADED, m.build.toString())
                        msg = if (UpdateInstall.install(ctx, f)) "المثبت فتح. لو النظام سأل، اسمح لرفيق بالتثبيت." else "معرفتش أفتح مثبت النظام."
                        found = null
                    }
                    r.onFailure { e ->
                        msg = e.message ?: "التنزيل ما كمّلش. جرّب تاني."
                    }
                    busy = false
                }
            })
        }
        if (msg.isNotEmpty()) MutedText(msg)
    }
}
