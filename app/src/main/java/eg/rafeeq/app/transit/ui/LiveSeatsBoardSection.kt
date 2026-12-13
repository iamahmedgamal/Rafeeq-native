package eg.rafeeq.app.transit.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import eg.rafeeq.app.transit.liveseats.LiveSeatsEngine
import eg.rafeeq.app.transit.liveseats.LiveSeatsResult
import java.time.LocalDate

/**
 * Fetches one operator board and renders [LiveSeatsBoardCard].
 * This is the caller the engines were missing: results reach the user
 * under the trip search, per operator, each failing alone.
 */
@Composable
fun LiveSeatsBoardSection(
    titleAr: String,
    engine: LiveSeatsEngine,
    operator: String,
    fromId: String,
    toId: String,
    date: LocalDate = LocalDate.now(),
) {
    // No concrete route (blank or «الكل») = no board, no request.
    if (fromId.isBlank() || toId.isBlank() || fromId == "الكل" || toId == "الكل") return
    var result by remember(operator, fromId, toId, date) {
        mutableStateOf<LiveSeatsResult?>(null)
    }
    LaunchedEffect(operator, fromId, toId, date) {
        result = engine.board(operator, fromId, toId, date)
    }
    result?.let { LiveSeatsBoardCard(titleAr, it) }
}
