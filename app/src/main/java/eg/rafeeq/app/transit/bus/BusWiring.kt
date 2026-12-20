package eg.rafeeq.app.transit.bus

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import eg.rafeeq.app.transit.TransportPriceStore
import eg.rafeeq.app.transit.ui.BusBoardScreen

/**
 * Wiring for the bus module — manual, no DI framework (same style as
 * trains/TrainsWiring.kt and MainActivity's AppServices construction).
 *
 * What lives here (and only here):
 * - [BusGraph]: the process-wide singleton graph (API + repository).
 *   The repository's snapshot fallback reads the transport prices
 *   through [TransportPriceStore] (the same source the
 *   TransportPricesPanel renders — no second copy of the data: the
 *   site's published snapshot when this device has installed it, and
 *   the bundled copy underneath it when it has not).
 * - [BusBoardHost]: mounts [BusBoardScreen] with a [BusViewModel]
 *   built from the graph. The intercity tab calls this one function;
 *   it needs nothing else passed in.
 *
 * NOT wired here: no workers, no periodic refresh, no reminders.
 * Bus counts are never re-read in the background — every read is a
 * user action (open the board's pickers, tap "اعرض الرحلات", tap a
 * seat map).
 */
object BusWiring {

    @Volatile
    private var cachedRepository: BusRepository? = null

    fun repository(context: Context): BusRepository = cachedRepository ?: synchronized(this) {
        // The published class names are read once here: every bus screen shows the operator's own Arabic when
        // it published one, and the Latin the source uses when it did not.
        BusClassNames.load(context)
        cachedRepository ?: DefaultBusRepository(
            api = BusApi(),
            priceSource = TransportPriceStore.load(context),
        ).also { cachedRepository = it }
    }
}

@Composable fun BusBoardHost() {
    val context = LocalContext.current
    val repository = remember(context) { BusWiring.repository(context) }
    val vm: BusViewModel = viewModel(factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BusViewModel(repository) as T
        }
    })
    BusBoardScreen(vm)
}
