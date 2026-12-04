package eg.rafeeq.app.notif

import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import eg.rafeeq.app.R

/** Fires a scheduled prayer notification. The body is the legacy one (writeWorshipNotifications). */
class NotifReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 0)
        val title = intent.getStringExtra("title") ?: return
        val channel = intent.getStringExtra("channel") ?: return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, channel) else @Suppress("DEPRECATION") Notification.Builder(ctx)
            val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
            if (open != null) b.setContentIntent(android.app.PendingIntent.getActivity(ctx, 0, open, android.app.PendingIntent.FLAG_IMMUTABLE))
            nm.notify(id, b.setSmallIcon(R.drawable.ic_stat_rafeeq).setContentTitle(title)
                .setContentText("حافظ على صلاتك في وقتها — رفيق معاك في كل خطوة.").setAutoCancel(true).build())
        } catch (e: Exception) { }
    }
}
