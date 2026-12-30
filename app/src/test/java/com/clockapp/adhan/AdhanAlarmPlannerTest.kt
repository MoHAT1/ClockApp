package com.clockapp.adhan

import android.view.Gravity
import com.clockapp.data.ClockSettings
import com.clockapp.domain.prayer.AdhanTriggerMode
import com.clockapp.domain.prayer.PrayerMilestone
import com.clockapp.domain.prayer.PrayerOffsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class AdhanAlarmPlannerTest {

    private val baghdad = ZoneId.of("Asia/Baghdad")

    @Test
    fun plansNextTriggerAcrossThreeShiaModeAndRollsOverToTomorrowFajr() {
        val settings = ClockSettings(
            selectedCityId = "iq_najaf",
            adhanTriggerMode = AdhanTriggerMode.THREE_SHIA
        )
        val date = LocalDate.of(2026, 12, 20)
        val morning = ZonedDateTime.of(date, LocalTime.of(9, 0), baghdad)
        val nextMorning = AdhanAlarmPlanner.planNextTrigger(morning, settings)
        assertNotNull(nextMorning)
        assertEquals(PrayerMilestone.DHUHR, nextMorning!!.milestone)
        assertFalse(nextMorning.isFajr)

        val afternoon = ZonedDateTime.of(date, LocalTime.of(14, 0), baghdad)
        val nextAfternoon = AdhanAlarmPlanner.planNextTrigger(afternoon, settings)
        assertEquals(PrayerMilestone.MAGHRIB, nextAfternoon!!.milestone)

        val night = ZonedDateTime.of(date, LocalTime.of(21, 0), baghdad)
        val nextNight = AdhanAlarmPlanner.planNextTrigger(night, settings)
        assertEquals(PrayerMilestone.FAJR, nextNight!!.milestone)
        assertTrue(nextNight.isFajr)
        assertEquals(date.plusDays(1), nextNight.triggerAt.toLocalDate())
    }

    @Test
    fun excludeTriggerPreventsEarlyAlarmReschedulingSameMilestone() {
        val settings = ClockSettings(selectedCityId = "iq_najaf")
        val date = LocalDate.of(2026, 12, 20)
        val dhuhr = settings.calculateScheduleFor(date).timeOf(PrayerMilestone.DHUHR)

        // Simulate alarm firing 2 seconds early before exact Dhuhr timestamp
        val slightlyEarly = dhuhr.minusSeconds(2)
        val next = AdhanAlarmPlanner.planNextTrigger(
            now = slightlyEarly,
            settings = settings,
            excludeTrigger = date to PrayerMilestone.DHUHR
        )
        assertNotNull(next)
        assertEquals(PrayerMilestone.MAGHRIB, next!!.milestone)
    }

    @Test
    fun fiveAllModeIncludesAsrAndIshaAndAppliesPrayerOffsets() {
        val offsets = PrayerOffsets().withOffset(PrayerMilestone.ASR, 4)
        val settings = ClockSettings(
            selectedCityId = "iq_najaf",
            adhanTriggerMode = AdhanTriggerMode.FIVE_ALL,
            prayerOffsets = offsets
        )
        val date = LocalDate.of(2026, 12, 20)
        val expectedSchedule = settings.calculateScheduleFor(date)

        val afterDhuhr = expectedSchedule.timeOf(PrayerMilestone.DHUHR).plusMinutes(5)
        val nextAfterDhuhr = AdhanAlarmPlanner.planNextTrigger(afterDhuhr, settings)
        assertEquals(PrayerMilestone.ASR, nextAfterDhuhr!!.milestone)
        assertEquals(expectedSchedule.timeOf(PrayerMilestone.ASR), nextAfterDhuhr.triggerAt)

        val afterMaghrib = expectedSchedule.timeOf(PrayerMilestone.MAGHRIB).plusMinutes(5)
        val nextAfterMaghrib = AdhanAlarmPlanner.planNextTrigger(afterMaghrib, settings)
        assertEquals(PrayerMilestone.ISHA, nextAfterMaghrib!!.milestone)
    }

    @Test
    fun triggerGuardPreventsPostDismissalRetriggerAndResetsOnNewDay() {
        val guard = AdhanTriggerGuard()
        val day1 = LocalDate.of(2026, 12, 20)
        val day2 = day1.plusDays(1)

        assertTrue(guard.tryAcquire(day1, PrayerMilestone.MAGHRIB))
        assertFalse(guard.tryAcquire(day1, PrayerMilestone.MAGHRIB))
        assertTrue(guard.isHandled(day1, PrayerMilestone.MAGHRIB))
        assertTrue(guard.tryAcquire(day2, PrayerMilestone.MAGHRIB))
    }

    @Test
    fun floatingOverlayUsesPhysicalRightLeftGravityNotRtlEndStart() {
        @Suppress("RtlHardcoded")
        assertEquals(Gravity.RIGHT or Gravity.CENTER_VERTICAL, FloatingAdhanOverlay.physicalBannerGravity(90f))
        @Suppress("RtlHardcoded")
        assertEquals(Gravity.LEFT or Gravity.CENTER_VERTICAL, FloatingAdhanOverlay.physicalBannerGravity(270f))
        assertEquals(Gravity.TOP or Gravity.CENTER_HORIZONTAL, FloatingAdhanOverlay.physicalBannerGravity(0f))
    }
}
