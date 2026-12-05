package eg.rafeeq.app.core

import android.content.Context
import android.os.PowerManager

/**
 * Whether the system may hold back this app's alarms. Legacy reads batteryUnrestricted from the native bridge and
 * shows the battery row only when the answer is known; Play policy forbids asking for the exemption with the system
 * dialog, so the row is a pointer into the app's settings page and nothing more.
 */
interface BatteryExemption { fun exempt(): Boolean? }

object NoBatteryExemption : BatteryExemption { override fun exempt(): Boolean? = null }

class AndroidBatteryExemption(private val ctx: Context) : BatteryExemption {
    override fun exempt(): Boolean? = runCatching {
        (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    }.getOrNull()
}
