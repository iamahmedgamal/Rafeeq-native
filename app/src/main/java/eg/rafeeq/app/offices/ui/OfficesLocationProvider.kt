package eg.rafeeq.app.offices.ui

import eg.rafeeq.app.offices.Coords
import eg.rafeeq.app.offices.OfficesLocation

/**
 * The app's one location seam, adapted to what the nearest block asks for. No fix is ever invented.
 *
 * It lives in its own file, away from OfficesReader.kt, because it is the only part of that block
 * that names eg.rafeeq.app.core.LocationProvider, which imports android.* and cannot be compiled
 * off-device. Keeping the pure geometry and the interface gate-compilable is what lets the parity
 * gate test the nearest-office rule. Same split as SchoolsLocationProvider.
 */
class ProviderOfficesLocation(private val provider: eg.rafeeq.app.core.LocationProvider) : OfficesLocation {
    override suspend fun coords(): Coords? = provider.current()?.let { Coords(it.lat, it.lng) }
}
