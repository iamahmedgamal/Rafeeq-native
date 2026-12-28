package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
        // The proof exists only in a build with a Firebase config: without one there is no account to prove,
        // and the entry point stays out.
        val proof = androidx.compose.runtime.remember {
            try {
                if (com.google.firebase.FirebaseApp.getApps(ctx).isNotEmpty()) {
                    eg.rafeeq.app.vault.GoogleVaultRecoveryProof(
                        com.google.firebase.auth.FirebaseAuth.getInstance(),
                        services.googlePicker
                    )
                } else null
            } catch (e: Exception) {
                null
            }
        }
        var recovering by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        var recoveredKey by androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf<javax.crypto.SecretKey?>(null)
        }
        if (recovering && proof != null) {
            eg.rafeeq.app.vault.ui.VaultRecoveryScreen(
                services, nav, docs, proof,
                onRecovered = { key ->
                    recoveredKey = key
                    recovering = false
                },
                // A phone with no vault file gets its documents from the person's own Drive copy.
                readDriveBackup = {
                    val found = drive.findBackup()
                    val payload = found?.let { drive.download(it.first) }
                    payload?.let { eg.rafeeq.app.expenses.Json.parse(it) }
                }
            )
            return@Content
        }
        VaultScreen(
            services, nav, docs,
            backupIo = eg.rafeeq.app.vault.rememberVaultBackupIo(),
            pdfIo = eg.rafeeq.app.vault.rememberVaultPdfIo(),
            picker = eg.rafeeq.app.vault.rememberVaultImagePicker(),
            drive = drive,
            startKey = recoveredKey,
            requestAdd = route == "add",
            // Always offered (Ahmed, 21 Dec): «زرار نسي الباسورد يدوس عليه، يسجل دخول، يكريت رقم سري جديد».
            // Only a build with no account at all has nowhere to prove, and there the button would lead to a
            // screen that cannot verify anyone.
            onForgotPin = if (proof != null) ({ recovering = true }) else null,
            onSignIn = {
                scope.launch {
                    // A sign-in that fails says so (Claude's review, item 27): the token request and the Firebase call
                    // both ran unguarded inside this coroutine, so a cancelled picker or a failed call was nothing at
                    // all - the button simply did nothing and the person was left guessing.
                    val failed = eg.rafeeq.app.i18n.VaultChrome.tr("مقدرناش نسجّل الدخول — جرّب تاني.")
                    try {
                        val token = services.googlePicker.idToken()
                        if (token == null || !services.auth.signInWithGoogle(token)) {
                            android.widget.Toast.makeText(ctx, failed, android.widget.Toast.LENGTH_LONG).show()
                        }
                    } catch (e: Exception) {
                        android.widget.Toast.makeText(ctx, failed, android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            },
        )
    }
}
