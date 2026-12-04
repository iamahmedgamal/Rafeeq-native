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
  private val askLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> pending?.complete(r.values.any { it }) }
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val location = AndroidLocationProvider(applicationContext) {
      CompletableDeferred<Boolean>().also { pending = it; askLocation.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION)) }.await()
    }
    val services = AppServices(store = PrefsStore(applicationContext), location = location) // OfflineHttp and SignedOut until live wiring is added
    setContent { RafeeqTheme { AppHost(services) } }
  }
}
