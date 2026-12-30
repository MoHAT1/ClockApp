package com.clockapp.ui.dashboard

import com.clockapp.domain.format.NumeralFormatter
import com.clockapp.domain.model.NumeralScript
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

object NightDimmingPolicy {
    /**
     * Evaluates whether visual Night Dimming is active for [nowTime].
     * Supports overnight wrap (e.g. startHour=23, endHour=5) and same-day windows.
     */
    fun isDimmingActive(
        nowTime: LocalTime,
        enabled: Boolean,
        startHour: Int,
        endHour: Int
    ): Boolean {
        if (!enabled) return false
        val start = startHour.coerceIn(0, 23)
        val end = endHour.coerceIn(0, 23)
        val hour = nowTime.hour
        return when {
            start == end -> false
            start > end -> hour >= start || hour < end
            else -> hour in start until end
        }
    }
}

object TimeDisplayFormatter {
    fun formatCountdown(duration: Duration, script: NumeralScript): String =
        NumeralFormatter.formatCountdown(duration, script)

    fun formatMilestoneTime(
        time: ZonedDateTime,
        use24Hour: Boolean,
        script: NumeralScript
    ): String = NumeralFormatter.formatMilestoneTime(time, use24Hour, script)
}
