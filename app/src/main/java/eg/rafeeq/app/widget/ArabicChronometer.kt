package eg.rafeeq.app.widget

import android.content.Context
import android.util.AttributeSet
import android.widget.Chronometer
import android.widget.RemoteViews

/**
 * Kept only so existing widget layouts that name this class keep inflating.
 *
 * It no longer converts digits: Ahmed's rule is Western digits everywhere
 * except Quran text inside the Mushaf, and the countdown is now a static
 * minute label (see [PrayerCountdown]), never a ticking chronometer.
 * The RemoteView annotation stays: RemoteViews refuses View classes without it.
 */
@RemoteViews.RemoteView
class ArabicChronometer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : Chronometer(context, attrs, defStyleAttr)
