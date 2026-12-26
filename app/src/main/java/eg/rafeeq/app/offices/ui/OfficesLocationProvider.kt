package eg.rafeeq.app.offices.ui

import eg.rafeeq.app.offices.Coords
import eg.rafeeq.app.offices.OfficesLocation
import eg.rafeeq.app.offices.OfficeFixQuality

/**
 * The app's one location seam, adapted to what the nearest block asks for. No fix is ever invented.
 *
 * It lives in its own file, away from OfficesReader.kt, because it is the only part of that block
 * that names eg.rafeeq.app.core.LocationProvider, which imports android.* and cannot be compiled
 * off-device. Keeping the pure geometry and the interface gate-compilable is what lets the parity
 * gate test the nearest-office rule. Same split as SchoolsLocationProvider.
 */
class ProviderOfficesLocation(private val provider: eg.rafeeq.app.core.LocationProvider) : OfficesLocation {
    // Contextual re-ask (2026-12-17): coords() is only called from the «nearest» button, so
    // whoever skipped the welcome screen meets the system dialog here, where the need is
    // obvious — not a silent DENIED. A refusal still returns null and the screen says so.
    override suspend fun coords(): Coords? {
        if (!provider.permitted && !provider.requestPermission()) return null
        val fix = provider.current() ?: return null
        if (!OfficeFixQuality.acceptable(fix.lat, fix.lng, fix.accuracyM, fix.timeMs, System.currentTimeMillis())) return null
        return Coords(fix.lat, fix.lng)
    }
}
