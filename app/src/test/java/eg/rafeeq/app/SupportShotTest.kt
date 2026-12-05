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
import eg.rafeeq.app.support.TicketLoad
import eg.rafeeq.app.support.ThreadMessage
import eg.rafeeq.app.support.TicketSource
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

    private fun shot(
        name: String,
        s: MemoryStore,
        startNew: Boolean = false,
        startSubmitted: Boolean = false,
        startTicket: String? = null,
        source: TicketSource? = null
    ) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic") {
            Surface(Modifier.fillMaxSize()) {
                SupportScreen(AppServices(store = s), startNew = startNew, startSubmitted = startSubmitted, startTicket = startTicket, source = source)
            }
        }
    }

    @Test fun empty() = shot("support_empty", store())

    @Test fun savedTicket() = shot("support_ticket", store(listOf(saved)))

    @Test fun formOpen() = shot("support_form", store(listOf(saved)), startNew = true)

    /** The one thing between a person and a silent failure: legacy's single validation line, on submit. */
    @Test fun formRejected() = shot("support_invalid", store(), startNew = true, startSubmitted = true)

    /** The seam's two other paths, drawn today so a real source lands into states that already exist. */
    private val withThread = saved.copy(
        thread = listOf(ThreadMessage("user", "شكراً، مستني ردكم.", 1_764_900_100_000))
    )

    @Test fun thread() = shot("support_thread", store(listOf(withThread)), startTicket = "local-1")

    @Test fun loading() = shot("support_loading", store(), source = object : TicketSource {
        override val sends: Boolean = false
        override suspend fun create(ticket: eg.rafeeq.app.support.LocalTicket, uid: String?, meta: eg.rafeeq.app.support.DeviceMeta?): TicketLoad = TicketLoad.Loaded(emptyList())
        override suspend fun load(): TicketLoad { kotlinx.coroutines.delay(Long.MAX_VALUE); return TicketLoad.Loaded(emptyList()) }
        override suspend fun reply(ticketId: String, text: String, nowMs: Long): TicketLoad = TicketLoad.Loaded(emptyList())
    })

    @Test fun failed() = shot("support_error", store(), source = object : TicketSource {
        override val sends: Boolean = true
        override suspend fun create(ticket: eg.rafeeq.app.support.LocalTicket, uid: String?, meta: eg.rafeeq.app.support.DeviceMeta?): TicketLoad = load()
        override suspend fun load(): TicketLoad = TicketLoad.Failed(eg.rafeeq.app.support.TicketStore.LOAD_ERROR)
        override suspend fun reply(ticketId: String, text: String, nowMs: Long): TicketLoad = load()
    })
}
