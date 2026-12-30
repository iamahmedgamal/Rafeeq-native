package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.pro.ui.BoardRow
import eg.rafeeq.app.pro.ui.BoardPage
import eg.rafeeq.app.pro.ui.Reward
import eg.rafeeq.app.pro.ui.RewardsApi
import eg.rafeeq.app.pro.ui.RewardsCenter
import eg.rafeeq.app.pro.ui.RewardsResult
import eg.rafeeq.app.pro.ui.RewardsStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/** Sample balance, rewards and leaderboard live in this test only. */
class RewardsShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 1400))
    private val store = RewardsStore(120, 300, true, listOf(
        Reward("r1", "frame", "f1", "إطار ذهبي", "Gold frame", 30, 50, 0),
        Reward("r2", "avatar", "a2", "أفاتار نادر", "Rare avatar", 30, 80, 100),
    ))
    private val rows = listOf(BoardRow("sara", 420), BoardRow("ahmed", 310))
    private inner class Fake : RewardsApi {
        override suspend fun store() = RewardsResult.Ok(store)
        override suspend fun board(period: String, cursor: String?) = RewardsResult.Ok(BoardPage(rows, null))
        override suspend fun setVisible(visible: Boolean) = RewardsResult.Ok(Unit)
        override suspend fun redeem(rewardId: String, requestId: String, expectedCost: Int, expectedRevision: String) = RewardsResult.Ok(Unit)
    }
    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("rw_$name") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { Box(Modifier.padding(16.dp)) { c() } } } }
        paparazzi.snapshot("rw_${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { Box(Modifier.padding(16.dp)) { c() } } } }
    }
    @Test fun collapsed() = both("collapsed") { RewardsCenter(authorized = true) }
    @Test fun signedOut() = both("out") { RewardsCenter(authorized = false, startOpened = true) }
    @Test fun board() = both("board") { RewardsCenter(authorized = true, api = Fake(), startOpened = true, initialStore = store, initialBoard = rows) }
}
