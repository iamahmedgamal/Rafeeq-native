package eg.rafeeq.app.transit.bus

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import eg.rafeeq.app.transit.TransportPriceAssets
import eg.rafeeq.app.transit.ui.BusBoardScreen

/**
 * Wiring for the bus module — manual, no DI framework (same style as
 * trains/TrainsWiring.kt and MainActivity's AppServices construction).
 *
 * What lives here (and only here):
 * - [BusGraph]: the process-wide singleton graph (API + repository).
 *   The repository's snapshot fallback reads the bundled transport
 *   prices through [TransportPriceAssets] (the same source the
 *   TransportPricesPanel renders — no second copy of the data).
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
        cachedRepository ?: DefaultBusRepository(
            api = BusApi(),
            priceSource = TransportPriceAssets.load(context),
        ).also { cachedRepository = it }
    }
}

/**
 * The board's view model, shared by the grouped board and by «الأفضل» so both read the same wiring and the same
 * repository — one graph, not two.
 */
@Composable fun rememberBusViewModel(): BusViewModel {
    val context = LocalContext.current
    val repository = remember(context) { BusWiring.repository(context) }
    return viewModel(factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BusViewModel(repository) as T
        }
    })
}

@Composable fun BusBoardHost() {
    BusBoardScreen(rememberBusViewModel())
}
