package eg.rafeeq.app.core

import kotlinx.coroutines.CompletableDeferred

/**
 * The account picker, as a seam. It produces a Google ID token and nothing else; trading that token for a session
 * is [AuthState.signInWithGoogle]'s job, which keeps the picker replaceable and the exchange testable.
 */
interface GooglePicker {
    /** False when the build has no Firebase config, so a sign-in row can hide itself instead of failing a tap. */
    fun available(): Boolean
    /** Opens the picker and returns its token, or null when the person backed out or the picker failed. */
    suspend fun idToken(): String?
}

object NoGooglePicker : GooglePicker {
    override fun available(): Boolean = false
    override suspend fun idToken(): String? = null
}

/**
 * The real one: launches Google's own account intent and hands back the ID token from the result.
 *
 * Thin on purpose - every line here is a call into Play services, which no test on a plain JVM can reach, so the
 * logic that could be tested lives on the other side of the seam instead of in here.
 */
class AndroidGooglePicker(
    private val signInIntent: () -> android.content.Intent,
    private val launch: (android.content.Intent) -> Unit
) : GooglePicker {

    private var pending: CompletableDeferred<String?>? = null

    override fun available(): Boolean = true

    override suspend fun idToken(): String? {
        // One picker at a time (main, 25 Dec): a second tap used to overwrite `pending`, so the first call waited
        // on a deferred nothing could ever complete - a coroutine leaked for the life of the process. The second
        // caller is answered instead of being parked, and a launch that throws completes the deferred rather than
        // leaving it open.
        val d = CompletableDeferred<String?>()
        val previous = pending
        pending = d
        previous?.complete(null)
        try {
            launch(signInIntent())
        } catch (e: Exception) {
            if (pending === d) pending = null
            d.complete(null)
        }
        return d.await()
    }

    /** Called from the Activity's result callback. A cancelled picker or a failed task is a null token, not a crash. */
    fun deliver(data: android.content.Intent?) {
        val d = pending ?: return
        pending = null
        val token = try {
            com.google.android.gms.auth.api.signin.GoogleSignIn.getSignedInAccountFromIntent(data)
                .getResult(com.google.android.gms.common.api.ApiException::class.java)?.idToken
        } catch (e: Exception) { null }
        d.complete(token)
    }
}
