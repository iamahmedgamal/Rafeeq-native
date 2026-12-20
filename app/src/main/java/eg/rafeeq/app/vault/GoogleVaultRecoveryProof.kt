package eg.rafeeq.app.vault

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import eg.rafeeq.app.core.GooglePicker
import kotlinx.coroutines.tasks.await

/**
 * "Sign in with Google again" as the proof of account ownership, in front of the vault recovery.
 *
 * It asks the account picker for a fresh ID token (Google itself will ask for the password or a passkey if the
 * session is not fresh) and hands it to Firebase as a re-authentication of the account that is already signed
 * in. The answer is true only when the same uid comes back: a different account proves a different person, and
 * a cancelled picker proves nothing.
 *
 * Nothing here changes the account: no password is set, no provider is added, no email is sent.
 */
class GoogleVaultRecoveryProof(
    private val auth: FirebaseAuth,
    private val picker: GooglePicker
) : VaultRecoveryGate.Proof {

    override fun available(): Boolean = try {
        picker.available() && auth.currentUser != null
    } catch (e: Exception) {
        false
    }

    override fun accountEmail(): String? = try {
        auth.currentUser?.email?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        null
    }

    override suspend fun prove(): Boolean {
        val before = try {
            auth.currentUser?.uid?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        } ?: return false
        val token = try {
            picker.idToken()
        } catch (e: Exception) {
            null
        } ?: return false
        val user = try {
            auth.currentUser
        } catch (e: Exception) {
            null
        } ?: return false
        return try {
            user.reauthenticate(GoogleAuthProvider.getCredential(token, null)).await()
            auth.currentUser?.uid == before
        } catch (e: Exception) {
            false
        }
    }
}
