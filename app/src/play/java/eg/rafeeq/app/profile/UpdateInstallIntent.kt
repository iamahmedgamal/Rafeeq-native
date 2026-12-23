package eg.rafeeq.app.profile

import android.content.Context
import java.io.File

/**
 * The Play build never installs anything it downloaded (main, 23 Dec): the store owns updates, and a build that
 * carried the installer hand-off is exactly what Play reviews reject. This is the same object the website build
 * implements with the real intent, so [UpdateInstall] calls one name and only one of the two is compiled into each
 * artefact. Nothing here names the package-archive type or the install action, on purpose.
 */
object UpdateInstallIntent {
    /** Always false: this build has no install path. The card routes a store-owned copy to the listing instead. */
    fun start(ctx: Context, file: File): Boolean = false
}
