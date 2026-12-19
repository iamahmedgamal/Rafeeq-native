package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.vault.ui.VaultScreen
import kotlinx.coroutines.launch

/** Lane E. Owned by that lane only. Replace the body of Content; keep the object name and tabId. */
object VaultLane : LaneEntry {
    override val tabId = "vault"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        // Sealed with the device key like the rest of the local data; the vault PIN still seals the documents themselves.
        val docs = androidx.compose.runtime.remember {
            eg.rafeeq.app.vault.FileVaultDocuments(
                java.io.File(ctx.filesDir, "vault_docs.json"),
                eg.rafeeq.app.storage.seal.LocalSealProvider.of(ctx)
            )
        }
        // The Drive backup, and the sign-in it needs: the same picker the account screen uses, asked for here
        // because the vault is where the Drive scope first matters.
        val drive = androidx.compose.runtime.remember { eg.rafeeq.app.vault.drive.AndroidVaultDrive(ctx) }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        VaultScreen(
            services, nav, docs,
            backupIo = eg.rafeeq.app.vault.rememberVaultBackupIo(),
            pdfIo = eg.rafeeq.app.vault.rememberVaultPdfIo(),
            picker = eg.rafeeq.app.vault.rememberVaultImagePicker(),
            drive = drive,
            onSignIn = {
                scope.launch {
                    val token = services.googlePicker.idToken()
                    if (token != null) services.auth.signInWithGoogle(token)
                }
            },
        )
    }
}
