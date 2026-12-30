package com.clockapp.ui.dashboard

import com.clockapp.ui.format.NumeralScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class NightDimmingAndCountdownTest {

    @Test
    fun overnightNightDimmingActivatesAcrossMidnightAndTurnsOffAtEndHour() {
        assertTrue(NightDimmingPolicy.isDimmingActive(LocalTime.of(23, 0), enabled = true, startHour = 23, endHour = 5))
        assertTrue(NightDimmingPolicy.isDimmingActive(LocalTime.of(2, 30), enabled = true, startHour = 23, endHour = 5))
        assertFalse(NightDimmingPolicy.isDimmingActive(LocalTime.of(5, 0), enabled = true, startHour = 23, endHour = 5))
        assertFalse(NightDimmingPolicy.isDimmingActive(LocalTime.of(14, 0), enabled = true, startHour = 23, endHour = 5))
        assertFalse(NightDimmingPolicy.isDimmingActive(LocalTime.of(23, 30), enabled = false, startHour = 23, endHour = 5))
    }

    @Test
    fun countdownAndMilestoneFormattersRespectNumeralScriptAnd12h24h() {
        val duration = Duration.ofHours(1).plusMinutes(24).plusSeconds(9)
        assertEquals("٠١:٢٤:٠٩", TimeDisplayFormatter.formatCountdown(duration, NumeralScript.EASTERN_ARABIC))
        assertEquals("01:24:09", TimeDisplayFormatter.formatCountdown(duration, NumeralScript.WESTERN))
        assertEquals("00:00:00", TimeDisplayFormatter.formatCountdown(Duration.ofSeconds(-10), NumeralScript.WESTERN))

        val evening = ZonedDateTime.of(LocalDate.of(2026, 12, 20), LocalTime.of(17, 15), ZoneId.of("Asia/Baghdad"))
        assertEquals("٠٥:١٥ م", TimeDisplayFormatter.formatMilestoneTime(evening, use24Hour = false, NumeralScript.EASTERN_ARABIC))
        assertEquals("17:15", TimeDisplayFormatter.formatMilestoneTime(evening, use24Hour = true, NumeralScript.WESTERN))

        val midnight = ZonedDateTime.of(LocalDate.of(2026, 12, 20), LocalTime.of(0, 5), ZoneId.of("Asia/Baghdad"))
        assertEquals("12:05 ص", TimeDisplayFormatter.formatMilestoneTime(midnight, use24Hour = false, NumeralScript.WESTERN))
    }
}
