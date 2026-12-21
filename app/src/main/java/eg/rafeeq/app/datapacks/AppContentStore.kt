package eg.rafeeq.app.datapacks

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Observe the atomic pointer flip, not the network. Every reader also loads the current installed
 * document on screen entry (works offline and after a process restart). */
object AppContentStore {
    private val revision = MutableStateFlow(0L)
    fun installed() { revision.update { it + 1 } }
    fun load(context: Context): AppContent = AppContent.parse(DataPacks.readInstalledText(context, "appContent")) ?: AppContent.EMPTY

    @Composable fun current(): AppContent {
        val context = LocalContext.current.applicationContext
        val version by revision.collectAsState()
        return remember(context, version) { load(context) }
    }
}
