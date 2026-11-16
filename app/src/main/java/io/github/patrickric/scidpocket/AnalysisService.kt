package io.github.patrickric.scidpocket

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Keeps the app alive while a whole game is analysed (PLAN.md, open point 3): a foreground service
 * with a notification (progress, "Cancel") and a partial wake lock, so that the analysis goes on
 * when the screen is off or another app is in front. The work itself stays in [EngineFeatures];
 * this service only holds the process and the CPU awake. DroidFish has no such service; the
 * Lichess app analyses on the server.
 */
class AnalysisService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> { onCancel?.invoke(); stopSelf(); return START_NOT_STICKY }
            ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
        }
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification(this, progress),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
            )
        } catch (e: Exception) {
            // Android 12+ refuses a foreground service started from the background; the analysis
            // still runs while the app lives.
            Log.w("AnalysisService", "startForeground", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (wakeLock == null) {
            wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ScidPocket:analysis").apply {
                    setReferenceCounted(false)
                    acquire(6 * 60 * 60 * 1000L)        // at most 6 hours
                }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        running = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "analysis"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_CANCEL = "cancel"
        private const val ACTION_STOP = "stop"

        /** Called (on the main thread) when "Cancel" in the notification is tapped. */
        var onCancel: (() -> Unit)? = null
        private var progress = 0
        private var running = false

        fun start(context: Context, onCancel: () -> Unit) {
            this.onCancel = onCancel
            progress = 0
            running = true
            try {
                ContextCompat.startForegroundService(context, Intent(context, AnalysisService::class.java))
            } catch (e: Exception) {
                Log.w("AnalysisService", "start", e)
                running = false
            }
        }

        /** Shows [percent] in the notification (only when it changed). */
        fun progress(context: Context, percent: Int) {
            if (!running || percent == progress) return
            progress = percent
            val nm = context.getSystemService(NotificationManager::class.java)
            try { nm.notify(NOTIFICATION_ID, notification(context, percent)) } catch (_: SecurityException) {}
        }

        fun stop(context: Context) {
            onCancel = null
            if (!running) return
            running = false
            context.startService(Intent(context, AnalysisService::class.java).setAction(ACTION_STOP))
        }

        private fun notification(context: Context, percent: Int): Notification {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, context.getString(R.string.analysis_channel), NotificationManager.IMPORTANCE_LOW),
                )
            }
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val cancel = PendingIntent.getService(
                context, 1, Intent(context, AnalysisService::class.java).setAction(ACTION_CANCEL),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_analysis)
                .setContentTitle(context.getString(R.string.annotate_title))
                .setContentText(context.getString(R.string.annotate_running, percent))
                .setProgress(100, percent, false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setContentIntent(open)
                .addAction(0, context.getString(R.string.cancel), cancel)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        }
    }
}
