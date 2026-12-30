package com.clockapp.audio

import com.clockapp.data.ClockSettings
import com.clockapp.data.StreamAdhanEntry
import com.clockapp.data.StreamCatalog
import com.clockapp.data.StreamDuaEntry
import com.clockapp.domain.dua.DuaId
import com.clockapp.domain.dua.DuaSlotSource
import com.clockapp.domain.dua.PlannedDuaSlot
import com.clockapp.domain.model.ScreenLayout
import com.clockapp.domain.prayer.PrayerMilestone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class ClockAudioEngineTest {

    @Test
    fun adhanRampsLinearlyOverThreeSecondsAndEmitsNaturalCompletionAfterIdle() = runTest {
        val platform = FakePlatformAudioAdapter()
        val settings = MutableStateFlow(ClockSettings(adhanVolume = 0.90f))
        val catalog = MutableStateFlow(StreamCatalog())
        val clock = MutableClock(Instant.parse("2026-03-10T09:00:00Z"), ZoneId.of("Asia/Baghdad"))
        val engine = ClockAudioEngine(platform, settings, catalog, backgroundScope, clock)

        var stateAtEventEmission: PlaybackState? = null
        val finishedEvents = mutableListOf<AdhanFinished>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            engine.adhanFinished.collect { event ->
                stateAtEventEmission = engine.playbackState.value
                finishedEvents += event
            }
        }

        val adhanJob = async { engine.playAdhan(PrayerMilestone.DHUHR, isTest = false) }
        runCurrent()

        val active = engine.playbackState.value as PlaybackState.Adhan
        assertEquals(PrayerMilestone.DHUHR, active.milestone)
        assertEquals(AudioTier.BUNDLED, active.audio.tier)
        assertEquals(ClockSettings.DEFAULT_ADHAN_ID, active.audio.bundledRawName)
        assertEquals(PlatformAudioTarget.BundledRaw(ClockSettings.DEFAULT_ADHAN_ID), platform.lastPlayedTarget)
        assertEquals(0.15f, platform.currentVolume, 0.001f)
        assertTrue(platform.hasAudioFocus)
        assertEquals(AudioFocusMode.TRANSIENT, platform.lastFocusMode)
        assertEquals(1, platform.activeMediaSessions)

        // Halfway through 3s fade-in (1.5s) -> midpoint between 0.15 and 0.90 = 0.525
        advanceTimeBy(1_500L)
        runCurrent()
        assertEquals(0.525f, platform.currentVolume, 0.005f)

        // Ready + progress ticker updates duration and position cleanly
        platform.setProgress(positionMs = 1_500L, durationMs = 180_000L)
        platform.emitSignal(PlatformAudioSignal.Ready(180_000L))
        advanceTimeBy(1_500L)
        runCurrent()
        assertEquals(0.90f, platform.currentVolume, 0.001f)
        val readyState = engine.playbackState.value as PlaybackState.Adhan
        assertEquals(180_000L, readyState.durationMs)
        assertEquals(1_500L, readyState.positionMs)

        // Natural end transitions to Idle BEFORE notifying listeners and closes MediaSession & focus
        platform.emitSignal(PlatformAudioSignal.PlaybackEnded)
        runCurrent()

        val finished = adhanJob.await()
        assertEquals(AdhanEndReason.COMPLETED_NATURALLY, finished.reason)
        assertTrue(finished.eligibleForPostAdhanDua)
        assertTrue(stateAtEventEmission is PlaybackState.Idle)
        assertEquals(1, finishedEvents.size)
        assertEquals(0, platform.activeMediaSessions)
        assertFalse(platform.hasAudioFocus)

        // Test Adhan natural completion is NOT eligible for Post-Adhan Du'a
        val testJob = async { engine.playAdhan(PrayerMilestone.MAGHRIB, isTest = true) }
        runCurrent()
        platform.emitSignal(PlatformAudioSignal.PlaybackEnded)
        runCurrent()
        val testFinished = testJob.await()
        assertEquals(AdhanEndReason.COMPLETED_NATURALLY, testFinished.reason)
        assertFalse(testFinished.eligibleForPostAdhanDua)
    }

    @Test
    fun fajrAdhanFallsBackWithFreshFadeIn_unrelatedEditsPreserveFade_andMuteCancelsImmediately() = runTest {
        val platform = FakePlatformAudioAdapter()
        val settings = MutableStateFlow(
            ClockSettings(
                useSeparateFajrAdhan = true,
                selectedFajrAdhanId = "adhan_fajr_remote",
                fajrAdhanVolume = 0.80f
            )
        )
        val catalog = MutableStateFlow(
            StreamCatalog(
                adhans = listOf(
                    StreamAdhanEntry("adhan_fajr_remote", "أذان الفجر", "مؤذن", "https://example.com/fajr.mp3")
                )
            )
        )
        val engine = ClockAudioEngine(platform, settings, catalog, backgroundScope)

        val adhanJob = async { engine.playAdhan(PrayerMilestone.FAJR) }
        runCurrent()
        assertEquals(PlatformAudioTarget.RemoteStream("https://example.com/fajr.mp3"), platform.lastPlayedTarget)
        assertEquals(0.15f, platform.currentVolume, 0.001f)

        // Unrelated setting change (ScreenLayout) must NOT cancel active fade-in
        advanceTimeBy(1_500L)
        settings.value = settings.value.copy(screenLayout = ScreenLayout.MINIMAL)
        runCurrent()
        assertEquals(0.475f, platform.currentVolume, 0.005f)

        // Stream fails mid-fade -> Silent Fallback to the bundled Fajr default with fresh 3s fade starting at 0.15f
        platform.emitSignal(PlatformAudioSignal.PlaybackFailed("HTTP_503"))
        runCurrent()
        val fallbackState = engine.playbackState.value as PlaybackState.Adhan
        assertEquals(AudioTier.BUNDLED, fallbackState.audio.tier)
        assertEquals(ClockSettings.DEFAULT_FAJR_ADHAN_ID, fallbackState.audio.bundledRawName)
        assertEquals(0.15f, platform.currentVolume, 0.001f)

        // Advances partway into fresh fade, then user mutes -> fade cancels permanently and stays at 0f
        advanceTimeBy(1_000L)
        runCurrent()
        assertTrue(platform.currentVolume > 0.30f)

        settings.value = settings.value.copy(muted = true)
        runCurrent()
        assertEquals(0f, platform.currentVolume, 0.001f)
        assertTrue(engine.playbackState.value.isMuted)

        advanceTimeBy(3_500L)
        runCurrent()
        assertEquals(0f, platform.currentVolume, 0.001f)

        // If the bundled Fajr default fails too -> cascades to the main default (stays muted at 0f)
        platform.emitSignal(PlatformAudioSignal.PlaybackFailed("DECODE_ERROR"))
        runCurrent()
        val finalFallback = engine.playbackState.value as PlaybackState.Adhan
        assertEquals(ClockSettings.DEFAULT_ADHAN_ID, finalFallback.audio.bundledRawName)
        assertEquals(0f, platform.currentVolume, 0.001f)

        // If that also fails -> stops silently with FAILED_SILENTLY, closes MediaSession & focus
        platform.emitSignal(PlatformAudioSignal.PlaybackFailed("MISSING"))
        runCurrent()
        val finished = adhanJob.await()
        assertEquals(AdhanEndReason.FAILED_SILENTLY, finished.reason)
        assertFalse(finished.eligibleForPostAdhanDua)
        assertTrue(engine.playbackState.value is PlaybackState.Idle)
        assertEquals(0, platform.activeMediaSessions)
        assertFalse(platform.hasAudioFocus)
    }

    @Test
    fun adhanPreemptsQueuedDuasWithoutResume_handlesRemoteDismiss_supersede_andCancellation() = runTest {
        val platform = FakePlatformAudioAdapter()
        val settings = MutableStateFlow(ClockSettings())
        val catalog = MutableStateFlow(StreamCatalog())
        val engine = ClockAudioEngine(platform, settings, catalog, backgroundScope)
        val now = ZonedDateTime.parse("2026-03-10T06:00:00+03:00")

        // Enqueue two Du'as so one is playing and one is pending
        engine.enqueueDua(PlannedDuaSlot(DuaId.DUA_SABAH, now, DuaSlotSource.SCHEDULED, 1))
        engine.enqueueDua(PlannedDuaSlot(DuaId.DUA_AHD, now, DuaSlotSource.SCHEDULED, 2))
        runCurrent()
        val duaState = engine.playbackState.value as PlaybackState.Dua
        assertEquals(DuaId.DUA_SABAH.id, duaState.audio.id)
        assertEquals(1, duaState.queuedCount)

        // Adhan immediately preempts & discards active + queued Du'as
        val firstAdhan = async { engine.playAdhan(PrayerMilestone.DHUHR) }
        runCurrent()
        assertTrue(engine.playbackState.value is PlaybackState.Adhan)

        // Superseding Adhan completes earlier Adhan with SUPERSEDED and keeps MediaSession attached
        val secondAdhan = async { engine.playAdhan(PrayerMilestone.MAGHRIB) }
        runCurrent()
        assertEquals(AdhanEndReason.SUPERSEDED, firstAdhan.await().reason)
        assertEquals(PrayerMilestone.MAGHRIB, (engine.playbackState.value as PlaybackState.Adhan).milestone)
        assertEquals(1, platform.activeMediaSessions)

        // TV remote Pause/Stop via MediaSession dismisses Adhan completely; Du'a never resumes
        platform.emitSignal(PlatformAudioSignal.RemoteDismissRequested)
        runCurrent()
        val secondResult = secondAdhan.await()
        assertEquals(AdhanEndReason.DISMISSED, secondResult.reason)
        assertFalse(secondResult.eligibleForPostAdhanDua)
        assertTrue(engine.playbackState.value is PlaybackState.Idle)
        assertEquals(0, platform.activeMediaSessions)
        assertFalse(platform.hasAudioFocus)

        // Cancelling caller coroutine dismisses only that Adhan session and closes MediaSession
        val cancelledAdhan = async { engine.playAdhan(PrayerMilestone.FAJR) }
        runCurrent()
        assertEquals(1, platform.activeMediaSessions)
        cancelledAdhan.cancel()
        runCurrent()
        assertTrue(engine.playbackState.value is PlaybackState.Idle)
        assertEquals(0, platform.activeMediaSessions)
        assertFalse(platform.hasAudioFocus)
    }

    @Test
    fun duaSilentFallbackPrefersLocalCopy_cascadesCoreSlots_andResetsFailuresAtCityMidnightAndCatalogChange() = runTest {
        val baghdad = ZoneId.of("Asia/Baghdad") // UTC+3
        val clock = MutableClock(Instant.parse("2026-03-10T20:55:00Z"), baghdad) // 23:55 Baghdad
        val platform = FakePlatformAudioAdapter()
        val settings = MutableStateFlow(ClockSettings(selectedCityId = "iq_najaf"))
        val initialCatalog = StreamCatalog(
            duas = listOf(
                StreamDuaEntry(
                    id = "dua_sabah",
                    titleAr = "دعاء الصباح",
                    reciterAr = "أباذر الحلواجي",
                    url = "https://example.com/sabah.mp3"
                )
            )
        )
        val catalog = MutableStateFlow(initialCatalog)
        val engine = ClockAudioEngine(platform, settings, catalog, backgroundScope, clock)
        val slot = PlannedDuaSlot(DuaId.DUA_SABAH, ZonedDateTime.now(clock), DuaSlotSource.SCHEDULED, 1)

        // 1. Starts Streamed override for dua_sabah
        engine.enqueueDua(slot)
        runCurrent()
        assertEquals(AudioTier.STREAMED, (engine.playbackState.value as PlaybackState.Dua).audio.tier)

        // 2. Stream fails -> falls back to local Bundled dua_sabah first (keeping stream ID separate from raw name)
        platform.emitSignal(PlatformAudioSignal.PlaybackFailed("TIMEOUT"))
        runCurrent()
        val localSabah = engine.playbackState.value as PlaybackState.Dua
        assertEquals(AudioTier.BUNDLED, localSabah.audio.tier)
        assertEquals("dua_sabah", localSabah.audio.bundledRawName)

        // 3. If local dua_sabah and dua_fallback_core fail too -> cascades to dua_ahd -> dua_faraj
        platform.missingBundledRaws.add("dua_fallback_core")
        platform.emitSignal(PlatformAudioSignal.PlaybackFailed("CORRUPT_RAW"))
        runCurrent()
        assertEquals("dua_ahd", (engine.playbackState.value as PlaybackState.Dua).audio.bundledRawName)

        platform.emitSignal(PlatformAudioSignal.PlaybackFailed("CORRUPT_RAW"))
        runCurrent()
        assertEquals("dua_faraj", (engine.playbackState.value as PlaybackState.Dua).audio.bundledRawName)

        // End playback so next enqueue tests stream-failure memory within the same city day
        platform.emitSignal(PlatformAudioSignal.PlaybackEnded)
        runCurrent()
        assertTrue(engine.playbackState.value is PlaybackState.Idle)

        // Same city day (23:57 Baghdad): failed stream ID is skipped straight to local Bundled dua_sabah
        clock.advance(Duration.ofMinutes(2))
        engine.enqueueDua(slot)
        runCurrent()
        assertEquals(AudioTier.BUNDLED, (engine.playbackState.value as PlaybackState.Dua).audio.tier)
        assertEquals("dua_sabah", (engine.playbackState.value as PlaybackState.Dua).audio.bundledRawName)
        engine.stopAll()
        runCurrent()

        // Cross Asia/Baghdad midnight (20:57Z -> 21:05Z = 00:05 Baghdad, still March 10 UTC!): stream retries!
        clock.advance(Duration.ofMinutes(8))
        engine.enqueueDua(slot)
        runCurrent()
        assertEquals(AudioTier.STREAMED, (engine.playbackState.value as PlaybackState.Dua).audio.tier)

        // Fail stream again, then emit updated Stream Catalog -> clears failure memory immediately
        platform.emitSignal(PlatformAudioSignal.PlaybackFailed("TIMEOUT"))
        runCurrent()
        engine.stopAll()
        runCurrent()

        catalog.value = initialCatalog.copy(updatedAt = "2026-03-11")
        runCurrent()
        engine.enqueueDua(slot)
        runCurrent()
        assertEquals(AudioTier.STREAMED, (engine.playbackState.value as PlaybackState.Dua).audio.tier)
    }

    @Test
    fun exhaustingAllDuaFallbacksFromIdleNeverWedgesQueue() = runTest {
        val platform = FakePlatformAudioAdapter(
            missingBundledRaws = mutableSetOf("dua_fallback_core", "dua_sabah", "dua_ahd", "dua_faraj")
        )
        val settings = MutableStateFlow(ClockSettings())
        val catalog = MutableStateFlow(StreamCatalog())
        val engine = ClockAudioEngine(platform, settings, catalog, backgroundScope)
        val now = ZonedDateTime.parse("2026-03-10T06:00:00+03:00")

        // Every bundled raw missing from Idle -> returns cleanly to Idle, releases focus, never wedges
        engine.enqueueDua(PlannedDuaSlot(DuaId.DUA_SABAH, now, DuaSlotSource.SCHEDULED, 1))
        runCurrent()
        assertTrue(engine.playbackState.value is PlaybackState.Idle)
        assertFalse(platform.hasAudioFocus)

        // Once a bundled asset is available again, subsequent enqueue plays immediately (proving no wedge)
        platform.missingBundledRaws.remove("dua_ahd")
        engine.enqueueDua(PlannedDuaSlot(DuaId.DUA_AHD, now.plusMinutes(1), DuaSlotSource.SCHEDULED, 2))
        runCurrent()
        val recovered = engine.playbackState.value as PlaybackState.Dua
        assertEquals("dua_ahd", recovered.audio.bundledRawName)
        assertTrue(platform.hasAudioFocus)
    }

    @Test
    fun overlapQueueUsesFiveSecondPendingDuaGap_keepsCatalogFresh_andSupportsSkipAndPlayToggle() = runTest {
        val platform = FakePlatformAudioAdapter()
        val settings = MutableStateFlow(ClockSettings(duaVolume = 0.60f))
        val catalog = MutableStateFlow(StreamCatalog())
        val engine = ClockAudioEngine(platform, settings, catalog, backgroundScope)
        val now = ZonedDateTime.parse("2026-03-10T06:00:00+03:00")

        engine.enqueueDua(PlannedDuaSlot(DuaId.DUA_SABAH, now, DuaSlotSource.SCHEDULED, 1))
        engine.enqueueDua(PlannedDuaSlot(DuaId.DUA_AHD, now, DuaSlotSource.SCHEDULED, 2))
        runCurrent()
        assertEquals("dua_sabah", (engine.playbackState.value as PlaybackState.Dua).audio.bundledRawName)

        // Natural completion enters PendingDua for 5 seconds
        platform.emitSignal(PlatformAudioSignal.PlaybackEnded)
        runCurrent()
        val pending = engine.playbackState.value as PlaybackState.PendingDua
        assertEquals(DuaId.DUA_AHD, pending.nextDuaId)

        // During PendingDua, Rotation Pool onlyIfIdle = true is rejected (no collision mid-gap)
        engine.enqueueDua(
            PlannedDuaSlot(DuaId.ZIYARAT_ASHURA, now.plusSeconds(1), DuaSlotSource.ROTATION_POOL, 100),
            onlyIfIdle = true
        )
        runCurrent()
        assertEquals(0, (engine.playbackState.value as PlaybackState.PendingDua).queuedCount)

        // Update Stream Catalog while waiting in PendingDua -> slot 2 picks up the fresh stream!
        catalog.value = StreamCatalog(
            duas = listOf(
                StreamDuaEntry(
                    id = "dua_ahd",
                    titleAr = "دعاء العهد",
                    reciterAr = "أباذر الحلواجي",
                    url = "https://example.com/ahd.mp3"
                )
            )
        )
        advanceTimeBy(4_900L)
        runCurrent()
        assertTrue(engine.playbackState.value is PlaybackState.PendingDua)

        advanceTimeBy(100L)
        runCurrent()
        val nextDua = engine.playbackState.value as PlaybackState.Dua
        assertEquals(AudioTier.STREAMED, nextDua.audio.tier)
        assertEquals("أباذر الحلواجي", nextDua.audio.reciterAr)

        // Manual skip with empty queue invokes ifQueueEmpty immediately
        engine.skipCurrentDua(ifQueueEmpty = { DuaRequest(DuaId.DUA_FARAJ) })
        runCurrent()
        assertEquals("dua_faraj", (engine.playbackState.value as PlaybackState.Dua).audio.bundledRawName)

        // Pause -> Resume -> Stop -> toggleDuaPlayPause(ifIdle) starts from Idle
        engine.toggleDuaPlayPause()
        runCurrent()
        assertTrue((engine.playbackState.value as PlaybackState.Dua).isPaused)

        engine.toggleDuaPlayPause()
        runCurrent()
        assertTrue((engine.playbackState.value as PlaybackState.Dua).isPlaying)

        engine.stopAll()
        runCurrent()
        assertTrue(engine.playbackState.value is PlaybackState.Idle)

        engine.toggleDuaPlayPause(ifIdle = { DuaRequest(DuaId.ZIYARAT_ASHURA) })
        runCurrent()
        assertEquals("dua_fallback_core", (engine.playbackState.value as PlaybackState.Dua).audio.bundledRawName)
    }

    @Test
    fun audioFocusRespectsManualPause_handlesPermanentLoss_cacheOperations_andAvailableAdhans() = runTest {
        val platform = FakePlatformAudioAdapter(cacheBytes = 12_345_678L)
        val settings = MutableStateFlow(ClockSettings())
        val catalog = MutableStateFlow(
            StreamCatalog(
                adhans = listOf(
                    StreamAdhanEntry("adhan_remote", "أذان العتبة", "مؤذن", "https://example.com/a.mp3")
                )
            )
        )
        val engine = ClockAudioEngine(platform, settings, catalog, backgroundScope)

        // Available Adhans merges bundled (3 named reciters) + streamed entries
        val choices = engine.availableAdhans(catalog.value)
        assertEquals(4, choices.size)
        assertEquals(AudioTier.BUNDLED, choices[0].tier)
        assertEquals(ClockAudioEngine.ADHAN_ABDULHAI_QAMBAR_ID, choices[0].id)
        assertEquals(AudioTier.STREAMED, choices.last().tier)
        assertEquals("adhan_remote", choices.last().id)

        // Cache delegation
        assertEquals(12_345_678L, engine.cacheBytesUsed())
        assertEquals(0L, engine.clearCache())
        assertEquals(0L, engine.cacheBytesUsed())

        // Transient focus loss pauses and focus regain resumes automatically
        engine.playDuaNow(DuaRequest(DuaId.DUA_SABAH))
        runCurrent()
        platform.emitSignal(PlatformAudioSignal.AudioFocusChanged(PlatformFocusChange.LOSS_TRANSIENT))
        runCurrent()
        assertTrue((engine.playbackState.value as PlaybackState.Dua).isPaused)

        platform.emitSignal(PlatformAudioSignal.AudioFocusChanged(PlatformFocusChange.GAIN))
        runCurrent()
        assertTrue((engine.playbackState.value as PlaybackState.Dua).isPlaying)

        // Manual pause is NOT overridden by focus regain
        engine.toggleDuaPlayPause()
        runCurrent()
        assertTrue((engine.playbackState.value as PlaybackState.Dua).isPaused)
        platform.emitSignal(PlatformAudioSignal.AudioFocusChanged(PlatformFocusChange.LOSS_TRANSIENT))
        platform.emitSignal(PlatformAudioSignal.AudioFocusChanged(PlatformFocusChange.GAIN))
        runCurrent()
        assertTrue((engine.playbackState.value as PlaybackState.Dua).isPaused)

        // Permanent focus loss stops Du'a cleanly and releases audio focus
        platform.emitSignal(PlatformAudioSignal.AudioFocusChanged(PlatformFocusChange.LOSS_PERMANENT))
        runCurrent()
        assertTrue(engine.playbackState.value is PlaybackState.Idle)
        assertFalse(platform.hasAudioFocus)
    }

    @Test
    fun coldSettingsFlowDefersAdhanUntilPersistedSettingsEmit() = runTest {
        val platform = FakePlatformAudioAdapter()
        val coldSettings = MutableSharedFlow<ClockSettings>(replay = 0)
        val catalog = MutableStateFlow(StreamCatalog())
        val engine = ClockAudioEngine(platform, coldSettings, catalog, backgroundScope)

        val adhanJob = async { engine.playAdhan(PrayerMilestone.FAJR) }
        runCurrent()
        // Has not started with default settings yet
        assertTrue(engine.playbackState.value is PlaybackState.Idle)

        // Once DataStore emits persisted Fajr setting, Adhan starts with that exact preference
        coldSettings.emit(
            ClockSettings(
                useSeparateFajrAdhan = true,
                selectedFajrAdhanId = ClockSettings.DEFAULT_FAJR_ADHAN_ID,
                fajrAdhanVolume = 0.70f
            )
        )
        runCurrent()
        val active = engine.playbackState.value as PlaybackState.Adhan
        assertEquals(ClockSettings.DEFAULT_FAJR_ADHAN_ID, active.audio.bundledRawName)

        platform.emitSignal(PlatformAudioSignal.PlaybackEnded)
        runCurrent()
        assertEquals(AdhanEndReason.COMPLETED_NATURALLY, adhanJob.await().reason)
    }

    @Test
    fun skipCurrentDuaCyclesAcrossDistinctBundledDuasAndAvoidsRepeatingFallbackOnStreamFailure() = runTest {
        val platform = FakePlatformAudioAdapter()
        val settings = MutableStateFlow(ClockSettings())
        val catalog = MutableStateFlow(StreamCatalog())
        val engine = ClockAudioEngine(platform, settings, catalog, backgroundScope)

        val offlinePool = catalog.value.combinedRotationEntries()
        assertEquals(4, offlinePool.size)

        var cursor = 0
        fun nextEntry(): DuaRequest {
            val (duaId, remoteId) = offlinePool[cursor]
            cursor = (cursor + 1) % offlinePool.size
            return DuaRequest(duaId, remoteId)
        }

        // Start from Idle, then press Skip 3 times -> every press plays a distinct bundled Du'a
        val playedIds = mutableListOf<String>()
        engine.toggleDuaPlayPause(ifIdle = ::nextEntry)
        runCurrent()
        playedIds += (engine.playbackState.value as PlaybackState.Dua).audio.id

        repeat(3) {
            engine.skipCurrentDua(ifQueueEmpty = ::nextEntry)
            runCurrent()
            playedIds += (engine.playbackState.value as PlaybackState.Dua).audio.id
        }
        assertEquals(4, playedIds.toSet().size)

        // When skipping onto a remote stream that fails offline, Silent Fallback avoids repeating the just-played bundled track
        catalog.value = StreamCatalog(
            duas = listOf(
                StreamDuaEntry(
                    id = "dua_remote_broken",
                    titleAr = "دعاء بث",
                    category = "ROTATION_POOL",
                    url = "https://example.com/broken.mp3"
                )
            )
        )
        runCurrent()
        engine.playDuaNow(DuaRequest(DuaId.ZIYARAT_ASHURA))
        runCurrent()
        assertEquals("dua_fallback_core", (engine.playbackState.value as PlaybackState.Dua).audio.bundledRawName)

        engine.skipCurrentDua(ifQueueEmpty = { DuaRequest(DuaId.ZIYARAT_ASHURA, remoteCatalogEntryId = "dua_remote_broken") })
        runCurrent()
        platform.emitSignal(PlatformAudioSignal.PlaybackFailed("OFFLINE"))
        runCurrent()
        val fallbackAfterSkip = (engine.playbackState.value as PlaybackState.Dua).audio.bundledRawName
        assertFalse("Fallback on skip should not repeat dua_fallback_core", fallbackAfterSkip == "dua_fallback_core")
    }

    @Test
    fun namedAdhanReciterSlotsPlayBundled_supportStreamOverride_andFallbackSilentlyWhenMissing() = runTest {
        val platform = FakePlatformAudioAdapter(
            missingBundledRaws = mutableSetOf(
                ClockAudioEngine.ADHAN_ABDULHAI_QAMBAR_ID
            )
        )
        val settings = MutableStateFlow(ClockSettings(selectedAdhanId = ClockAudioEngine.ADHAN_ABAZAR_ID))
        val catalog = MutableStateFlow(
            StreamCatalog(
                adhans = listOf(
                    StreamAdhanEntry(
                        id = ClockAudioEngine.ADHAN_ALI_HAMADI_ID,
                        titleAr = "علي حمادي",
                        reciterAr = "علي حمادي",
                        url = "https://example.com/hamadi.mp3"
                    )
                )
            )
        )
        val engine = ClockAudioEngine(platform, settings, catalog, backgroundScope)

        // Deduplicated list reports bundled readiness & stream overrides accurately
        val choices = engine.availableAdhans(catalog.value)
        assertEquals(3, choices.size)
        val abdulhai = choices.first { it.id == ClockAudioEngine.ADHAN_ABDULHAI_QAMBAR_ID }
        val hamadi = choices.first { it.id == ClockAudioEngine.ADHAN_ALI_HAMADI_ID }
        val abazar = choices.first { it.id == ClockAudioEngine.ADHAN_ABAZAR_ID }
        assertFalse(abdulhai.isLocallyBundled)
        assertEquals(AudioTier.STREAMED, hamadi.tier)
        assertTrue(hamadi.isLocallyBundled)
        assertTrue(abazar.isLocallyBundled)

        // 1. Named reciter present locally plays directly with Arabic reciter name
        val abazarJob = async { engine.playAdhan(PrayerMilestone.MAGHRIB, isTest = true) }
        runCurrent()
        val abazarState = engine.playbackState.value as PlaybackState.Adhan
        assertEquals(AudioTier.BUNDLED, abazarState.audio.tier)
        assertEquals(ClockAudioEngine.ADHAN_ABAZAR_ID, abazarState.audio.bundledRawName)
        assertEquals("أباذر الحلواجي", abazarState.audio.reciterAr)
        platform.emitSignal(PlatformAudioSignal.PlaybackEnded)
        runCurrent()
        assertEquals(AdhanEndReason.COMPLETED_NATURALLY, abazarJob.await().reason)

        // 2. Named reciter whose raw MP3 is not yet dropped in falls back silently to another bundled Adhan
        settings.value = settings.value.copy(selectedAdhanId = ClockAudioEngine.ADHAN_ABDULHAI_QAMBAR_ID)
        runCurrent()
        val missingJob = async { engine.playAdhan(PrayerMilestone.DHUHR, isTest = true) }
        runCurrent()
        val fallbackState = engine.playbackState.value as PlaybackState.Adhan
        assertEquals(ClockAudioEngine.ADHAN_ABAZAR_ID, fallbackState.audio.bundledRawName)
        platform.emitSignal(PlatformAudioSignal.PlaybackEnded)
        runCurrent()
        assertEquals(AdhanEndReason.COMPLETED_NATURALLY, missingJob.await().reason)

        // 3. Stream Catalog override for Ali Hamadi streams first and falls back to local copy on error
        settings.value = settings.value.copy(selectedAdhanId = ClockAudioEngine.ADHAN_ALI_HAMADI_ID)
        runCurrent()
        val hamadiJob = async { engine.playAdhan(PrayerMilestone.MAGHRIB, isTest = true) }
        runCurrent()
        assertEquals(AudioTier.STREAMED, (engine.playbackState.value as PlaybackState.Adhan).audio.tier)
        platform.emitSignal(PlatformAudioSignal.PlaybackFailed("OFFLINE"))
        runCurrent()
        val localHamadi = engine.playbackState.value as PlaybackState.Adhan
        assertEquals(AudioTier.BUNDLED, localHamadi.audio.tier)
        assertEquals(ClockAudioEngine.ADHAN_ALI_HAMADI_ID, localHamadi.audio.bundledRawName)
        platform.emitSignal(PlatformAudioSignal.PlaybackEnded)
        runCurrent()
        assertEquals(AdhanEndReason.COMPLETED_NATURALLY, hamadiJob.await().reason)
    }

    @Test
    fun perDuaReciterSelectionPlaysNamedBundled_streamsRemoteReciter_andFallsBackSilentlyWhenMissing() = runTest {
        val abazarSabahRaw = ClockAudioEngine.bundledReciterRawName(
            DuaId.DUA_SABAH,
            ClockAudioEngine.DUA_RECITER_ABAZAR_ID
        )
        val maythamSabahRaw = ClockAudioEngine.bundledReciterRawName(
            DuaId.DUA_SABAH,
            ClockAudioEngine.DUA_RECITER_MAYTHAM_ID
        )
        val platform = FakePlatformAudioAdapter(
            missingBundledRaws = mutableSetOf(
                maythamSabahRaw,
                ClockAudioEngine.bundledReciterRawName(DuaId.DUA_SABAH, ClockAudioEngine.DUA_RECITER_GHAREEB_ID),
                ClockAudioEngine.bundledReciterRawName(DuaId.DUA_SABAH, ClockAudioEngine.DUA_RECITER_QAMBAR_ID)
            )
        )
        val settings = MutableStateFlow(
            ClockSettings().withDuaReciter(DuaId.DUA_SABAH, ClockAudioEngine.DUA_RECITER_ABAZAR_ID)
        )
        val catalog = MutableStateFlow(
            StreamCatalog(
                duas = listOf(
                    StreamDuaEntry(
                        id = "dua_sabah_ghareeb_stream",
                        titleAr = "دعاء الصباح",
                        reciterAr = "حسين غريب",
                        scheduleKey = "MORNING_SABAH",
                        url = "https://example.com/sabah_ghareeb.mp3"
                    ),
                    StreamDuaEntry(
                        id = "dua_sabah_custom_reciter",
                        titleAr = "دعاء الصباح",
                        reciterAr = "قارئ خاص",
                        scheduleKey = "MORNING_SABAH",
                        url = "https://example.com/sabah_custom.mp3"
                    )
                )
            )
        )
        val engine = ClockAudioEngine(platform, settings, catalog, backgroundScope)

        // 4 pre-defined reciters (default first) + 1 extra non-duplicate remote reciter = 5 choices
        val choices = engine.availableRecitersFor(DuaId.DUA_SABAH, catalog.value)
        assertEquals(5, choices.size)
        assertEquals(ClockSettings.defaultReciterFor(DuaId.DUA_SABAH), choices.first().id)
        val abazarChoice = choices.first { it.id == ClockAudioEngine.DUA_RECITER_ABAZAR_ID }
        val ghareebChoice = choices.first { it.id == ClockAudioEngine.DUA_RECITER_GHAREEB_ID }
        val maythamChoice = choices.first { it.id == ClockAudioEngine.DUA_RECITER_MAYTHAM_ID }
        val customChoice = choices.first { it.id == "${ClockAudioEngine.STREAM_RECITER_PREFIX}dua_sabah_custom_reciter" }
        assertTrue(abazarChoice.isLocallyBundled)
        assertEquals(AudioTier.STREAMED, ghareebChoice.tier)
        assertFalse(maythamChoice.isLocallyBundled)
        assertEquals("قارئ خاص", customChoice.labelAr)

        // 1. Named bundled reciter plays the Du'a's bundled recording while preserving `id == dua_sabah` for text lookup
        engine.playDuaNow(DuaRequest(DuaId.DUA_SABAH))
        runCurrent()
        val abazarState = engine.playbackState.value as PlaybackState.Dua
        assertEquals(AudioTier.BUNDLED, abazarState.audio.tier)
        assertEquals(abazarSabahRaw, abazarState.audio.bundledRawName)
        assertEquals(DuaId.DUA_SABAH.id, abazarState.audio.id)
        assertEquals("أباذر الحلواجي", abazarState.audio.reciterAr)

        // 2. Named reciter whose raw file isn't added yet falls back silently to default `dua_sabah`
        settings.value = settings.value.withDuaReciter(DuaId.DUA_SABAH, ClockAudioEngine.DUA_RECITER_MAYTHAM_ID)
        runCurrent()
        engine.playDuaNow(DuaRequest(DuaId.DUA_SABAH))
        runCurrent()
        val fallbackState = engine.playbackState.value as PlaybackState.Dua
        assertEquals(AudioTier.BUNDLED, fallbackState.audio.tier)
        assertEquals("dua_sabah", fallbackState.audio.bundledRawName)

        // 3. Explicit remote Stream Catalog reciter streams first and falls back to `dua_sabah` on error
        settings.value = settings.value.withDuaReciter(DuaId.DUA_SABAH, customChoice.id)
        runCurrent()
        engine.playDuaNow(DuaRequest(DuaId.DUA_SABAH))
        runCurrent()
        val remoteState = engine.playbackState.value as PlaybackState.Dua
        assertEquals(AudioTier.STREAMED, remoteState.audio.tier)
        assertEquals("قارئ خاص", remoteState.audio.reciterAr)

        platform.emitSignal(PlatformAudioSignal.PlaybackFailed("OFFLINE"))
        runCurrent()
        val recoveredLocal = engine.playbackState.value as PlaybackState.Dua
        assertEquals(AudioTier.BUNDLED, recoveredLocal.audio.tier)
        assertEquals("dua_sabah", recoveredLocal.audio.bundledRawName)
    }

    @Test
    fun recitersWithoutARecordingAreNotOffered_andSavedPicksRevertToDefault() = runTest {
        val unavailable = mapOf(
            DuaId.ZIYARAT_ASHURA to ClockAudioEngine.DUA_RECITER_ABAZAR_ID,
            DuaId.HADITH_AL_KISA to ClockAudioEngine.DUA_RECITER_MAYTHAM_ID,
            DuaId.DUA_MASHLOOL to ClockAudioEngine.DUA_RECITER_MAYTHAM_ID,
            DuaId.ZIYARAT_AL_YASIN to ClockAudioEngine.DUA_RECITER_MAYTHAM_ID,
            DuaId.DUA_YASTASHIR to ClockAudioEngine.DUA_RECITER_QAMBAR_ID
        )
        val platform = FakePlatformAudioAdapter()
        val settings = MutableStateFlow(ClockSettings(selectedAdhanId = "adhan_mortada_qureish"))
        val catalog = MutableStateFlow(StreamCatalog())
        val engine = ClockAudioEngine(platform, settings, catalog, backgroundScope)

        // 4 named reciters, minus any with no recording of that Du'a (Ziyarat Ashura gains Ali Hamadi)
        DuaId.entries.forEach { duaId ->
            val ids = engine.availableRecitersFor(duaId, catalog.value).map { it.id }
            assertEquals(duaId.id, if (duaId in unavailable && duaId != DuaId.ZIYARAT_ASHURA) 3 else 4, ids.size)
            assertEquals(duaId.id, ClockSettings().selectedReciterFor(duaId), ids.first())
            unavailable[duaId]?.let { reciterId ->
                assertFalse(duaId.id, reciterId in ids)
                assertEquals(
                    ClockSettings.defaultReciterFor(duaId),
                    ClockSettings().withDuaReciter(duaId, reciterId).selectedReciterFor(duaId)
                )
            }
        }

        // The removed Adhan is not listed, and a saved pick of it plays the default Adhan
        assertFalse(engine.availableAdhans(catalog.value).any { it.id == "adhan_mortada_qureish" })
        val job = async { engine.playAdhan(PrayerMilestone.MAGHRIB, isTest = true) }
        runCurrent()
        val state = engine.playbackState.value as PlaybackState.Adhan
        assertEquals(ClockSettings.DEFAULT_ADHAN_ID, state.audio.bundledRawName)
        platform.emitSignal(PlatformAudioSignal.PlaybackEnded)
        runCurrent()
        assertEquals(AdhanEndReason.COMPLETED_NATURALLY, job.await().reason)
    }

    @Test
    fun defaultsAreNamedReciters_andRetiredPicksRevertToThem() = runTest {
        val platform = FakePlatformAudioAdapter()
        val retired = ClockSettings(
            selectedAdhanId = "adhan_standard",
            selectedDuaReciters = DuaId.entries.associateWith { "mehdi_samavati" }
        )
        val catalog = MutableStateFlow(StreamCatalog())
        val engine = ClockAudioEngine(platform, MutableStateFlow(retired), catalog, backgroundScope)

        DuaId.entries.forEach { duaId ->
            val expected = if (duaId == DuaId.ZIYARAT_ASHURA) "ali_hamadi" else "abazar"
            assertEquals(duaId.id, expected, retired.selectedReciterFor(duaId))
            assertFalse(engine.availableRecitersFor(duaId, catalog.value).any { it.id in setOf("default", "mehdi_samavati") })
        }
        assertTrue(engine.availableAdhans(catalog.value).none { it.id == "adhan_standard" })

        // The bundled Du'a now names its reciter and still plays offline
        engine.playDuaNow(DuaRequest(DuaId.ZIYARAT_ASHURA))
        runCurrent()
        val ashura = engine.playbackState.value as PlaybackState.Dua
        assertEquals("dua_fallback_core", ashura.audio.bundledRawName)
        assertEquals("علي حمادي", ashura.audio.reciterAr)

        // A catalog entry named after the Du'a itself still overrides the default reciter's recording
        catalog.value = StreamCatalog(
            duas = listOf(
                StreamDuaEntry(id = "dua_kumayl_abazar", titleAr = "دعاء كميل", url = "https://example.com/a.mp3"),
                StreamDuaEntry(id = "dua_kumayl", titleAr = "دعاء كميل", url = "https://example.com/custom.mp3")
            )
        )
        engine.playDuaNow(DuaRequest(DuaId.DUA_KUMAYL))
        runCurrent()
        assertEquals(PlatformAudioTarget.RemoteStream("https://example.com/custom.mp3"), platform.lastPlayedTarget)
    }

    private class FakePlatformAudioAdapter(
        val missingBundledRaws: MutableSet<String> = mutableSetOf(),
        var cacheBytes: Long = 0L
    ) : PlatformAudioPort {

        private val _signals = MutableSharedFlow<PlatformAudioSignal>(
            extraBufferCapacity = 64,
            onBufferOverflow = BufferOverflow.DROP_OLDEST
        )
        override val signals: Flow<PlatformAudioSignal> = _signals.asSharedFlow()

        var lastPlayedTarget: PlatformAudioTarget? = null
            private set
        var currentVolume: Float = 0f
            private set
        var hasAudioFocus: Boolean = false
            private set
        var lastFocusMode: AudioFocusMode? = null
            private set
        var activeMediaSessions: Int = 0
            private set
        private var progress = PlaybackProgress(0L, 0L)

        fun emitSignal(signal: PlatformAudioSignal) {
            _signals.tryEmit(signal)
        }

        fun setProgress(positionMs: Long, durationMs: Long) {
            progress = PlaybackProgress(positionMs, durationMs)
        }

        override fun play(target: PlatformAudioTarget, initialVolume: Float): Boolean {
            if (target is PlatformAudioTarget.BundledRaw && target.rawName in missingBundledRaws) {
                return false
            }
            lastPlayedTarget = target
            currentVolume = initialVolume.coerceIn(0f, 1f)
            return true
        }

        override fun hasBundledAsset(rawName: String): Boolean = rawName !in missingBundledRaws

        override fun pause() = Unit

        override fun resume() = Unit

        override fun stop() = Unit

        override fun setVolume(volume: Float) {
            currentVolume = volume.coerceIn(0f, 1f)
        }

        override fun playbackProgress(): PlaybackProgress = progress

        override fun requestAudioFocus(mode: AudioFocusMode) {
            hasAudioFocus = true
            lastFocusMode = mode
        }

        override fun abandonAudioFocus() {
            hasAudioFocus = false
        }

        override fun attachAdhanDismissSession(): AutoCloseable {
            activeMediaSessions++
            var closed = false
            return AutoCloseable {
                if (!closed) {
                    closed = true
                    activeMediaSessions--
                }
            }
        }

        override suspend fun cacheBytesUsed(): Long = cacheBytes

        override suspend fun clearCache(): Long {
            cacheBytes = 0L
            return 0L
        }
    }

    private class MutableClock(
        private var currentInstant: Instant,
        private val zoneId: ZoneId
    ) : Clock() {
        fun advance(duration: Duration) {
            currentInstant = currentInstant.plus(duration)
        }

        override fun getZone(): ZoneId = zoneId
        override fun withZone(zone: ZoneId): Clock = MutableClock(currentInstant, zone)
        override fun instant(): Instant = currentInstant
    }
}
