package com.clockapp.domain.prayer

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

enum class CalculationMethod(
    val labelAr: String,
    val fajrAngle: Double,
    val maghribAngle: Double,
    val ishaAngle: Double
) {
    LEVA_QOM(
        labelAr = "معهد لواء الأبحاث - قم",
        fajrAngle = 16.0,
        maghribAngle = 4.0,
        ishaAngle = 14.0
    ),
    TEHRAN_IGUT(
        labelAr = "جامعة طهران - معهد الجيوفيزياء",
        fajrAngle = 17.7,
        maghribAngle = 4.5,
        ishaAngle = 14.0
    )
}

enum class PrayerMilestone(
    val labelAr: String,
    val defaultDisplayed: Boolean
) {
    IMSAK("الإمساك", defaultDisplayed = false),
    FAJR("الفجر", defaultDisplayed = true),
    SUNRISE("الشروق", defaultDisplayed = true),
    DHUHR("الظهر", defaultDisplayed = true),
    ASR("العصر", defaultDisplayed = false),
    SUNSET("الغروب", defaultDisplayed = true),
    MAGHRIB("المغرب", defaultDisplayed = true),
    ISHA("العشاء", defaultDisplayed = false),
    ISLAMIC_MIDNIGHT("منتصف الليل الشرعي", defaultDisplayed = true);

    /** Countdown label, naming the Adhan only when this milestone actually triggers one. */
    fun remainingLabelAr(triggersAdhan: Boolean): String = when {
        triggersAdhan -> "المتبقي لأذان $labelAr"
        labelAr.startsWith("ال") -> "المتبقي لل${labelAr.removePrefix("ال")}"
        else -> "المتبقي ل$labelAr"
    }
}

enum class AdhanTriggerMode(
    val labelAr: String,
    val triggeredMilestones: Set<PrayerMilestone>
) {
    THREE_SHIA(
        labelAr = "٣ أذانات (الفجر، الظهر، المغرب)",
        triggeredMilestones = setOf(
            PrayerMilestone.FAJR,
            PrayerMilestone.DHUHR,
            PrayerMilestone.MAGHRIB
        )
    ),
    FIVE_ALL(
        labelAr = "٥ أذانات (الفجر، الظهر، العصر، المغرب، العشاء)",
        triggeredMilestones = setOf(
            PrayerMilestone.FAJR,
            PrayerMilestone.DHUHR,
            PrayerMilestone.ASR,
            PrayerMilestone.MAGHRIB,
            PrayerMilestone.ISHA
        )
    )
}

data class GeoCoordinates(
    val latitude: Double,
    val longitude: Double
) {
    init {
        require(latitude in -90.0..90.0) { "Latitude out of range: $latitude" }
        require(longitude in -180.0..180.0) { "Longitude out of range: $longitude" }
    }
}

data class PrayerOffsets(
    val minutesByMilestone: Map<PrayerMilestone, Int> = emptyMap()
) {
    fun offsetMinutes(milestone: PrayerMilestone): Int =
        (minutesByMilestone[milestone] ?: 0).coerceIn(MIN_OFFSET_MINUTES, MAX_OFFSET_MINUTES)

    fun withOffset(milestone: PrayerMilestone, minutes: Int): PrayerOffsets =
        copy(
            minutesByMilestone = minutesByMilestone + (
                milestone to minutes.coerceIn(MIN_OFFSET_MINUTES, MAX_OFFSET_MINUTES)
                )
        )

    companion object {
        const val MIN_OFFSET_MINUTES = -30
        const val MAX_OFFSET_MINUTES = 30
    }
}

data class DailyPrayerSchedule(
    val date: LocalDate,
    val zoneId: ZoneId,
    val method: CalculationMethod,
    val adhanTriggerMode: AdhanTriggerMode,
    val milestones: Map<PrayerMilestone, ZonedDateTime>
) {
    fun timeOf(milestone: PrayerMilestone): ZonedDateTime =
        requireNotNull(milestones[milestone]) { "Missing milestone: $milestone" }

    fun orderedAdhanTriggers(): List<Pair<PrayerMilestone, ZonedDateTime>> =
        PrayerMilestone.entries
            .filter { it in adhanTriggerMode.triggeredMilestones }
            .map { it to timeOf(it) }
            .sortedBy { it.second }

    fun nextAdhanAfter(
        now: ZonedDateTime,
        tomorrowSchedule: DailyPrayerSchedule? = null
    ): Pair<PrayerMilestone, ZonedDateTime>? {
        val todayNext = orderedAdhanTriggers().firstOrNull { it.second.isAfter(now) }
        if (todayNext != null) return todayNext
        return tomorrowSchedule?.orderedAdhanTriggers()?.firstOrNull { it.second.isAfter(now) }
    }

    /**
     * The next of [visibleMilestones], whether or not it triggers an Adhan. [yesterdaySchedule] matters
     * just after 12:00 AM, when last night's Islamic Midnight can still be ahead.
     */
    fun nextMilestoneAfter(
        now: ZonedDateTime,
        visibleMilestones: Collection<PrayerMilestone>,
        yesterdaySchedule: DailyPrayerSchedule? = null,
        tomorrowSchedule: DailyPrayerSchedule? = null
    ): Pair<PrayerMilestone, ZonedDateTime>? =
        listOfNotNull(yesterdaySchedule, this, tomorrowSchedule)
            .flatMap { schedule -> visibleMilestones.map { it to schedule.timeOf(it) } }
            .filter { it.second.isAfter(now) }
            .minByOrNull { it.second }
}
