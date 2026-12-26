package eg.rafeeq.app.ui.home

/**
 * Pure home-visibility rules (Instinct review): the daily card and the
 * «النهارده» mini-list must never duplicate each other on one screen.
 * Daily card shows for a new user, or when today's content is not already
 * covered by the today mini-list. Tour link is new-user only.
 */
object HomeRules {
    fun showDailyCard(hasCard: Boolean, isNewUser: Boolean, todayAny: Boolean, edit: Boolean): Boolean =
        hasCard && !edit && (isNewUser || !todayAny)

    fun prayerUnavailable(loadFinished: Boolean, hasNext: Boolean): Boolean = loadFinished && !hasNext

    fun cachedPrayerPlaceUnconfirmed(hasNext: Boolean, cachedKey: String?, selectedKey: String?): Boolean =
        hasNext && (cachedKey.isNullOrBlank() || selectedKey.isNullOrBlank() || cachedKey != selectedKey)

    fun showWeatherFx(abroadActive: Boolean, hasWeather: Boolean): Boolean = abroadActive || hasWeather

    fun showTour(isNewUser: Boolean, edit: Boolean): Boolean = isNewUser && !edit
}
