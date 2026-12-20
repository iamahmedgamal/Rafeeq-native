package eg.rafeeq.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The banner may only say «مفيش نت» about a network the system actually answered for (Ahmed, build 460: the banner
 * showed on working Wi-Fi). A null answer - no active network yet at cold start, no capabilities object - is not
 * evidence of no internet, so it must not produce the claim.
 */
class ConnectivityLogicTest {

    @Test
    fun anAnsweredNetworkWithoutInternetIsOffline() {
        assertTrue(ConnectivityLogic.isOffline(hasNetwork = true, hasCapabilities = true, hasInternet = false))
    }

    @Test
    fun anAnsweredNetworkWithInternetIsOnline() {
        assertFalse(ConnectivityLogic.isOffline(hasNetwork = true, hasCapabilities = true, hasInternet = true))
    }

    @Test
    fun noActiveNetworkYetIsNotAnOfflineClaim() {
        assertFalse(ConnectivityLogic.isOffline(hasNetwork = false, hasCapabilities = false, hasInternet = false))
    }

    @Test
    fun missingCapabilitiesIsNotAnOfflineClaim() {
        assertFalse(ConnectivityLogic.isOffline(hasNetwork = true, hasCapabilities = false, hasInternet = false))
    }
}
