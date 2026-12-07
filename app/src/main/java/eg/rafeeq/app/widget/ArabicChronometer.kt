package eg.rafeeq.app.widget

import android.content.Context
import android.util.AttributeSet
import android.widget.Chronometer
import android.widget.RemoteViews
import eg.rafeeq.app.core.ArabicDigits

/**
 * A Chronometer that prints Arabic-Indic digits.
 *
 * DateUtils.formatElapsedTime formats through java.util.Formatter with Locale.getDefault() (AOSP DateUtils.java:476),
 * so the framework's own output follows the phone's language: Arabic-Indic on an Arabic phone, Latin on an English
 * one. Every tick ends in setText, so converting there makes the countdown Arabic-Indic on every device, while it
 * keeps ticking with no app wake and no minute alarm. The rule wins over the device language, not the other way round.
 *
 * The annotation is not decoration: RemoteViews inflates a widget layout through a filter that refuses any View class
 * without it (AOSP RemoteViews.java:362-363), so without this line the widget throws at draw time.
 */
@RemoteViews.RemoteView
class ArabicChronometer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : Chronometer(context, attrs, defStyleAttr) {
    override fun setText(text: CharSequence?, type: android.widget.TextView.BufferType?) {
        super.setText(text?.let { ArabicDigits.of(it.toString()) }, type)
    }
}
