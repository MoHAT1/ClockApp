package com.clockapp.domain.dua

import com.clockapp.domain.hijri.LiturgicalContext
import com.clockapp.domain.prayer.DailyPrayerSchedule
import com.clockapp.domain.prayer.PrayerMilestone
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Pure-Kotlin Twelver Shia Du'a scheduling engine:
 * - Daily & weekly Scheduled Du'as respecting post-Maghrib Liturgical Nights (ADR-0003)
 * - Deterministic overlap queuing with configurable 5-second pause
 * - Periodic Rotation Pool respecting the 15-minute Pre-Adhan Guard
 * - Configurable Quiet Hours (default 23:00 -> Fajr) with optional Ramadan Nights exception
 */
object DuaScheduler {

    /**
     * Computes all Scheduled Du'a slots for the given civil day, honoring authentic Shia evening
     * timing (Tuesday post-Maghrib -> Du'a al-Tawassul, Thursday post-Maghrib -> Du'a Kumayl,
     * Ramadan post-Maghrib -> Du'a al-Iftitah).
     */
    fun planDailyScheduledDuas(
        schedule: DailyPrayerSchedule,
        liturgicalContext: LiturgicalContext,
        config: DuaSchedulerConfig
    ): List<PlannedDuaSlot> {
        val fajr = schedule.timeOf(PrayerMilestone.FAJR)
        val sunrise = schedule.timeOf(PrayerMilestone.SUNRISE)
        val maghrib = schedule.timeOf(PrayerMilestone.MAGHRIB)
        val civilDayOfWeek = schedule.date.dayOfWeek
        val isRamadanEvening = liturgicalContext.upcomingNightIsRamadan

        val candidates = mutableListOf<PlannedDuaSlot>()

        // Morning slots (after Fajr / Sunrise)
        if (DuaId.DUA_SABAH in config.enabledScheduledDuas) {
            candidates += PlannedDuaSlot(
                duaId = DuaId.DUA_SABAH,
                scheduledAt = fajr.plusMinutes(15),
                source = DuaSlotSource.SCHEDULED,
                priorityOrder = 1
            )
        }
        if (DuaId.DUA_AHD in config.enabledScheduledDuas) {
            candidates += PlannedDuaSlot(
                duaId = DuaId.DUA_AHD,
                scheduledAt = fajr.plusMinutes(35),
                source = DuaSlotSource.SCHEDULED,
                priorityOrder = 2
            )
        }

        val weekdayDua = DuaId.dailyDuaFor(civilDayOfWeek)
        if (weekdayDua in config.enabledScheduledDuas) {
            candidates += PlannedDuaSlot(
                duaId = weekdayDua,
                scheduledAt = sunrise.plusMinutes(20),
                source = DuaSlotSource.SCHEDULED,
                priorityOrder = 3
            )
        }

        if (civilDayOfWeek == DayOfWeek.FRIDAY && DuaId.DUA_NUDBAH in config.enabledScheduledDuas) {
            candidates += PlannedDuaSlot(
                duaId = DuaId.DUA_NUDBAH,
                scheduledAt = sunrise.plusMinutes(45),
                source = DuaSlotSource.SCHEDULED,
                priorityOrder = 4
            )
        }

        if (civilDayOfWeek == DayOfWeek.FRIDAY && DuaId.DUA_SIMAT in config.enabledScheduledDuas) {
            candidates += PlannedDuaSlot(
                duaId = DuaId.DUA_SIMAT,
                scheduledAt = maghrib.minusMinutes(45),
                source = DuaSlotSource.SCHEDULED,
                priorityOrder = 5
            )
        }

        // Liturgical Night weekly highlights: Tuesday evening -> Laylat al-Arbi'a (Tawassul)
        if (civilDayOfWeek == DayOfWeek.TUESDAY && DuaId.DUA_TAWASSUL in config.enabledScheduledDuas) {
            candidates += PlannedDuaSlot(
                duaId = DuaId.DUA_TAWASSUL,
                scheduledAt = maghrib.plusMinutes(45),
                source = DuaSlotSource.SCHEDULED,
                priorityOrder = 6
            )
        }

        // Liturgical Night weekly highlights: Thursday evening -> Laylat al-Jumu'ah (Kumayl)
        if (civilDayOfWeek == DayOfWeek.THURSDAY && DuaId.DUA_KUMAYL in config.enabledScheduledDuas) {
            candidates += PlannedDuaSlot(
                duaId = DuaId.DUA_KUMAYL,
                scheduledAt = maghrib.plusMinutes(45),
                source = DuaSlotSource.SCHEDULED,
                priorityOrder = 7
            )
        }

        // Ramadan nights optional Du'a al-Iftitah
        if (isRamadanEvening && DuaId.DUA_IFTITAH in config.enabledScheduledDuas) {
            candidates += PlannedDuaSlot(
                duaId = DuaId.DUA_IFTITAH,
                scheduledAt = maghrib.plusMinutes(90),
                source = DuaSlotSource.SCHEDULED,
                priorityOrder = 8
            )
        }

        return candidates
            .filter { slot ->
                !isSuppressedByQuietHours(
                    time = slot.scheduledAt,
                    fajrTime = fajr,
                    config = config,
                    duaId = slot.duaId,
                    isRamadanNight = isRamadanEvening && !slot.scheduledAt.isBefore(maghrib)
                )
            }
            .sortedWith(compareBy<PlannedDuaSlot> { it.scheduledAt }.thenBy { it.priorityOrder })
    }

    /**
     * Builds a deterministic sequential queue from overlapping or simultaneously due slots,
     * applying [DuaSchedulerConfig.overlapGapSeconds] between consecutive Du'as.
     */
    fun buildOverlapQueue(
        dueSlots: List<PlannedDuaSlot>,
        config: DuaSchedulerConfig = DuaSchedulerConfig()
    ): DuaPlaybackQueueState {
        val ordered = dueSlots.sortedWith(
            compareBy<PlannedDuaSlot> { it.scheduledAt }.thenBy { it.priorityOrder }
        )
        var state = DuaPlaybackQueueState()
        for (slot in ordered) {
            state = state.enqueue(slot, overlapGapSeconds = config.overlapGapSeconds)
        }
        return state
    }

    /**
     * Checks whether automatic Du'a playback at [time] is suppressed by Quiet Hours
     * (default 23:00 until daily Fajr), honoring the optional Ramadan Nights exception for Du'a al-Iftitah.
     */
    fun isSuppressedByQuietHours(
        time: ZonedDateTime,
        fajrTime: ZonedDateTime,
        config: DuaSchedulerConfig,
        duaId: DuaId? = null,
        isRamadanNight: Boolean = false
    ): Boolean {
        if (!config.quietHoursEnabled) return false
        if (config.ramadanNightsException && isRamadanNight && duaId == DuaId.DUA_IFTITAH) {
            return false
        }
        return isWithinQuietWindow(
            localTime = time.toLocalTime(),
            quietStart = config.quietHoursStart,
            fajrLocalTime = fajrTime.toLocalTime()
        )
    }

    internal fun isWithinQuietWindow(
        localTime: LocalTime,
        quietStart: LocalTime,
        fajrLocalTime: LocalTime
    ): Boolean {
        return if (quietStart.isAfter(fajrLocalTime)) {
            // Typical overnight wrap: e.g. 23:00 -> 04:30
            !localTime.isBefore(quietStart) || localTime.isBefore(fajrLocalTime)
        } else if (quietStart.isBefore(fajrLocalTime)) {
            // Same-morning window: e.g. 00:30 -> 04:30
            !localTime.isBefore(quietStart) && localTime.isBefore(fajrLocalTime)
        } else {
            false
        }
    }

    /**
     * Returns true if an Adhan Trigger is within the 15-minute Pre-Adhan Guard window
     * (inclusive of exact 15 minutes, non-negative).
     */
    fun isBlockedByPreAdhanGuard(
        now: ZonedDateTime,
        schedule: DailyPrayerSchedule,
        tomorrowSchedule: DailyPrayerSchedule? = null,
        config: DuaSchedulerConfig = DuaSchedulerConfig()
    ): Boolean {
        val nextAdhan = schedule.nextAdhanAfter(now, tomorrowSchedule)?.second ?: return false
        val secondsUntil = Duration.between(now, nextAdhan).seconds
        return secondsUntil in 0..(config.preAdhanGuardMinutes * 60L)
    }

    /**
     * Selects the next Rotation Pool Du'a if rotation is enabled, interval elapsed,
     * outside Quiet Hours, and outside the 15-minute Pre-Adhan Guard.
     */
    fun selectNextRotationDua(
        now: ZonedDateTime,
        lastRotationPlayedAt: ZonedDateTime?,
        lastRotationIndex: Int,
        schedule: DailyPrayerSchedule,
        tomorrowSchedule: DailyPrayerSchedule? = null,
        config: DuaSchedulerConfig = DuaSchedulerConfig()
    ): Pair<PlannedDuaSlot, Int>? {
        if (!config.rotationEnabled || config.rotationPool.isEmpty()) return null
        val fajr = schedule.timeOf(PrayerMilestone.FAJR)
        if (isSuppressedByQuietHours(now, fajr, config)) return null
        if (isBlockedByPreAdhanGuard(now, schedule, tomorrowSchedule, config)) return null

        if (lastRotationPlayedAt != null) {
            val elapsedMinutes = Duration.between(lastRotationPlayedAt, now).toMinutes()
            if (elapsedMinutes < config.rotationIntervalHours.coerceAtLeast(1) * 60L) {
                return null
            }
        }

        val nextIndex = (lastRotationIndex + 1).mod(config.rotationPool.size)
        val duaId = config.rotationPool[nextIndex]
        val slot = PlannedDuaSlot(
            duaId = duaId,
            scheduledAt = now,
            source = DuaSlotSource.ROTATION_POOL,
            priorityOrder = 100
        )
        return slot to nextIndex
    }

    fun postAdhanDuaIfEnabled(
        now: ZonedDateTime,
        fajrTime: ZonedDateTime,
        config: DuaSchedulerConfig
    ): PlannedDuaSlot? {
        if (!config.postAdhanDuaEnabled) return null
        if (isSuppressedByQuietHours(now, fajrTime, config, DuaId.DUA_FARAJ)) return null
        return PlannedDuaSlot(
            duaId = DuaId.DUA_FARAJ,
            scheduledAt = now,
            source = DuaSlotSource.POST_ADHAN,
            priorityOrder = 0
        )
    }
}
