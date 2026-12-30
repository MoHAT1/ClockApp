package com.clockapp.adhan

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
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.clockapp.ClockApp
import com.clockapp.MainActivity
import com.clockapp.R
import com.clockapp.audio.AdhanEndReason
import com.clockapp.domain.prayer.PrayerMilestone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

/**
 * Foreground Media Playback Service for background and foreground Adhan playback:
 * - Delegates Adhan playback, AudioFocus, fade-in, Silent Fallback, and dismiss-on-Pause/Stop
 *   MediaSession lifecycle to ClockAudioEngine.playAdhan().
 * - Optionally displays the orientation-aware FloatingAdhanOverlay if opted-in and permitted.
 * - Reschedules the next exact Adhan alarm excluding the current milestone.
 */
class AdhanPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var floatingOverlay: FloatingAdhanOverlay? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        floatingOverlay = FloatingAdhanOverlay(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = (application as ClockApp).container
        if (intent?.action == ACTION_STOP_ADHAN) {
            container.audioEngine.dismissAdhan()
            cleanupAndStop()
            return START_NOT_STICKY
        }

        val milestoneName = intent?.getStringExtra(EXTRA_MILESTONE_NAME)
        val milestone = milestoneName?.let {
            runCatching { PrayerMilestone.valueOf(it) }.getOrNull()
        } ?: PrayerMilestone.MAGHRIB
        val isTest = intent?.getBooleanExtra(EXTRA_IS_TEST, false) ?: false

        val notification = buildNotification(milestone)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        serviceScope.launch {
            val settings = container.settingsRepository.currentSettings()
            val zonedNow = ZonedDateTime.now(settings.activeZoneId)

            if (!isTest) {
                container.adhanTriggerGuard.markHandled(zonedNow.toLocalDate(), milestone)
                container.adhanAlarmScheduler.scheduleNext(
                    settings = settings,
                    now = zonedNow,
                    excludeTrigger = zonedNow.toLocalDate() to milestone
                )
            }

            if (!container.isForegroundActivityVisible && settings.floatingAdhanBannerEnabled) {
                floatingOverlay?.showIfPermitted(
                    milestone = milestone,
                    orientation = settings.displayOrientation,
                    colors = OverlayBannerColors.forPalette(settings.paletteId)
                )
            }

            val finished = container.audioEngine.playAdhan(milestone = milestone, isTest = isTest)
            if (finished.reason != AdhanEndReason.SUPERSEDED) {
                cleanupAndStop()
            }
        }

        return START_NOT_STICKY
    }

    private fun cleanupAndStop() {
        floatingOverlay?.dismiss()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        floatingOverlay?.dismiss()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "الأذان",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "تشغيل الأذان في الخلفية عند دخول وقت الصلاة"
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(milestone: PrayerMilestone): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AdhanPlaybackService::class.java).apply { action = ACTION_STOP_ADHAN },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("حان الآن موعد أذان ${milestone.labelAr}")
            .setContentText("ساعة الصلاة")
            .setContentIntent(openAppIntent)
            .addAction(0, "إيقاف", stopIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "clockapp_adhan_playback"
        private const val NOTIFICATION_ID = 2001
        const val ACTION_PLAY_ADHAN = "com.clockapp.action.PLAY_ADHAN"
        const val ACTION_STOP_ADHAN = "com.clockapp.action.STOP_ADHAN"
        const val EXTRA_MILESTONE_NAME = "extra_milestone_name"
        const val EXTRA_IS_TEST = "extra_is_test"

        fun start(context: Context, milestone: PrayerMilestone, isTest: Boolean = false) {
            val intent = Intent(context, AdhanPlaybackService::class.java).apply {
                action = ACTION_PLAY_ADHAN
                putExtra(EXTRA_MILESTONE_NAME, milestone.name)
                putExtra(EXTRA_IS_TEST, isTest)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AdhanPlaybackService::class.java).apply {
                action = ACTION_STOP_ADHAN
            }
            context.startService(intent)
        }
    }
}
