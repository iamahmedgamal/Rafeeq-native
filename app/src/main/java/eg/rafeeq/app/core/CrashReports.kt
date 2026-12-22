package eg.rafeeq.app.core

import eg.rafeeq.app.i18n.LanesChrome
import android.content.Context
import eg.rafeeq.app.BuildConfig
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Where the app is right now, written by the shell on every route change. Read only when something crashes. */
object ScreenTrace {
    @Volatile var route: String = ""
}

/**
 * The last crash, kept on the phone so a person can hand it over.
 *
 * Why: an app that closes itself on someone's phone leaves nothing to read, and asking them to run adb is not a plan.
 * So the app writes its own stack to its private files directory, and the next launch offers it in one line with a
 * share button. Nothing is uploaded and nothing leaves the device unless the person taps share.
 *
 * What this can and cannot catch, stated here so nobody assumes more: this is a Java/Kotlin uncaught-exception
 * handler. It does NOT catch an ANR (an app that stops responding) and it does NOT catch a native crash. Those are
 * the two other ways Android can close an app, and both are reported by the system, not here.
 *
 * The handler itself must stay tiny and synchronous: it runs while the process is already dying, it must write
 * inside a try/catch, and it must call the previous handler at the end so the platform still tears the process down.
 */
object CrashReports {

    /** The folder under filesDir. Public because the seal's migration sweep walks it. */
    const val DIR_NAME = "crash-reports"
    private const val DIR = DIR_NAME
    private const val MAX_KEPT = 3
    private const val MAX_CHARS = 64_000
    private const val OFFERED = ".offered"

    @Volatile private var installed = false

    /** Call once, as early as possible, before any screen exists. Safe to call twice. */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(app, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    /**
     * A screen NAME, never a value: the query string and anything after the route's own colon are dropped, and a
     * segment that is mostly digits is replaced, because that is an identifier and not a screen. «مواصلات/المترو»
     * is useful in a report; «expenses:add?id=93f1...» is somebody's data.
     */
    fun sanitizeRoute(raw: String): String {
        if (raw.isBlank()) return LanesChrome.tr("غير معروفة")
        val nameOnly = raw.substringBefore('?').substringBefore(':')
        val segments = nameOnly.split('/').filter { it.isNotBlank() }.map { segment ->
            val digits = segment.count { it.isDigit() }
            when {
                digits >= 3 -> "…"
                segment.length > 24 && digits > 0 -> "…"
                else -> segment
            }
        }
        return segments.joinToString("/").ifEmpty { LanesChrome.tr("غير معروفة") }
    }

    private fun write(context: Context, thread: Thread, error: Throwable) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val body = buildString {
            appendLine(LanesChrome.tr("رفيق — تقرير إغلاق"))
            appendLine(LanesChrome.tr("الإصدار: {v}", mapOf("v" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")))
            appendLine(LanesChrome.tr("الوقت: {v}", mapOf("v" to stamp)))
            appendLine(LanesChrome.tr("الشاشة: {v}", mapOf("v" to sanitizeRoute(ScreenTrace.route))))
            appendLine(LanesChrome.tr("الجهاز: {v}", mapOf("v" to "${Build.MANUFACTURER} ${Build.MODEL} · " + LanesChrome.tr("أندرويد {v}", mapOf("v" to Build.VERSION.SDK_INT)))))
            appendLine(LanesChrome.tr("مكان الخطأ: {v}", mapOf("v" to thread.name)))
            appendLine()
            appendLine(error.stackTraceToString())
        }.take(MAX_CHARS)
        val file = File(dir(context), "crash-$stamp.txt".replace(' ', '_').replace(':', '-'))
        // Sealed like the rest of the app's local data: a stack trace names the screens the person used.
        // If the seal cannot be built here, the report is written plain rather than lost - a report the
        // person can still choose to share is worth more than a silent gap.
        val bytes = body.toByteArray(Charsets.UTF_8)
        val seal = eg.rafeeq.app.storage.seal.LocalSealProvider.of(context)
        file.writeBytes(seal?.sealBytes(bytes) ?: bytes)
        // Keep the newest few, and nothing else: a phone that crashes in a loop must not fill its own storage.
        dir(context).listFiles()?.filter { it.extension == "txt" }?.sortedByDescending { it.name }
            ?.drop(MAX_KEPT)?.forEach { runCatching { it.delete() } }
    }

    /** The newest crash the person has not been shown yet, or null. */
    fun pending(context: Context): File? =
        dir(context).listFiles()
            ?.filter { it.name.endsWith(".txt") }
            ?.maxByOrNull { it.name }

    /** Marks it shown, so the line appears once and not on every launch. The file stays until a new one replaces it. */
    fun markOffered(context: Context, file: File) {
        runCatching { file.renameTo(File(dir(context), file.name + OFFERED)) }
    }

    /** The report as text: opened when it was sealed by [write], read as it is when it was written plain. */
    fun text(context: Context, file: File): String = runCatching {
        val bytes = file.readBytes()
        val seal = eg.rafeeq.app.storage.seal.LocalSealProvider.of(context)
            ?: return@runCatching String(bytes, Charsets.UTF_8)
        when (val opened = seal.openBytes(bytes)) {
            is eg.rafeeq.app.storage.seal.LocalSeal.Opened.Bytes -> String(opened.bytes, Charsets.UTF_8)
            // A report that does not open is not shown as base64 noise in the banner.
            else -> ""
        }
    }.getOrDefault("")
}
