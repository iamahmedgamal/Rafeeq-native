package eg.rafeeq.app.worship

import eg.rafeeq.app.core.PermState

/**
 * Which permission notices the prayer card shows (Worship.jsx:1264-1266), decided as data so it can be
 * tested without a screen. GPS mode and a chosen city both suppress the location notices: the times on
 * screen are then either the user's own position or the city they picked.
 */
data class PrayerPermissionPanels(
    val locationRefused: Boolean,
    val locationNotGranted: Boolean,
    val notificationsRefused: Boolean
)

fun prayerPermissionPanels(cityChosen: Boolean, hasFix: Boolean, location: PermState, notifications: PermState): PrayerPermissionPanels {
    val auto = !cityChosen && !hasFix
    return PrayerPermissionPanels(
        locationRefused = auto && location == PermState.DENIED,
        locationNotGranted = auto && location == PermState.UNKNOWN,
        notificationsRefused = notifications == PermState.DENIED
    )
}
