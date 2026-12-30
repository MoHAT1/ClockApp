package com.clockapp.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.clockapp.domain.hijri.OccasionTone
import com.clockapp.domain.prayer.DailyPrayerSchedule
import com.clockapp.domain.prayer.GeoCoordinates
import com.clockapp.domain.prayer.JafariPrayerCalculator
import com.clockapp.domain.prayer.PrayerMilestone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DynamicSkyTest {

    private class Place(val name: String, val coordinates: GeoCoordinates, val zone: ZoneId)

    private val ahsa = Place("Al-Ahsa", GeoCoordinates(25.38, 49.59), ZoneId.of("Asia/Riyadh"))
    private val places = listOf(
        ahsa,
        Place("Toronto", GeoCoordinates(43.65, -79.38), ZoneId.of("America/Toronto")),
        Place("Stockholm", GeoCoordinates(59.33, 18.07), ZoneId.of("Europe/Stockholm")),
        Place("Melbourne", GeoCoordinates(-37.81, 144.96), ZoneId.of("Australia/Melbourne"))
    )
    private val winter = LocalDate.of(2026, 12, 28)
    private val dates = listOf(winter, LocalDate.of(2027, 3, 21), LocalDate.of(2027, 6, 21))

    private fun schedules(place: Place, date: LocalDate): List<DailyPrayerSchedule> =
        listOf(date.minusDays(1), date, date.plusDays(1)).map {
            JafariPrayerCalculator.calculate(it, place.coordinates, place.zone)
        }

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun sunIsOnScreenOnlyBetweenSunriseAndSunset() {
        val days = schedules(ahsa, winter)
        val today = days[1]
        fun sunAt(time: ZonedDateTime) = DynamicSky.sceneAt(time, days).sunHeight

        assertNull(sunAt(today.timeOf(PrayerMilestone.FAJR)))
        assertNull(sunAt(today.timeOf(PrayerMilestone.SUNRISE).minusMinutes(1)))
        val justRisen = sunAt(today.timeOf(PrayerMilestone.SUNRISE).plusMinutes(10))
        assertNotNull(justRisen)
        assertTrue("The Sun starts low, was $justRisen", justRisen!! in 0.01f..0.15f)
        assertTrue(sunAt(today.timeOf(PrayerMilestone.DHUHR))!! > 0.99f)
        assertNull(sunAt(today.timeOf(PrayerMilestone.SUNSET)))
        assertNull(sunAt(today.timeOf(PrayerMilestone.MAGHRIB)))
    }

    @Test
    fun themeIsBrightByDayAndDarkAroundTheNight() {
        for (place in places) for (date in dates) {
            val days = schedules(place, date)
            fun at(milestone: PrayerMilestone) = DynamicSky.sceneAt(days[1].timeOf(milestone), days)
            val label = "${place.name} $date"

            assertTrue(label, at(PrayerMilestone.DHUHR).palette.isLight)
            for (dark in listOf(PrayerMilestone.FAJR, PrayerMilestone.SUNRISE, PrayerMilestone.SUNSET, PrayerMilestone.MAGHRIB)) {
                assertFalse("$label $dark", at(dark).palette.isLight)
            }
        }
        val days = schedules(ahsa, winter)
        val midnight = DynamicSky.sceneAt(days[1].timeOf(PrayerMilestone.ISLAMIC_MIDNIGHT), days)
        assertEquals(ClockPalettes.MidnightGold, midnight.palette)
        assertEquals(1f, midnight.sky.stars)
    }

    @Test
    fun everyMilestoneLooksDifferent() {
        val days = schedules(ahsa, winter)
        val shown = PrayerMilestone.entries.filter { it.defaultDisplayed }
        val skies = shown.map { DynamicSky.sceneAt(days[1].timeOf(it), days).sky }
        assertEquals(shown.size, skies.toSet().size)
    }

    @Test
    fun textStaysReadableAllDayInEverySeasonAndOccasion() {
        val worst = sortedMapOf<String, Pair<Float, String>>()
        for (place in places) for (date in dates) {
            val days = schedules(place, date)
            val midnight = date.atStartOfDay(place.zone)
            for (minute in 0 until 24 * 60 step 5) {
                val scene = DynamicSky.sceneAt(midnight.plusMinutes(minute.toLong()), days)
                for (tone in OccasionTone.entries) {
                    val toned = scene.withOccasionTone(tone, occasionTintEnabled = true)
                    val p = toned.palette
                    val sky = toned.sky
                    fun check(name: String, minimum: Float, text: Color, behind: List<Color>) {
                        val key = "$name (needs $minimum) ${if (p.isLight) "light" else "dark"} $tone"
                        val value = behind.minOf { contrast(text, it) } / minimum
                        if (value < (worst[key]?.first ?: Float.MAX_VALUE)) {
                            worst[key] = value to "${place.name} $date +${minute}min"
                        }
                    }
                    // Text straight on the sky, then on the cards. 3 is enough for large bold text.
                    check("clock", 4.5f, p.onBackground, listOf(sky.top, sky.middle, sky.horizon))
                    check("date", 3f, p.accent, listOf(sky.top, sky.middle, sky.horizon))
                    check("small text", 4.5f, p.onSurfaceMuted, listOf(sky.top, sky.middle, sky.ground))
                    check("am/pm", 3f, p.secondaryAccent, listOf(sky.middle, sky.horizon))
                    check("card text", 4.5f, p.onBackground, listOf(p.surface, p.surfaceElevated, p.background))
                    check("card label", 4.5f, p.onSurfaceMuted, listOf(p.surface, p.surfaceElevated))
                    check("countdown", 3f, p.accent, listOf(p.surface, p.surfaceElevated, p.background))
                    check("next label", 4.5f, p.accent, listOf(p.highlightFill(p.accent)))
                    check("next time", 4.5f, p.onBackground, listOf(p.highlightFill(p.accent)))
                    check("badge", 4.5f, p.occasionBadgeText, listOf(p.occasionBadgeBg, p.surfaceElevated))
                }
            }
        }
        val failures = worst.filterValues { it.first < 1f }
            .map { (key, value) -> "$key: %.2f at ${value.second}".format(value.first) }
        assertTrue(failures.joinToString("\n", prefix = "Too little contrast (1.00 = enough):\n"), failures.isEmpty())
    }
}
