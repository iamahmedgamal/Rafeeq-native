package eg.rafeeq.app.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Opens a link in whatever the device uses for browsing. Only http and https are accepted: a screen that
 * passes any other scheme (a file:, an intent:, a javascript:) gets false instead of handing the system an
 * unexpected target.
 */
interface UrlOpener {
    fun available(): Boolean
    fun open(url: String): Boolean
}

object NoUrlOpener : UrlOpener {
    override fun available(): Boolean = false
    override fun open(url: String): Boolean = false
}

class AndroidUrlOpener(private val ctx: Context) : UrlOpener {

    override fun available(): Boolean = true

    override fun open(url: String): Boolean {
        if (!isWebUrl(url)) return false
        return try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        /**
         * The only schemes a link in the app may carry. Case-insensitive, and the host has to be there (review,
         * 22 Dec): a strict `startsWith("https://")` refused a link written `HTTPS://…`, and a length check alone let
         * `http://a` through to the browser.
         */
        fun isWebUrl(url: String): Boolean {
            val trimmed = url.trim()
            val lower = trimmed.lowercase()
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
            val rest = trimmed.substringAfter("://", "")
            val host = rest.substringBefore('/').substringBefore('?').substringBefore('#')
            return host.isNotBlank() && host.contains('.') && !host.startsWith('.') && !host.endsWith('.')
        }
    }
}

@Composable
fun rememberUrlOpener(): UrlOpener {
    val ctx = LocalContext.current
    return remember { AndroidUrlOpener(ctx) }
}
