package com.clockapp.domain.prayer

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure-Kotlin offline Ja'fari (Twelver Shia) astronomical Prayer Milestone calculator.
 * Implements USNO/PrayTimes iterative solar equations with Leva Qom and Tehran IGUT angles,
 * twilight Maghrib (eastern redness fade), Sunset-to-next-Fajr Islamic Midnight,
 * high-latitude twilight fallback, and UTC-to-ZoneId conversion for exact DST safety.
 */
object JafariPrayerCalculator {

    private const val SUNRISE_SUNSET_ANGLE = 0.833
    private const val DEFAULT_IMSAK_BEFORE_FAJR_MINUTES = 10L

    fun calculate(
        date: LocalDate,
        coordinates: GeoCoordinates,
        zoneId: ZoneId,
        method: CalculationMethod = CalculationMethod.LEVA_QOM,
        offsets: PrayerOffsets = PrayerOffsets(),
        adhanTriggerMode: AdhanTriggerMode = AdhanTriggerMode.THREE_SHIA
    ): DailyPrayerSchedule {
        val rawToday = computeRawSolarTimes(date, coordinates, zoneId, method)
        val rawTomorrow = computeRawSolarTimes(date.plusDays(1), coordinates, zoneId, method)

        val adjustedFajr = rawToday.fajr.plusMinutes(offsets.offsetMinutes(PrayerMilestone.FAJR).toLong())
        val adjustedTomorrowFajr = rawTomorrow.fajr.plusMinutes(offsets.offsetMinutes(PrayerMilestone.FAJR).toLong())
        val adjustedSunrise = rawToday.sunrise.plusMinutes(offsets.offsetMinutes(PrayerMilestone.SUNRISE).toLong())
        val adjustedDhuhr = rawToday.dhuhr.plusMinutes(offsets.offsetMinutes(PrayerMilestone.DHUHR).toLong())
        val adjustedAsr = rawToday.asr.plusMinutes(offsets.offsetMinutes(PrayerMilestone.ASR).toLong())
        val adjustedSunset = rawToday.sunset.plusMinutes(offsets.offsetMinutes(PrayerMilestone.SUNSET).toLong())
        val adjustedMaghrib = rawToday.maghrib.plusMinutes(offsets.offsetMinutes(PrayerMilestone.MAGHRIB).toLong())
        val adjustedIsha = rawToday.isha.plusMinutes(offsets.offsetMinutes(PrayerMilestone.ISHA).toLong())

        val rawImsak = adjustedFajr.minusMinutes(DEFAULT_IMSAK_BEFORE_FAJR_MINUTES)
        val adjustedImsak = rawImsak.plusMinutes(offsets.offsetMinutes(PrayerMilestone.IMSAK).toLong())

        // Shia Islamic Midnight: midpoint of Sunset (Ghurub) to next day's Fajr
        val nightDuration = Duration.between(adjustedSunset, adjustedTomorrowFajr)
        val rawMidnight = adjustedSunset.plus(nightDuration.dividedBy(2))
        val adjustedMidnight = rawMidnight.plusMinutes(offsets.offsetMinutes(PrayerMilestone.ISLAMIC_MIDNIGHT).toLong())

        return DailyPrayerSchedule(
            date = date,
            zoneId = zoneId,
            method = method,
            adhanTriggerMode = adhanTriggerMode,
            milestones = mapOf(
                PrayerMilestone.IMSAK to adjustedImsak,
                PrayerMilestone.FAJR to adjustedFajr,
                PrayerMilestone.SUNRISE to adjustedSunrise,
                PrayerMilestone.DHUHR to adjustedDhuhr,
                PrayerMilestone.ASR to adjustedAsr,
                PrayerMilestone.SUNSET to adjustedSunset,
                PrayerMilestone.MAGHRIB to adjustedMaghrib,
                PrayerMilestone.ISHA to adjustedIsha,
                PrayerMilestone.ISLAMIC_MIDNIGHT to adjustedMidnight
            )
        )
    }

    private data class RawSolarTimes(
        val fajr: ZonedDateTime,
        val sunrise: ZonedDateTime,
        val dhuhr: ZonedDateTime,
        val asr: ZonedDateTime,
        val sunset: ZonedDateTime,
        val maghrib: ZonedDateTime,
        val isha: ZonedDateTime
    )

    private data class SolarPosition(
        val declinationDeg: Double,
        val equationOfTimeHours: Double
    )

    private fun computeRawSolarTimes(
        date: LocalDate,
        coordinates: GeoCoordinates,
        zoneId: ZoneId,
        method: CalculationMethod
    ): RawSolarTimes {
        val jdBase = julianDate(date.year, date.monthValue, date.dayOfMonth) - coordinates.longitude / (15.0 * 24.0)
        val lat = coordinates.latitude

        var fajrSolar = 5.0
        var sunriseSolar = 6.0
        var dhuhrSolar = 12.0
        var asrSolar = 15.0
        var sunsetSolar = 18.0
        var maghribSolar = 18.3
        var ishaSolar = 19.5

        // Two iterations converge solar declination and equation of time to sub-second precision.
        repeat(2) {
            dhuhrSolar = computeMidDay(jdBase, dhuhrSolar / 24.0)
            sunriseSolar = computeSunAngleTime(jdBase, sunriseSolar / 24.0, lat, SUNRISE_SUNSET_ANGLE, isBeforeNoon = true)
                ?: (dhuhrSolar - 6.0)
            sunsetSolar = computeSunAngleTime(jdBase, sunsetSolar / 24.0, lat, SUNRISE_SUNSET_ANGLE, isBeforeNoon = false)
                ?: (dhuhrSolar + 6.0)

            val nightHours = positiveHourDiff(sunsetSolar, sunriseSolar)

            fajrSolar = computeSunAngleTime(jdBase, fajrSolar / 24.0, lat, method.fajrAngle, isBeforeNoon = true)
                ?: (sunriseSolar - (method.fajrAngle / 60.0) * nightHours)

            asrSolar = computeAsrTime(jdBase, asrSolar / 24.0, lat, shadowFactor = 1.0)
                ?: (dhuhrSolar + 3.5)

            maghribSolar = computeSunAngleTime(jdBase, maghribSolar / 24.0, lat, method.maghribAngle, isBeforeNoon = false)
                ?: (sunsetSolar + (method.maghribAngle / 60.0) * nightHours)

            ishaSolar = computeSunAngleTime(jdBase, ishaSolar / 24.0, lat, method.ishaAngle, isBeforeNoon = false)
                ?: (sunsetSolar + (method.ishaAngle / 60.0) * nightHours)
        }

        // High-latitude safety: only clamp if twilight crosses past half the night (solar midnight)
        val nightHours = positiveHourDiff(sunsetSolar, sunriseSolar)
        val halfNight = nightHours / 2.0
        if (positiveHourDiff(fajrSolar, sunriseSolar) > halfNight) {
            fajrSolar = sunriseSolar - (method.fajrAngle / 60.0) * nightHours
        }
        if (positiveHourDiff(sunsetSolar, ishaSolar) > halfNight) {
            ishaSolar = sunsetSolar + (method.ishaAngle / 60.0) * nightHours
        }

        return RawSolarTimes(
            fajr = solarHoursToZoned(date, fajrSolar, coordinates.longitude, zoneId),
            sunrise = solarHoursToZoned(date, sunriseSolar, coordinates.longitude, zoneId),
            dhuhr = solarHoursToZoned(date, dhuhrSolar, coordinates.longitude, zoneId),
            asr = solarHoursToZoned(date, asrSolar, coordinates.longitude, zoneId),
            sunset = solarHoursToZoned(date, sunsetSolar, coordinates.longitude, zoneId),
            maghrib = solarHoursToZoned(date, maghribSolar, coordinates.longitude, zoneId),
            isha = solarHoursToZoned(date, ishaSolar, coordinates.longitude, zoneId)
        )
    }

    private fun solarHoursToZoned(
        date: LocalDate,
        solarHours: Double,
        longitude: Double,
        zoneId: ZoneId
    ): ZonedDateTime {
        val utcHours = solarHours - (longitude / 15.0)
        val utcSeconds = (utcHours * 3600.0).roundToLong()
        val utcInstant = date.atStartOfDay(ZoneOffset.UTC).toInstant().plusSeconds(utcSeconds)
        return utcInstant.atZone(zoneId)
    }

    private fun computeMidDay(jdBase: Double, dayFraction: Double): Double {
        val eqt = sunPosition(jdBase + dayFraction).equationOfTimeHours
        return fixHour(12.0 - eqt)
    }

    private fun computeSunAngleTime(
        jdBase: Double,
        dayFraction: Double,
        latitude: Double,
        depressionAngleDeg: Double,
        isBeforeNoon: Boolean
    ): Double? {
        val pos = sunPosition(jdBase + dayFraction)
        val noon = fixHour(12.0 - pos.equationOfTimeHours)
        val hourAngleHours = computeHourAngleHours(
            sinAltitude = -sinDeg(depressionAngleDeg),
            declinationDeg = pos.declinationDeg,
            latitude = latitude
        ) ?: return null
        return if (isBeforeNoon) noon - hourAngleHours else noon + hourAngleHours
    }

    private fun computeAsrTime(
        jdBase: Double,
        dayFraction: Double,
        latitude: Double,
        shadowFactor: Double
    ): Double? {
        val pos = sunPosition(jdBase + dayFraction)
        val noon = fixHour(12.0 - pos.equationOfTimeHours)
        val altitudeDeg = atanDeg(1.0 / (shadowFactor + tanDeg(abs(latitude - pos.declinationDeg))))
        val hourAngleHours = computeHourAngleHours(
            sinAltitude = sinDeg(altitudeDeg),
            declinationDeg = pos.declinationDeg,
            latitude = latitude
        ) ?: return null
        return noon + hourAngleHours
    }

    private fun computeHourAngleHours(
        sinAltitude: Double,
        declinationDeg: Double,
        latitude: Double
    ): Double? {
        val numerator = sinAltitude - sinDeg(declinationDeg) * sinDeg(latitude)
        val denominator = cosDeg(declinationDeg) * cosDeg(latitude)
        if (abs(denominator) < 1e-12) return null
        val cosH = numerator / denominator
        if (cosH < -1.0 || cosH > 1.0) return null
        return acosDeg(cosH) / 15.0
    }

    private fun sunPosition(jd: Double): SolarPosition {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinDeg(g) + 0.020 * sinDeg(2.0 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = atan2Deg(cosDeg(e) * sinDeg(l), cosDeg(l)) / 15.0
        val decl = asinDeg(sinDeg(e) * sinDeg(l))
        var eqt = q / 15.0 - fixHour(ra)
        if (eqt > 12.0) eqt -= 24.0
        if (eqt < -12.0) eqt += 24.0
        return SolarPosition(declinationDeg = decl, equationOfTimeHours = eqt)
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun positiveHourDiff(earlier: Double, later: Double): Double =
        fixHour(later - earlier)

    private fun fixAngle(deg: Double): Double {
        val a = deg - 360.0 * floor(deg / 360.0)
        return if (a < 0.0) a + 360.0 else a
    }

    private fun fixHour(h: Double): Double {
        val a = h - 24.0 * floor(h / 24.0)
        return if (a < 0.0) a + 24.0 else a
    }

    private fun sinDeg(d: Double): Double = sin(d * PI / 180.0)
    private fun cosDeg(d: Double): Double = cos(d * PI / 180.0)
    private fun tanDeg(d: Double): Double = tan(d * PI / 180.0)
    private fun asinDeg(x: Double): Double = asin(x) * 180.0 / PI
    private fun acosDeg(x: Double): Double = acos(x) * 180.0 / PI
    private fun atanDeg(x: Double): Double = atan(x) * 180.0 / PI
    private fun atan2Deg(y: Double, x: Double): Double = atan2(y, x) * 180.0 / PI
}
