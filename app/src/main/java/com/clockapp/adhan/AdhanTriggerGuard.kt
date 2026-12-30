package com.clockapp.adhan

import com.clockapp.domain.prayer.PrayerMilestone
import java.time.LocalDate

/**
 * Shared in-process guard preventing duplicate or post-dismissal re-triggers
 * of the same (date, PrayerMilestone) Adhan between AlarmManager and foreground polling.
 */
class AdhanTriggerGuard {
    private val lock = Any()
    private var trackedDate: LocalDate? = null
    private val triggered = mutableSetOf<PrayerMilestone>()

    fun tryAcquire(date: LocalDate, milestone: PrayerMilestone): Boolean = synchronized(lock) {
        if (trackedDate != date) {
            trackedDate = date
            triggered.clear()
        }
        triggered.add(milestone)
    }

    fun markHandled(date: LocalDate, milestone: PrayerMilestone) = synchronized(lock) {
        if (trackedDate != date) {
            trackedDate = date
            triggered.clear()
        }
        triggered.add(milestone)
    }

    fun isHandled(date: LocalDate, milestone: PrayerMilestone): Boolean = synchronized(lock) {
        trackedDate == date && milestone in triggered
    }
}
