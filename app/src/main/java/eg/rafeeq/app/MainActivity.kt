package eg.rafeeq.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.AppHost
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
class MainActivity : ComponentActivity() {
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val services = AppServices(store = PrefsStore(applicationContext)) // OfflineHttp and SignedOut until live wiring is added
    setContent { RafeeqTheme { AppHost(services) } }
  }
}
