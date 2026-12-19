package eg.rafeeq.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.core.FileExportIo
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.expenses.ui.ExpensesExportCard
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The expenses export block in its three states (Expenses.jsx:263-267): nothing for a member without rows,
 * the subscriber note for a non-pro member with rows, and the two 50dp buttons for a pro member.
 *
 * A fake entitlement and a fake handoff stand in for Play Billing and the share sheet, so the block can be
 * framed at all: with the real defaults it renders nothing and a "before" shot would be empty.
 */
class ExpensesExportShotTest {

    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 900))

    private fun entitlements(pro: Boolean) = eg.rafeeq.app.core.FixedEntitlements(pro)

    private val handoff = object : FileExportIo {
        override fun available(): Boolean = true
        override suspend fun share(fileName: String, mimeType: String, bytes: ByteArray): Boolean = true
    }

    private val rows = listOf(
        ExpensesLog.Expense("a", 120.5, "food", "غدا", "2026-12-02", 1L),
        ExpensesLog.Expense("b", 30.0, "bus", "", "2026-12-01", 2L),
    )
    private val period = ExpensesLog.Period("2026-12-01", "2027-01-01", 1)

    private fun shot(name: String, pro: Boolean, withRows: Boolean = true) {
        val services = AppServices(entitlements = entitlements(pro), exportIo = handoff)
        val block: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                ExpensesExportCard(
                    services = services,
                    rows = if (withRows) rows else emptyList(),
                    period = period,
                    todayKey = "2026-12-19",
                )
            }
        }
        paparazzi.snapshot("${name}_light") { RafeeqTheme { androidx.compose.material3.Surface(Modifier.fillMaxSize()) { block() } } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { androidx.compose.material3.Surface(Modifier.fillMaxSize()) { block() } } }
    }

    @Test fun proWithRows() = shot("exp_export_pro", pro = true)
    @Test fun freeWithRows() = shot("exp_export_free", pro = false)
    @Test fun freeWithNoRows() = shot("exp_export_empty", pro = false, withRows = false)
}
