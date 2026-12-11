package io.github.frado0.rinaproxy.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import io.github.frado0.rinaproxy.R
import io.github.frado0.rinaproxy.ui.MainActivity
import io.github.frado0.rinaproxy.util.formatDuration
import io.github.frado0.rinaproxy.util.formatSpeed

/** Persistent notification: shows the current profile, tunnel status, live ping latency, current speed and connection duration, with a one-tap disconnect. */
object VpnNotifications {

    const val CHANNEL_ID = "vpn_status"
    const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService<NotificationManager>() ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
            setShowBadge(false)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun build(context: Context, state: VpnState): Notification {
        val profileName = state.profileName.orEmpty().ifBlank { "Proxy" }
        val pingStr = if (state.pingMs > 0) "${state.pingMs} ms" else "Measuring…"
        val title = if (state.status == VpnStatus.CONNECTED) {
            "$profileName · Ping: $pingStr"
        } else {
            context.getString(R.string.notif_connecting_title)
        }

        val elapsed = if (state.connectedSince > 0) SystemClock.elapsedRealtime() - state.connectedSince else 0L
        val timeConnected = formatDuration(elapsed)
        val uploadSpeed = formatSpeed(state.uploadBytesPerSecond)
        val downloadSpeed = formatSpeed(state.downloadBytesPerSecond)

        val contentText = "Profile: $profileName  |  ↑ $uploadSpeed  ↓ $downloadSpeed  |  ⏱ $timeConnected"
        val expandedText = "Profile: $profileName\nPing: $pingStr\nSpeed: ↑ $uploadSpeed  ↓ $downloadSpeed\nConnected: $timeConnected"

        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val stopIntent = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, VpnControlReceiver::class.java)
                .setAction(VpnControlReceiver.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(contentText)
            .setSubText(context.getString(R.string.app_name))
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                R.drawable.ic_notification,
                context.getString(R.string.notif_action_stop),
                stopIntent,
            )
            .build()
    }
}
