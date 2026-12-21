package eg.rafeeq.app.profile

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Where the update button sends a person, decided by how the app was installed (main, 21 Dec 2026).
 *
 * The failure this prevents: a copy installed from Google Play showed the same «حدّث» button as a copy from the
 * site, and that button downloaded the site's APK — signed with the upload key, not with the key Play re-signs
 * with, so Android refuses the install after an 18 MB download. A Play copy must go to the store listing.
 */
class UpdateRouteTest {

    @Test fun aPlayInstallOpensTheStore() {
        // `com.android.vending` is the installer package Android reports for anything installed from Play.
        assertEquals(UpdateTarget.STORE, UpdateRoute.targetFor(UpdateRoute.PLAY_PACKAGE))
        assertEquals(UpdateTarget.STORE, UpdateRoute.targetFor("com.android.vending"))
    }

    @Test fun everyOtherInstallKeepsThePublishedApk() {
        // Sideloaded from the site: the browser, a file manager, or nothing at all. All of them keep the APK path.
        assertEquals(UpdateTarget.APK, UpdateRoute.targetFor(null))
        assertEquals(UpdateTarget.APK, UpdateRoute.targetFor(""))
        assertEquals(UpdateTarget.APK, UpdateRoute.targetFor("com.android.chrome"))
        assertEquals(UpdateTarget.APK, UpdateRoute.targetFor("com.google.android.packageinstaller"))
        // A near-miss is not Play: the comparison is the whole package name, never a prefix.
        assertEquals(UpdateTarget.APK, UpdateRoute.targetFor("com.android.vending.backup"))
    }

    @Test fun theStoreLinksNameThisPackage() {
        assertEquals("market://details?id=eg.rafeeq.app", UpdateRoute.MARKET + UpdateCheck.PACKAGE)
        assertEquals("https://play.google.com/store/apps/details?id=eg.rafeeq.app", UpdateRoute.STORE_WEB + UpdateCheck.PACKAGE)
    }
}
