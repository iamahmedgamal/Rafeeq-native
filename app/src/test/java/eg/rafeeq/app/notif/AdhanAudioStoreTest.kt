package eg.rafeeq.app.notif

import eg.rafeeq.app.profile.AdhanSounds
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bundled-recording path (main, 20 Dec): a recording inside the APK must never send the app to the network.
 *
 * The bug this pins: `ensure()` only ever looked at the downloaded file, so picking a full adhan on a phone that
 * already carried the .ogg in res/raw still tried the site, got the 404 on /audio/adhan/, and reported «تعذر تنزيل
 * صوت الأذان» - and the choice was never saved, because saving it was gated on that success.
 */
class AdhanAudioStoreTest {

    @Test fun aBundledRecordingNeedsNoNetworkEvenWithNothingDownloaded() {
        assertFalse(AdhanAudioStore.needsNetwork(isBundled = true, isDownloaded = false))
    }

    @Test fun anAlreadyDownloadedRecordingNeedsNoNetworkEither() {
        assertFalse(AdhanAudioStore.needsNetwork(isBundled = false, isDownloaded = true))
    }

    @Test fun onlyARecordingThePhoneDoesNotCarryGoesToTheNetwork() {
        assertTrue(AdhanAudioStore.needsNetwork(isBundled = false, isDownloaded = false))
    }

    @Test fun thePickerOffersTheThreeBundledRecordings() {
        // The picker's names and the res/raw file names have to agree, or a bundled file is never found.
        val names = AdhanSounds.SOUNDS.map { it.rawName }
        assertTrue(names.contains("ahmed_al_imadi"))
        assertTrue(names.contains("mishary_afasy_fajr"))
        assertTrue(names.contains("dua_after_adhan"))
    }
}
