package eg.rafeeq.app.schools.ui

import eg.rafeeq.app.schools.SchoolsLogic.School

/** A position, or null when permission was refused or no fix is available. */
data class Coords(val lat: Double, val lng: Double)

/**
 * The nearest-school block's only outside dependency. The shipped default has no fix, so the screen
 * degrades to state 17 (permission denied) instead of crashing or doing nothing silently.
 */
interface SchoolsLocation {
    suspend fun coords(): Coords?
}

object NoSchoolsLocation : SchoolsLocation {
    override suspend fun coords(): Coords? = null
}

/** Great-circle distance in km, the same formula placesSchema.haversineKm uses. */
fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
        Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2)
    val clamped = a.coerceIn(0.0, 1.0) // fp can push antipodal a past 1 -> sqrt(negative) = NaN
    return r * 2 * Math.atan2(Math.sqrt(clamped), Math.sqrt(1 - clamped))
}

/** The closest school that has coordinates, rounded to one decimal like the legacy screen. */
fun nearestSchool(rows: List<School>, at: Coords): Pair<School, Double>? {
    var best: School? = null
    var min = Double.MAX_VALUE
    rows.forEach { school ->
        val lat = school.lat
        val lng = school.lng
        if (lat != null && lng != null) {
            val km = haversineKm(at.lat, at.lng, lat, lng)
            if (km < min) {
                min = km
                best = school
            }
        }
    }
    val found = best ?: return null
    return found to Math.round(min * 10.0) / 10.0
}
