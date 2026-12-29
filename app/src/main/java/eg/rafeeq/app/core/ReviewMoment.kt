package eg.rafeeq.app.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.google.android.play.core.review.ReviewManagerFactory
import eg.rafeeq.app.BuildConfig

/**
 * The Play rating sheet, asked at a good moment and never on the first days (Ahmed, 30 Dec 2026).
 *
 * The moments are the ones a person feels good about: the fifth prayer ticked for the day, the last paper of a
 * service checklist ticked, a trip saved. Not the first launch, not after an error.
 *
 * Play decides by itself whether the sheet really shows (it has its own quota), so this side only keeps the app from
 * asking too often: three days after install at the earliest, then at most once every 120 days, at most three times
 * in all. The website build has no Play and never asks.
 */
object ReviewMoment {
    const val MIN_AGE_MS = 3L * 24 * 60 * 60 * 1000
    const val GAP_MS = 120L * 24 * 60 * 60 * 1000
    const val MAX_ASKS = 3

    private const val PREFS = "rafeeq_review"
    private const val K_LAST = "last_ask_ms"
    private const val K_COUNT = "asks"

    /** Pure rule, tested in ReviewMomentTest. */
    fun eligible(nowMs: Long, installedMs: Long, lastAskMs: Long, asks: Int): Boolean =
        asks < MAX_ASKS &&
            nowMs - installedMs >= MIN_AGE_MS &&
            (lastAskMs <= 0L || nowMs - lastAskMs >= GAP_MS)

    fun ask(context: Context) {
        if (!BuildConfig.PLAY_BUILD) return
        val activity = context.findActivity() ?: return
        runCatching {
            val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val installed = activity.packageManager.getPackageInfo(activity.packageName, 0).firstInstallTime
            val asks = prefs.getInt(K_COUNT, 0)
            if (!eligible(now, installed, prefs.getLong(K_LAST, 0L), asks)) return
            // Counted before the sheet, so a flow that fails never turns into a second ask the same evening.
            prefs.edit().putLong(K_LAST, now).putInt(K_COUNT, asks + 1).apply()
            val manager = ReviewManagerFactory.create(activity)
            manager.requestReviewFlow().addOnCompleteListener { request ->
                if (request.isSuccessful && !activity.isFinishing) {
                    runCatching { manager.launchReviewFlow(activity, request.result) }
                }
            }
        }
    }

    private fun Context.findActivity(): Activity? {
        var ctx: Context? = this
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return ctx as? Activity
    }
}

/** For a composable: `val review = rememberReviewMoment()` and call `review()` right after the good thing happened. */
@Composable
fun rememberReviewMoment(): () -> Unit {
    val context = LocalContext.current
    return remember(context) { { ReviewMoment.ask(context) } }
}
