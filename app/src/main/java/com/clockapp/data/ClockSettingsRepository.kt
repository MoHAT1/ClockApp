package com.clockapp.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.clockapp.domain.city.CityCatalog
import com.clockapp.domain.dua.DuaId
import com.clockapp.domain.hijri.HijriCalendarEngine
import com.clockapp.domain.model.DisplayOrientation
import com.clockapp.domain.model.NumeralScript
import com.clockapp.domain.model.ScreenLayout
import com.clockapp.domain.model.ThemePaletteId
import com.clockapp.domain.prayer.AdhanTriggerMode
import com.clockapp.domain.prayer.CalculationMethod
import com.clockapp.domain.prayer.PrayerMilestone
import com.clockapp.domain.prayer.PrayerOffsets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.clockSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "clock_settings")

class ClockSettingsRepository(private val context: Context) {

    val settingsFlow: Flow<ClockSettings> = context.clockSettingsDataStore.data.map { prefs ->
        decodeSettings(prefs)
    }

    suspend fun currentSettings(): ClockSettings = settingsFlow.first()

    suspend fun update(transform: (ClockSettings) -> ClockSettings) {
        context.clockSettingsDataStore.edit { prefs ->
            val updated = transform(decodeSettings(prefs))
            encodeSettings(prefs, updated)
        }
    }

    private fun decodeSettings(prefs: Preferences): ClockSettings {
        val offsetsMap = buildMap<PrayerMilestone, Int> {
            for (milestone in PrayerMilestone.entries) {
                val value = prefs[offsetKey(milestone)]
                if (value != null && value != 0) {
                    put(milestone, value)
                }
            }
        }
        val enabledDuaNames = prefs[Keys.ENABLED_SCHEDULED_DUAS]
        val enabledDuas = if (enabledDuaNames == null) {
            DuaId.defaultScheduledEnabled
        } else {
            enabledDuaNames.mapNotNull { name -> runCatching { DuaId.valueOf(name) }.getOrNull() }.toSet()
        }
        val selectedDuaReciters = buildMap<DuaId, String> {
            for (duaId in DuaId.entries) {
                val reciterId = prefs[duaReciterKey(duaId)]?.trim()
                if (reciterId != null && ClockSettings.isDuaReciterAvailable(duaId, reciterId)) {
                    put(duaId, reciterId)
                }
            }
        }

        return ClockSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            selectedCityId = prefs[Keys.SELECTED_CITY_ID] ?: CityCatalog.defaultCity.id,
            useCustomLocation = prefs[Keys.USE_CUSTOM_LOCATION] ?: false,
            customCityNameAr = prefs[Keys.CUSTOM_CITY_NAME] ?: "موقع مخصص",
            customLatitude = prefs[Keys.CUSTOM_LAT] ?: CityCatalog.defaultCity.latitude,
            customLongitude = prefs[Keys.CUSTOM_LON] ?: CityCatalog.defaultCity.longitude,
            customTimezoneId = prefs[Keys.CUSTOM_TZ] ?: CityCatalog.defaultCity.timezoneId,
            calculationMethod = enumOrDefault(prefs[Keys.CALCULATION_METHOD], CalculationMethod.LEVA_QOM),
            adhanTriggerMode = enumOrDefault(prefs[Keys.ADHAN_TRIGGER_MODE], AdhanTriggerMode.THREE_SHIA),
            prayerOffsets = PrayerOffsets(offsetsMap),
            showOptionalMilestones = prefs[Keys.SHOW_OPTIONAL_MILESTONES] ?: false,
            hijriOffsetDays = (prefs[Keys.HIJRI_OFFSET_DAYS] ?: 0).coerceIn(
                HijriCalendarEngine.MIN_OFFSET_DAYS,
                HijriCalendarEngine.MAX_OFFSET_DAYS
            ),
            screenLayout = enumOrDefault(prefs[Keys.SCREEN_LAYOUT], ScreenLayout.DASHBOARD),
            displayOrientation = enumOrDefault(prefs[Keys.DISPLAY_ORIENTATION], DisplayOrientation.HORIZONTAL_0),
            numeralScript = enumOrDefault(prefs[Keys.NUMERAL_SCRIPT], NumeralScript.EASTERN_ARABIC),
            use24HourFormat = prefs[Keys.USE_24H] ?: false,
            showSeconds = prefs[Keys.SHOW_SECONDS] ?: true,
            analogSweepSeconds = prefs[Keys.ANALOG_SWEEP] ?: true,
            paletteId = enumOrDefault(prefs[Keys.PALETTE_ID], ThemePaletteId.DYNAMIC_SKY),
            occasionTintEnabled = prefs[Keys.OCCASION_TINT_ENABLED] ?: true,
            nightDimmingEnabled = prefs[Keys.NIGHT_DIMMING_ENABLED] ?: false,
            nightDimmingStartHour = prefs[Keys.NIGHT_DIMMING_START_HOUR] ?: 23,
            nightDimmingEndHour = prefs[Keys.NIGHT_DIMMING_END_HOUR] ?: 5,
            nightDimmingOpacity = prefs[Keys.NIGHT_DIMMING_OPACITY] ?: 0.65f,
            autoLaunchOnBoot = prefs[Keys.AUTO_LAUNCH_ON_BOOT] ?: false,
            backgroundAdhanEnabled = prefs[Keys.BACKGROUND_ADHAN_ENABLED] ?: true,
            floatingAdhanBannerEnabled = prefs[Keys.FLOATING_ADHAN_BANNER] ?: false,
            adhanVolume = prefs[Keys.ADHAN_VOLUME] ?: 0.90f,
            useSeparateFajrAdhan = prefs[Keys.USE_SEPARATE_FAJR_ADHAN] ?: false,
            fajrAdhanVolume = prefs[Keys.FAJR_ADHAN_VOLUME] ?: 0.70f,
            selectedAdhanId = prefs[Keys.SELECTED_ADHAN_ID] ?: ClockSettings.DEFAULT_ADHAN_ID,
            selectedFajrAdhanId = prefs[Keys.SELECTED_FAJR_ADHAN_ID] ?: ClockSettings.DEFAULT_FAJR_ADHAN_ID,
            duaVolume = prefs[Keys.DUA_VOLUME] ?: 0.60f,
            muted = prefs[Keys.MUTED] ?: false,
            enabledScheduledDuas = enabledDuas,
            selectedDuaReciters = selectedDuaReciters,
            postAdhanDuaEnabled = prefs[Keys.POST_ADHAN_DUA_ENABLED] ?: false,
            rotationEnabled = prefs[Keys.ROTATION_ENABLED] ?: true,
            rotationIntervalHours = prefs[Keys.ROTATION_INTERVAL_HOURS] ?: 2,
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: true,
            quietHoursStartHour = prefs[Keys.QUIET_HOURS_START_HOUR] ?: 23,
            ramadanNightsException = prefs[Keys.RAMADAN_NIGHTS_EXCEPTION] ?: false,
            streamCatalogUrl = prefs[Keys.STREAM_CATALOG_URL]?.takeIf { it.isNotBlank() }
                ?: ClockSettings.DEFAULT_STREAM_CATALOG_URL
        )
    }

    private fun encodeSettings(prefs: MutablePreferences, s: ClockSettings) {
        prefs[Keys.ONBOARDING_COMPLETED] = s.onboardingCompleted
        prefs[Keys.SELECTED_CITY_ID] = s.selectedCityId
        prefs[Keys.USE_CUSTOM_LOCATION] = s.useCustomLocation
        prefs[Keys.CUSTOM_CITY_NAME] = s.customCityNameAr
        prefs[Keys.CUSTOM_LAT] = s.customLatitude
        prefs[Keys.CUSTOM_LON] = s.customLongitude
        prefs[Keys.CUSTOM_TZ] = s.customTimezoneId
        prefs[Keys.CALCULATION_METHOD] = s.calculationMethod.name
        prefs[Keys.ADHAN_TRIGGER_MODE] = s.adhanTriggerMode.name
        for (milestone in PrayerMilestone.entries) {
            prefs[offsetKey(milestone)] = s.prayerOffsets.offsetMinutes(milestone)
        }
        prefs[Keys.SHOW_OPTIONAL_MILESTONES] = s.showOptionalMilestones
        prefs[Keys.HIJRI_OFFSET_DAYS] = s.hijriOffsetDays.coerceIn(
            HijriCalendarEngine.MIN_OFFSET_DAYS,
            HijriCalendarEngine.MAX_OFFSET_DAYS
        )
        prefs[Keys.SCREEN_LAYOUT] = s.screenLayout.name
        prefs[Keys.DISPLAY_ORIENTATION] = s.displayOrientation.name
        prefs[Keys.NUMERAL_SCRIPT] = s.numeralScript.name
        prefs[Keys.USE_24H] = s.use24HourFormat
        prefs[Keys.SHOW_SECONDS] = s.showSeconds
        prefs[Keys.ANALOG_SWEEP] = s.analogSweepSeconds
        prefs[Keys.PALETTE_ID] = s.paletteId.name
        prefs[Keys.OCCASION_TINT_ENABLED] = s.occasionTintEnabled
        prefs[Keys.NIGHT_DIMMING_ENABLED] = s.nightDimmingEnabled
        prefs[Keys.NIGHT_DIMMING_START_HOUR] = s.nightDimmingStartHour
        prefs[Keys.NIGHT_DIMMING_END_HOUR] = s.nightDimmingEndHour
        prefs[Keys.NIGHT_DIMMING_OPACITY] = s.nightDimmingOpacity
        prefs[Keys.AUTO_LAUNCH_ON_BOOT] = s.autoLaunchOnBoot
        prefs[Keys.BACKGROUND_ADHAN_ENABLED] = s.backgroundAdhanEnabled
        prefs[Keys.FLOATING_ADHAN_BANNER] = s.floatingAdhanBannerEnabled
        prefs[Keys.ADHAN_VOLUME] = s.adhanVolume.coerceIn(0f, 1f)
        prefs[Keys.USE_SEPARATE_FAJR_ADHAN] = s.useSeparateFajrAdhan
        prefs[Keys.FAJR_ADHAN_VOLUME] = s.fajrAdhanVolume.coerceIn(0f, 1f)
        prefs[Keys.SELECTED_ADHAN_ID] = s.selectedAdhanId
        prefs[Keys.SELECTED_FAJR_ADHAN_ID] = s.selectedFajrAdhanId
        prefs[Keys.DUA_VOLUME] = s.duaVolume.coerceIn(0f, 1f)
        prefs[Keys.MUTED] = s.muted
        prefs[Keys.ENABLED_SCHEDULED_DUAS] = s.enabledScheduledDuas.map { it.name }.toSet()
        for (duaId in DuaId.entries) {
            val reciterId = s.selectedDuaReciters[duaId]?.takeIf { ClockSettings.isDuaReciterAvailable(duaId, it) }
            if (reciterId == null) {
                prefs.remove(duaReciterKey(duaId))
            } else {
                prefs[duaReciterKey(duaId)] = reciterId
            }
        }
        prefs[Keys.POST_ADHAN_DUA_ENABLED] = s.postAdhanDuaEnabled
        prefs[Keys.ROTATION_ENABLED] = s.rotationEnabled
        prefs[Keys.ROTATION_INTERVAL_HOURS] = s.rotationIntervalHours.coerceIn(1, 6)
        prefs[Keys.QUIET_HOURS_ENABLED] = s.quietHoursEnabled
        prefs[Keys.QUIET_HOURS_START_HOUR] = s.quietHoursStartHour.coerceIn(0, 23)
        prefs[Keys.RAMADAN_NIGHTS_EXCEPTION] = s.ramadanNightsException
        prefs[Keys.STREAM_CATALOG_URL] = s.streamCatalogUrl.trim()
    }

    private fun offsetKey(milestone: PrayerMilestone) = intPreferencesKey("prayer_offset_${milestone.name}")

    private fun duaReciterKey(duaId: DuaId) = stringPreferencesKey("dua_reciter_${duaId.name}")

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T =
        if (raw == null) default else runCatching { enumValueOf<T>(raw) }.getOrDefault(default)

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SELECTED_CITY_ID = stringPreferencesKey("selected_city_id")
        val USE_CUSTOM_LOCATION = booleanPreferencesKey("use_custom_location")
        val CUSTOM_CITY_NAME = stringPreferencesKey("custom_city_name")
        val CUSTOM_LAT = doublePreferencesKey("custom_lat")
        val CUSTOM_LON = doublePreferencesKey("custom_lon")
        val CUSTOM_TZ = stringPreferencesKey("custom_tz")
        val CALCULATION_METHOD = stringPreferencesKey("calculation_method")
        val ADHAN_TRIGGER_MODE = stringPreferencesKey("adhan_trigger_mode")
        val SHOW_OPTIONAL_MILESTONES = booleanPreferencesKey("show_optional_milestones")
        // Renamed when month starts moved to crescent visibility: offsets saved before that corrected
        // the old Umm al-Qura dates and would now shift a correct date.
        val HIJRI_OFFSET_DAYS = intPreferencesKey("hijri_offset_days_crescent")
        val SCREEN_LAYOUT = stringPreferencesKey("screen_layout")
        val DISPLAY_ORIENTATION = stringPreferencesKey("display_orientation")
        val NUMERAL_SCRIPT = stringPreferencesKey("numeral_script")
        val USE_24H = booleanPreferencesKey("use_24h")
        val SHOW_SECONDS = booleanPreferencesKey("show_seconds")
        val ANALOG_SWEEP = booleanPreferencesKey("analog_sweep")
        // Renamed when the dynamic sky theme became the default: every install had already saved the
        // old default, so reading it would have kept them all on the fixed dark colors.
        val PALETTE_ID = stringPreferencesKey("theme_palette_id")
        val OCCASION_TINT_ENABLED = booleanPreferencesKey("occasion_tint_enabled")
        val NIGHT_DIMMING_ENABLED = booleanPreferencesKey("night_dimming_enabled")
        val NIGHT_DIMMING_START_HOUR = intPreferencesKey("night_dimming_start_hour")
        val NIGHT_DIMMING_END_HOUR = intPreferencesKey("night_dimming_end_hour")
        val NIGHT_DIMMING_OPACITY = floatPreferencesKey("night_dimming_opacity")
        val AUTO_LAUNCH_ON_BOOT = booleanPreferencesKey("auto_launch_on_boot")
        val BACKGROUND_ADHAN_ENABLED = booleanPreferencesKey("background_adhan_enabled")
        val FLOATING_ADHAN_BANNER = booleanPreferencesKey("floating_adhan_banner")
        val ADHAN_VOLUME = floatPreferencesKey("adhan_volume")
        val USE_SEPARATE_FAJR_ADHAN = booleanPreferencesKey("use_separate_fajr_adhan")
        val FAJR_ADHAN_VOLUME = floatPreferencesKey("fajr_adhan_volume")
        val SELECTED_ADHAN_ID = stringPreferencesKey("selected_adhan_id")
        val SELECTED_FAJR_ADHAN_ID = stringPreferencesKey("selected_fajr_adhan_id")
        val DUA_VOLUME = floatPreferencesKey("dua_volume")
        val MUTED = booleanPreferencesKey("muted")
        val ENABLED_SCHEDULED_DUAS = stringSetPreferencesKey("enabled_scheduled_duas")
        val POST_ADHAN_DUA_ENABLED = booleanPreferencesKey("post_adhan_dua_enabled")
        val ROTATION_ENABLED = booleanPreferencesKey("rotation_enabled")
        val ROTATION_INTERVAL_HOURS = intPreferencesKey("rotation_interval_hours")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_HOURS_START_HOUR = intPreferencesKey("quiet_hours_start_hour")
        val RAMADAN_NIGHTS_EXCEPTION = booleanPreferencesKey("ramadan_nights_exception")
        val STREAM_CATALOG_URL = stringPreferencesKey("stream_catalog_url")
    }
}
