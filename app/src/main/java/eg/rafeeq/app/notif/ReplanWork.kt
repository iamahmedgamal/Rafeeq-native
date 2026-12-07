package eg.rafeeq.app.notif

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * The two enqueue points for [ReplanWorker]. Both use unique names, so a launch on every cold start and a boot cannot
 * stack work: the periodic job is one job for the life of the install, and a "run now" replaces the one before it.
 */
object ReplanWork {
    const val PERIODIC = "rafeeq-notif-replan-periodic"
    const val ONCE = "rafeeq-notif-replan-now"

    /** Six hours: often enough that a dropped window is restored the same day, rarely enough to cost nothing. */
    const val HOURS = 6L

    /** Called from every app launch. UPDATE rather than KEEP, so a change to the interval here takes effect on the
     *  next launch instead of never. */
    fun ensure(ctx: Context) {
        try {
            val request = PeriodicWorkRequestBuilder<ReplanWorker>(HOURS, TimeUnit.HOURS).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
        } catch (e: Exception) { }
    }

    /** One run now: at boot, so a phone that has just come up does not wait six hours for its first refill. */
    fun now(ctx: Context) {
        try {
            WorkManager.getInstance(ctx).enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ReplanWorker>().build())
        } catch (e: Exception) { }
    }
}
