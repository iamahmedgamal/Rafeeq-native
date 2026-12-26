package eg.rafeeq.app.notif

/**
 * One step of a re-plan pass, run so that its failure is a fact instead of an exception.
 *
 * The pass sets the five prayer alarms of the week and then the advice reminders. A throw in the second half used
 * to abort the first: the advice plan was built before a single alarm was set, so one exception in it cost every
 * prayer alarm of the week, and the only trace was a `catch (e: Exception) { }` in the caller. Nothing on the phone
 * said the app had stopped calling to prayer.
 *
 * Android-free on purpose: this is a decision, and it is tested as one.
 */
object ReplanSteps {

    /**
     * Runs [block] and answers what it produced plus why it failed ("" when it did not). Never throws, so a caller
     * can record the reason and carry on with the rest of the pass.
     */
    fun <T> attempt(block: () -> T): Attempt<T> = try {
        Attempt(block(), "")
    } catch (e: Exception) {
        Attempt(null, reason(e), displayReason(e))
    }

    /**
     * The same failure in words a person can read (review, 25 Dec): «تنبيهات الصلاة» printed
     * «الجدولة فشلت: IllegalStateException: 1 prayer alarms failed to schedule» - a class name and an English
     * sentence inside an Arabic line. [reason] stays the technical form for the log; this is the only form that
     * is written where a screen reads it, and it never carries a class name or English.
     */
    fun displayReason(e: Throwable): String = when (e) {
        is PrayerAlarmsNotScheduled -> eg.rafeeq.app.i18n.WorshipChrome.tr(
            "مقدرناش نضبط {n} منبه من منبهات الصلاة.", mapOf("n" to e.failed.toString()),
        )
        is SecurityException -> eg.rafeeq.app.i18n.WorshipChrome.tr("التطبيق مش مسموح له يضبط المنبهات.")
        is java.time.DateTimeException -> eg.rafeeq.app.i18n.WorshipChrome.tr("تاريخ الصلاة محسوب غلط.")
        is IllegalArgumentException -> eg.rafeeq.app.i18n.WorshipChrome.tr("بيانات الجدولة مش مكتملة.")
        else -> eg.rafeeq.app.i18n.WorshipChrome.tr("حصل خطأ غير متوقع في جدولة التنبيهات.")
    }

    /**
     * Whether a pass may touch the alarms that are already armed. A plan that came out empty because nothing is
     * ahead is not an instruction to delete them: cancelling leaves the phone with nothing at all, which is the
     * silence this whole file exists to prevent. An empty plan the person asked for — every prayer switched off —
     * is the one case that is allowed to cancel.
     */
    fun canSchedule(planned: Int, allPrayersOff: Boolean): Boolean = planned > 0 || allPrayersOff

    /** [attempt], for a step whose result is thrown away. */
    fun run(block: () -> Unit): String = attempt(block).failure

    data class Attempt<T>(val value: T?, val failure: String, val display: String = failure) {
        val ok: Boolean get() = failure.isEmpty()
    }

    /**
     * A failure in the words «تنبيهات الصلاة» can show: the exception's own name, plus its message cut short. The
     * class name alone already separates the cases a person can act on (a SecurityException from the alarm
     * service, a DateTimeException from a bad template, a NullPointerException from a bug), and the message is
     * capped so the settings line stays one line.
     */
    fun reason(e: Throwable): String {
        val name = e.javaClass.simpleName.ifBlank { "Exception" }
        val message = e.message.orEmpty().trim().replace(Regex("\\s+"), " ").take(60)
        return if (message.isEmpty()) name else "$name: $message"
    }
}
