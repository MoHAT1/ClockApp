package com.clockapp.adhan

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.clockapp.ClockApp
import com.clockapp.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reschedules exact Adhan alarms after TV boot, time change, timezone change, or exact-alarm grant.
 * Optional Auto-Launch on Boot respects Android 10+ background activity launch restrictions by
 * checking SYSTEM_ALERT_WINDOW exemption before calling startActivity().
 */
class SystemRescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val handledActions = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            ACTION_EXACT_ALARM_PERMISSION_CHANGED
        )
        if (action !in handledActions) return

        val pendingResult = goAsync()
        val app = context.applicationContext as ClockApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = app.container.settingsRepository.currentSettings()
                app.container.adhanAlarmScheduler.scheduleNext(settings)

                if (action == Intent.ACTION_BOOT_COMPLETED && settings.autoLaunchOnBoot) {
                    val canLaunchFromBackground = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                        Settings.canDrawOverlays(context.applicationContext)
                    if (canLaunchFromBackground) {
                        runCatching {
                            val launch = Intent(context.applicationContext, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                            context.applicationContext.startActivity(launch)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val ACTION_EXACT_ALARM_PERMISSION_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
    }
}
