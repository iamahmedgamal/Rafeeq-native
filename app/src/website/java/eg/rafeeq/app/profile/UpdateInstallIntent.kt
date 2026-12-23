package eg.rafeeq.app.profile

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * The website build updates itself, so it is the only build that carries the hand-off to the system installer
 * (main, 23 Dec). This file lives in the `website` source set and nowhere else: the Play build compiles
 * [PlayUpdateInstallIntent] instead, so no install-a-downloaded-APK path and no package-archive intent exists in the
 * artefact Google reviews. The proof in build-check reads that out of the bundle's dex, not out of this comment.
 */
object UpdateInstallIntent {
    /** True when the system installer was opened for this file. */
    fun start(ctx: Context, file: File): Boolean = try {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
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
