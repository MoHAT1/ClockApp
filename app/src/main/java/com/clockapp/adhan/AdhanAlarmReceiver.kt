package com.clockapp.adhan

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.clockapp.ClockApp
import com.clockapp.domain.prayer.PrayerMilestone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AdhanAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AdhanAlarmScheduler.ACTION_ADHAN_ALARM) return
        val milestoneName = intent.getStringExtra(AdhanAlarmScheduler.EXTRA_MILESTONE_NAME)
        val milestone = milestoneName?.let {
            runCatching { PrayerMilestone.valueOf(it) }.getOrNull()
        } ?: return

        val pendingResult = goAsync()
        val app = context.applicationContext as ClockApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = app.container.settingsRepository.currentSettings()
                if (settings.backgroundAdhanEnabled || app.container.isForegroundActivityVisible) {
                    AdhanPlaybackService.start(context.applicationContext, milestone, isTest = false)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
