package com.clockapp.adhan

import com.clockapp.data.ClockSettings
import com.clockapp.domain.prayer.PrayerMilestone
import java.time.LocalDate
import java.time.ZonedDateTime

data class NextAdhanTrigger(
    val milestone: PrayerMilestone,
    val triggerAt: ZonedDateTime,
    val isFajr: Boolean = milestone == PrayerMilestone.FAJR
)

object AdhanAlarmPlanner {

    fun planNextTrigger(
        now: ZonedDateTime,
        settings: ClockSettings,
        excludeTrigger: Pair<LocalDate, PrayerMilestone>? = null
    ): NextAdhanTrigger? {
        val zone = settings.activeZoneId
        val zonedNow = now.withZoneSameInstant(zone)
        val today = zonedNow.toLocalDate()

        val todaySchedule = settings.calculateScheduleFor(today)
        val tomorrowSchedule = settings.calculateScheduleFor(today.plusDays(1))

        val candidates = (todaySchedule.orderedAdhanTriggers() + tomorrowSchedule.orderedAdhanTriggers())
            .filter { (milestone, triggerAt) ->
                val isExcluded = excludeTrigger != null &&
                    excludeTrigger.first == triggerAt.toLocalDate() &&
                    excludeTrigger.second == milestone
                !isExcluded && triggerAt.isAfter(zonedNow)
            }
            .sortedBy { it.second }

        val next = candidates.firstOrNull() ?: return null
        return NextAdhanTrigger(
            milestone = next.first,
            triggerAt = next.second,
            isFajr = next.first == PrayerMilestone.FAJR
        )
    }
}
