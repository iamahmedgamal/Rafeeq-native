package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.vault.ui.VaultScreen

/** Lane E. Owned by that lane only. Replace the body of Content; keep the object name and tabId. */
object VaultLane : LaneEntry {
    override val tabId = "vault"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val docs = androidx.compose.runtime.remember { eg.rafeeq.app.vault.FileVaultDocuments(java.io.File(ctx.filesDir, "vault_docs.json")) }
        VaultScreen(services, nav, docs, backupIo = eg.rafeeq.app.vault.rememberVaultBackupIo(), pdfIo = eg.rafeeq.app.vault.rememberVaultPdfIo(), picker = eg.rafeeq.app.vault.rememberVaultImagePicker())
    }
    override fun hidesAskFab(route: String?) = true // legacy hides the Ask button here
}
