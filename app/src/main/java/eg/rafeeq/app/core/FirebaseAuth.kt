package eg.rafeeq.app.core

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.tasks.await

/**
 * Maps whatever the SDK hands back onto the app's own type. A blank uid is nobody, and blank name/email/photo are
 * absent rather than empty strings, so a screen can tell "no name" from "a name that is empty".
 */
fun authUserOf(uid: String?, name: String?, email: String?, photoUrl: String?, emailVerified: Boolean = false): AuthUser? =
    if (uid.isNullOrBlank()) null
    else AuthUser(
        uid = uid,
        name = name?.takeIf { it.isNotBlank() },
        email = email?.takeIf { it.isNotBlank() },
        photoUrl = photoUrl?.takeIf { it.isNotBlank() },
        emailVerified = emailVerified,
    )

/**
 * Trading a Google ID token for a Firebase session. A seam, so the state around it can be driven with a fake
 * credential; the Firebase side of it is the part that needs a real project and a real account.
 */
interface GoogleTokenExchange {
    suspend fun exchange(idToken: String): AuthUser?
}

class FirebaseGoogleExchange(private val auth: FirebaseAuth) : GoogleTokenExchange {
    override suspend fun exchange(idToken: String): AuthUser? {
        return try {
            val result = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            val u = result.user ?: return null
            authUserOf(u.uid, u.displayName, u.email, u.photoUrl?.toString())
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { null }
    }
}

/**
 * `AuthState` over FirebaseAuth. The account picker itself belongs to the Activity that owns it; this takes the
 * Google ID token that picker produces, which is the same division the web app has.
 *
 * `webClientId` is the OAuth web client from the Firebase project - the generated `default_web_client_id`
 * resource, which exists whenever the project has one (it does: rafeeq-22196).
 */
class FirebaseAuthState(
    private val auth: FirebaseAuth,
    private val exchange: GoogleTokenExchange,
    private val webClientId: String,
    /**
     * Called only when Firebase Auth itself answers USER_NOT_FOUND while refreshing the token - the server saying
     * this account was deleted. A failed read, an offline device and a timeout are all "we do not know" and reach
     * nothing (main, 27 Dec).
     */
    private val onDeadAccount: (() -> Unit)? = null,
) : AuthState {

    override val user: AuthUser?
        get() = try {
            auth.currentUser?.let { authUserOf(it.uid, it.displayName, it.email, it.photoUrl?.toString(), it.isEmailVerified) }
        } catch (e: Exception) { null }

    override suspend fun idToken(): String? = try {
        auth.currentUser?.getIdToken(false)?.await()?.token
    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
    catch (e: com.google.firebase.auth.FirebaseAuthInvalidUserException) {
        // The one signal that may touch the vault: the SDK's own exception for a user the server no longer has,
        // and only when its code is exactly that. Anything else is a plain null, as before.
        if (eg.rafeeq.app.sync.DeadAccount.isDeadAccount(e.errorCode)) onDeadAccount?.invoke()
        null
    }
    catch (e: Exception) { null }

    /** True when the exchange produced a session. A refused or expired Google token is a plain false, not a crash. */
    override suspend fun signInWithGoogle(idToken: String): Boolean =
        if (idToken.isBlank()) false else exchange.exchange(idToken) != null

    override suspend fun signOut(): Boolean = try { auth.signOut(); true } catch (e: Exception) { false }

    /** What the account picker asks for: an ID token, not just a profile. */
    fun signInOptions(): com.google.android.gms.auth.api.signin.GoogleSignInOptions =
        com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
            com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
        ).requestIdToken(webClientId).requestEmail().build()
}
