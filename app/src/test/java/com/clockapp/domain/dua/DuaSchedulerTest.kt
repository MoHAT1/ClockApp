package com.clockapp.domain.dua

import com.clockapp.domain.city.CityCatalog
import com.clockapp.domain.hijri.CrescentCalendar
import com.clockapp.domain.hijri.HijriCalendarEngine
import com.clockapp.domain.prayer.JafariPrayerCalculator
import com.clockapp.domain.prayer.PrayerMilestone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

class DuaSchedulerTest {

    private val najaf = CityCatalog.findById("iq_najaf")!!

    @Test
    fun weeklyEveningDuasScheduleOnAuthenticShiaNights() {
        // Thursday -> Du'a Kumayl post-Maghrib
        val thursday = LocalDate.of(2026, 12, 24)
        assertEquals(DayOfWeek.THURSDAY, thursday.dayOfWeek)
        val thursdaySchedule = JafariPrayerCalculator.calculate(thursday, najaf.coordinates, najaf.zoneId)
        val thursdayCtx = HijriCalendarEngine.resolveContext(
            now = ZonedDateTime.of(thursday, LocalTime.of(12, 0), najaf.zoneId),
            todayMaghrib = thursdaySchedule.timeOf(PrayerMilestone.MAGHRIB)
        )
        val thursdayDuas = DuaScheduler.planDailyScheduledDuas(thursdaySchedule, thursdayCtx, DuaSchedulerConfig())
        assertTrue(thursdayDuas.any { it.duaId == DuaId.DUA_KUMAYL && it.scheduledAt.isAfter(thursdaySchedule.timeOf(PrayerMilestone.MAGHRIB)) })
        assertFalse(thursdayDuas.any { it.duaId == DuaId.DUA_TAWASSUL })

        // Tuesday -> Du'a al-Tawassul post-Maghrib
        val tuesday = LocalDate.of(2026, 12, 22)
        assertEquals(DayOfWeek.TUESDAY, tuesday.dayOfWeek)
        val tuesdaySchedule = JafariPrayerCalculator.calculate(tuesday, najaf.coordinates, najaf.zoneId)
        val tuesdayCtx = HijriCalendarEngine.resolveContext(
            now = ZonedDateTime.of(tuesday, LocalTime.of(12, 0), najaf.zoneId),
            todayMaghrib = tuesdaySchedule.timeOf(PrayerMilestone.MAGHRIB)
        )
        val tuesdayDuas = DuaScheduler.planDailyScheduledDuas(tuesdaySchedule, tuesdayCtx, DuaSchedulerConfig())
        assertTrue(tuesdayDuas.any { it.duaId == DuaId.DUA_TAWASSUL && it.scheduledAt.isAfter(tuesdaySchedule.timeOf(PrayerMilestone.MAGHRIB)) })
    }

    @Test
    fun fridayMorningOverlappingScheduledDuasQueueDeterministicallyWithFiveSecondGap() {
        val friday = LocalDate.of(2026, 12, 25)
        assertEquals(DayOfWeek.FRIDAY, friday.dayOfWeek)
        val fridaySchedule = JafariPrayerCalculator.calculate(friday, najaf.coordinates, najaf.zoneId)
        val fridayCtx = HijriCalendarEngine.resolveContext(
            now = ZonedDateTime.of(friday, LocalTime.of(6, 0), najaf.zoneId),
            todayMaghrib = fridaySchedule.timeOf(PrayerMilestone.MAGHRIB)
        )
        val planned = DuaScheduler.planDailyScheduledDuas(fridaySchedule, fridayCtx, DuaSchedulerConfig())
        val morningSlots = planned.filter {
            it.duaId in setOf(DuaId.DUA_SABAH, DuaId.DUA_AHD, DuaId.DUA_DAY_FRIDAY, DuaId.DUA_NUDBAH)
        }
        assertEquals(4, morningSlots.size)

        var queue = DuaScheduler.buildOverlapQueue(morningSlots, DuaSchedulerConfig(overlapGapSeconds = 5L))
        assertEquals(DuaId.DUA_SABAH, queue.active?.duaId)
        assertEquals(0L, queue.pendingGapSeconds)

        queue = queue.onActiveCompleted()
        assertEquals(DuaId.DUA_AHD, queue.active?.duaId)
        assertEquals(5L, queue.pendingGapSeconds)

        queue = queue.onActiveCompleted()
        assertEquals(DuaId.DUA_DAY_FRIDAY, queue.active?.duaId)
        assertEquals(5L, queue.pendingGapSeconds)

        queue = queue.onActiveCompleted()
        assertEquals(DuaId.DUA_NUDBAH, queue.active?.duaId)
        assertEquals(5L, queue.pendingGapSeconds)

        // Friday afternoon also includes Du'a al-Simat before Maghrib
        assertTrue(planned.any { it.duaId == DuaId.DUA_SIMAT && it.scheduledAt.isBefore(fridaySchedule.timeOf(PrayerMilestone.MAGHRIB)) })
    }

    @Test
    fun adhanPreemptionCancelsActiveAndQueuedDuasWithoutResuming() {
        val friday = LocalDate.of(2026, 12, 25)
        val schedule = JafariPrayerCalculator.calculate(friday, najaf.coordinates, najaf.zoneId)
        val ctx = HijriCalendarEngine.resolveContext(
            now = ZonedDateTime.of(friday, LocalTime.of(6, 0), najaf.zoneId),
            todayMaghrib = schedule.timeOf(PrayerMilestone.MAGHRIB)
        )
        val queue = DuaScheduler.buildOverlapQueue(
            DuaScheduler.planDailyScheduledDuas(schedule, ctx, DuaSchedulerConfig())
        )
        assertNotNull(queue.active)
        assertTrue(queue.pending.isNotEmpty())

        val afterAdhan = queue.onAdhanTriggered()
        assertNull(afterAdhan.active)
        assertTrue(afterAdhan.pending.isEmpty())
    }

    @Test
    fun preAdhanGuardBlocksRotationPoolWithinFifteenMinutes() {
        val date = LocalDate.of(2026, 12, 20)
        val schedule = JafariPrayerCalculator.calculate(date, najaf.coordinates, najaf.zoneId)
        val maghrib = schedule.timeOf(PrayerMilestone.MAGHRIB)
        val config = DuaSchedulerConfig(preAdhanGuardMinutes = 15L)

        // 15 minutes before Maghrib -> blocked
        assertTrue(DuaScheduler.isBlockedByPreAdhanGuard(maghrib.minusMinutes(15), schedule, config = config))
        assertNull(DuaScheduler.selectNextRotationDua(maghrib.minusMinutes(10), null, -1, schedule, config = config))

        // 16 minutes before Maghrib -> allowed
        assertFalse(DuaScheduler.isBlockedByPreAdhanGuard(maghrib.minusMinutes(16), schedule, config = config))
        val selected = DuaScheduler.selectNextRotationDua(maghrib.minusMinutes(16), null, -1, schedule, config = config)
        assertNotNull(selected)
        assertEquals(DuaId.ZIYARAT_ASHURA, selected?.first?.duaId)
        assertEquals(0, selected?.second)
    }

    @Test
    fun quietHoursSuppressAutomaticDuasWithRamadanIftitahException() {
        val ramadan10Date = CrescentCalendar.firstDayOf(1447, 9).plusDays(9)
        val schedule = JafariPrayerCalculator.calculate(ramadan10Date, najaf.coordinates, najaf.zoneId)
        val fajr = schedule.timeOf(PrayerMilestone.FAJR)
        val lateNight = ZonedDateTime.of(ramadan10Date, LocalTime.of(23, 30), najaf.zoneId)
        val preFajr = fajr.minusMinutes(30)
        val daytime = ZonedDateTime.of(ramadan10Date, LocalTime.of(10, 0), najaf.zoneId)

        val defaultConfig = DuaSchedulerConfig(quietHoursEnabled = true, ramadanNightsException = false)
        assertTrue(DuaScheduler.isSuppressedByQuietHours(lateNight, fajr, defaultConfig, DuaId.DUA_IFTITAH, isRamadanNight = true))
        assertTrue(DuaScheduler.isSuppressedByQuietHours(preFajr, fajr, defaultConfig))
        assertFalse(DuaScheduler.isSuppressedByQuietHours(daytime, fajr, defaultConfig))

        val ramadanConfig = defaultConfig.copy(
            enabledScheduledDuas = defaultConfig.enabledScheduledDuas + DuaId.DUA_IFTITAH,
            ramadanNightsException = true
        )
        assertFalse(DuaScheduler.isSuppressedByQuietHours(lateNight, fajr, ramadanConfig, DuaId.DUA_IFTITAH, isRamadanNight = true))
        // Rotation Pool still stays suppressed during Quiet Hours even with Ramadan Nights exception
        assertTrue(DuaScheduler.isSuppressedByQuietHours(lateNight, fajr, ramadanConfig, DuaId.HADITH_AL_KISA, isRamadanNight = true))

        // Post-Adhan Du'a respects Quiet Hours (suppressed at 23:30, allowed daytime)
        val postAdhanConfig = defaultConfig.copy(postAdhanDuaEnabled = true)
        assertNull(DuaScheduler.postAdhanDuaIfEnabled(lateNight, fajr, postAdhanConfig))
        assertNotNull(DuaScheduler.postAdhanDuaIfEnabled(daytime, fajr, postAdhanConfig))

        // Optional Du'a al-Iftitah is disabled by default
        assertFalse(DuaId.DUA_IFTITAH in DuaId.defaultScheduledEnabled)

        // On the final day of Ramadan (evening enters 1 Shawwal / Eid), Du'a al-Iftitah is NOT scheduled
        val finalRamadanDate = CrescentCalendar.firstDayOf(1447, 10).minusDays(1)
        val finalSchedule = JafariPrayerCalculator.calculate(finalRamadanDate, najaf.coordinates, najaf.zoneId)
        val finalCtx = HijriCalendarEngine.resolveContext(
            now = ZonedDateTime.of(finalRamadanDate, LocalTime.of(12, 0), najaf.zoneId),
            todayMaghrib = finalSchedule.timeOf(PrayerMilestone.MAGHRIB)
        )
        val eidEveDuas = DuaScheduler.planDailyScheduledDuas(finalSchedule, finalCtx, ramadanConfig)
        assertFalse(eidEveDuas.any { it.duaId == DuaId.DUA_IFTITAH })
    }
}
