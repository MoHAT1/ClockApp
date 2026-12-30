package com.clockapp.adhan

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.clockapp.data.ClockSettings
import java.time.LocalDate
import java.time.ZonedDateTime
import com.clockapp.domain.prayer.PrayerMilestone

class AdhanAlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

    fun scheduleNext(
        settings: ClockSettings,
        now: ZonedDateTime = ZonedDateTime.now(),
        excludeTrigger: Pair<LocalDate, PrayerMilestone>? = null
    ): NextAdhanTrigger? {
        if (!settings.backgroundAdhanEnabled) {
            cancel()
            return null
        }
        val next = AdhanAlarmPlanner.planNextTrigger(now, settings, excludeTrigger) ?: return null
        val triggerAtMillis = next.triggerAt.toInstant().toEpochMilli()
        val intent = Intent(context, AdhanAlarmReceiver::class.java).apply {
            action = ACTION_ADHAN_ALARM
            putExtra(EXTRA_MILESTONE_NAME, next.milestone.name)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        runCatching {
            if (canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to schedule Adhan alarm", err)
        }

        return next
    }

    fun cancel() {
        val intent = Intent(context, AdhanAlarmReceiver::class.java).apply {
            action = ACTION_ADHAN_ALARM
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    companion object {
        private const val TAG = "AdhanAlarmScheduler"
        private const val ALARM_REQUEST_CODE = 1001
        const val ACTION_ADHAN_ALARM = "com.clockapp.action.ADHAN_ALARM"
        const val EXTRA_MILESTONE_NAME = "extra_milestone_name"
    }
}
