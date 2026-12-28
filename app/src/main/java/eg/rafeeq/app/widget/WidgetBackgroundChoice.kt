package eg.rafeeq.app.widget

/**
 * Whether the prayer widget draws a chosen picture (Ahmed, 27 Dec: «خليه بالخلفية الجديدة عادي»).
 *
 * The drawn card is the widget's default, even when the dashboard has chosen a picture for the home prayer card. The
 * dashboard puts the picture back on the widget by opting in, which reaches the phone as `onWidget: true` in the
 * prayerCard pack and lands here as [KEY_ON_WIDGET].
 *
 * Two separate questions on purpose: the home card keeps drawing the chosen picture, and only the widget asks this.
 * With no opt-in written - every phone today - the widget shows the drawn card.
 */
object WidgetBackgroundChoice {

    /** "1" when the widget should draw the chosen picture. Absent or "" is the drawn card. */
    const val KEY_ON_WIDGET = "bg_on_widget"

    fun isOn(raw: String?): Boolean = raw == "1" || raw.equals("true", ignoreCase = true)

    fun showsPicture(picture: String?, onWidget: String?): Boolean =
        picture.orEmpty().isNotBlank() && isOn(onWidget)
}
