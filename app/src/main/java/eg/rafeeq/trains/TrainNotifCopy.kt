package eg.rafeeq.trains

import eg.rafeeq.app.i18n.NotificationsChrome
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
    fun arrivedTitle(stationAr: String): String =
        NotificationsChrome.tr("وصلت {station}", mapOf("station" to stationAr))

    /** «وصلت {destination} — انتهت الرحلة» — the alighting station of the tracked trip. */
    fun tripEndedTitle(destinationAr: String): String =
        NotificationsChrome.tr("وصلت {destination} — انتهت الرحلة", mapOf("destination" to destinationAr))

    /** One body for both: the trip ending is the title's job, not the body's. */
    val ARRIVED_BODY: String get() = NotificationsChrome.tr("وصلت بالسلامة.")

    /**
     * The approaching title, and what to say when the next stop is not known yet. The old fallback was the
     * placeholder word itself, so the phone printed the placeholder twice in a row
     * (train_approaching.unknown_station_fallback).
     */
    val APPROACHING_UNKNOWN: String get() = NotificationsChrome.tr("قربت توصل للمحطة التالية")

    fun approachingTitle(stationAr: String): String =
        if (stationAr.isBlank()) APPROACHING_UNKNOWN
        else NotificationsChrome.tr("المحطة التالية: {station}", mapOf("station" to stationAr))

    /** The body under the approaching title: a readable distance and one eta wording, never «4500 م» or «بعد 2 دقيقة». */
    fun approachingBody(distanceMetres: Int, etaMin: Int?): String =
        NotificationsChrome.tr("باقي {distance}", mapOf("distance" to distance(distanceMetres))) +
            (etaMin?.let { NotificationsChrome.tr(" · بعد {eta} د", mapOf("eta" to it)) } ?: "")

    /** Metres under a kilometre, kilometres with one decimal above it. */
    fun distance(metres: Int): String =
        if (metres < 1000) NotificationsChrome.tr("{metres} م", mapOf("metres" to metres))
        else NotificationsChrome.tr("{km} كم", mapOf("km" to String.format(Locale.US, "%.1f", metres / 1000.0)))

    /** «رحلة واحدة» / «رحلتين» / «{n} رحلات» — the forms Arabic actually uses, not «1 رحلة». */
    fun weeklySummaryBody(tripCount: Int, mostUsedRouteAr: String?): String {
        val trips = when {
            tripCount == 1 -> NotificationsChrome.tr("رحلة واحدة هذا الأسبوع")
            tripCount == 2 -> NotificationsChrome.tr("رحلتين هذا الأسبوع")
            tripCount in 3..10 -> NotificationsChrome.tr("{n} رحلات هذا الأسبوع", mapOf("n" to tripCount))
            else -> NotificationsChrome.tr("{n} رحلة هذا الأسبوع", mapOf("n" to tripCount))
        }
        return trips + (mostUsedRouteAr?.let {
            NotificationsChrome.tr(" — أكثر خط: {route}", mapOf("route" to it))
        } ?: "")
    }
}
