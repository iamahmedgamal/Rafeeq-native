package eg.rafeeq.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import eg.rafeeq.app.core.AndroidLocationProvider
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.AppHost
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import kotlinx.coroutines.CompletableDeferred
class MainActivity : ComponentActivity() {
  private var pending: CompletableDeferred<Boolean>? = null
  private var googlePicker: eg.rafeeq.app.core.AndroidGooglePicker? = null
  private val googleSignIn = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
    googlePicker?.deliver(r.data)
  }
  private val askLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> pending?.complete(r.values.any { it }) }
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val location = AndroidLocationProvider(applicationContext) {
      CompletableDeferred<Boolean>().also { pending = it; askLocation.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION)) }.await()
    }
    // The account picker exists only when the app has a Firebase config; without one the sign-in row hides itself.
    val picker: eg.rafeeq.app.core.GooglePicker = try {
      if (com.google.firebase.FirebaseApp.getApps(this).isNotEmpty()) {
        val client = com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(
          this,
          com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
            com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
          ).requestIdToken(getString(R.string.default_web_client_id)).requestEmail().build()
        )
        eg.rafeeq.app.core.AndroidGooglePicker({ client.signInIntent }, { googleSignIn.launch(it) })
          .also { googlePicker = it }
      } else eg.rafeeq.app.core.NoGooglePicker
    } catch (e: Exception) { eg.rafeeq.app.core.NoGooglePicker }
    val services = AppServices(
      googlePicker = picker,
      store = PrefsStore(applicationContext),
      // The live network seam: the same Pages deployment the web app talks to. Without it every backend call in the
      // app falls through to its offline branch, which is why the Ask Rafeeq sheet had no engine.
      http = eg.rafeeq.app.core.AndroidHttp(),
      location = location,
      exportIo = eg.rafeeq.app.core.AndroidFileExportIo(applicationContext),
      urlOpener = eg.rafeeq.app.core.AndroidUrlOpener(applicationContext),
      appSettings = eg.rafeeq.app.core.AndroidAppSettings(applicationContext),
      notifPermission = eg.rafeeq.app.core.AndroidNotifPermission(applicationContext),
      audio = eg.rafeeq.app.core.AndroidAudioEngine(applicationContext),
      // Firebase auth when the app has a config (google-services.json is gitignored, so a machine without it builds
      // with SignedOut instead of crashing). The account picker that produces the ID token is not wired yet.
      auth = run {
        try {
          if (com.google.firebase.FirebaseApp.getApps(this).isNotEmpty()) {
            val fb = com.google.firebase.auth.FirebaseAuth.getInstance()
            eg.rafeeq.app.core.FirebaseAuthState(fb, eg.rafeeq.app.core.FirebaseGoogleExchange(fb), getString(R.string.default_web_client_id))
          } else eg.rafeeq.app.core.SignedOut
        } catch (e: Exception) { eg.rafeeq.app.core.SignedOut }
      }
    ) // OfflineHttp until live wiring is added
    setContent {
      val st = services.settings
      val unlocked = { _: String -> services.flags.pro } // Pro/reward grants are not wired yet: locked colour themes fall back to classic
      RafeeqTheme(theme = st.effectiveTheme(unlocked), forceDark = st.mode == "dark", amoled = st.mode == "amoled", followSystem = st.mode == "system") {
        // first run shows the permissions screen before the app, once (rfq_perms_done)
        eg.rafeeq.app.tutorial.PermsGateHost(services, eg.rafeeq.app.core.AndroidBatteryExemption(applicationContext)) { AppHost(services) }
      }
    }
  }
}
