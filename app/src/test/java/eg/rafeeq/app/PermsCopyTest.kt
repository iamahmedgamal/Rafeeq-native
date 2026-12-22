package eg.rafeeq.app

import eg.rafeeq.app.core.PermState
import eg.rafeeq.app.tutorial.PermsCopy
import eg.rafeeq.app.tutorial.RowKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The first-run screen may not promise an adhan: there is none, and the sound is the phone's own. */
class PermsCopyTest {

    private fun all() = listOf(
        PermsCopy.welcomeTitle, PermsCopy.welcomeValue, PermsCopy.welcomeNote, PermsCopy.setupPerms, PermsCopy.title, PermsCopy.intro, PermsCopy.locationTitle, PermsCopy.locationNote, PermsCopy.notifTitle,
        PermsCopy.notifNote, PermsCopy.batteryTitle, PermsCopy.batteryOkNote, PermsCopy.batteryRestrictedNote,
        PermsCopy.allowLocation, PermsCopy.allowNotif, PermsCopy.openSettings, PermsCopy.busy, PermsCopy.skip,
        PermsCopy.start
    )

    @Test fun noLinePromisesAnAdhan() {
        all().forEach { assertFalse("adhan in: $it", it.contains("أذان")) }
    }

    @Test fun theNotificationNoteNamesThePrayerAlert() {
        assertEquals("عشان يوصلك تنبيه الصلاة وتنبيهاتك المهمة في معادها.", PermsCopy.notifNote)
    }

    @Test fun aRefusedRowOpensSettingsInsteadOfAskingAgain() {
        assertEquals(PermsCopy.openSettings, PermsCopy.actionLabel(RowKind.LOCATION, PermState.DENIED))
        assertEquals(PermsCopy.openSettings, PermsCopy.actionLabel(RowKind.NOTIFICATIONS, PermState.DENIED))
        assertEquals(PermsCopy.allowLocation, PermsCopy.actionLabel(RowKind.LOCATION, PermState.UNKNOWN))
        assertEquals(PermsCopy.allowNotif, PermsCopy.actionLabel(RowKind.NOTIFICATIONS, PermState.UNKNOWN))
    }

    @Test fun theWelcomeStatesTheValueBeforeAnyPermission() {
        assertEquals("صلاتك وخدماتك ومواصلاتك في مكان واحد.", PermsCopy.welcomeValue)
        assertEquals("تخطى دلوقتي", PermsCopy.skip)
    }

    @Test fun theIntroKeepsLegacysSkipLine() {
        assertEquals(
            "شوية ضبط سريع عشان الخدمات المهمة تشتغل صح. تقدر تتخطى دلوقتي وترجع لهم في أي وقت من «حسابي».",
            PermsCopy.intro
        )
    }
}
