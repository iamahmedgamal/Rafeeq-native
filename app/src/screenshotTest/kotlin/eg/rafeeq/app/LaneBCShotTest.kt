package eg.rafeeq.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.community.DeletePrompt
import eg.rafeeq.app.community.FakeCommunityRepository
import eg.rafeeq.app.community.ui.CommunityFeedScreen
import eg.rafeeq.app.community.ui.PostComposer
import eg.rafeeq.app.community.ui.ConfirmSheet
import eg.rafeeq.app.community.ui.ProfileSheet
import eg.rafeeq.app.community.ui.REPORT_REASONS
import eg.rafeeq.app.community.ui.ReportSheet
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.transit.FakeTransitCommunityRepository
import eg.rafeeq.app.transit.TransitRepo
import eg.rafeeq.app.transit.ui.CommunityTransitCard
import eg.rafeeq.app.transit.ui.TransitScreen
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * Lane B (Community) + Lane C (Transit) surface shots: one test per surface that exists in code, light and dark.
 * A render is evidence, not acceptance: a surface is closed only after main accepts its render.
 *
 * Surfaces with no renderable code yet, so no test here: metro map viewer, nearest transit and the share card
 * sheet (all three stay out of this rebuild), edit post and the saved posts view (both built, but showing them
 * needs an interaction state a shot cannot make). The comment thread is wired into the post card and is shot in
 * context with initialOpenPostId, which is the same entry point the legacy deep link (rfq_focus_post) uses.
 * CommunityTransit renders inside the hubs tab with a fake repository; its add form needs a tap, so it is shot
 * through initialFormOpen, the same kind of render-only entry point.
 */
class LaneBCShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))

    private fun shot(dark: Boolean, content: @Composable () -> Unit) {
        paparazzi.snapshot {
            if (dark) RafeeqTheme(theme = "classic", forceDark = true) { content() } else RafeeqTheme { content() }
        }
    }

    private fun transit(sub: String, dark: Boolean) {
        shot(dark) { TransitScreen(NavState(), AppServices(), initialSub = sub) }
    }

    // Lane C: Transit, 7 surfaces. LRT and Monorail are one screen with a network toggle, shot once.

    @Test fun transitMetroLight() { transit("metro", false) }
    @Test fun transitMetroDark() { transit("metro", true) }

    @Test fun transitTrainsLight() { transit("trains", false) }
    @Test fun transitTrainsDark() { transit("trains", true) }

    @Test fun transitIntercityLight() { transit("intercity", false) }
    @Test fun transitIntercityDark() { transit("intercity", true) }

    @Test fun transitBusesLight() { transit("buses", false) }
    @Test fun transitBusesDark() { transit("buses", true) }

    @Test fun transitBrtLight() { transit("brt", false) }
    @Test fun transitBrtDark() { transit("brt", true) }

    @Test fun transitLrtLight() { transit("lrt", false) }
    @Test fun transitLrtDark() { transit("lrt", true) }

    @Test fun transitHubsLight() { transit("community", false) }
    @Test fun transitHubsDark() { transit("community", true) }

    // Lane B: Community, feed and composer.

    @Test fun communityFeedLight() {
        shot(false) { CommunityFeedScreen(NavState(), AppServices(), FakeCommunityRepository(), nowMs = { FakeCommunityRepository.NOW }) }
    }

    @Test fun communityFeedDark() {
        shot(true) { CommunityFeedScreen(NavState(), AppServices(), FakeCommunityRepository(), nowMs = { FakeCommunityRepository.NOW }) }
    }

    // Comment thread wired into the card: same surface as the feed, shot with the thread open on p1.
    @Test fun communityFeedCommentsLight() {
        shot(false) { CommunityFeedScreen(NavState(), AppServices(), FakeCommunityRepository(), nowMs = { FakeCommunityRepository.NOW }, initialOpenPostId = "p1") }
    }

    @Test fun communityFeedCommentsDark() {
        shot(true) { CommunityFeedScreen(NavState(), AppServices(), FakeCommunityRepository(), nowMs = { FakeCommunityRepository.NOW }, initialOpenPostId = "p1") }
    }

    // Profile sheet: content only, the feed draws the scrim. Component shot, not a screen shot.
    @Test fun communityProfileLight() {
        shot(false) { Column(Modifier.fillMaxSize()) { ProfileSheet(FakeCommunityRepository.SAMPLE_PROFILE, health = true, onClose = {}) } }
    }

    @Test fun communityProfileDark() {
        shot(true) { Column(Modifier.fillMaxSize()) { ProfileSheet(FakeCommunityRepository.SAMPLE_PROFILE, health = true, onClose = {}) } }
    }


    // Report and delete sheets: content only, the feed draws the scrim. Component shots.
    @Test fun communityReportLight() {
        shot(false) { Column(Modifier.fillMaxSize()) { ReportSheet(REPORT_REASONS.first().first, sending = false, error = "", canBlock = true, onReason = {}, onSend = {}, onBlock = {}, onCancel = {}) } }
    }

    @Test fun communityReportDark() {
        shot(true) { Column(Modifier.fillMaxSize()) { ReportSheet(REPORT_REASONS.first().first, sending = false, error = "", canBlock = true, onReason = {}, onSend = {}, onBlock = {}, onCancel = {}) } }
    }

    @Test fun communityDeleteConfirmLight() {
        shot(false) { Column(Modifier.fillMaxSize()) { ConfirmSheet(DeletePrompt.build("post", "سؤال تجريبي عن مواعيد القطار"), busy = false, error = "", onConfirm = {}, onCancel = {}) } }
    }

    @Test fun communityDeleteConfirmDark() {
        shot(true) { Column(Modifier.fillMaxSize()) { ConfirmSheet(DeletePrompt.build("comment", "تعليق تجريبي"), busy = false, error = "", onConfirm = {}, onCancel = {}) } }
    }

    @Test fun communityComposerLight() {
        shot(false) { Column(Modifier.fillMaxSize()) { PostComposer(FakeCommunityRepository(), health = true, isPro = false, isAdmin = false, onDone = {}, onMessage = {}) } }
    }

    @Test fun communityComposerDark() {
        shot(true) { Column(Modifier.fillMaxSize()) { PostComposer(FakeCommunityRepository(), health = true, isPro = false, isAdmin = false, onDone = {}, onMessage = {}) } }
    }

    // Lane C: CommunityTransit, the route list inside the hubs tab and the add form. Both use the fake backend.
    @Test fun transitCommunityLight() {
        shot(false) { TransitScreen(NavState(), AppServices(), initialSub = "community", transitCommunity = FakeTransitCommunityRepository()) }
    }

    @Test fun transitCommunityDark() {
        shot(true) { TransitScreen(NavState(), AppServices(), initialSub = "community", transitCommunity = FakeTransitCommunityRepository()) }
    }

    @Test fun transitCommunityFormLight() {
        shot(false) { CommunityTransitFormShot() }
    }

    @Test fun transitCommunityFormDark() {
        shot(true) { CommunityTransitFormShot() }
    }
}

/** The add form opens on a tap in the app; this is the render-only entry point that shows it. */
@Composable
private fun CommunityTransitFormShot() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = androidx.compose.runtime.remember { TransitRepo.load(context) }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        CommunityTransitCard(repo, FakeTransitCommunityRepository(), initialFormOpen = true)
    }
}
