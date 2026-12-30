package com.clockapp.data

import com.clockapp.domain.city.City
import com.clockapp.domain.city.CityCatalog
import com.clockapp.domain.dua.DuaId
import com.clockapp.domain.dua.DuaSchedulerConfig
import com.clockapp.domain.hijri.HijriCalendarEngine
import com.clockapp.domain.model.DisplayOrientation
import com.clockapp.domain.model.NumeralScript
import com.clockapp.domain.model.ScreenLayout
import com.clockapp.domain.model.ThemePaletteId
import com.clockapp.domain.prayer.AdhanTriggerMode
import com.clockapp.domain.prayer.CalculationMethod
import com.clockapp.domain.prayer.DailyPrayerSchedule
import com.clockapp.domain.prayer.GeoCoordinates
import com.clockapp.domain.prayer.JafariPrayerCalculator
import com.clockapp.domain.prayer.PrayerMilestone
import com.clockapp.domain.prayer.PrayerOffsets
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class ClockSettings(
    // First-run & location
    val onboardingCompleted: Boolean = false,
    val selectedCityId: String = CityCatalog.defaultCity.id,
    val useCustomLocation: Boolean = false,
    val customCityNameAr: String = "موقع مخصص",
    val customLatitude: Double = CityCatalog.defaultCity.latitude,
    val customLongitude: Double = CityCatalog.defaultCity.longitude,
    val customTimezoneId: String = CityCatalog.defaultCity.timezoneId,

    // Prayer & Hijri
    val calculationMethod: CalculationMethod = CalculationMethod.LEVA_QOM,
    val adhanTriggerMode: AdhanTriggerMode = AdhanTriggerMode.THREE_SHIA,
    val prayerOffsets: PrayerOffsets = PrayerOffsets(),
    val showOptionalMilestones: Boolean = false,
    val hijriOffsetDays: Int = 0,

    // Clock, layout, orientation & theme
    val screenLayout: ScreenLayout = ScreenLayout.DASHBOARD,
    val displayOrientation: DisplayOrientation = DisplayOrientation.HORIZONTAL_0,
    val numeralScript: NumeralScript = NumeralScript.EASTERN_ARABIC,
    val use24HourFormat: Boolean = false,
    val showSeconds: Boolean = true,
    val analogSweepSeconds: Boolean = true,
    val paletteId: ThemePaletteId = ThemePaletteId.DYNAMIC_SKY,
    val occasionTintEnabled: Boolean = true,

    // Always-on display & boot
    val nightDimmingEnabled: Boolean = false,
    val nightDimmingStartHour: Int = 23,
    val nightDimmingEndHour: Int = 5,
    val nightDimmingOpacity: Float = 0.65f,
    val autoLaunchOnBoot: Boolean = false,

    // Background Adhan & Audio
    val backgroundAdhanEnabled: Boolean = true,
    val floatingAdhanBannerEnabled: Boolean = false,
    val adhanVolume: Float = 0.90f,
    val useSeparateFajrAdhan: Boolean = false,
    val fajrAdhanVolume: Float = 0.70f,
    val selectedAdhanId: String = DEFAULT_ADHAN_ID,
    val selectedFajrAdhanId: String = DEFAULT_FAJR_ADHAN_ID,
    val duaVolume: Float = 0.60f,
    val muted: Boolean = false,

    // Du'a schedule & Stream Catalog
    val enabledScheduledDuas: Set<DuaId> = DuaId.defaultScheduledEnabled,
    val selectedDuaReciters: Map<DuaId, String> = emptyMap(),
    val postAdhanDuaEnabled: Boolean = false,
    val rotationEnabled: Boolean = true,
    val rotationIntervalHours: Int = 2,
    val quietHoursEnabled: Boolean = true,
    val quietHoursStartHour: Int = 23,
    val ramadanNightsException: Boolean = false,
    val streamCatalogUrl: String = DEFAULT_STREAM_CATALOG_URL
) {
    val activeCity: City
        get() = if (useCustomLocation) {
            City(
                id = "custom",
                nameAr = customCityNameAr.ifBlank { "موقع مخصص" },
                countryAr = "",
                latitude = customLatitude.coerceIn(-90.0, 90.0),
                longitude = customLongitude.coerceIn(-180.0, 180.0),
                timezoneId = runCatching { ZoneId.of(customTimezoneId).id }.getOrDefault(ZoneId.systemDefault().id)
            )
        } else {
            CityCatalog.findById(selectedCityId) ?: CityCatalog.defaultCity
        }

    val activeCoordinates: GeoCoordinates get() = activeCity.coordinates
    val activeZoneId: ZoneId get() = activeCity.zoneId

    fun calculateScheduleFor(date: LocalDate): DailyPrayerSchedule =
        JafariPrayerCalculator.calculate(
            date = date,
            coordinates = activeCoordinates,
            zoneId = activeZoneId,
            method = calculationMethod,
            offsets = prayerOffsets,
            adhanTriggerMode = adhanTriggerMode
        )

    fun withDetectedLocation(detected: DetectedLocation): ClockSettings =
        if (detected.matchedCatalogCity != null) {
            copy(
                selectedCityId = detected.matchedCatalogCity.id,
                useCustomLocation = false
            )
        } else {
            copy(
                useCustomLocation = true,
                customCityNameAr = detected.cityName,
                customLatitude = detected.latitude,
                customLongitude = detected.longitude,
                customTimezoneId = detected.timezoneId
            )
        }

    fun visibleMilestones(showRamadanImsak: Boolean): List<PrayerMilestone> =
        PrayerMilestone.entries.filter { milestone ->
            milestone.defaultDisplayed ||
                showOptionalMilestones ||
                (milestone == PrayerMilestone.IMSAK && showRamadanImsak) ||
                milestone in adhanTriggerMode.triggeredMilestones
        }

    fun withAdjustedHijriOffset(delta: Int): ClockSettings =
        copy(
            hijriOffsetDays = (hijriOffsetDays + delta).coerceIn(
                HijriCalendarEngine.MIN_OFFSET_DAYS,
                HijriCalendarEngine.MAX_OFFSET_DAYS
            )
        )

    fun selectedReciterFor(duaId: DuaId): String =
        selectedDuaReciters[duaId]
            ?.takeIf { isDuaReciterAvailable(duaId, it) }
            ?: defaultReciterFor(duaId)

    fun withDuaReciter(duaId: DuaId, reciterId: String): ClockSettings {
        val cleaned = reciterId.trim()
        val updated = if (cleaned.isEmpty()) {
            selectedDuaReciters - duaId
        } else {
            selectedDuaReciters + (duaId to cleaned)
        }
        return copy(selectedDuaReciters = updated)
    }

    fun toDuaSchedulerConfig(): DuaSchedulerConfig = DuaSchedulerConfig(
        enabledScheduledDuas = enabledScheduledDuas,
        postAdhanDuaEnabled = postAdhanDuaEnabled,
        rotationEnabled = rotationEnabled,
        rotationPool = DuaId.defaultRotationPool,
        rotationIntervalHours = rotationIntervalHours.coerceIn(1, 6),
        quietHoursEnabled = quietHoursEnabled,
        quietHoursStart = LocalTime.of(quietHoursStartHour.coerceIn(0, 23), 0),
        ramadanNightsException = ramadanNightsException
    )

    companion object {
        const val DEFAULT_ADHAN_ID = "adhan_abdulhai_qambar"
        const val DEFAULT_FAJR_ADHAN_ID = "adhan_abazar"
        const val STREAM_RECITER_PREFIX = "stream:"

        /** Catalog hosted next to the recordings, so audio works without typing any URL. */
        const val DEFAULT_STREAM_CATALOG_URL =
            "https://raw.githubusercontent.com/MoHAT1/dua-audio/main/stream_catalog.json"

        private const val DEFAULT_DUA_RECITER_ID = "abazar"
        private val DUA_RECITERS = setOf("abazar", "maytham_altammar", "hussain_ghareeb", "abdulhai_qambar")

        /** Named reciters with no known recording of a given Du'a; never offered, and saved picks revert to default. */
        private val UNAVAILABLE_DUA_RECITERS: Map<DuaId, Set<String>> = mapOf(
            DuaId.ZIYARAT_ASHURA to setOf("abazar"),
            DuaId.HADITH_AL_KISA to setOf("maytham_altammar"),
            DuaId.DUA_MASHLOOL to setOf("maytham_altammar"),
            DuaId.ZIYARAT_AL_YASIN to setOf("maytham_altammar"),
            DuaId.DUA_YASTASHIR to setOf("abdulhai_qambar")
        )

        /** The reciter bundled for offline playback, or the first named reciter when nothing is bundled. */
        fun defaultReciterFor(duaId: DuaId): String = duaId.bundledReciterId ?: DEFAULT_DUA_RECITER_ID

        fun isDuaReciterAvailable(duaId: DuaId, reciterId: String): Boolean =
            reciterId.startsWith(STREAM_RECITER_PREFIX) ||
                reciterId == duaId.bundledReciterId ||
                (reciterId in DUA_RECITERS && reciterId !in UNAVAILABLE_DUA_RECITERS[duaId].orEmpty())
    }
}
