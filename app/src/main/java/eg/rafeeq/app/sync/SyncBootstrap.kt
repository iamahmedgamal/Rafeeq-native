package eg.rafeeq.app.sync

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.vault.VaultDocuments
import kotlinx.coroutines.launch

/**
 * The one wiring point. MainActivity calls [ensure] once in onCreate; everything
 * else in the sync package is reachable from the engine it returns.
 *
 * - Process-wide single engine: a second onCreate (rotation, process restart of
 *   the activity) reuses the first engine instead of starting a second scheduler.
 * - The legacy one-shot import runs here (no-op today: no dump producer exists —
 *   see [LegacyRestore]).
 * - The first cloud sync launches in the background; launch is never blocked on it.
 * - [maybeSyncOnResume] re-syncs at most every 15 minutes while the app is used.
 *
 * Auth changes are observed here directly on FirebaseAuth: sign-in triggers a
 * restore pass, account switch rebinds bookkeeping first (SyncOwner), and the
 * engine pins every pass to the uid it started under.
 */
object SyncBootstrap {

    @Volatile
    private var engine: SyncEngine? = null

    @Volatile
    private var backend: SyncBackend = NoSyncBackend

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var lastResumeSyncMs: Long = 0L

    /**
     * Creates the engine once and starts the first sync. Safe to call again: later
     * calls return the existing engine. [firestore]/[auth] are null on a build
     * without google-services.json — the engine then runs against [NoSyncBackend].
     */
    @Synchronized
    fun ensure(
        context: Context,
        services: AppServices,
        syncStore: SyncingKeyValueStore,
        firestore: FirebaseFirestore?,
        auth: FirebaseAuth?,
        vaultDocs: VaultDocuments
    ): SyncEngine {
        engine?.let { return it }
        appContext = context.applicationContext
        val activeBackend: SyncBackend =
            if (firestore != null && auth != null) FirestoreSyncBackend(firestore, auth)
            else NoSyncBackend
        backend = activeBackend
        val created = SyncEngine(
            store = syncStore,
            backend = activeBackend,
            vaultDocs = vaultDocs,
            silenced = { block -> syncStore.runSilenced(block) },
            applySettings = { mode, appTheme, haptic, lang ->
                if (mode != null) services.settings.chooseMode(mode)
                if (appTheme != null) services.settings.chooseAppTheme(appTheme)
                if (haptic != null) services.settings.chooseHaptic(haptic)
                // A language downloaded from another phone has to switch this one now, not on the next
                // launch: chooseLang writes the key and updates Strings.lang, which every screen reads.
                if (lang == "ar" || lang == "en") services.settings.chooseLang(lang)
            }
        )
        engine = created
        // Auth-state listener: sign-in after launch restores immediately, and an
        // account switch rebinds sync bookkeeping before any write can happen
        // under the new account (engine also pins each pass to one uid).
        if (auth != null) {
            auth.addAuthStateListener { firebaseAuth ->
                val uid = try {
                    // Anonymous = guest: never bind sync bookkeeping to it (binding
                    // resets meta) and never launch a pass under it.
                    firebaseAuth.currentUser?.takeIf { !it.isAnonymous }?.uid
                } catch (e: Exception) {
                    null
                }
                if (uid.isNullOrBlank()) {
                    SyncStatusHolder.publish(SyncStatus(signedIn = false))
                } else {
                    SyncOwner.bind(syncStore, uid)
                    created.launchSyncNow()
                    refreshFcmToken()
                }
            }
        }
        syncStore.onDirty = { docId, key, deleted -> created.noteLocalChange(docId, key, deleted) }
        // One-shot legacy import (no-op until a dump producer plugs in), then the
        // first cloud pass. Both run off the main thread.
        created.scope.launch {
            try {
                LegacyRestore.restoreIfNeeded(LegacyRestore.NoLegacyDumpSource, syncStore)
            } catch (e: Exception) {
            }
            created.syncNow()
            refreshFcmToken()
        }
        return created
    }

    /** The engine, or null before [ensure]. */
    fun current(): SyncEngine? = engine

    /** A full sync pass now (launch, resume, or any call site, e.g. after sign-in). */
    fun syncNow() {
        engine?.launchSyncNow()
    }

    /** The vault screen calls this after saving a document: vault documents live in
     * a file, not in the observed store, so their writes need this explicit nudge. */
    fun noteVaultChanged() {
        // The vault no longer syncs through Firestore; its backup goes to Drive.
    }

    /** Resume-time re-sync, at most every 15 minutes. */
    fun maybeSyncOnResume() {
        val now = System.currentTimeMillis()
        if (now - lastResumeSyncMs < RESUME_MIN_INTERVAL_MS) return
        lastResumeSyncMs = now
        engine?.launchSyncNow()
    }

    /** Best-effort FCM token refresh; silent when there is no Firebase config. */
    fun refreshFcmToken() {
        val ctx = appContext ?: return
        val active = backend
        engine?.scope?.launch {
            try {
                FcmTokenSync.refreshAndUpload(ctx, active)
            } catch (e: Exception) {
            }
        }
    }

    private const val RESUME_MIN_INTERVAL_MS = 15 * 60 * 1000L
}
