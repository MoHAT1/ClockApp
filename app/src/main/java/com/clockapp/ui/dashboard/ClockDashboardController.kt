package com.clockapp.ui.dashboard

import android.content.Context
import com.clockapp.AppContainer
import com.clockapp.adhan.AdhanPlaybackService
import com.clockapp.audio.AdhanChoice
import com.clockapp.audio.ClockAudioEngine
import com.clockapp.audio.DuaReciterChoice
import com.clockapp.audio.DuaRequest
import com.clockapp.audio.PlaybackState
import com.clockapp.data.CatalogSyncStatus
import com.clockapp.data.ClockSettings
import com.clockapp.data.DuaReadingText
import com.clockapp.data.StreamCatalog
import com.clockapp.domain.dua.DuaId
import com.clockapp.domain.dua.DuaScheduler
import com.clockapp.domain.hijri.HijriCalendarEngine
import com.clockapp.domain.hijri.LiturgicalContext
import com.clockapp.domain.prayer.AdhanTriggerMode
import com.clockapp.domain.prayer.CalculationMethod
import com.clockapp.domain.prayer.DailyPrayerSchedule
import com.clockapp.domain.prayer.GeoCoordinates
import com.clockapp.domain.prayer.PrayerMilestone
import com.clockapp.domain.prayer.PrayerOffsets
import com.clockapp.ui.theme.DynamicSky
import com.clockapp.ui.theme.SkyScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

data class ClockDashboardUiState(
    val settingsLoaded: Boolean = false,
    val settings: ClockSettings = ClockSettings(),
    val now: ZonedDateTime = ZonedDateTime.now(),
    val todaySchedule: DailyPrayerSchedule? = null,
    val nextAdhanMilestone: PrayerMilestone? = null,
    val nextMilestone: PrayerMilestone? = null,
    val nextMilestoneCountdown: Duration = Duration.ZERO,
    val liturgicalContext: LiturgicalContext? = null,
    val playbackState: PlaybackState = PlaybackState.Idle(),
    val activeDuaText: DuaReadingText? = null,
    val skyScene: SkyScene? = null,
    val isNightDimmingActive: Boolean = false,
    val isNightDimmingPreview: Boolean = false,
    val streamCatalog: StreamCatalog = StreamCatalog(),
    val availableAdhans: List<AdhanChoice> = ClockAudioEngine.bundledAdhans,
    val catalogSyncStatus: CatalogSyncStatus = CatalogSyncStatus.Idle,
    val audioCacheBytes: Long = 0L
)

private data class ScheduleCacheKey(
    val date: LocalDate,
    val coordinates: GeoCoordinates,
    val zoneId: ZoneId,
    val method: CalculationMethod,
    val triggerMode: AdhanTriggerMode,
    val offsets: PrayerOffsets
)

class ClockDashboardController(
    private val appContext: Context,
    private val container: AppContainer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(ClockDashboardUiState())
    val uiState: StateFlow<ClockDashboardUiState> = _uiState.asStateFlow()

    val isAdhanActive: Boolean
        get() = _uiState.value.playbackState is PlaybackState.Adhan

    val canScheduleExactAlarms: Boolean
        get() = container.adhanAlarmScheduler.canScheduleExactAlarms()

    private var cachedKey: ScheduleCacheKey? = null
    private var cachedYesterdaySchedule: DailyPrayerSchedule? = null
    private var cachedTodaySchedule: DailyPrayerSchedule? = null
    private var cachedTomorrowSchedule: DailyPrayerSchedule? = null

    private var lastMinuteEvaluated: Long = -1L
    private var firedScheduledDuasDate: LocalDate? = null
    private val firedScheduledDuasToday = mutableSetOf<DuaId>()
    private var lastRotationPlayedAt: ZonedDateTime? = null
    private var lastRotationIndex: Int = -1
    private var lastSyncedCatalogUrl: String = ""
    private var dimmingPreviewJob: Job? = null
    private var skyPreviewJob: Job? = null
    private var cachedSkyScene: SkyScene? = null
    private var cachedSkyMinute: Long = -1L

    init {
        observeSettings()
        observeAudioState()
        observeStreamCatalog()
        refreshCacheUsage()
        startClockTicker()
    }

    private fun observeSettings() {
        scope.launch {
            container.settingsRepository.settingsFlow.collectLatest { settings ->
                _uiState.update { it.copy(settingsLoaded = true, settings = settings) }
                if (settings.onboardingCompleted) {
                    container.adhanAlarmScheduler.scheduleNext(settings)
                }
                recomputeScheduleIfNeeded(ZonedDateTime.now(settings.activeZoneId), settings)

                val trimmedUrl = settings.streamCatalogUrl.trim()
                if (trimmedUrl.isNotEmpty() && trimmedUrl != lastSyncedCatalogUrl) {
                    lastSyncedCatalogUrl = trimmedUrl
                    scope.launch(Dispatchers.IO) {
                        val refreshed = container.streamCatalogRepository.refreshFromUrl(trimmedUrl)
                        if (refreshed) container.audioEngine.retryFailedStreams()
                    }
                } else if (trimmedUrl.isEmpty() && lastSyncedCatalogUrl.isNotEmpty()) {
                    lastSyncedCatalogUrl = ""
                    scope.launch(Dispatchers.IO) {
                        container.streamCatalogRepository.clearCatalog()
                    }
                }
            }
        }
    }

    private fun observeAudioState() {
        scope.launch {
            container.audioEngine.playbackState.collectLatest { playback ->
                val text = (playback as? PlaybackState.Dua)?.let { dua ->
                    container.duaTextRepository.getReadingText(
                        duaId = dua.audio.id,
                        streamEntry = dua.audio.streamEntry,
                        fallbackAssetKey = dua.audio.bundledRawName
                    )
                }
                _uiState.update { it.copy(playbackState = playback, activeDuaText = text) }
            }
        }
        // Post-Adhan Du'a runs ONLY in foreground after a real Adhan ends naturally, respecting Quiet Hours.
        scope.launch {
            container.audioEngine.adhanFinished.collect { finished ->
                if (finished.eligibleForPostAdhanDua && container.isForegroundActivityVisible) {
                    enqueuePostAdhanDuaIfEnabled()
                }
            }
        }
    }

    private fun enqueuePostAdhanDuaIfEnabled() {
        val settings = _uiState.value.settings
        if (!settings.postAdhanDuaEnabled) return
        val now = ZonedDateTime.now(settings.activeZoneId)
        val schedule = cachedTodaySchedule?.takeIf { it.date == now.toLocalDate() }
            ?: settings.calculateScheduleFor(now.toLocalDate())
        val todayFajr = schedule.timeOf(PrayerMilestone.FAJR)
        DuaScheduler.postAdhanDuaIfEnabled(
            now = now,
            fajrTime = todayFajr,
            config = settings.toDuaSchedulerConfig()
        )?.let { postAdhanSlot ->
            container.audioEngine.enqueueDua(postAdhanSlot)
        }
    }

    private fun observeStreamCatalog() {
        scope.launch {
            container.streamCatalogRepository.catalog.collectLatest { catalog ->
                _uiState.update {
                    it.copy(
                        streamCatalog = catalog,
                        availableAdhans = container.audioEngine.availableAdhans(catalog)
                    )
                }
            }
        }
        scope.launch {
            container.streamCatalogRepository.syncStatus.collectLatest { status ->
                _uiState.update { it.copy(catalogSyncStatus = status) }
            }
        }
    }

    private fun startClockTicker() {
        scope.launch {
            while (isActive) {
                val snapshot = _uiState.value
                val settings = snapshot.settings
                val now = ZonedDateTime.now(settings.activeZoneId)
                recomputeScheduleIfNeeded(now, settings)

                val todaySchedule = cachedTodaySchedule
                val tomorrowSchedule = cachedTomorrowSchedule

                if (todaySchedule != null) {
                    val nextAdhan = todaySchedule.nextAdhanAfter(now, tomorrowSchedule)
                    val litCtx = HijriCalendarEngine.resolveContext(
                        now = now,
                        todayMaghrib = todaySchedule.timeOf(PrayerMilestone.MAGHRIB),
                        hijriOffsetDays = settings.hijriOffsetDays,
                        coordinates = settings.activeCoordinates
                    )
                    val nextMilestone = todaySchedule.nextMilestoneAfter(
                        now = now,
                        visibleMilestones = settings.visibleMilestones(litCtx.showRamadanImsak),
                        yesterdaySchedule = cachedYesterdaySchedule,
                        tomorrowSchedule = tomorrowSchedule
                    )
                    val dimmingScheduled = NightDimmingPolicy.isDimmingActive(
                        nowTime = now.toLocalTime(),
                        enabled = settings.nightDimmingEnabled,
                        startHour = settings.nightDimmingStartHour,
                        endHour = settings.nightDimmingEndHour
                    )

                    _uiState.update { state ->
                        state.copy(
                            now = now,
                            todaySchedule = todaySchedule,
                            nextAdhanMilestone = nextAdhan?.first,
                            nextMilestone = nextMilestone?.first,
                            nextMilestoneCountdown = nextMilestone?.let { Duration.between(now, it.second) }
                                ?: Duration.ZERO,
                            liturgicalContext = litCtx,
                            skyScene = if (skyPreviewJob?.isActive == true) state.skyScene else skySceneAt(now),
                            isNightDimmingActive = dimmingScheduled || state.isNightDimmingPreview
                        )
                    }

                    // Never trigger Adhan or Du'a before DataStore loads or during first-run Onboarding
                    if (snapshot.settingsLoaded && settings.onboardingCompleted) {
                        if (lastRotationPlayedAt == null) {
                            lastRotationPlayedAt = now
                        }
                        evaluateForegroundAdhanTrigger(now, todaySchedule)

                        val epochMinute = now.toEpochSecond() / 60L
                        if (epochMinute != lastMinuteEvaluated) {
                            lastMinuteEvaluated = epochMinute
                            evaluateForegroundDuaTriggers(now, todaySchedule, tomorrowSchedule, litCtx, settings)
                        }
                    }
                }

                val tickDelay = if (settings.analogSweepSeconds && settings.showSeconds) {
                    100L
                } else {
                    500L
                }
                delay(tickDelay)
            }
        }
    }

    private fun recomputeScheduleIfNeeded(now: ZonedDateTime, settings: ClockSettings) {
        val today = now.toLocalDate()
        val key = ScheduleCacheKey(
            date = today,
            coordinates = settings.activeCoordinates,
            zoneId = settings.activeZoneId,
            method = settings.calculationMethod,
            triggerMode = settings.adhanTriggerMode,
            offsets = settings.prayerOffsets
        )
        if (cachedKey == key && cachedTodaySchedule != null) return

        cachedKey = key
        cachedSkyScene = null
        cachedYesterdaySchedule = settings.calculateScheduleFor(today.minusDays(1))
        cachedTodaySchedule = settings.calculateScheduleFor(today)
        cachedTomorrowSchedule = settings.calculateScheduleFor(today.plusDays(1))
    }

    /** The sky drifts slowly, so one scene per minute is enough. */
    private fun skySceneAt(now: ZonedDateTime): SkyScene? {
        val minute = now.toEpochSecond() / 60L
        if (cachedSkyScene == null || cachedSkyMinute != minute) {
            val schedules = cachedSchedules()
            cachedSkyScene = if (schedules.isEmpty()) null else DynamicSky.sceneAt(now, schedules)
            cachedSkyMinute = minute
        }
        return cachedSkyScene
    }

    private fun cachedSchedules(): List<DailyPrayerSchedule> =
        listOfNotNull(cachedYesterdaySchedule, cachedTodaySchedule, cachedTomorrowSchedule)

    /**
     * Checks foreground Adhan triggers at sub-second precision using the shared AdhanTriggerGuard
     * so an alarm-fired & dismissed Adhan never re-triggers and foreground-only mode has zero minute lag.
     */
    private fun evaluateForegroundAdhanTrigger(
        now: ZonedDateTime,
        todaySchedule: DailyPrayerSchedule
    ) {
        val today = now.toLocalDate()
        for ((milestone, triggerTime) in todaySchedule.orderedAdhanTriggers()) {
            val diffSec = Duration.between(triggerTime, now).seconds
            if (diffSec in 0..59 && container.adhanTriggerGuard.tryAcquire(today, milestone)) {
                if (_uiState.value.playbackState !is PlaybackState.Adhan) {
                    AdhanPlaybackService.start(appContext, milestone, isTest = false)
                }
                return
            }
        }
    }

    private fun evaluateForegroundDuaTriggers(
        now: ZonedDateTime,
        todaySchedule: DailyPrayerSchedule,
        tomorrowSchedule: DailyPrayerSchedule?,
        liturgicalContext: LiturgicalContext,
        settings: ClockSettings
    ) {
        val today = now.toLocalDate()
        if (firedScheduledDuasDate != today) {
            firedScheduledDuasDate = today
            firedScheduledDuasToday.clear()
        }

        if (_uiState.value.playbackState is PlaybackState.Adhan) return

        val duaConfig = settings.toDuaSchedulerConfig()
        val catalog = container.streamCatalogRepository.catalog.value

        // 1. Check Scheduled Du'as due within the current 2-minute trigger window
        val planned = DuaScheduler.planDailyScheduledDuas(todaySchedule, liturgicalContext, duaConfig)
        for (slot in planned) {
            if (slot.duaId in firedScheduledDuasToday) continue
            val deltaSec = Duration.between(slot.scheduledAt, now).seconds
            if (deltaSec in 0..119) {
                firedScheduledDuasToday.add(slot.duaId)
                container.audioEngine.enqueueDua(slot)
            }
        }

        // 2. Check periodic Rotation Pool (including newly added remote ROTATION_POOL entries)
        if (_uiState.value.playbackState is PlaybackState.Idle) {
            val rotation = DuaScheduler.selectNextRotationDua(
                now = now,
                lastRotationPlayedAt = lastRotationPlayedAt,
                lastRotationIndex = lastRotationIndex,
                schedule = todaySchedule,
                tomorrowSchedule = tomorrowSchedule,
                config = duaConfig
            )
            if (rotation != null) {
                val combined = catalog.combinedRotationEntries()
                val nextIndex = (lastRotationIndex + 1).mod(combined.size)
                val (duaId, remoteId) = combined[nextIndex]
                lastRotationPlayedAt = now
                lastRotationIndex = nextIndex
                container.audioEngine.enqueueDua(
                    slot = rotation.first.copy(duaId = duaId, remoteCatalogEntryId = remoteId),
                    onlyIfIdle = true
                )
            }
        }
    }

    // --- Quick Action Dock & Settings Commands ---

    fun toggleScreenLayout() = updateSettings { it.copy(screenLayout = it.screenLayout.toggle()) }
    fun cycleOrientation() = updateSettings { it.copy(displayOrientation = it.displayOrientation.next()) }
    fun toggleNumeralScript() = updateSettings { it.copy(numeralScript = it.numeralScript.toggle()) }
    fun adjustHijriOffset(delta: Int) = updateSettings { it.withAdjustedHijriOffset(delta) }
    fun toggleMute() = updateSettings { it.copy(muted = !it.muted) }

    fun togglePlayOrStartDua() =
        container.audioEngine.toggleDuaPlayPause(ifIdle = ::nextRotationDuaRequest)

    fun skipDua() =
        container.audioEngine.skipCurrentDua(ifQueueEmpty = ::nextRotationDuaRequest)

    private fun nextRotationDuaRequest(): DuaRequest? {
        val settings = _uiState.value.settings
        val catalog = container.streamCatalogRepository.catalog.value
        val combined = catalog.combinedRotationEntries()
        if (combined.isEmpty()) return null

        val currentId = (_uiState.value.playbackState as? PlaybackState.Dua)?.audio?.id
        var nextIndex = (lastRotationIndex + 1).mod(combined.size)
        if (combined.size > 1 && currentId != null) {
            val (candidateDua, candidateRemoteId) = combined[nextIndex]
            val matchesCurrent = candidateRemoteId == currentId ||
                (candidateRemoteId == null && candidateDua.id == currentId)
            if (matchesCurrent) {
                nextIndex = (nextIndex + 1).mod(combined.size)
            }
        }

        lastRotationIndex = nextIndex
        lastRotationPlayedAt = ZonedDateTime.now(settings.activeZoneId)
        val (duaId, remoteId) = combined[nextIndex]
        return DuaRequest(duaId = duaId, remoteCatalogEntryId = remoteId)
    }

    fun dismissAdhan() {
        val activeAdhan = _uiState.value.playbackState as? PlaybackState.Adhan
        if (activeAdhan != null && !activeAdhan.isTest) {
            val today = ZonedDateTime.now(_uiState.value.settings.activeZoneId).toLocalDate()
            container.adhanTriggerGuard.markHandled(today, activeAdhan.milestone)
        }
        container.audioEngine.dismissAdhan()
    }

    fun triggerTestAdhan(milestone: PrayerMilestone? = null) {
        val target = milestone ?: _uiState.value.nextAdhanMilestone ?: PrayerMilestone.MAGHRIB
        AdhanPlaybackService.start(appContext, target, isTest = true)
    }

    fun availableRecitersFor(duaId: DuaId): List<DuaReciterChoice> =
        container.audioEngine.availableRecitersFor(duaId, _uiState.value.streamCatalog)

    fun previewDua(duaId: DuaId) {
        container.audioEngine.playDuaNow(DuaRequest(duaId))
    }

    fun previewNightDimming(durationMs: Long = 6_000L) {
        dimmingPreviewJob?.cancel()
        _uiState.update { it.copy(isNightDimmingPreview = true, isNightDimmingActive = true) }
        dimmingPreviewJob = scope.launch {
            delay(durationMs)
            _uiState.update { it.copy(isNightDimmingPreview = false) }
        }
    }

    /** Plays the dynamic theme's whole day, from before Fajr until night, in under half a minute. */
    fun previewDaySky() {
        val today = cachedTodaySchedule ?: return
        val schedules = cachedSchedules()
        val start = today.timeOf(PrayerMilestone.FAJR).minusMinutes(20)
        val length = Duration.between(start, today.timeOf(PrayerMilestone.MAGHRIB).plusMinutes(60))
        skyPreviewJob?.cancel()
        skyPreviewJob = scope.launch {
            for (step in 0..SKY_PREVIEW_STEPS) {
                val time = start.plusSeconds(length.seconds * step / SKY_PREVIEW_STEPS)
                _uiState.update { it.copy(skyScene = DynamicSky.sceneAt(time, schedules)) }
                delay(SKY_PREVIEW_STEP_MS)
            }
        }
    }

    fun saveAndRefreshStreamCatalog(url: String) {
        val trimmed = url.trim().ifEmpty { ClockSettings.DEFAULT_STREAM_CATALOG_URL }
        lastSyncedCatalogUrl = trimmed
        updateSettings { it.copy(streamCatalogUrl = trimmed) }
        scope.launch(Dispatchers.IO) {
            val refreshed = container.streamCatalogRepository.refreshFromUrl(trimmed)
            if (refreshed) container.audioEngine.retryFailedStreams()
        }
    }

    /** Returns to the default catalog URL, dropping entries cached from a custom one. */
    fun resetStreamCatalogUrl() {
        val defaultUrl = ClockSettings.DEFAULT_STREAM_CATALOG_URL
        lastSyncedCatalogUrl = defaultUrl
        updateSettings { it.copy(streamCatalogUrl = defaultUrl) }
        scope.launch(Dispatchers.IO) {
            container.streamCatalogRepository.clearCatalog()
            container.streamCatalogRepository.refreshFromUrl(defaultUrl)
            container.audioEngine.retryFailedStreams()
        }
    }

    fun refreshCacheUsage() {
        scope.launch {
            val bytes = container.audioEngine.cacheBytesUsed()
            _uiState.update { it.copy(audioCacheBytes = bytes) }
        }
    }

    fun clearAudioCache(onDone: () -> Unit = {}) {
        scope.launch {
            val bytes = container.audioEngine.clearCache()
            _uiState.update { it.copy(audioCacheBytes = bytes) }
            onDone()
        }
    }

    fun updateSettings(transform: (ClockSettings) -> ClockSettings) {
        scope.launch {
            container.settingsRepository.update(transform)
        }
    }

    fun dispose() {
        scope.cancel()
    }

    private companion object {
        const val SKY_PREVIEW_STEPS = 250
        const val SKY_PREVIEW_STEP_MS = 100L
    }
}
