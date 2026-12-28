package pe.lee.feature.audiobook

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

internal class AudiobookNotifications(private val context: Context) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private var shownPercent = -1

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = context.getString(R.string.audiobook_channel)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_LOW))
        }
    }

    fun update(title: String, fraction: Float, projectId: String) {
        val percent = (fraction * FULL).toInt()
        if (percent == shownPercent) return
        shownPercent = percent
        manager.notify(PROGRESS, progress(title, percent, projectId))
    }

    fun progress(title: String, percent: Int, projectId: String): Notification {
        val stop = PendingIntent.getService(context, 1, AudiobookService.stopIntent(context), PendingIntent.FLAG_IMMUTABLE)
        return builder(context.getString(R.string.audiobook_creating, percent), title, projectId)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setProgress(FULL, percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, context.getString(R.string.audiobook_pause), stop)
            .build()
    }

    fun showReady(title: String, projectId: String) = manager.notify(
        READY,
        builder(context.getString(R.string.audiobook_ready), title, projectId)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setAutoCancel(true)
            .build(),
    )

    private fun builder(heading: String, text: String, projectId: String): NotificationCompat.Builder {
        val intent = Intent(context, AudiobookActivity::class.java)
            .putExtra(AudiobookActivity.EXTRA_PROJECT, projectId)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(context, CHANNEL).setContentTitle(heading).setContentText(text).setContentIntent(open)
    }

    companion object {
        const val PROGRESS = 4207
        private const val READY = 4208
        private const val CHANNEL = "audiobook"
        private const val FULL = 100
    }
}
