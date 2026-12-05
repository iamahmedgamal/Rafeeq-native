package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.support.LocalTicket
import eg.rafeeq.app.support.SupportScreen
import eg.rafeeq.app.support.TicketStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.json.JSONArray
import org.junit.Rule
import org.junit.Test

/** 1.7 support portal, the server-free half: empty, one saved ticket with its badge, and the form open. */
class SupportShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 786, screenHeight = 1000, density = Density.XHIGH)
    )

    private fun store(tickets: List<LocalTicket> = emptyList()): MemoryStore {
        val a = JSONArray()
        tickets.forEach { a.put(it.toJson()) }
        return MemoryStore(mapOf(TicketStore.KEY to a.toString()))
    }

    private val saved = LocalTicket(
        id = "local-1", kind = "مشكلة في التطبيق", name = "أحمد",
        email = "ahmed@example.com", text = "الإشعارات مش بتوصل بعد ما فعّلت الصلاحية.",
        tsMs = 1_764_900_000_000, updatedMs = 1_764_900_000_000
    )

    private fun shot(name: String, s: MemoryStore, startNew: Boolean = false) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic") {
            Surface(Modifier.fillMaxSize()) { SupportScreen(AppServices(store = s), startNew = startNew) }
        }
    }

    @Test fun empty() = shot("support_empty", store())

    @Test fun savedTicket() = shot("support_ticket", store(listOf(saved)))

    @Test fun formOpen() = shot("support_form", store(listOf(saved)), startNew = true)
}
