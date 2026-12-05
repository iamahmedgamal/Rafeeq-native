package eg.rafeeq.app.core

import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.storage.MemoryStore
import org.json.JSONObject
import java.time.Instant

/** HTTP seam. The live implementation (OkHttp, backend base URL, Firebase ID token header) is added with the sign-in work. Tests and previews use FakeHttp. */
interface Http { suspend fun getJson(path: String, headers: Map<String, String> = emptyMap()): JSONObject?; suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String> = emptyMap()): JSONObject? }

class FakeHttp(private val routes: Map<String, JSONObject?> = emptyMap()) : Http {
    val calls = mutableListOf<String>()
    override suspend fun getJson(path: String, headers: Map<String, String>): JSONObject? { calls += "GET $path"; return routes[path] }
    override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject? { calls += "POST $path"; return routes[path] }
}
/** No network at all: every call returns null (the screens show their offline/empty state). Default until live wiring exists. */
object OfflineHttp : Http {
    override suspend fun getJson(path: String, headers: Map<String, String>): JSONObject? = null
    override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject? = null
}

data class AuthUser(val uid: String, val name: String?, val email: String?, val photoUrl: String?)
/**
 * Signed in or not. The Firebase implementation is [FirebaseAuthState]; [SignedOut] stays the default so a build
 * without a Firebase config still runs, and it refuses a sign-in rather than pretending one happened.
 */
interface AuthState {
    val user: AuthUser?
    suspend fun idToken(): String?
    /** Takes the Google ID token from the account picker; true when a session resulted. */
    suspend fun signInWithGoogle(idToken: String): Boolean
    suspend fun signOut()
}
object SignedOut : AuthState {
    override val user: AuthUser? = null
    override suspend fun idToken(): String? = null
    override suspend fun signInWithGoogle(idToken: String): Boolean = false
    override suspend fun signOut() {}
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
) { val healthFeatures get() = !playBuild }

/** Voice entry, for the screens that let the user speak an expense or a search. Nothing is recorded without a tap. */
interface VoiceInput {
    fun available(): Boolean
    suspend fun listen(): String?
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
