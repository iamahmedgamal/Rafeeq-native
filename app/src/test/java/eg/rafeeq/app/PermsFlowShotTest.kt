package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.core.BatteryExemption
import eg.rafeeq.app.nav.AppHost
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.tutorial.PermsGate
import eg.rafeeq.app.tutorial.PermsGateHost
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The flow, not the screen: first launch shows the permissions screen in front of the app, finishing it drops the user
 * into the app, and the «أذونات التطبيق» row in «حسابي» opens it again. Each frame is a separate launch, because the
 * gate reads the stored flag when it starts.
 */
class PermsFlowShotTest {

    /** On a phone the battery answer comes from PowerManager; here it says "restricted", which is the state that
     *  shows the pointer row. */
    private val battery = object : BatteryExemption { override fun exempt(): Boolean? = false }

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 786, screenHeight = 1000, density = Density.XHIGH)
    )

    @Test fun firstLaunch() = paparazzi.snapshot("flow_1_first_launch") {
        RafeeqTheme(theme = "classic") {
            PermsGateHost(AppServices(store = MemoryStore()), battery) { AppHost(AppServices(store = MemoryStore())) }
        }
    }

    @Test fun afterFinishing() {
        val store = MemoryStore().also { PermsGate.markDone(it) }
        paparazzi.snapshot("flow_2_after_finishing") {
            RafeeqTheme(theme = "classic") { PermsGateHost(AppServices(store = store), battery) { AppHost(AppServices(store = store)) } }
        }
    }

    @Test fun theAccountRowOpensItAgain() {
        val store = MemoryStore().also { PermsGate.markDone(it) }
        paparazzi.snapshot("flow_3_account_row") {
            // حسابي registers a photo picker, which needs an Activity on a real phone and a stub owner in a render
            WithActivityResults {
                RafeeqTheme(theme = "classic") {
                    val services = AppServices(store = store)
                    val nav = NavState().also { it.open("profile") }
                    AppHost(services, nav)
                }
            }
        }
    }

    @Test fun reopenedFromAccount() {
        val store = MemoryStore().also { PermsGate.markDone(it) }
        paparazzi.snapshot("flow_4_reopened") {
            RafeeqTheme(theme = "classic") {
                eg.rafeeq.app.lanes.PermsLane.Content(AppServices(store = store), NavState(), null)
            }
        }
    }
}
