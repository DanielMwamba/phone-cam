package com.phonecam.app.stream

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.phonecam.app.MainActivity
import com.phonecam.app.R

/** The foreground-service notification: the only control left while the screen is locked. */
object StreamNotification {
    const val ID = 1
    private const val CHANNEL_ID = "streaming"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_streaming),
            NotificationManager.IMPORTANCE_LOW, // silent, no heads-up
        ).apply { setShowBadge(false) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun build(context: Context, state: StreamState): Notification {
        val title = when (state.phase) {
            StreamPhase.LIVE -> context.getString(
                if (state.viewer?.isObs == false) R.string.status_live_raw else R.string.status_live,
            )
            StreamPhase.STARTING -> context.getString(R.string.status_starting)
            else -> context.getString(R.string.status_waiting)
        }
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            context,
            1,
            Intent(context, StreamingService::class.java).setAction(StreamingService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_stream)
            .setContentTitle(context.getString(R.string.notification_title, title))
            .setContentText(detail(context, state))
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.action_stop), stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** "1080p · 30 fps · 192.168.1.24:5050", or "· USB" when the PC came through the cable. */
    private fun detail(context: Context, state: StreamState): String = buildString {
        state.format?.let { append(context.getString(R.string.format_short, it.height, it.fps)) }
        if (state.viewer?.link == Link.USB) {
            append(" · ").append(context.getString(R.string.link_usb))
        } else {
            state.localAddress?.let { append(" · ").append(it).append(':').append(state.port) }
        }
    }
}
