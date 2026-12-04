package eg.rafeeq.app.lanes

import androidx.compose.runtime.*
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.profile.*

/**
 * Lane H. Profile page with its sheets, over the real settings and the real saved notification choices.
 * Not wired yet: sign-in, community profile fields (name, avatar, points), share and clipboard, audio preview, test notification, edit-profile sheet.
 */
object ProfileLane : LaneEntry {
    override val tabId = "profile"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        val s = services.settings
        var prefs by remember { mutableStateOf(NotifPrefsStore.get(services.store)) }
        val policy = remember(prefs) { NotifPrefsStore.advicePolicy(services.store) }
        val remote = remember(prefs) { NotifPrefsStore.remoteAudioConfig(services.store) }
        val au = services.auth.user
        val user = au?.let { ProfileUser(email = it.email ?: "", uid = it.uid, displayName = it.name, referralCode = ProfileLogic.referralCodeForUid(it.uid)) }
        ProfileHost(
            user = user, themeMode = s.mode, onThemeMode = s::chooseMode, hapticLevel = s.haptic, onHaptic = s::chooseHaptic,
            appTheme = s.appTheme, onAppTheme = s::chooseAppTheme, isPro = services.flags.pro,
            prayersOn = prefs.prayers.values.count { it != "off" }, silentAdhan = prefs.adhanStyle == "silent",
            versionName = "3.0.0-native-dev", buildNo = "1",
            notifPrefs = prefs, notifPolicy = policy, remoteAudio = remote,
            onNotifChange = { prefs = it; NotifPrefsStore.save(services.store, it) },
        )
    }
}
