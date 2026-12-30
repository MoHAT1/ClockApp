package com.clockapp.domain.prayer

import com.clockapp.domain.city.City
import com.clockapp.domain.city.CityCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

class JafariPrayerCalculatorTest {

    @Test
    fun najafSummerSolsticeLevaQomMatchesAstronomicalReferences() {
        val najaf = CityCatalog.findById("iq_najaf")!!
        val schedule = JafariPrayerCalculator.calculate(
            date = LocalDate.of(2026, 6, 21),
            coordinates = najaf.coordinates,
            zoneId = najaf.zoneId,
            method = CalculationMethod.LEVA_QOM
        )

        // Expected Najaf June 21 (UTC+3, Leva Qom 16/4/14):
        // Fajr ~03:29, Sunrise ~04:57, Dhuhr ~12:04, Asr ~15:44, Sunset ~19:11, Maghrib ~19:29, Isha ~20:26, Midnight ~23:20
        assertTimeNear(LocalTime.of(3, 29), schedule.timeOf(PrayerMilestone.FAJR).toLocalTime(), toleranceMinutes = 4)
        assertTimeNear(LocalTime.of(4, 57), schedule.timeOf(PrayerMilestone.SUNRISE).toLocalTime(), toleranceMinutes = 3)
        assertTimeNear(LocalTime.of(12, 4), schedule.timeOf(PrayerMilestone.DHUHR).toLocalTime(), toleranceMinutes = 2)
        assertTimeNear(LocalTime.of(15, 44), schedule.timeOf(PrayerMilestone.ASR).toLocalTime(), toleranceMinutes = 3)
        assertTimeNear(LocalTime.of(19, 11), schedule.timeOf(PrayerMilestone.SUNSET).toLocalTime(), toleranceMinutes = 3)
        assertTimeNear(LocalTime.of(19, 29), schedule.timeOf(PrayerMilestone.MAGHRIB).toLocalTime(), toleranceMinutes = 4)
        assertTimeNear(LocalTime.of(20, 26), schedule.timeOf(PrayerMilestone.ISHA).toLocalTime(), toleranceMinutes = 4)
        assertTimeNear(LocalTime.of(23, 20), schedule.timeOf(PrayerMilestone.ISLAMIC_MIDNIGHT).toLocalTime(), toleranceMinutes = 4)

        // Maghrib must be clearly after Sunset (eastern redness fade)
        val maghribAfterSunsetMin = Duration.between(
            schedule.timeOf(PrayerMilestone.SUNSET),
            schedule.timeOf(PrayerMilestone.MAGHRIB)
        ).toMinutes()
        assertTrue("Expected Shia Maghrib 14..24 min after Sunset, got $maghribAfterSunsetMin", maghribAfterSunsetMin in 14..24)

        // Imsak defaults to 10 minutes before Fajr
        val imsakBeforeFajrMin = Duration.between(
            schedule.timeOf(PrayerMilestone.IMSAK),
            schedule.timeOf(PrayerMilestone.FAJR)
        ).toMinutes()
        assertEquals(10L, imsakBeforeFajrMin)
    }

    @Test
    fun tehranIgutHasEarlierFajrAndLaterMaghribThanLevaQom() {
        val tehran = City("tehran", "طهران", "إيران", 35.6892, 51.3890, "Asia/Tehran")
        val date = LocalDate.of(2026, 3, 21) // Vernal equinox (also tests EoT wrap-around!)

        val leva = JafariPrayerCalculator.calculate(date, tehran.coordinates, tehran.zoneId, CalculationMethod.LEVA_QOM)
        val igut = JafariPrayerCalculator.calculate(date, tehran.coordinates, tehran.zoneId, CalculationMethod.TEHRAN_IGUT)

        // Tehran IGUT uses 17.7° Fajr (earlier) and 4.5° Maghrib (later) vs Leva Qom 16° / 4°
        assertTrue(igut.timeOf(PrayerMilestone.FAJR).isBefore(leva.timeOf(PrayerMilestone.FAJR)))
        assertTrue(igut.timeOf(PrayerMilestone.MAGHRIB).isAfter(leva.timeOf(PrayerMilestone.MAGHRIB)))
        // Dhuhr is identical regardless of twilight angle method
        assertEquals(leva.timeOf(PrayerMilestone.DHUHR), igut.timeOf(PrayerMilestone.DHUHR))
        // Tehran equinox Dhuhr (UTC+3:30, lon 51.39E) ~12:12
        assertTimeNear(LocalTime.of(12, 12), igut.timeOf(PrayerMilestone.DHUHR).toLocalTime(), toleranceMinutes = 3)
    }

    @Test
    fun islamicMidnightIsExactMidpointOfSunsetAndTomorrowFajr() {
        val qom = City("qom", "قم المقدسة", "إيران", 34.6416, 50.8746, "Asia/Tehran")
        val today = LocalDate.of(2026, 12, 20)
        val todaySchedule = JafariPrayerCalculator.calculate(today, qom.coordinates, qom.zoneId)
        val tomorrowSchedule = JafariPrayerCalculator.calculate(today.plusDays(1), qom.coordinates, qom.zoneId)

        val sunset = todaySchedule.timeOf(PrayerMilestone.SUNSET)
        val midnight = todaySchedule.timeOf(PrayerMilestone.ISLAMIC_MIDNIGHT)
        val nextFajr = tomorrowSchedule.timeOf(PrayerMilestone.FAJR)

        val firstHalfSec = Duration.between(sunset, midnight).seconds
        val secondHalfSec = Duration.between(midnight, nextFajr).seconds
        assertTrue("Midpoint halves differed by ${abs(firstHalfSec - secondHalfSec)}s", abs(firstHalfSec - secondHalfSec) <= 1L)
    }

    @Test
    fun prayerOffsetsAndAdhanTriggerModesApplyCleanly() {
        val najaf = CityCatalog.findById("iq_najaf")!!
        val date = LocalDate.of(2026, 12, 20)

        val base = JafariPrayerCalculator.calculate(date, najaf.coordinates, najaf.zoneId)
        val offsets = PrayerOffsets()
            .withOffset(PrayerMilestone.FAJR, 3)
            .withOffset(PrayerMilestone.MAGHRIB, -2)

        val adjustedThree = JafariPrayerCalculator.calculate(
            date = date,
            coordinates = najaf.coordinates,
            zoneId = najaf.zoneId,
            offsets = offsets,
            adhanTriggerMode = AdhanTriggerMode.THREE_SHIA
        )
        val adjustedFive = JafariPrayerCalculator.calculate(
            date = date,
            coordinates = najaf.coordinates,
            zoneId = najaf.zoneId,
            offsets = offsets,
            adhanTriggerMode = AdhanTriggerMode.FIVE_ALL
        )

        assertEquals(base.timeOf(PrayerMilestone.FAJR).plusMinutes(3), adjustedThree.timeOf(PrayerMilestone.FAJR))
        assertEquals(base.timeOf(PrayerMilestone.MAGHRIB).minusMinutes(2), adjustedThree.timeOf(PrayerMilestone.MAGHRIB))
        assertEquals(3, adjustedThree.orderedAdhanTriggers().size)
        assertEquals(5, adjustedFive.orderedAdhanTriggers().size)

        // After Maghrib in 3-Adhan mode, next Adhan rolls to tomorrow's Fajr
        val tomorrow = JafariPrayerCalculator.calculate(date.plusDays(1), najaf.coordinates, najaf.zoneId)
        val afterMaghrib = adjustedThree.timeOf(PrayerMilestone.MAGHRIB).plusMinutes(10)
        val next = adjustedThree.nextAdhanAfter(afterMaghrib, tomorrow)
        assertEquals(PrayerMilestone.FAJR, next?.first)
        assertEquals(tomorrow.timeOf(PrayerMilestone.FAJR), next?.second)
    }

    @Test
    fun nextMilestoneCoversEveryVisibleTimeInOrder() {
        val najaf = CityCatalog.findById("iq_najaf")!!
        val zone = najaf.zoneId
        val date = LocalDate.of(2026, 12, 25)
        fun scheduleOf(day: LocalDate) = JafariPrayerCalculator.calculate(day, najaf.coordinates, zone)
        val today = scheduleOf(date)
        val tomorrow = scheduleOf(date.plusDays(1))
        val visible = PrayerMilestone.entries.filter { it.defaultDisplayed }

        var now = date.atStartOfDay(zone)
        val seen = List(7) {
            val next = today.nextMilestoneAfter(now, visible, scheduleOf(date.minusDays(1)), tomorrow)!!
            now = next.second
            next.first
        }
        assertEquals(
            listOf(
                PrayerMilestone.FAJR, PrayerMilestone.SUNRISE, PrayerMilestone.DHUHR, PrayerMilestone.SUNSET,
                PrayerMilestone.MAGHRIB, PrayerMilestone.ISLAMIC_MIDNIGHT, PrayerMilestone.FAJR
            ),
            seen
        )
        assertEquals(tomorrow.timeOf(PrayerMilestone.FAJR), now)

        assertEquals("المتبقي لأذان الظهر", PrayerMilestone.DHUHR.remainingLabelAr(triggersAdhan = true))
        assertEquals("المتبقي للشروق", PrayerMilestone.SUNRISE.remainingLabelAr(triggersAdhan = false))
        assertEquals("المتبقي لمنتصف الليل الشرعي", PrayerMilestone.ISLAMIC_MIDNIGHT.remainingLabelAr(false))
    }

    @Test
    fun islamicMidnightAfterTwelveIsStillNextInTheEarlyHours() {
        val toronto = CityCatalog.findById("ca_toronto")!!
        val date = LocalDate.of(2026, 7, 10)
        fun scheduleOf(day: LocalDate) = JafariPrayerCalculator.calculate(day, toronto.coordinates, toronto.zoneId)
        val lastNightMidnight = scheduleOf(date.minusDays(1)).timeOf(PrayerMilestone.ISLAMIC_MIDNIGHT)
        assertEquals(date, lastNightMidnight.toLocalDate())

        val next = scheduleOf(date).nextMilestoneAfter(
            now = date.atStartOfDay(toronto.zoneId).plusMinutes(1),
            visibleMilestones = PrayerMilestone.entries,
            yesterdaySchedule = scheduleOf(date.minusDays(1)),
            tomorrowSchedule = scheduleOf(date.plusDays(1))
        )
        assertEquals(PrayerMilestone.ISLAMIC_MIDNIGHT to lastNightMidnight, next)
    }

    @Test
    fun highLatitudeSummerProducesStrictlyOrderedValidTimes() {
        for (cityId in listOf("gb_london", "se_stockholm")) {
            val city = CityCatalog.findById(cityId)!!
            val schedule = JafariPrayerCalculator.calculate(
                date = LocalDate.of(2026, 6, 21),
                coordinates = city.coordinates,
                zoneId = city.zoneId,
                method = CalculationMethod.TEHRAN_IGUT
            )
            val ordered = listOf(
                PrayerMilestone.IMSAK,
                PrayerMilestone.FAJR,
                PrayerMilestone.SUNRISE,
                PrayerMilestone.DHUHR,
                PrayerMilestone.ASR,
                PrayerMilestone.SUNSET,
                PrayerMilestone.MAGHRIB,
                PrayerMilestone.ISHA
            ).map { schedule.timeOf(it) }

            for (i in 0 until ordered.lastIndex) {
                assertTrue(
                    "Out-of-order milestones for $cityId: ${ordered[i]} !< ${ordered[i + 1]}",
                    ordered[i].isBefore(ordered[i + 1])
                )
            }
        }
    }

    @Test
    fun dstSpringForwardDayComputesValidLocalTimes() {
        val dearborn = CityCatalog.findById("us_dearborn")!!
        // US DST spring-forward date in 2026 is March 8
        val dstDate = LocalDate.of(2026, 3, 8)
        val schedule = JafariPrayerCalculator.calculate(dstDate, dearborn.coordinates, dearborn.zoneId)

        // Dhuhr in Dearborn after springing to EDT (UTC-4) is around 13:43
        assertTimeNear(LocalTime.of(13, 43), schedule.timeOf(PrayerMilestone.DHUHR).toLocalTime(), toleranceMinutes = 4)
        assertEquals(ZoneId.of("America/Detroit"), schedule.zoneId)
        assertTrue(schedule.timeOf(PrayerMilestone.FAJR).isBefore(schedule.timeOf(PrayerMilestone.SUNRISE)))
        assertTrue(schedule.timeOf(PrayerMilestone.SUNSET).isBefore(schedule.timeOf(PrayerMilestone.MAGHRIB)))
    }

    private fun assertTimeNear(expected: LocalTime, actual: LocalTime, toleranceMinutes: Long) {
        val diffMinutes = abs(Duration.between(expected, actual).toMinutes())
        assertTrue(
            "Expected ~$expected (±$toleranceMinutes min), got $actual (diff=${diffMinutes}m)",
            diffMinutes <= toleranceMinutes
        )
    }
}
