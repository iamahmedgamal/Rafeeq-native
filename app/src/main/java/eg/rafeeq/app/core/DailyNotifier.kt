package eg.rafeeq.app.core

/**
 * Schedules the app's repeating local notifications (the khatma reminder, and later the prayer alerts).
 * The Android implementation posts through the notification channel; until it is wired nothing is
 * scheduled and the caller tells the user so, which is what legacy does when permission is missing.
 */
interface DailyNotifier {
    /** True when the notification was actually scheduled. */
    fun scheduleDaily(id: Int, hour: Int, minute: Int, title: String, body: String): Boolean

    /**
     * One notification at one instant, and nothing after it (Ahmed, 22 Dec: «تذكير واحد بتاريخ اختاره هو»).
     * A daily repeat is a decision the person did not make; a date is one they did.
     */
    fun scheduleOnce(id: Int, atMillis: Long, title: String, body: String): Boolean = false

    fun cancel(id: Int)
}

object NoDailyNotifier : DailyNotifier {
    override fun scheduleDaily(id: Int, hour: Int, minute: Int, title: String, body: String) = false
    override fun cancel(id: Int) {}
}
