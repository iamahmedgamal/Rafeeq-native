package eg.rafeeq.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.pro.ui.ProGate
import eg.rafeeq.app.transit.FakeTransitCommunityRepository
import eg.rafeeq.app.transit.TransitCommunityRepository
import eg.rafeeq.app.transit.TransitRepo
import eg.rafeeq.app.transit.ui.CommunityTransitCard
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The kit's state views as a screen actually shows them, not as an isolated demo: the community-routes card in the
 * transit screen, loading, empty and failed, and the Pro gate while it checks a subscription.
 *
 * Legacy puts these states in real flows - `LoadingState` is the Suspense fallback for every section and the Pro
 * gate's check (StateViews.jsx:61, ProGate.jsx:9), `EmptyState` is the community routes list
 * (CommunityTransit.jsx:476). Legacy's support screen is NOT one of them: it draws inline status lines
 * (App.jsx:814-886), so the support flow is the wrong place to accept these components.
 */
class StateAcceptanceShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 1400))

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) = paparazzi.snapshot(name) {
        if (dark) RafeeqTheme(theme = "classic", forceDark = true) { content() } else RafeeqTheme { content() }
    }

    private fun card(repo: TransitCommunityRepository): @Composable () -> Unit = {
        val context = androidx.compose.ui.platform.LocalContext.current
        val transit = androidx.compose.runtime.remember { TransitRepo.load(context) }
        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                CommunityTransitCard(transit, repo)
            }
        }
    }

    /** The community routes list with nothing in it: EmptyState with legacy's title, hint and «ضيف خط». */
    @Test fun emptyState() = shot("state_flow_empty", content = card(FakeTransitCommunityRepository(routes = emptyList())))
    @Test fun emptyStateDark() = shot("state_flow_empty_dark", dark = true, content = card(FakeTransitCommunityRepository(routes = emptyList())))

    /** A load that fails: ErrorStateCompact with the retry the user can press. */
    @Test fun errorState() = shot("state_flow_error", content = card(FakeTransitCommunityRepository(routes = emptyList(), failWith = "تعذر الاتصال بالسيرفر، جرّب تاني.")))
    @Test fun errorStateDark() = shot("state_flow_error_dark", dark = true, content = card(FakeTransitCommunityRepository(routes = emptyList(), failWith = "تعذر الاتصال بالسيرفر، جرّب تاني.")))

    /** A load still running: LoadingState with legacy's skeleton blocks. */
    @Test fun loadingState() = shot("state_flow_loading", content = card(object : TransitCommunityRepository {
        override suspend fun loadRoutes(): TransitCommunityRepository.RoutesResult {
            kotlinx.coroutines.delay(Long.MAX_VALUE)
            return TransitCommunityRepository.RoutesResult(emptyList())
        }
    }))

    /** ProGate's subscription check, with legacy's exact line (ProGate.jsx:9). */
    @Test fun proGateLoading() = shot("state_flow_progate") {
        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) { ProGate(isPro = false, loading = true) {} }
    }
    @Test fun proGateLoadingDark() = shot("state_flow_progate_dark", dark = true) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) { ProGate(isPro = false, loading = true) {} }
    }
}
