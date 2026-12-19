package eg.rafeeq.trains

import java.util.Locale

/**
 * The words a train notification puts on screen, kept out of the notifier so they can be tested without a device.
 *
 * The arrival title is composed once, here. The service used to hand the notifier a string that already began with
 * the arrival word, and the notifier prefixed its own, so the phone showed it twice in a row (fixed 19 Dec, Muse's
 * list: train_arrived.destination_title).
 *
 * The trip's last stop gets its own title; an intermediate stop only says the train arrived, because «انتهت الرحلة»
 * there is false (train_arrived.body on the same list).
 */
object TrainNotifCopy {
    /** «وصلت {station}» — an intermediate stop, or any arrival with no trip end. */
    fun arrivedTitle(stationAr: String): String = "وصلت $stationAr"

    /** «وصلت {destination} — انتهت الرحلة» — the alighting station of the tracked trip. */
    fun tripEndedTitle(destinationAr: String): String = "وصلت $destinationAr — انتهت الرحلة"

    /** One body for both: the trip ending is the title's job, not the body's. */
    const val ARRIVED_BODY = "وصلت بالسلامة."

    /**
     * The approaching title, and what to say when the next stop is not known yet. The old fallback was the
     * placeholder word itself, so the phone printed the placeholder twice in a row
     * (train_approaching.unknown_station_fallback).
     */
    const val APPROACHING_UNKNOWN = "قربت توصل للمحطة التالية"

    fun approachingTitle(stationAr: String): String =
        if (stationAr.isBlank()) APPROACHING_UNKNOWN else "المحطة التالية: $stationAr"

    /** The body under the approaching title: a readable distance and one eta wording, never «4500 م» or «بعد 2 دقيقة». */
    fun approachingBody(distanceMetres: Int, etaMin: Int?): String =
        "باقي " + distance(distanceMetres) + (etaMin?.let { " · بعد $it د" } ?: "")

    /** Metres under a kilometre, kilometres with one decimal above it. */
    fun distance(metres: Int): String =
        if (metres < 1000) "$metres م" else String.format(Locale.US, "%.1f كم", metres / 1000.0)

    /** «رحلة واحدة» / «رحلتين» / «{n} رحلات» — the forms Arabic actually uses, not «1 رحلة». */
    fun weeklySummaryBody(tripCount: Int, mostUsedRouteAr: String?): String {
        val trips = when {
            tripCount == 1 -> "رحلة واحدة"
            tripCount == 2 -> "رحلتين"
            tripCount in 3..10 -> "$tripCount رحلات"
            else -> "$tripCount رحلة"
        }
        return "$trips هذا الأسبوع" + (mostUsedRouteAr?.let { " — أكثر خط: $it" } ?: "")
    }
}
