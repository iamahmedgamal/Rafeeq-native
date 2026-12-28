package eg.rafeeq.app.profile

import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.mutedText

import eg.rafeeq.app.i18n.HomeProfileChrome

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.BuildConfig
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.core.Http
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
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
/** How the dashboard wants an available update presented (settings/app, read through the same API). */
data class UpdateReleaseNotes(val version: String, val build: Int, val apkUrl: String, val sha: String,
                              val show: Boolean, val ar: String, val en: String) {
    fun forManifest(m: UpdateManifest, english: Boolean): String =
        if (show && version == m.version && build == m.build && apkUrl == m.apkUrl && sha == m.apkSha256)
            (if (english) en else ar).take(4000) else ""
}
data class UpdatePolicy(val mode: String, val minSupportedBuild: Int, val notes: UpdateReleaseNotes? = null) {
    val mandatory: Boolean get() = mode == "mandatory"
    val silent: Boolean get() = mode == "silent"
    companion object { val DEFAULT = UpdatePolicy("optional", 0) }
}

object UpdateCheck {
    const val PATH = "/api/account?action=android_release"
    const val POLICY_PATH = "/api/account?action=app_update"
    const val PACKAGE = "eg.rafeeq.app"
    private val SEMVER = Regex("^\\d+\\.\\d+\\.\\d+$")
    private val SHA = Regex("^[0-9a-f]{64}$")

    fun apkUrlFor(version: String) = "https://github.com/iamahmedgamal/Rafeeq-eg/releases/download/v$version/rafeeq.apk"

    suspend fun newer(http: Http, currentBuild: Int = BuildConfig.VERSION_CODE): UpdateManifest? {
        if (BuildConfig.PLAY_BUILD) return null
        val o = http.getJson(PATH) ?: return null
        return parse(o, currentBuild)
    }

    /**
     * The dashboard's decision, or the default when it cannot be read. A policy that cannot be read never turns a
     * screen into a wall: it falls back to the optional banner, which is the behaviour the app shipped with.
     */
    suspend fun policy(http: Http): UpdatePolicy {
        if (BuildConfig.PLAY_BUILD) return UpdatePolicy.DEFAULT
        val o = try { http.getJson(POLICY_PATH) } catch (e: Exception) { null } ?: return UpdatePolicy.DEFAULT
        return parsePolicy(o)
    }

    fun parsePolicy(o: JSONObject): UpdatePolicy {
        val mode = o.optString("updateMode")
        if (mode !in setOf("optional", "mandatory", "silent")) return UpdatePolicy.DEFAULT
        val min = if (o.opt("minSupportedBuild") is Number) o.optInt("minSupportedBuild", 0) else 0
        val notes = o.optJSONObject("release")?.let { r ->
            parse(r.put("packageName", PACKAGE), 0)?.let { manifest ->
                UpdateReleaseNotes(manifest.version, manifest.build, manifest.apkUrl, manifest.apkSha256,
                    r.optBoolean("showWhatsNew"), r.optString("notesAr"), r.optString("notesEn"))
            }
        }
        return UpdatePolicy(mode, if (min > 0) min else 0, notes)
    }

    /** Whether this build is below the floor the dashboard published: the one case that blocks the app. */
    fun mustUpdate(policy: UpdatePolicy, currentBuild: Int = BuildConfig.VERSION_CODE): Boolean =
        policy.minSupportedBuild > 0 && currentBuild < policy.minSupportedBuild

    /**
     * Whether the blocking screen owns the app. The published floor always blocks; `updateMode=mandatory`
     * blocks only when a newer installable manifest actually exists, so a mandatory flag published ahead of
     * its release cannot wall a build with nothing to install. Before this, mandatory without a floor fell
     * through to the dismissible home banner, which is the opposite of what the dashboard asked for.
     */
    fun blocksApp(policy: UpdatePolicy, currentBuild: Int, hasNewerManifest: Boolean): Boolean =
        mustUpdate(policy, currentBuild) || (policy.mandatory && hasNewerManifest)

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

/**
 * Where the update button must send a person, decided by how this copy was installed (main, 21 Dec).
 *
 * A copy that came from Google Play cannot be updated by our APK: Play re-signs the app with the app-signing key,
 * so the upload-key APK we publish on the site does not match the installed signature and Android refuses the
 * install — after an 18 MB download. A Play copy therefore opens the store listing, and every other copy keeps the
 * APK the site publishes. Pure, so both branches are unit-testable without a phone.
 */
enum class UpdateTarget { STORE, APK }

object UpdateRoute {
    /** Google Play's own installer package, the value `getInstallSourceInfo` reports for a store install. */
    const val PLAY_PACKAGE = "com.android.vending"
    const val MARKET = "market://details?id="
    const val STORE_WEB = "https://play.google.com/store/apps/details?id="

    fun targetFor(installerPackage: String?): UpdateTarget =
        if (installerPackage == PLAY_PACKAGE) UpdateTarget.STORE else UpdateTarget.APK
}

/** Download, fingerprint check, and the hand-off to the system installer. Nothing here installs silently. */
/** The page that hands the same build out by hand, for anyone the in-app path cannot reach (main, 24 Dec). */
const val INSTALL_PAGE = "https://rafeeq-eg.pages.dev/install"

object UpdateInstall {
    /** «بعدين» — the build the person said not to offer again (the old app's rfq_upd_dismissed). */
    const val KEY_DISMISSED = "rfq_update_dismissed_build"

    fun file(ctx: Context, manifest: UpdateManifest): File =
        UpdateArtifactFiles.target(File(ctx.cacheDir, "shared"), manifest.build, manifest.apkSha256)

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** The one fingerprint rule: a manifest and an APK that do not match install nothing. */
    fun verify(target: File, expected: String): Boolean {
        // Streamed, never readBytes(): the APK is tens of megabytes and the floor device is Android 7
        // with little heap to spare, so holding the whole file to hash it is the one allocation that
        // can kill the update on exactly the phones that need it most.
        val got = try {
            val digest = MessageDigest.getInstance("SHA-256")
            target.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    digest.update(buf, 0, n)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) { return false }
        if (got == expected) return true
        target.delete()
        return false
    }

    /**
     * The download the banner drives, with the percentage the old app showed on its button. Same fingerprint
     * rule as [download]; it streams so the person sees movement on an 18 MB file over a phone connection.
     */
    suspend fun downloadStreaming(m: UpdateManifest, target: File, onProgress: (Int) -> Unit = {}): Result<File> =
        withContext(Dispatchers.IO) {
            // Every attempt owns its temporary file: a cancelled screen may still be unwinding while
            // another screen starts downloading. It must never delete or truncate the next attempt's bytes.
            try {
                UpdateArtifactFiles.withPending(target) { part ->
                    val conn = (java.net.URL(m.apkUrl).openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 15_000
                        readTimeout = 60_000
                        instanceFollowRedirects = true
                    }
                    try {
                        if (conn.responseCode !in 200..299) {
                            return@withPending Result.failure(IllegalStateException("الخادم رد ${conn.responseCode}"))
                        }
                        val total = conn.contentLengthLong.takeIf { it > 0 } ?: m.size
                        // The manifest names the size, so anything past it is not the published APK: stop
                        // there instead of filling the cache until the fingerprint fails at the end. With no
                        // published size, a generous ceiling still bounds a runaway response.
                        val cap = if (m.size > 0) m.size else 256L * 1024 * 1024
                        var read = 0L
                        conn.inputStream.use { input ->
                            part.outputStream().use { out ->
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    // A cancelled download stops writing (review, 7.3): the loop had no cancellation
                                    // check, so leaving the screen left an IO thread writing an 18MB file.
                                    currentCoroutineContext().ensureActive()
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    read += n
                                    if (read > cap) throw IllegalStateException("ملف التحديث مش مطابق للنسخة المنشورة، فالتثبيت اتوقف. جرّب تاني بعد شوية.")
                                    out.write(buf, 0, n)
                                    if (total > 0) onProgress(((read * 100) / total).toInt().coerceIn(0, 100))
                                }
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                    currentCoroutineContext().ensureActive()
                    if (!verify(part, m.apkSha256)) {
                        return@withPending Result.failure(IllegalStateException("ملف التحديث مش مطابق للنسخة المنشورة، فالتثبيت اتوقف. جرّب تاني بعد شوية."))
                    }
                    currentCoroutineContext().ensureActive()
                    // A publish failure is a failed attempt, not a copy into the installer-visible destination.
                    UpdateArtifactFiles.publish(part, target)
                    Result.success(target)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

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
                return@withContext Result.failure(IllegalStateException("ملف التحديث مش مطابق للنسخة المنشورة، فالتثبيت اتوقف. جرّب تاني بعد شوية."))
            }
            target.writeBytes(bytes)
            Result.success(target)
        } catch (e: Exception) {
            target.delete()
            Result.failure(e)
        }
    }

    /**
     * Android refuses an install intent from an app that is not allowed to install unknown apps, and it refuses
     * it with a system dialog the app cannot see the answer to. So the permission is checked first and the person
     * is sent to the one switch that fixes it; coming back and tapping again is the whole flow, which is what the
     * published build did with its `needs_permission` result.
     */
    /**
     * REJECTED is the download that is not the update we asked for: the file the installer was about to receive
     * named another package, another build, or a certificate that is not the one already on the phone. It is a
     * separate outcome from FAILED because the person can do nothing about it by pressing again - the next thing
     * to try is the install page, not the same button.
     */
    enum class Outcome { STARTED, NEEDS_PERMISSION, FAILED, REJECTED }

    private val infoFlags: Int
        get() = if (android.os.Build.VERSION.SDK_INT >= 28) {
            android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION") android.content.pm.PackageManager.GET_SIGNATURES
        }

    /** The signing certificate of a package, installed or archived, as the same sha256 the release prints. */
    private fun signerSha256(info: android.content.pm.PackageInfo?): String? = runCatching {
        val bytes = if (android.os.Build.VERSION.SDK_INT >= 28) {
            info?.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION") info?.signatures?.firstOrNull()?.toByteArray()
        }
        bytes?.let { sha256(it) }
    }.getOrNull()

    /**
     * What the downloaded file claims to be, read from the file itself. The Capacitor wrapper checked all three of
     * these before handing a file to the installer and the native path kept only the sha256 (security review, 24
     * Dec): a manifest whose sha256 matched a file that is not this app, or is this app at another build, or is
     * signed with a stranger's key, would have gone straight to the system installer.
     */
    fun verifyArchive(ctx: Context, f: File, expectedBuild: Int): Boolean {
        val pm = ctx.packageManager
        // The ?: wraps the whole conditional (review, 24 Dec): written after the else branch it bound to that
        // branch alone, so on API 33+ a file that is not an APK returned null and was dereferenced instead of
        // rejected - the person saw «معرفتش أفتح مثبت النظام» instead of the honest refusal.
        val archive = (
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                pm.getPackageArchiveInfo(f.absolutePath, android.content.pm.PackageManager.PackageInfoFlags.of(infoFlags.toLong()))
            } else {
                pm.getPackageArchiveInfo(f.absolutePath, infoFlags)
            }
            ) ?: return false
        if (archive.packageName != UpdateCheck.PACKAGE) return false
        // longVersionCode arrived in API 28 and minSdk is 24: the deprecated field is the same number below it.
        val archiveBuild = if (android.os.Build.VERSION.SDK_INT >= 28) {
            archive.longVersionCode
        } else {
            @Suppress("DEPRECATION") archive.versionCode.toLong()
        }
        if (archiveBuild != expectedBuild.toLong()) return false
        val installed = if (android.os.Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(infoFlags.toLong()))
        } else {
            pm.getPackageInfo(ctx.packageName, infoFlags)
        }
        val mine = signerSha256(installed) ?: return false
        val theirs = signerSha256(archive) ?: return false
        return mine == theirs
    }

    /**
     * The package that installed this copy, or null when the system does not say. `getInstallSourceInfo` needs
     * API 30; below that the deprecated call answers the same question, and a failure is "unknown", which keeps
     * the APK path rather than sending a sideloaded copy to a store it never came from.
     */
    fun installSource(ctx: Context): String? = runCatching {
        val pm = ctx.packageManager
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            pm.getInstallSourceInfo(ctx.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(ctx.packageName)
        }
    }.getOrNull()

    /** True when the store owns this copy's updates. */
    fun fromPlay(ctx: Context): Boolean = UpdateRoute.targetFor(installSource(ctx)) == UpdateTarget.STORE

    /**
     * The store listing, opened in the Play app when it is there and in the browser when it is not. Never a silent
     * no-op: if neither opens, the person sees nothing happen, which is why the web link is the second try.
     */
    fun openStore(ctx: Context) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse(UpdateRoute.MARKET + UpdateCheck.PACKAGE))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = Intent(Intent.ACTION_VIEW, Uri.parse(UpdateRoute.STORE_WEB + UpdateCheck.PACKAGE))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(market) }.isFailure) runCatching { ctx.startActivity(web) }
    }

    fun install(ctx: Context, f: File, expectedBuild: Int): Outcome {
        // Before any permission prompt or hand-off: the file must be this app, at the build the manifest named,
        // signed with the key already on this phone. A block body, not an expression body, because the refusal
        // returns before the try: Kotlin does not allow return in an expression body (compile-check 51465619040).
        if (!verifyArchive(ctx, f, expectedBuild)) return Outcome.REJECTED
        return try {
        // API 26+ only (review, 22 Dec): minSdk is 24, and canRequestPackageInstalls does not exist on 24/25 - it
        // throws NoSuchMethodError, which is an Error, so the catch below never saw it and the process died right
        // after an 18MB download on exactly the phones the comments say need the update most. Below 26 the system
        // installer shows its own unknown-sources prompt.
        if (android.os.Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            Outcome.NEEDS_PERMISSION
        } else {
            // The hand-off itself lives in the flavour source sets (main, 23 Dec): the website build compiles the
            // real intent, the Play build compiles a no-op, so the Play artefact carries no install path at all.
            if (UpdateInstallIntent.start(ctx, f)) Outcome.STARTED else Outcome.FAILED
        }
        } catch (e: Exception) {
            Outcome.FAILED
        }
    }
}

/**
 * «تحديث جاهز» on «حسابي». Checks once per screen open and shows a manifest with a newer build than
 * the one actually installed. Opening Android's installer does not hide it.
 * The Play build renders nothing at all.
 */
@Composable
fun UpdateCard(services: AppServices, currentBuild: Int = BuildConfig.VERSION_CODE) {
    if (BuildConfig.PLAY_BUILD) {
        // The Play copy updates itself nowhere (main, 23 Dec: Rafeeq is live on Play, and Google's Device and
        // Network Abuse policy forbids a store app from updating itself outside Play or pulling executable code
        // from anywhere else). So the Play build renders no download, no installer and no progress: one row that
        // answers "how do I update" with the store listing, which is where the update actually comes from.
        PlayStoreUpdateCard()
        return
    }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf<UpdateManifest?>(null) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf<UpdateReleaseNotes?>(null) }

    LaunchedEffect(Unit) {
        val m = runCatching { UpdateCheck.newer(services.http, currentBuild) }.getOrNull() ?: return@LaunchedEffect
        // An installer hand-off does not prove a successful installation. The manifest's comparison
        // with the actually installed version is the only suppression after an update.
        found = m
        notes = UpdateCheck.policy(services.http).notes
    }

    val m = found
    if (m == null && msg.isEmpty()) return

    RfCard {
        SectionTitle(HomeProfileChrome.tr("تحديث جاهز"))
        if (m != null) {
            val mb = if (m.size > 0) " · ${"%.1f".format(m.size / 1048576.0)} ${HomeProfileChrome.tr("ميجا")}" else ""
            MutedText(HomeProfileChrome.tr("نسخة {m_version} نزلت على الموقع{mb}. التنزيل من جوه التطبيق والتثبيت بموافقتك.", mapOf("m_version" to (m.version), "mb" to (mb))))
            notes?.forManifest(m, eg.rafeeq.app.i18n.Strings.lang == "en")?.takeIf { it.isNotBlank() }?.let { MutedText(it) }
            RfButton(if (busy) HomeProfileChrome.tr("بنزّل…") else HomeProfileChrome.tr("نزّل وثبّت"), enabled = !busy, onClick = {
                if (UpdateInstall.fromPlay(ctx)) { UpdateInstall.openStore(ctx); return@RfButton }
                busy = true
                msg = HomeProfileChrome.tr("بنزّل النسخة… استنى شوية.")
                scope.launch {
                    // Streaming like the banner and the gate: download() holds the whole APK in memory,
                    // which is the allocation a low-heap Android 7 phone cannot spare.
                    val r = UpdateInstall.downloadStreaming(m, UpdateInstall.file(ctx, m))
                    r.onSuccess { f ->
                        val outcome = UpdateInstall.install(ctx, f, m.build)
                        msg = when (outcome) {
                            UpdateInstall.Outcome.STARTED -> HomeProfileChrome.tr("كمّل التثبيت من شاشة أندرويد. لو خرجت منها قبل التثبيت، تقدر تحاول تاني.")
                            UpdateInstall.Outcome.NEEDS_PERMISSION ->
                                HomeProfileChrome.tr("اسمح لرفيق بالتثبيت من الإعدادات اللي فتحت، وبعدين اضغط «نزّل وثبّت» تاني.")
                            UpdateInstall.Outcome.FAILED -> HomeProfileChrome.tr("معرفتش أفتح مثبت النظام. جرّب تاني.")
                            UpdateInstall.Outcome.REJECTED ->
                                HomeProfileChrome.tr("الملف اللي نزل مش نسخة رفيق الموقّعة، فمش هيتثبت. جرّب تنزّله من صفحة التثبيت.")
                        }
                        // Keep the retry button after every outcome. STARTED only opened Android's installer.
                    }
                    r.onFailure { e ->
                        msg = e.message ?: HomeProfileChrome.tr("التنزيل ما كمّلش. جرّب تاني.")
                    }
                    busy = false
                }
            })
        }
        if (msg.isNotEmpty()) MutedText(msg)
    }
}

/**
 * The Play build's only update surface: a quiet card whose button opens the store listing.
 *
 * It carries no version number, no size and no promise of an in-app install - on Play the store owns the update,
 * and the words here must not suggest otherwise.
 */
@Composable
private fun PlayStoreUpdateCard() {
    val ctx = LocalContext.current
    RfCard {
        SectionTitle(HomeProfileChrome.tr("تحديث جاهز"))
        MutedText(HomeProfileChrome.tr("التحديثات بتيجي من جوجل بلاي. لو فيه نسخة أحدث، هتلاقيها على صفحة رفيق في المتجر."))
        RfButton(HomeProfileChrome.tr("افتح صفحة المتجر"), onClick = { UpdateInstall.openStore(ctx) })
    }
}

/**
 * The home-screen banner, taken from the build people are running today (App.jsx: the optional update card):
 * the same words, the same two choices, and the percentage on the button while the file comes down. Tapping
 * «حدّث» downloads inside the app and hands the file to Android's own installer; nothing here installs anything
 * by itself. «بعدين» remembers that build, so the same version is never offered twice.
 */
@Composable
fun UpdateBanner(services: AppServices, currentBuild: Int = BuildConfig.VERSION_CODE) {
    if (BuildConfig.PLAY_BUILD) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf<UpdateManifest?>(null) }
    var pct by remember { mutableStateOf<Int?>(null) }
    var notice by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val m = runCatching { UpdateCheck.newer(services.http, currentBuild) }.getOrNull() ?: return@LaunchedEffect
        val policy = UpdateCheck.policy(services.http)
        // Mandatory is a wall, not a banner, and silent means the dashboard does not want a banner at all.
        if (policy.silent || policy.mandatory || UpdateCheck.mustUpdate(policy, currentBuild)) return@LaunchedEffect
        val dismissed = services.store.get(UpdateInstall.KEY_DISMISSED)?.toIntOrNull() ?: 0
        if (dismissed >= m.build) return@LaunchedEffect
        found = m
    }

    val m = found
    if (m == null && notice.isEmpty()) return
    RfCard {
        if (m == null) {
            MutedText(notice)
            return@RfCard
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(HomeProfileChrome.tr("فيه تحديث جديد"), fontSize = RafeeqType.label, fontWeight = FontWeight.Bold)
                    Text("  v${m.version}", fontSize = RafeeqType.caption)
                }
                MutedText(HomeProfileChrome.tr("اختياري، نزّله وقت ما تحب."))
            }
            Text(
                HomeProfileChrome.tr("بعدين"),
                fontSize = RafeeqType.caption,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable {
                    services.store.set(UpdateInstall.KEY_DISMISSED, m.build.toString())
                    found = null
                }.padding(horizontal = 10.dp, vertical = 8.dp),
            )
            RfButton(if (pct != null) "${pct}%" else HomeProfileChrome.tr("حدّث"), enabled = pct == null, onClick = {
                if (UpdateInstall.fromPlay(ctx)) { UpdateInstall.openStore(ctx); return@RfButton }
                pct = 0
                notice = ""
                scope.launch {
                    val r = UpdateInstall.downloadStreaming(m, UpdateInstall.file(ctx, m)) { pct = it }
                    r.onSuccess { f ->
                        val outcome = UpdateInstall.install(ctx, f, m.build)
                        notice = when (outcome) {
                            UpdateInstall.Outcome.STARTED ->
                                HomeProfileChrome.tr("كمّل التثبيت من شاشة أندرويد. لو خرجت منها قبل التثبيت، تقدر تحاول تاني.")
                            UpdateInstall.Outcome.NEEDS_PERMISSION ->
                                HomeProfileChrome.tr("اسمح بتثبيت التطبيقات من الإعدادات ثم اضغط «حدّث» مرة أخرى.")
                            UpdateInstall.Outcome.FAILED ->
                                HomeProfileChrome.tr("معرفتش أفتح مثبت النظام. جرّب تاني.")
                            UpdateInstall.Outcome.REJECTED ->
                                HomeProfileChrome.tr("الملف اللي نزل مش نسخة رفيق الموقّعة، فمش هيتثبت. جرّب تنزّله من صفحة التثبيت.")
                        }
                        pct = null
                        // STARTED only opened the installer; cancelling it must leave this button retryable.
                    }
                    r.onFailure { e ->
                        pct = null
                        notice = if (e.message?.contains("البصمة") == true) {
                            HomeProfileChrome.tr("بيانات التحديث المنشور مش متطابقة، ما بدأش التنزيل. جرّب لاحقاً أو تواصل مع الدعم.")
                        } else {
                            HomeProfileChrome.tr("التحديث ما اتحمّلش جوه التطبيق: {error}", mapOf("error" to (e.message ?: HomeProfileChrome.tr("الشبكة فصلت"))))
                        }
                    }
                }
            })
        }
        if (notice.isNotEmpty()) MutedText(notice)
    }
}

/**
 * The blocking screen, for a build the dashboard has marked as no longer supported: the same words the published
 * build shows, and the only way past it is the update. It cannot be dismissed, but it can fail: if the manifest
 * does not hold together there is nothing to install, and a wall with no door is worse than no wall - so a build
 * with no installable release shows the reason instead of pretending to update.
 */
@Composable
fun MandatoryUpdateGate(services: AppServices, currentBuild: Int = BuildConfig.VERSION_CODE) {
    if (BuildConfig.PLAY_BUILD) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var blocking by remember { mutableStateOf(false) }
    // Whether the wall is allowed to be the last word (main, 28 Dec 2026): a floor the dashboard published as
    // `optional` must not become a one-way door. The wall still blocks the unsupported build, but the person keeps a
    // way back into the app and the ordinary update banner carries the rest.
    var policy by remember { mutableStateOf(UpdatePolicy.DEFAULT) }
    var dismissed by remember { mutableStateOf(false) }
    var manifest by remember { mutableStateOf<UpdateManifest?>(null) }
    var pct by remember { mutableStateOf<Int?>(null) }
    var notice by remember { mutableStateOf("") }
    var retry by remember { mutableStateOf(0) }

    LaunchedEffect(retry) {
        // The wall lifts before anything is asked (review, 7.9): blocking was set and never cleared, so a floor the
        // dashboard later lifted - or a retry whose policy call failed - left a full-screen wall with no message
        // until the process restarted.
        blocking = false
        dismissed = false
        val asked = UpdateCheck.policy(services.http)
        policy = asked
        if (!asked.mandatory && !UpdateCheck.mustUpdate(asked, currentBuild)) return@LaunchedEffect
        // Nothing installable means no wall (review, 7.2): a policy published before its asset existed, a typo in
        // the manifest, or one flaky request used to lock every sideloaded user out of the app, prayer times
        // included - the opposite of the rule this file states in its own comments.
        val found = runCatching { UpdateCheck.newer(services.http, currentBuild) }.getOrNull()
            ?: return@LaunchedEffect
        if (!UpdateCheck.blocksApp(asked, currentBuild, true)) return@LaunchedEffect
        blocking = true
        manifest = found
    }

    if (!blocking || dismissed) return
    Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
        RfCard(Modifier.padding(24.dp)) {
            SectionTitle(HomeProfileChrome.tr("محتاج تحدّث رفيق"))
            MutedText(HomeProfileChrome.tr("النسخة دي مبقتش مدعومة. التحديث بيحافظ على بياناتك كلها."))
            val m = manifest
            if (m != null) {
                MutedText(HomeProfileChrome.tr("النسخة الجديدة: v{m_version}", mapOf("m_version" to (m.version))))
                RfButton(if (pct != null) HomeProfileChrome.tr("جارٍ التحميل {pct}%", mapOf("pct" to (pct))) else HomeProfileChrome.tr("حدّث دلوقتي"), enabled = pct == null, onClick = {
                    if (UpdateInstall.fromPlay(ctx)) { UpdateInstall.openStore(ctx); return@RfButton }
                    pct = 0
                    notice = ""
                    scope.launch {
                        val r = UpdateInstall.downloadStreaming(m, UpdateInstall.file(ctx, m)) { pct = it }
                        r.onSuccess { f ->
                            pct = null
                            notice = when (UpdateInstall.install(ctx, f, m.build)) {
                                UpdateInstall.Outcome.STARTED -> HomeProfileChrome.tr("كمّل التثبيت من شاشة أندرويد.")
                                UpdateInstall.Outcome.NEEDS_PERMISSION ->
                                    HomeProfileChrome.tr("اسمح بتثبيت التطبيقات من الإعدادات ثم اضغط «حدّث دلوقتي» مرة أخرى.")
                                UpdateInstall.Outcome.FAILED -> HomeProfileChrome.tr("معرفتش أفتح مثبت النظام. جرّب تاني.")
                                UpdateInstall.Outcome.REJECTED -> {
                                    // A file this build cannot install will never install on retry: leave for the
                                    // page that hands over the right build instead of looping the same download.
                                    HomeProfileChrome.tr("الملف اللي نزل مش نسخة رفيق الموقّعة، فمش هيتثبت. نزّلها من صفحة التثبيت.")
                                        .also { openInstallPage(ctx) }
                                }
                            }
                        }
                        r.onFailure { e ->
                            pct = null
                            notice = HomeProfileChrome.tr("التحديث ما اتحمّلش جوه التطبيق: {error}", mapOf("error" to (e.message ?: HomeProfileChrome.tr("الشبكة فصلت"))))
                        }
                    }
                })
            }
            if (notice.isNotEmpty()) MutedText(notice)
            // Retry was dead (review, 24 Dec): its condition was m == null, and while the wall is up the manifest
            // is always non-null, so the counter never moved and the effect never ran again. A notice means the
            // last attempt failed; that is exactly when the person needs the button.
            if (notice.isNotEmpty() || m == null) {
                RfButton(HomeProfileChrome.tr("حاول تاني"), onClick = { notice = ""; retry++ })
            }
            // The door in the wall (main, 24 Dec, security review): every failure above - no manifest, a blocked
            // network, a sha that does not match, an installer that refuses - used to leave one button that
            // repeated the same failure. This one leaves the app for the install page, which is the same build by
            // hand. Secondary on purpose: retry stays the primary action, this is the way out.
            Text(
                HomeProfileChrome.tr("افتح صفحة التثبيت"),
                fontSize = RafeeqType.caption,
                fontWeight = FontWeight.SemiBold,
                color = LocalRafeeq.current.mutedText,
                modifier = Modifier
                    .clickable { openInstallPage(ctx) }
                    .padding(top = 10.dp, bottom = 4.dp),
            )
            // The way back into the app, for a floor that is not mandatory. A published floor still blocks the
            // unsupported build; it does not take the app away from someone whose dashboard never said «mandatory».
            if (!policy.mandatory) {
                Text(
                    HomeProfileChrome.tr("بعدين"),
                    fontSize = RafeeqType.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = LocalRafeeq.current.mutedText,
                    modifier = Modifier
                        .clickable { dismissed = true }
                        .padding(top = 4.dp, bottom = 10.dp),
                )
            }
        }
    }
}

/** Leaves the app for the install page: the same build, handed over by hand. */
private fun openInstallPage(ctx: Context) {
    runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(INSTALL_PAGE))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
