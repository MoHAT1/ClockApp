package com.clockapp.domain.hijri

import com.clockapp.domain.city.CityCatalog
import com.clockapp.domain.prayer.GeoCoordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CrescentCalendarTest {

    /**
     * First day of each month, Muharram to Dhu al-Hijjah, as forecast for Najaf in the yearly
     * crescent booklets of Sayyid al-Sistani's office (sistani.org/downloads/ahelleh<year>h.pdf).
     * 1437 is missing because its PDF has no readable text. 1448 was not used for calibration.
     */
    private val booklets = mapOf(
        1436 to "2014-10-26 2014-11-24 2014-12-24 2015-01-22 2015-02-21 2015-03-22 2015-04-20 2015-05-20 2015-06-18 2015-07-18 2015-08-17 2015-09-15",
        1438 to "2016-10-03 2016-11-02 2016-12-01 2016-12-31 2017-01-30 2017-02-28 2017-03-30 2017-04-28 2017-05-27 2017-06-26 2017-07-25 2017-08-24",
        1439 to "2017-09-22 2017-10-22 2017-11-20 2017-12-20 2018-01-19 2018-02-18 2018-03-19 2018-04-18 2018-05-17 2018-06-16 2018-07-15 2018-08-13",
        1440 to "2018-09-11 2018-10-11 2018-11-09 2018-12-09 2019-01-08 2019-02-07 2019-03-09 2019-04-07 2019-05-07 2019-06-05 2019-07-05 2019-08-03",
        1441 to "2019-09-01 2019-09-30 2019-10-30 2019-11-28 2019-12-28 2020-01-27 2020-02-25 2020-03-26 2020-04-25 2020-05-25 2020-06-23 2020-07-22",
        1442 to "2020-08-21 2020-09-19 2020-10-19 2020-11-17 2020-12-17 2021-01-15 2021-02-14 2021-03-15 2021-04-14 2021-05-14 2021-06-12 2021-07-12",
        1443 to "2021-08-10 2021-09-09 2021-10-08 2021-11-07 2021-12-06 2022-01-05 2022-02-03 2022-03-04 2022-04-03 2022-05-03 2022-06-01 2022-07-01",
        1444 to "2022-07-30 2022-08-29 2022-09-28 2022-10-27 2022-11-26 2022-12-25 2023-01-24 2023-02-22 2023-03-23 2023-04-22 2023-05-21 2023-06-20",
        1445 to "2023-07-20 2023-08-18 2023-09-17 2023-10-17 2023-11-16 2023-12-15 2024-01-13 2024-02-12 2024-03-12 2024-04-10 2024-05-10 2024-06-08",
        1446 to "2024-07-08 2024-08-06 2024-09-05 2024-10-05 2024-11-04 2024-12-03 2025-01-02 2025-01-31 2025-03-02 2025-03-31 2025-04-29 2025-05-29",
        1447 to "2025-06-27 2025-07-27 2025-08-25 2025-09-24 2025-10-24 2025-11-23 2025-12-22 2026-01-21 2026-02-19 2026-03-21 2026-04-19 2026-05-18",
        1448 to "2026-06-17 2026-07-16 2026-08-15 2026-09-13 2026-10-13 2026-11-12 2026-12-11 2027-01-10 2027-02-09 2027-03-10 2027-04-09 2027-05-08"
    )

    @Test
    fun monthStartsMatchSistaniOfficeBooklets() {
        val mismatches = booklets.flatMap { (year, starts) ->
            starts.split(" ").mapIndexedNotNull { index, expected ->
                val actual = CrescentCalendar.firstDayOf(year, index + 1).toString()
                if (actual == expected) null else "$year/${index + 1}: expected $expected, was $actual"
            }
        }
        // One borderline crescent out of 144: the booklet judged it not visible, the threshold just passes it.
        assertEquals(listOf("1445/1: expected 2023-07-20, was 2023-07-19"), mismatches)
    }

    @Test
    fun announced1448DatesAreShown() {
        val rajab15 = CrescentCalendar.lunarDayOf(LocalDate.of(2026, 12, 25))
        assertEquals(LunarDay(1448, 7, 15, 30), rajab15)
        assertEquals(LunarDay(1448, 1, 10, 29), CrescentCalendar.lunarDayOf(LocalDate.of(2026, 6, 26)))
    }

    @Test
    fun everyDayFollowsThePreviousOneAndMonthsLast29Or30DaysEverywhere() {
        val horizons = CityCatalog.allCities.map { it.coordinates } +
            listOf(GeoCoordinates(69.6, 18.9), GeoCoordinates(-54.8, -68.3), GeoCoordinates(0.0, 179.0))
        for (horizon in horizons.distinct()) {
            var previousStart = CrescentCalendar.firstDayOf(1445, 1, horizon)
            for (index in 1 until 12 * 25) {
                val year = 1445 + index / 12
                val month = index % 12 + 1
                val start = CrescentCalendar.firstDayOf(year, month, horizon)
                val length = (start.toEpochDay() - previousStart.toEpochDay()).toInt()
                assertTrue("$horizon $year/$month previous length $length", length in 29..30)
                val first = CrescentCalendar.lunarDayOf(start, horizon)
                assertEquals(listOf(year, month, 1), listOf(first.year, first.month, first.day))
                assertEquals(length, CrescentCalendar.lunarDayOf(start.minusDays(1), horizon).day)
                previousStart = start
            }
        }
    }

    @Test
    fun middleEastCitiesShareNajafMonthStarts() {
        val ahsa = CityCatalog.findById("sa_alahsa")!!.coordinates
        for (month in 1..12) {
            assertEquals(CrescentCalendar.firstDayOf(1448, month), CrescentCalendar.firstDayOf(1448, month, ahsa))
        }
    }
}
