package eg.rafeeq.app.ui.home

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay

/** Realign after sleep or a clock change. Only the prayer card ticks every second. */
@Composable
internal fun homeClock(period: Long, clock: () -> Long): Long {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val read by rememberUpdatedState(clock)
    var active by remember(lifecycle) { mutableStateOf(false) }
    var millis by remember { mutableLongStateOf(clock()) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            active = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(active, period) {
        while (active) {
            millis = read()
            delay(period - Math.floorMod(millis, period))
        }
    }
    return millis
}
