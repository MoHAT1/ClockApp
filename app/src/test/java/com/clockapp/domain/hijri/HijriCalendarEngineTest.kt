package com.clockapp.domain.hijri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class HijriCalendarEngineTest {

    private val baghdad = ZoneId.of("Asia/Baghdad")

    @Test
    fun thursdayPostMaghribKeepsCivilHijriDateUntilMidnightWhileActivatingLiturgicalNight() {
        // Thursday 2026-12-24
        val thursday = LocalDate.of(2026, 12, 24)
        assertEquals(DayOfWeek.THURSDAY, thursday.dayOfWeek)
        val maghrib = ZonedDateTime.of(thursday, LocalTime.of(17, 25), baghdad)

        val afternoonCtx = HijriCalendarEngine.resolveContext(
            now = ZonedDateTime.of(thursday, LocalTime.of(14, 0), baghdad),
            todayMaghrib = maghrib
        )
        val eveningCtx = HijriCalendarEngine.resolveContext(
            now = ZonedDateTime.of(thursday, LocalTime.of(20, 30), baghdad),
            todayMaghrib = maghrib
        )

        // ADR-0003: Civil Hijri Date does NOT advance at Maghrib
        assertEquals(afternoonCtx.civilHijriDate, eveningCtx.civilHijriDate)
        assertEquals("الخميس", eveningCtx.civilHijriDate.weekdayAr)

        // Liturgical Night activates after Maghrib -> Laylat al-Jumu'ah (Friday night)
        assertFalse(afternoonCtx.isLiturgicalNight)
        assertEquals(DayOfWeek.THURSDAY, afternoonCtx.liturgicalWeekday)
        assertNull(afternoonCtx.nightPreviewHijriDate)

        assertTrue(eveningCtx.isLiturgicalNight)
        assertEquals(DayOfWeek.FRIDAY, eveningCtx.liturgicalWeekday)
        assertNotNull(eveningCtx.nightPreviewHijriDate)
    }

    @Test
    fun hijriOffsetShiftsHijriDateWithoutChangingCivilWeekday() {
        val thursday = LocalDate.of(2026, 12, 24)
        val base = HijriCalendarEngine.toShiaHijriDate(thursday, hijriOffsetDays = 0)
        val plusOne = HijriCalendarEngine.toShiaHijriDate(thursday, hijriOffsetDays = 1)
        val minusOne = HijriCalendarEngine.toShiaHijriDate(thursday, hijriOffsetDays = -1)

        assertEquals("الخميس", base.weekdayAr)
        assertEquals("الخميس", plusOne.weekdayAr)
        assertEquals("الخميس", minusOne.weekdayAr)
        assertTrue(base != plusOne)
        assertTrue(base != minusOne)
    }

    @Test
    fun layaliAlQadrEveningPreviewsSurfaceOn18_20_22RamadanAfterMaghrib() {
        val expectedPreviews = mapOf(
            18 to "الليلة: ليلة القدر ١٩ رمضان",
            20 to "الليلة: ليلة القدر ٢١ رمضان",
            22 to "الليلة: ليلة القدر ٢٣ رمضان"
        )

        for ((ramadanDay, expectedLabel) in expectedPreviews) {
            val civilDate = CrescentCalendar.firstDayOf(1447, 9).plusDays(ramadanDay - 1L)
            val maghrib = ZonedDateTime.of(civilDate, LocalTime.of(18, 20), baghdad)

            val beforeMaghrib = HijriCalendarEngine.resolveContext(
                now = ZonedDateTime.of(civilDate, LocalTime.of(16, 0), baghdad),
                todayMaghrib = maghrib
            )
            assertTrue(beforeMaghrib.eveningPreviewLabelsAr.isEmpty())

            val afterMaghrib = HijriCalendarEngine.resolveContext(
                now = ZonedDateTime.of(civilDate, LocalTime.of(20, 0), baghdad),
                todayMaghrib = maghrib
            )
            // Displayed date stays 18/20/22 Ramadan until 12:00 AM
            assertEquals(9, afterMaghrib.civilHijriDate.month)
            assertEquals(ramadanDay, afterMaghrib.civilHijriDate.day)
            assertTrue(afterMaghrib.showRamadanImsak)
            assertTrue(
                "Expected '$expectedLabel' in ${afterMaghrib.eveningPreviewLabelsAr}",
                expectedLabel in afterMaghrib.eveningPreviewLabelsAr
            )
        }
    }

    @Test
    fun occasionsCoverDualFatimiyyahLastDayOfMonthAndVisualTones() {
        val fatimiyyah1 = ShiaOccasionsCatalog.occasionsFor(5, 13, 30)
        assertTrue(fatimiyyah1.any { it.id == "jum1_13_fatimiyyah_1" && it.tone == OccasionTone.MOURNING })

        val fatimiyyah2 = ShiaOccasionsCatalog.occasionsFor(6, 3, 29)
        assertTrue(fatimiyyah2.any { it.id == "jum2_03_fatimiyyah_2" && it.tone == OccasionTone.MOURNING })

        // Imam al-Askari birth is marked on both narrated days
        for (day in listOf(8, 10)) {
            val birth = ShiaOccasionsCatalog.occasionsFor(4, day, 30).single()
            assertTrue(birth.titleAr.startsWith("ولادة الإمام الحسن العسكري (ع)"))
            assertEquals(OccasionTone.CELEBRATION, birth.tone)
        }

        // Imam al-Ridha martyrdom (last day of Safar) matches both 29-day and 30-day Safar
        assertTrue(ShiaOccasionsCatalog.occasionsFor(2, 29, monthLength = 29).any { it.id == "saf_last_ridha" })
        assertTrue(ShiaOccasionsCatalog.occasionsFor(2, 30, monthLength = 30).any { it.id == "saf_last_ridha" })
        assertFalse(ShiaOccasionsCatalog.occasionsFor(2, 29, monthLength = 30).any { it.id == "saf_last_ridha" })

        // Eid al-Ghadir -> CELEBRATION; Muharram 5 (no named entry, but Ashura 1..10 mourning period) -> MOURNING
        val ghadirDate = CrescentCalendar.firstDayOf(1447, 12).plusDays(17)
        val ghadirCtx = HijriCalendarEngine.resolveContext(
            now = ZonedDateTime.of(ghadirDate, LocalTime.of(10, 0), baghdad),
            todayMaghrib = ZonedDateTime.of(ghadirDate, LocalTime.of(19, 15), baghdad)
        )
        assertEquals(OccasionTone.CELEBRATION, ghadirCtx.activeVisualTone)

        val muharram5Date = CrescentCalendar.firstDayOf(1448, 1).plusDays(4)
        val muharramCtx = HijriCalendarEngine.resolveContext(
            now = ZonedDateTime.of(muharram5Date, LocalTime.of(10, 0), baghdad),
            todayMaghrib = ZonedDateTime.of(muharram5Date, LocalTime.of(19, 15), baghdad)
        )
        assertEquals(OccasionTone.MOURNING, muharramCtx.activeVisualTone)
    }
}
