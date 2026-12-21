package eg.rafeeq.app.core

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The `users/{uid}` row the dashboard reads, written on every app open.
 *
 * [UserDoc.record] used to be called from one place only — the sign-in button in the profile lane — so anyone who
 * signed in and never opened that screen had no `native: true` row at all: the dashboard showed «٠ تثبيت» next to
 * «١٦٠ سجل فيه رقم إصدار», and an install that updated to a newer build kept reporting the version it first signed
 * in with. Recording here, before the first screen is drawn, keeps `lastSeen` and `appVersion`/`appBuild` current
 * for whoever is already signed in, and leaves the sign-in path untouched.
 *
 * Nothing here may reach the launch path as an exception. A bookkeeping write that throws would turn opening the
 * app into a crash, so every step is guarded — including the synchronous half, which runs on the caller's thread
 * before the coroutine starts. No record is a fine outcome; a crash is not.
 */
object SessionRecord {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    fun recordOnOpen(context: Context, auth: AuthState, appVersion: String, appBuild: String) {
        val user = try { auth.user } catch (e: Exception) { null } ?: return
        if (!firebaseReady(context)) return
        val app = try { context.applicationContext } catch (e: Exception) { null } ?: return
        scope.launch {
            try {
                val meta = eg.rafeeq.app.support.DeviceMetaReader.read(app, appVersion, appBuild)
                UserDoc.record(
                    FirebaseFirestore.getInstance(),
                    user,
                    device = meta.device,
                    appVersion = appVersion,
                    appBuild = appBuild,
                )
            } catch (e: Exception) {
                // Bookkeeping only, same rule as UserDoc.record: never a reason to disturb the open.
            }
        }
    }

    /** Split out so the decision can be read without a Firebase app on the device. */
    fun firebaseReady(context: Context): Boolean = try {
        com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()
    } catch (e: Exception) {
        false
    }
}
