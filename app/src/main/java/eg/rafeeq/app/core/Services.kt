package eg.rafeeq.app.core

import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.storage.MemoryStore
import java.time.Instant

/**
 * The signed-in account. [emailVerified] is the provider's own answer, not ours: an admin gate that trusts an
 * unverified address is a gate anyone can walk through by typing it into a new account (main, 23 Dec).
 */
data class AuthUser(
    val uid: String,
    val name: String?,
    val email: String?,
    val photoUrl: String?,
    val emailVerified: Boolean = false,
)
/**
 * Signed in or not. The Firebase implementation is [FirebaseAuthState]; [SignedOut] stays the default so a build
 * without a Firebase config still runs, and it refuses a sign-in rather than pretending one happened.
 */
interface AuthState {
    val user: AuthUser?
    suspend fun idToken(): String?
    /** Takes the Google ID token from the account picker; true when a session resulted. */
    suspend fun signInWithGoogle(idToken: String): Boolean
    /** True when the session was actually closed (21 Dec, Muse: the result used to be swallowed and the
     *  screen then said the person was signed out). */
    suspend fun signOut(): Boolean
}
object SignedOut : AuthState {
    override val user: AuthUser? = null
    override suspend fun idToken(): String? = null
    override suspend fun signInWithGoogle(idToken: String): Boolean = false
    override suspend fun signOut(): Boolean = true
}

/** Plan flags read by gates (Pro, play build). Billing is behind this; default is free. */
data class Flags(
    val playBuild: Boolean = false, val pro: Boolean = false, val proNaming: Boolean = false,
    /**
     * Points, tiers and the rewards centre are real systems with a real backend behind them, but nothing in this
     * build can read or move a point: Http is the offline stub, so a signed-in profile would show zero forever.
     * Off until a real account has moved a point end to end.
     */
    val rewardsLive: Boolean = false
) {
    /** «بيتك»/medical is cancelled in BOTH variants (Ahmed, 2026-12-13): always off, website included. */
    val healthFeatures get() = false
}

/**
 * What one tap on the microphone produced. A null used to stand for all four of these at once, so the screen could
 * only ever say «تعذر التقاط الصوت» — including when the real answer was "you refused the permission" (22 Dec).
 */
sealed interface VoiceOutcome {
    data class Heard(val text: String) : VoiceOutcome

    /** The runtime permission was refused (now, or earlier and permanently). */
    data object Denied : VoiceOutcome

    /** This device has no on-device recogniser, or the build is below API 31. Nothing leaves the phone either way. */
    data object Unavailable : VoiceOutcome

    /** The recogniser ran and produced nothing usable: no speech, a timeout, or an error. */
    data object Failed : VoiceOutcome
}

/** Voice entry, for the screens that let the user speak an expense or a search. Nothing is recorded without a tap. */
interface VoiceInput {
    fun available(): Boolean
    suspend fun listen(): String?

    /** The same attempt, with the reason kept. Implementations that only know [listen] keep working unchanged. */
    suspend fun listenOutcome(): VoiceOutcome {
        if (!available()) return VoiceOutcome.Unavailable
        val heard = listen()
        return if (heard.isNullOrBlank()) VoiceOutcome.Failed else VoiceOutcome.Heard(heard)
    }
}

/** No microphone in the build yet: [available] is false so every voice button hides itself. */
object NoVoiceInput : VoiceInput {
    override fun available(): Boolean = false
    override suspend fun listen(): String? = null
}

/** Everything a screen may depend on. No DI framework: one object passed down, replaced wholesale in tests. */
class AppServices(
    val store: KeyValueStore = MemoryStore(),
    val http: Http = OfflineHttp,
    val auth: AuthState = SignedOut,
    val flags: Flags = Flags(),
    val clock: () -> Instant = { Instant.now() },
    val location: LocationProvider = NoLocation,
    val voice: VoiceInput = NoVoiceInput,
    val entitlements: Entitlements = NoEntitlements,
    val exportIo: FileExportIo = NoFileExportIo,
    val urlOpener: UrlOpener = NoUrlOpener,
    val appSettings: AppSettingsOpener = NoAppSettings,
    val notifPermission: NotifPermission = UnknownNotifPermission,
    val notifier: DailyNotifier = NoDailyNotifier,
    val audio: eg.rafeeq.app.worship.AudioEngine = eg.rafeeq.app.worship.NoAudioEngine,
    val connectivity: Connectivity = AlwaysOnline,
    val googlePicker: GooglePicker = NoGooglePicker,
) {
    val settings = AppSettings(store)
}
