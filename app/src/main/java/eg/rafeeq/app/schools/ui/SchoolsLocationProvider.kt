package eg.rafeeq.app.schools.ui

/**
 * The app's one location seam, adapted to what the nearest block asks for. No fix is ever invented.
 *
 * It lives in its own file, away from SchoolsLocation.kt, because it is the only part of that block that names
 * eg.rafeeq.app.core.LocationProvider, which imports android.* and cannot be compiled off-device. Keeping the
 * pure geometry and the interface gate-compilable is what lets the parity gate test the nearest-school rule.
 */
class ProviderSchoolsLocation(private val provider: eg.rafeeq.app.core.LocationProvider) : SchoolsLocation {
    override suspend fun coords(): Coords? = provider.current()?.let { Coords(it.lat, it.lng) }
}
