package com.clockapp.domain.hijri

import com.clockapp.domain.prayer.GeoCoordinates
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/** A day in the crescent-based lunar calendar, before any display naming. */
data class LunarDay(val year: Int, val month: Int, val day: Int, val monthLength: Int)

/**
 * Offline Shia lunar calendar (ADR-0006): a month begins on the day after the first evening on which
 * the new crescent is expected to be visible to the naked eye, never on a civil calendar table.
 *
 * Sun and Moon positions follow Meeus, "Astronomical Algorithms" (ch. 25 and 47, truncated). The
 * visibility threshold is calibrated on the yearly crescent booklets that Sayyid al-Sistani's office
 * publishes for the horizon of Najaf. It is a forecast: the religious start of a month still
 * depends on an actual sighting, which is what the Hijri Offset is for.
 */
object CrescentCalendar {

    val NAJAF = GeoCoordinates(31.9958, 44.3146)

    // The crescent counts as visible at sunset when altitude° + 3.75 × illuminated% >= 11.75.
    private const val ILLUMINATION_WEIGHT = 3.75
    private const val VISIBILITY_THRESHOLD = 11.75

    // Far from the equator the Moon can skim the horizon for days; use the nearest moderate latitude.
    private const val MAX_LATITUDE = 45.0

    private const val SYNODIC_MONTH_DAYS = 29.530588861
    private const val MEAN_NEW_MOON_EPOCH_JD = 2451550.09766
    private const val UNIX_EPOCH_JD = 2440587.5

    // New moon number 0 (January 2000) opened Shawwal 1420.
    private const val MONTHS_BEFORE_NEW_MOON_ZERO = 1419 * 12 + 9

    private data class MonthKey(val horizon: GeoCoordinates, val lunation: Int)

    private val monthStartCache = ConcurrentHashMap<MonthKey, Long>()

    fun lunarDayOf(date: LocalDate, coordinates: GeoCoordinates = NAJAF): LunarDay {
        val horizon = referenceHorizon(coordinates)
        val epochDay = date.toEpochDay()
        val jd = epochDay + UNIX_EPOCH_JD
        var lunation = floor((jd - MEAN_NEW_MOON_EPOCH_JD) / SYNODIC_MONTH_DAYS).toInt() + 1
        while (monthStart(horizon, lunation) > epochDay) lunation--

        val start = monthStart(horizon, lunation)
        val monthIndex = lunation + MONTHS_BEFORE_NEW_MOON_ZERO
        return LunarDay(
            year = Math.floorDiv(monthIndex, 12) + 1,
            month = Math.floorMod(monthIndex, 12) + 1,
            day = (epochDay - start).toInt() + 1,
            monthLength = (monthStart(horizon, lunation + 1) - start).toInt()
        )
    }

    fun firstDayOf(year: Int, month: Int, coordinates: GeoCoordinates = NAJAF): LocalDate {
        val lunation = (year - 1) * 12 + (month - 1) - MONTHS_BEFORE_NEW_MOON_ZERO
        return LocalDate.ofEpochDay(monthStart(referenceHorizon(coordinates), lunation))
    }

    /**
     * Middle East locations share Najaf's horizon, as month starts are announced for the whole region.
     * Elsewhere the crescent is evaluated on the location's own horizon.
     */
    private fun referenceHorizon(coordinates: GeoCoordinates): GeoCoordinates {
        val isMiddleEast = coordinates.latitude in 12.0..42.0 && coordinates.longitude in 25.0..64.0
        if (isMiddleEast) return NAJAF
        return coordinates.copy(latitude = coordinates.latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE))
    }

    /** The day after the first visible crescent, or after 30 days when it stays hidden that long. */
    private fun monthStart(horizon: GeoCoordinates, lunation: Int): Long =
        monthStartCache.getOrPut(MonthKey(horizon, lunation)) {
            // Looking back several months covers runs where the crescent stays hidden month after month.
            (0..4).minOf { back -> dayAfterFirstCrescent(horizon, lunation - back) + 30L * back }
        }

    private fun dayAfterFirstCrescent(horizon: GeoCoordinates, lunation: Int): Long {
        val meanNewMoonJd = MEAN_NEW_MOON_EPOCH_JD + SYNODIC_MONTH_DAYS * lunation
        var evening = floor(meanNewMoonJd - UNIX_EPOCH_JD).toLong() - 1
        while (!isCrescentVisible(evening, horizon)) evening++
        return evening + 1
    }

    private fun isCrescentVisible(epochDay: Long, horizon: GeoCoordinates): Boolean {
        val sky = skyAt(sunsetJd(epochDay, horizon), horizon)
        // Elongation outside 0..90 means the old Moon is still waning before conjunction.
        if (sky.elongationDeg <= 0.0 || sky.elongationDeg >= 90.0 || sky.moonAltitudeDeg <= 0.0) return false
        return sky.moonAltitudeDeg + ILLUMINATION_WEIGHT * sky.illuminatedPercent >= VISIBILITY_THRESHOLD
    }

    private fun sunsetJd(epochDay: Long, horizon: GeoCoordinates): Double {
        var above = epochDay + UNIX_EPOCH_JD + 0.5 - horizon.longitude / 360.0
        var below = above + 0.5
        repeat(24) {
            val middle = (above + below) / 2.0
            if (skyAt(middle, horizon).sunAltitudeDeg > SUNSET_ALTITUDE_DEG) above = middle else below = middle
        }
        return (above + below) / 2.0
    }

    private class Sky(
        val sunAltitudeDeg: Double,
        val moonAltitudeDeg: Double,
        val elongationDeg: Double,
        val illuminatedPercent: Double
    )

    private const val SUNSET_ALTITUDE_DEG = -0.833
    private const val TERRESTRIAL_TIME_OFFSET_DAYS = 72.0 / 86_400.0
    private const val EARTH_RADIUS_KM = 6378.14

    private fun skyAt(jd: Double, horizon: GeoCoordinates): Sky {
        val t = (jd + TERRESTRIAL_TIME_OFFSET_DAYS - 2451545.0) / 36525.0

        val sunMeanAnomaly = 357.5291092 + 35999.0502909 * t
        val g = rad(sunMeanAnomaly)
        val sunLongitude = 280.46646 + 36000.76983 * t +
            (1.914602 - 0.004817 * t) * sin(g) + 0.019993 * sin(2 * g) + 0.000289 * sin(3 * g) - 0.0057

        val meanElongation = 297.8501921 + 445267.1114034 * t
        val moonMeanAnomaly = 134.9633964 + 477198.8675055 * t
        val latitudeArgument = 93.2720950 + 483202.0175233 * t
        val eccentricity = 1.0 - 0.002516 * t
        fun argument(term: IntArray) = rad(
            term[0] * meanElongation + term[1] * sunMeanAnomaly +
                term[2] * moonMeanAnomaly + term[3] * latitudeArgument
        )

        var longitudeSum = 0.0
        var distanceSum = 0.0
        for (term in LONGITUDE_DISTANCE_TERMS) {
            val scale = eccentricity.pow(abs(term[1]))
            longitudeSum += scale * term[4] * sin(argument(term))
            distanceSum += scale * term[5] * cos(argument(term))
        }
        var latitudeSum = 0.0
        for (term in LATITUDE_TERMS) {
            latitudeSum += eccentricity.pow(abs(term[1])) * term[4] * sin(argument(term))
        }
        val moonLongitude = 218.3164477 + 481267.88123421 * t + longitudeSum / 1e6
        val moonLatitude = latitudeSum / 1e6
        val moonDistanceKm = 385000.56 + distanceSum / 1000.0

        val obliquity = rad(23.4392911 - 0.0130042 * t)
        val siderealTime = rad(280.46061837 + 360.98564736629 * (jd - 2451545.0) + horizon.longitude)
        fun altitude(longitudeDeg: Double, latitudeDeg: Double): Double {
            val l = rad(longitudeDeg)
            val b = rad(latitudeDeg)
            val rightAscension = atan2(sin(l) * cos(obliquity) - tan(b) * sin(obliquity), cos(l))
            val declination = asin(sin(b) * cos(obliquity) + cos(b) * sin(obliquity) * sin(l))
            val observer = rad(horizon.latitude)
            return asin(
                sin(observer) * sin(declination) +
                    cos(observer) * cos(declination) * cos(siderealTime - rightAscension)
            )
        }

        val moonGeocentricAltitude = altitude(moonLongitude, moonLatitude)
        val parallax = asin(EARTH_RADIUS_KM / moonDistanceKm) * cos(moonGeocentricAltitude)
        val longitudeGap = moonLongitude - sunLongitude
        val arcOfLight = acos((cos(rad(moonLatitude)) * cos(rad(longitudeGap))).coerceIn(-1.0, 1.0))
        return Sky(
            sunAltitudeDeg = deg(altitude(sunLongitude, 0.0)),
            moonAltitudeDeg = deg(moonGeocentricAltitude - parallax),
            elongationDeg = longitudeGap - 360.0 * floor((longitudeGap + 180.0) / 360.0),
            illuminatedPercent = 50.0 * (1.0 - cos(arcOfLight))
        )
    }

    private fun rad(degrees: Double) = degrees * PI / 180.0
    private fun deg(radians: Double) = radians * 180.0 / PI

    // Meeus table 47.A: multiples of D, M, M', F, then longitude (1e-6 deg) and distance (1e-3 km).
    private val LONGITUDE_DISTANCE_TERMS = arrayOf(
        intArrayOf(0, 0, 1, 0, 6288774, -20905355),
        intArrayOf(2, 0, -1, 0, 1274027, -3699111),
        intArrayOf(2, 0, 0, 0, 658314, -2955968),
        intArrayOf(0, 0, 2, 0, 213618, -569925),
        intArrayOf(0, 1, 0, 0, -185116, 48888),
        intArrayOf(0, 0, 0, 2, -114332, -3149),
        intArrayOf(2, 0, -2, 0, 58793, 246158),
        intArrayOf(2, -1, -1, 0, 57066, -152138),
        intArrayOf(2, 0, 1, 0, 53322, -170733),
        intArrayOf(2, -1, 0, 0, 45758, -204586),
        intArrayOf(0, 1, -1, 0, -40923, -129620),
        intArrayOf(1, 0, 0, 0, -34720, 108743),
        intArrayOf(0, 1, 1, 0, -30383, 104755),
        intArrayOf(2, 0, 0, -2, 15327, 10321),
        intArrayOf(0, 0, 1, 2, -12528, 0),
        intArrayOf(0, 0, 1, -2, 10980, 79661),
        intArrayOf(4, 0, -1, 0, 10675, -34782),
        intArrayOf(0, 0, 3, 0, 10034, -23210),
        intArrayOf(4, 0, -2, 0, 8548, -21636),
        intArrayOf(2, 1, -1, 0, -7888, 24208),
        intArrayOf(2, 1, 0, 0, -6766, 30824),
        intArrayOf(1, 0, -1, 0, -5163, -8379),
        intArrayOf(1, 1, 0, 0, 4987, -16675),
        intArrayOf(2, -1, 1, 0, 4036, -12831),
        intArrayOf(2, 0, 2, 0, 3994, -10445),
        intArrayOf(4, 0, 0, 0, 3861, -11650),
        intArrayOf(2, 0, -3, 0, 3665, 14403)
    )

    // Meeus table 47.B: multiples of D, M, M', F, then latitude (1e-6 deg).
    private val LATITUDE_TERMS = arrayOf(
        intArrayOf(0, 0, 0, 1, 5128122),
        intArrayOf(0, 0, 1, 1, 280602),
        intArrayOf(0, 0, 1, -1, 277693),
        intArrayOf(2, 0, 0, -1, 173237),
        intArrayOf(2, 0, -1, 1, 55413),
        intArrayOf(2, 0, -1, -1, 46271),
        intArrayOf(2, 0, 0, 1, 32573),
        intArrayOf(0, 0, 2, 1, 17198),
        intArrayOf(2, 0, 1, -1, 9266),
        intArrayOf(0, 0, 2, -1, 8822),
        intArrayOf(2, -1, 0, -1, 8216),
        intArrayOf(2, 0, -2, -1, 4324),
        intArrayOf(2, 0, 1, 1, 4200),
        intArrayOf(2, 1, 0, -1, -3359),
        intArrayOf(2, -1, -1, 1, 2463),
        intArrayOf(2, -1, 0, 1, 2211),
        intArrayOf(2, -1, -1, -1, 2065)
    )
}
