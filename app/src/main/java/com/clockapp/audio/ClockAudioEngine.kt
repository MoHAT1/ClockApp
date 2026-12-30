package com.clockapp.audio

import com.clockapp.data.ClockSettings
import com.clockapp.data.StreamCatalog
import com.clockapp.data.StreamDuaEntry
import com.clockapp.domain.dua.DuaId
import com.clockapp.domain.dua.DuaPlaybackQueueState
import com.clockapp.domain.dua.DuaSlotSource
import com.clockapp.domain.dua.PlannedDuaSlot
import com.clockapp.domain.prayer.PrayerMilestone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicLong

enum class AudioTier {
    BUNDLED,
    STREAMED
}

/** Non-null metadata describing the actively loaded Adhan or Du'a recording. */
data class ActiveAudio(
    val id: String,
    val titleAr: String,
    val reciterAr: String,
    val tier: AudioTier,
    val bundledRawName: String? = null,
    val streamEntry: StreamDuaEntry? = null
)

/** Selectable Adhan option for Settings pickers (Bundled + Stream Catalog). */
data class AdhanChoice(
    val id: String,
    val titleAr: String,
    val reciterAr: String,
    val tier: AudioTier,
    val isLocallyBundled: Boolean = true
)

/** Selectable reciter option for a specific Du'a in Settings (named reciters + Stream Catalog). */
data class DuaReciterChoice(
    val id: String,
    val labelAr: String,
    val tier: AudioTier,
    val isLocallyBundled: Boolean
)

/** Lightweight manual Du'a playback request. */
data class DuaRequest(
    val duaId: DuaId,
    val remoteCatalogEntryId: String? = null
)

/**
 * Sealed read-only playback state eliminating impossible UI states by construction:
 * - [Adhan] guarantees non-null [PrayerMilestone] and [ActiveAudio], and cannot be paused.
 * - [Dua] guarantees non-null [ActiveAudio], derived [isPlaying], and clamped [progress].
 * - [PendingDua] models the 5-second overlap gap so [Idle] strictly guarantees an empty queue
 *   and abandoned audio focus.
 */
sealed interface PlaybackState {
    val isMuted: Boolean

    data class Idle(
        override val isMuted: Boolean = false
    ) : PlaybackState

    data class Adhan(
        val milestone: PrayerMilestone,
        val audio: ActiveAudio,
        val isTest: Boolean,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        override val isMuted: Boolean = false
    ) : PlaybackState

    data class Dua(
        val audio: ActiveAudio,
        val source: DuaSlotSource,
        val isPaused: Boolean = false,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val queuedCount: Int = 0,
        override val isMuted: Boolean = false
    ) : PlaybackState {
        val isPlaying: Boolean get() = !isPaused
        val progress: Float
            get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    }

    data class PendingDua(
        val nextDuaId: DuaId,
        val queuedCount: Int,
        override val isMuted: Boolean = false
    ) : PlaybackState
}

enum class AdhanEndReason {
    COMPLETED_NATURALLY,
    DISMISSED,
    FAILED_SILENTLY,
    SUPERSEDED
}

data class AdhanFinished(
    val milestone: PrayerMilestone,
    val isTest: Boolean,
    val reason: AdhanEndReason
) {
    /** True only when a real (non-test) Adhan completed naturally—eligible for Post-Adhan Du'a. */
    val eligibleForPostAdhanDua: Boolean
        get() = reason == AdhanEndReason.COMPLETED_NATURALLY && !isTest
}

/**
 * Deep pure-Kotlin audio orchestration module owning:
 * - Adhan preemption (cancels active/queued Du'as without resume) and automatic dismiss MediaSession
 * - Audio Tier resolution and Silent Fallback cascades (Adhan & Du'a) with city-timezone daily resets
 * - 3-second linear Adhan fade-in with immediate cancel on mute/volume edits and fresh fade on fallback
 * - Deterministic Du'a overlap queuing (5-second gap) and non-wedging exhaustion recovery
 * - Reactive ClockSettings and Stream Catalog freshness + 250 MB cache usage/clearing via [PlatformAudioPort]
 */
class ClockAudioEngine(
    private val platform: PlatformAudioPort,
    private val settings: Flow<ClockSettings>,
    private val catalog: Flow<StreamCatalog>,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val clock: Clock = Clock.systemDefaultZone()
) {
    private val _playbackState = MutableStateFlow<PlaybackState>(
        PlaybackState.Idle(isMuted = (settings as? StateFlow<ClockSettings>)?.value?.muted ?: false)
    )
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _adhanFinished = MutableSharedFlow<AdhanFinished>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val adhanFinished: SharedFlow<AdhanFinished> = _adhanFinished.asSharedFlow()

    private val mailbox = Channel<InternalEvent>(Channel.UNLIMITED)
    private val nextSessionId = AtomicLong(0L)

    // --- Serialized internal state (mutated exclusively by the actor coroutine) ---
    private var currentSettings: ClockSettings = (settings as? StateFlow<ClockSettings>)?.value ?: ClockSettings()
    private var settingsReady: Boolean = settings is StateFlow<ClockSettings>
    private var currentCatalog: StreamCatalog = (catalog as? StateFlow<StreamCatalog>)?.value ?: StreamCatalog()
    private var hasObservedCatalog: Boolean = catalog is StateFlow<StreamCatalog>
    private val deferredBeforeReady = ArrayDeque<InternalEvent>()

    private var activeAdhanSession: ActiveAdhanSession? = null
    private var activeAdhanCandidate: AudioCandidate? = null
    private val failedAdhanRawInAttempt = mutableSetOf<String>()

    private var duaQueue: DuaPlaybackQueueState = DuaPlaybackQueueState()
    private var activeDuaCandidate: AudioCandidate? = null
    private var avoidBundledDuaRawInAttempt: String? = null
    private var hasActiveDuaFocus: Boolean = false
    private var pausedByTransientFocusLoss: Boolean = false

    private var failedStreamCityDate: LocalDate? = null
    private val failedStreamIdsInSession = mutableSetOf<String>()
    private val failedBundledDuaRawInAttempt = mutableSetOf<String>()

    private var fadeJob: Job? = null
    private var activeFadeToken: Long = 0L

    private var gapJob: Job? = null
    private var activeGapToken: Long = 0L

    private var progressJob: Job? = null
    private var activeProgressToken: Long = 0L

    init {
        scope.launch {
            settings.collect { newSettings ->
                mailbox.trySend(InternalEvent.SettingsUpdated(newSettings))
            }
        }
        scope.launch {
            catalog.collect { newCatalog ->
                mailbox.trySend(InternalEvent.CatalogUpdated(newCatalog))
            }
        }
        scope.launch {
            platform.signals.collect { signal ->
                mailbox.trySend(InternalEvent.PlatformSignal(signal))
            }
        }
        scope.launch {
            for (event in mailbox) {
                processEvent(event)
            }
        }
    }

    /**
     * Starts an Adhan for [milestone] (preempting and discarding any active or queued Du'as),
     * automatically attaches a dismiss-on-Pause/Stop MediaSession for the session lifetime,
     * and suspends until the Adhan finishes, is dismissed, is superseded, or fails silently.
     *
     * Cancellation-safe: cancelling the caller's coroutine dismisses this specific session
     * (without disturbing a newer session or Post-Adhan Du'a) and releases its MediaSession.
     */
    suspend fun playAdhan(
        milestone: PrayerMilestone,
        isTest: Boolean = false
    ): AdhanFinished {
        val completion = CompletableDeferred<AdhanFinished>()
        val sessionId = nextSessionId.incrementAndGet()
        mailbox.trySend(InternalEvent.StartAdhan(sessionId, milestone, isTest, completion))
        return try {
            completion.await()
        } catch (cancelled: CancellationException) {
            mailbox.trySend(InternalEvent.DismissAdhanIfSession(sessionId))
            throw cancelled
        }
    }

    /** Dismisses an active Adhan; safe no-op when Idle, Dua, or PendingDua. */
    fun dismissAdhan() {
        mailbox.trySend(InternalEvent.DismissAdhan)
    }

    /**
     * Enqueues a Scheduled Du'a, Post-Adhan Du'a, or Rotation Pool slot using live settings and
     * Stream Catalog. Ignored while an Adhan is playing. When [onlyIfIdle] is true, enqueues only
     * if playback is strictly [PlaybackState.Idle] (never colliding with a 5-second [PlaybackState.PendingDua] gap).
     */
    fun enqueueDua(
        slot: PlannedDuaSlot,
        onlyIfIdle: Boolean = false
    ) {
        mailbox.trySend(InternalEvent.EnqueueDua(slot, onlyIfIdle))
    }

    /** Replaces active and queued Du'as immediately (ignored while an Adhan is playing). */
    fun playDuaNow(request: DuaRequest) {
        mailbox.trySend(InternalEvent.PlayDuaNow(request))
    }

    /**
     * Toggles play/pause for an active Du'a, starts a waiting [PlaybackState.PendingDua] immediately,
     * or—when strictly [PlaybackState.Idle]—invokes [ifIdle] and plays its returned request.
     * Ignored during Adhan.
     */
    fun toggleDuaPlayPause(ifIdle: () -> DuaRequest? = { null }) {
        mailbox.trySend(InternalEvent.ToggleDuaPlayPause(ifIdle))
    }

    /**
     * Skips the active Du'a (or waiting [PlaybackState.PendingDua] gap) immediately to the next
     * queued Du'a. When no queued Du'a remains, invokes [ifQueueEmpty] to play a replacement
     * immediately, or returns to [PlaybackState.Idle] if null. Ignored during Idle or Adhan.
     */
    fun skipCurrentDua(ifQueueEmpty: () -> DuaRequest? = { null }) {
        mailbox.trySend(InternalEvent.SkipCurrentDua(ifQueueEmpty))
    }

    /** Stops any active Adhan or Du'a, clears all queued Du'as, and abandons audio focus. */
    fun stopAll() {
        mailbox.trySend(InternalEvent.StopAll)
    }

    /** Clears remembered failed Streamed Audio Tier IDs immediately. */
    fun retryFailedStreams() {
        mailbox.trySend(InternalEvent.RetryFailedStreams)
    }

    suspend fun cacheBytesUsed(): Long = platform.cacheBytesUsed()

    suspend fun clearCache(): Long = platform.clearCache()

    /**
     * Returns all selectable Adhan reciters (named bundled slots +
     * remote Stream Catalog Adhans without duplicates), indicating whether each bundled slot
     * has its local raw audio file present in the APK or is currently overridden by a stream.
     */
    fun availableAdhans(catalog: StreamCatalog): List<AdhanChoice> {
        val bundledChoices = bundledAdhanCandidates.map { candidate ->
            val remoteOverride = catalog.findAdhan(candidate.id)
            val hasLocal = candidate.bundledRawName?.let { platform.hasBundledAsset(it) } == true
            if (remoteOverride != null) {
                AdhanChoice(
                    id = candidate.id,
                    titleAr = remoteOverride.titleAr.ifBlank { candidate.titleAr },
                    reciterAr = remoteOverride.reciterAr.ifBlank { candidate.reciterAr },
                    tier = AudioTier.STREAMED,
                    isLocallyBundled = hasLocal
                )
            } else {
                AdhanChoice(
                    id = candidate.id,
                    titleAr = candidate.titleAr,
                    reciterAr = candidate.reciterAr,
                    tier = AudioTier.BUNDLED,
                    isLocallyBundled = hasLocal
                )
            }
        }
        val knownIds = bundledAdhanCandidates.map { it.id }.toSet()
        val remoteExtras = catalog.adhans
            .filter { it.id !in knownIds }
            .map { remote ->
                AdhanChoice(
                    id = remote.id,
                    titleAr = remote.titleAr,
                    reciterAr = remote.reciterAr,
                    tier = AudioTier.STREAMED,
                    isLocallyBundled = false
                )
            }
        return bundledChoices + remoteExtras
    }

    /**
     * Returns all selectable reciters for [duaId], its default reciter first: the pre-defined
     * Shia Du'a reciters who have a recording of it (checking both `<duaId>_<reciterId>` local raw files and matching Stream
     * Catalog entries), plus any additional remote reciters for [duaId] in [catalog].
     */
    fun availableRecitersFor(duaId: DuaId, catalog: StreamCatalog): List<DuaReciterChoice> {
        val matchingRemoteEntries = catalog.findDuasFor(duaId)
        val matchedRemoteIds = mutableSetOf<String>()
        val namedChoices = namedDuaReciters.filter {
            ClockSettings.isDuaReciterAvailable(duaId, it.id)
        }.map { reciter ->
            val remoteMatch = findMatchingRemoteForReciter(duaId, reciter, matchingRemoteEntries)
            if (remoteMatch != null) matchedRemoteIds.add(remoteMatch.id)
            val localRaw = bundledReciterRawName(duaId, reciter.id)
            val hasLocal = platform.hasBundledAsset(localRaw)
            DuaReciterChoice(
                id = reciter.id,
                labelAr = reciter.labelAr,
                tier = if (remoteMatch != null) AudioTier.STREAMED else AudioTier.BUNDLED,
                isLocallyBundled = hasLocal
            )
        }

        val extraRemoteChoices = matchingRemoteEntries
            .filter { entry ->
                entry.id !in matchedRemoteIds &&
                    (entry.reciterAr.isNotBlank() || (entry.id != duaId.id && entry.id != duaId.bundledRawName))
            }
            .map { entry ->
                DuaReciterChoice(
                    id = "$STREAM_RECITER_PREFIX${entry.id}",
                    labelAr = entry.reciterAr.ifBlank { entry.titleAr },
                    tier = AudioTier.STREAMED,
                    isLocallyBundled = false
                )
            }

        val defaultReciterId = ClockSettings.defaultReciterFor(duaId)
        return namedChoices.sortedByDescending { it.id == defaultReciterId } + extraRemoteChoices
    }

    // --- Actor dispatch ---

    private fun processEvent(event: InternalEvent) {
        when (event) {
            is InternalEvent.SettingsUpdated -> {
                applySettingsUpdate(event.settings)
                if (!settingsReady) {
                    settingsReady = true
                    drainDeferredCommands()
                }
                return
            }
            is InternalEvent.CatalogUpdated -> {
                applyCatalogUpdate(event.catalog)
                return
            }
            is InternalEvent.RetryFailedStreams -> {
                failedStreamIdsInSession.clear()
                return
            }
            else -> Unit
        }

        // Sync StateFlow inputs immediately before executing commands so callers/tests that mutate
        // a StateFlow and immediately issue a command never see stale values.
        (settings as? StateFlow<ClockSettings>)?.value?.let { latest ->
            if (latest != currentSettings) applySettingsUpdate(latest)
        }
        (catalog as? StateFlow<StreamCatalog>)?.value?.let { latest ->
            if (latest != currentCatalog) applyCatalogUpdate(latest)
        }

        if (!settingsReady) {
            when (event) {
                is InternalEvent.StartAdhan,
                is InternalEvent.EnqueueDua,
                is InternalEvent.PlayDuaNow,
                is InternalEvent.ToggleDuaPlayPause,
                is InternalEvent.SkipCurrentDua,
                is InternalEvent.DismissAdhan,
                is InternalEvent.DismissAdhanIfSession,
                is InternalEvent.StopAll -> {
                    deferredBeforeReady.addLast(event)
                    return
                }
                else -> Unit
            }
        }

        executeReadyEvent(event)
    }

    private fun drainDeferredCommands() {
        while (deferredBeforeReady.isNotEmpty()) {
            executeReadyEvent(deferredBeforeReady.removeFirst())
        }
    }

    private fun executeReadyEvent(event: InternalEvent) {
        when (event) {
            is InternalEvent.StartAdhan -> handleStartAdhan(event)
            is InternalEvent.DismissAdhan -> handleDismissAdhan(sessionIdFilter = null)
            is InternalEvent.DismissAdhanIfSession -> handleDismissAdhan(sessionIdFilter = event.sessionId)
            is InternalEvent.EnqueueDua -> handleEnqueueDua(event.slot, event.onlyIfIdle)
            is InternalEvent.PlayDuaNow -> handlePlayDuaNow(event.request)
            is InternalEvent.ToggleDuaPlayPause -> handleToggleDuaPlayPause(event.ifIdle)
            is InternalEvent.SkipCurrentDua -> handleSkipCurrentDua(event.ifQueueEmpty)
            is InternalEvent.StopAll -> handleStopAll()
            is InternalEvent.PlatformSignal -> handlePlatformSignal(event.signal)
            is InternalEvent.ApplyFadeStep -> handleFadeStep(event.token, event.gain)
            is InternalEvent.GapElapsed -> handleGapElapsed(event.token)
            is InternalEvent.ProgressTick -> handleProgressTick(event.token)
            is InternalEvent.SettingsUpdated,
            is InternalEvent.CatalogUpdated,
            is InternalEvent.RetryFailedStreams -> Unit
        }
    }

    // --- Settings & Catalog reactivity ---

    private fun applySettingsUpdate(newSettings: ClockSettings) {
        val oldSettings = currentSettings
        currentSettings = newSettings
        if (oldSettings == newSettings) return

        when (val st = _playbackState.value) {
            is PlaybackState.Adhan -> {
                val isFajr = st.milestone == PrayerMilestone.FAJR
                val oldGain = targetAdhanVolume(isFajr, oldSettings)
                val newGain = targetAdhanVolume(isFajr, newSettings)
                if (oldGain != newGain || oldSettings.muted != newSettings.muted) {
                    // Immediately cancel any active 3-second fade-in so mute/volume changes stick.
                    cancelFade()
                    platform.setVolume(newGain)
                }
                if (st.isMuted != newSettings.muted) {
                    _playbackState.value = st.copy(isMuted = newSettings.muted)
                }
            }
            is PlaybackState.Dua -> {
                val oldGain = targetDuaVolume(oldSettings)
                val newGain = targetDuaVolume(newSettings)
                if (oldGain != newGain || oldSettings.muted != newSettings.muted) {
                    platform.setVolume(newGain)
                }
                if (st.isMuted != newSettings.muted) {
                    _playbackState.value = st.copy(isMuted = newSettings.muted)
                }
            }
            is PlaybackState.PendingDua -> {
                if (st.isMuted != newSettings.muted) {
                    _playbackState.value = st.copy(isMuted = newSettings.muted)
                }
            }
            is PlaybackState.Idle -> {
                if (st.isMuted != newSettings.muted) {
                    _playbackState.value = st.copy(isMuted = newSettings.muted)
                }
            }
        }
    }

    private fun applyCatalogUpdate(newCatalog: StreamCatalog) {
        val changed = hasObservedCatalog && newCatalog != currentCatalog
        hasObservedCatalog = true
        currentCatalog = newCatalog
        if (changed) {
            failedStreamIdsInSession.clear()
        }
    }

    // --- Adhan lifecycle ---

    private fun handleStartAdhan(event: InternalEvent.StartAdhan) {
        // Supersede any existing Adhan without dropping audio focus in between.
        activeAdhanSession?.let { prior ->
            cancelFade()
            cancelProgress()
            closeQuietly(prior.mediaSessionHandle)
            activeAdhanSession = null
            activeAdhanCandidate = null
            val superseded = AdhanFinished(prior.milestone, prior.isTest, AdhanEndReason.SUPERSEDED)
            _adhanFinished.tryEmit(superseded)
            prior.completion.complete(superseded)
        }

        // Immediately preempt and clear any active or queued Du'as (never resume after Adhan).
        cancelGap()
        cancelProgress()
        cancelFade()
        duaQueue = duaQueue.onAdhanTriggered()
        activeDuaCandidate = null
        hasActiveDuaFocus = false
        pausedByTransientFocusLoss = false

        failedAdhanRawInAttempt.clear()

        platform.requestAudioFocus(AudioFocusMode.TRANSIENT)
        val mediaHandle = platform.attachAdhanDismissSession()
        val session = ActiveAdhanSession(
            sessionId = event.sessionId,
            milestone = event.milestone,
            isTest = event.isTest,
            completion = event.completion,
            mediaSessionHandle = mediaHandle
        )
        activeAdhanSession = session

        val isFajr = event.milestone == PrayerMilestone.FAJR
        val initialCandidate = resolvePreferredAdhan(isFajr)
        startAdhanWithFallback(session, initialCandidate)
    }

    private fun startAdhanWithFallback(session: ActiveAdhanSession, firstCandidate: AudioCandidate?) {
        val isFajr = session.milestone == PrayerMilestone.FAJR
        var candidate = firstCandidate
        while (candidate != null) {
            val targetGain = targetAdhanVolume(isFajr, currentSettings)
            val initialGain = computeAdhanFadeGain(0L, targetGain)
            val target = candidate.toPlatformTarget()
            if (target != null && platform.play(target, initialGain)) {
                activeAdhanCandidate = candidate
                _playbackState.value = PlaybackState.Adhan(
                    milestone = session.milestone,
                    audio = candidate.toActiveAudio(),
                    isTest = session.isTest,
                    positionMs = 0L,
                    durationMs = 0L,
                    isMuted = currentSettings.muted
                )
                startAdhanFadeIn(targetGain)
                startProgressTicker()
                return
            }
            // Synchronous failure -> record bundled failure if applicable and cascade.
            val preferredLocalRaw = if (candidate.tier == AudioTier.STREAMED) candidate.bundledRawName else null
            if (candidate.tier == AudioTier.BUNDLED) {
                candidate.bundledRawName?.let { failedAdhanRawInAttempt.add(it) }
            }
            candidate = nextAdhanFallback(isFajr, preferredBundledRawName = preferredLocalRaw)
        }

        // All Adhan candidates exhausted -> stop silently and clean up.
        finishActiveAdhan(AdhanEndReason.FAILED_SILENTLY, stopPlatform = true)
    }

    private fun handleDismissAdhan(sessionIdFilter: Long?) {
        val session = activeAdhanSession ?: return
        if (sessionIdFilter != null && session.sessionId != sessionIdFilter) return
        finishActiveAdhan(AdhanEndReason.DISMISSED, stopPlatform = true)
    }

    private fun finishActiveAdhan(reason: AdhanEndReason, stopPlatform: Boolean) {
        val session = activeAdhanSession ?: return
        activeAdhanSession = null
        activeAdhanCandidate = null
        failedAdhanRawInAttempt.clear()

        cancelFade()
        cancelProgress()
        if (stopPlatform) {
            platform.stop()
        }
        closeQuietly(session.mediaSessionHandle)
        platform.abandonAudioFocus()

        // Transition to Idle BEFORE notifying listeners so Post-Adhan Du'a observers see Idle.
        _playbackState.value = PlaybackState.Idle(isMuted = currentSettings.muted)

        val finished = AdhanFinished(
            milestone = session.milestone,
            isTest = session.isTest,
            reason = reason
        )
        _adhanFinished.tryEmit(finished)
        session.completion.complete(finished)
    }

    // --- Du'a lifecycle & overlap queue ---

    private fun handleEnqueueDua(slot: PlannedDuaSlot, onlyIfIdle: Boolean) {
        if (_playbackState.value is PlaybackState.Adhan) return
        if (onlyIfIdle && _playbackState.value !is PlaybackState.Idle) return

        val wasQueueEmpty = duaQueue.active == null
        duaQueue = duaQueue.enqueue(slot, overlapGapSeconds = OVERLAP_GAP_SECONDS)

        if (wasQueueEmpty && duaQueue.active != null) {
            startActiveDuaSlot()
        } else {
            syncQueuedCountOnState()
        }
    }

    private fun handlePlayDuaNow(request: DuaRequest) {
        if (_playbackState.value is PlaybackState.Adhan) return
        playDuaNowInternal(request)
    }

    private fun playDuaNowInternal(request: DuaRequest, avoidBundledRawName: String? = null) {
        cancelGap()
        cancelProgress()
        val now = ZonedDateTime.now(clock.withZone(currentSettings.activeZoneId))
        val slot = PlannedDuaSlot(
            duaId = request.duaId,
            scheduledAt = now,
            source = DuaSlotSource.MANUAL,
            priorityOrder = 0,
            remoteCatalogEntryId = request.remoteCatalogEntryId
        )
        duaQueue = DuaPlaybackQueueState(active = slot)
        startActiveDuaSlot(avoidBundledRawName = avoidBundledRawName)
    }

    private fun handleToggleDuaPlayPause(ifIdle: () -> DuaRequest?) {
        when (val st = _playbackState.value) {
            is PlaybackState.Adhan -> Unit
            is PlaybackState.Idle -> {
                val request = ifIdle() ?: return
                playDuaNowInternal(request)
            }
            is PlaybackState.PendingDua -> {
                cancelGap()
                startActiveDuaSlot()
            }
            is PlaybackState.Dua -> {
                pausedByTransientFocusLoss = false
                if (st.isPaused) {
                    platform.resume()
                    _playbackState.value = st.copy(isPaused = false)
                    startProgressTicker()
                } else {
                    platform.pause()
                    _playbackState.value = st.copy(isPaused = true)
                    cancelProgress()
                }
            }
        }
    }

    private fun handleSkipCurrentDua(ifQueueEmpty: () -> DuaRequest?) {
        when (val st = _playbackState.value) {
            is PlaybackState.Adhan,
            is PlaybackState.Idle -> Unit

            is PlaybackState.PendingDua -> {
                cancelGap()
                startActiveDuaSlot()
            }

            is PlaybackState.Dua -> {
                val previousBundledRaw = st.audio.bundledRawName
                cancelProgress()
                platform.stop()
                if (duaQueue.pending.isNotEmpty()) {
                    duaQueue = duaQueue.onActiveCompleted()
                    startActiveDuaSlot(avoidBundledRawName = previousBundledRaw)
                } else {
                    val replacement = ifQueueEmpty()
                    if (replacement != null) {
                        playDuaNowInternal(replacement, avoidBundledRawName = previousBundledRaw)
                    } else {
                        transitionToIdleFromDua(stopPlatform = false)
                    }
                }
            }
        }
    }

    private fun handleStopAll() {
        if (activeAdhanSession != null) {
            finishActiveAdhan(AdhanEndReason.DISMISSED, stopPlatform = true)
            return
        }
        transitionToIdleFromDua(stopPlatform = true)
    }

    private fun startActiveDuaSlot(avoidBundledRawName: String? = null) {
        var avoidRaw = avoidBundledRawName
        while (true) {
            val slot = duaQueue.active
            if (slot == null) {
                transitionToIdleFromDua(stopPlatform = false)
                return
            }

            resetStreamFailuresIfCityDayChanged()
            failedBundledDuaRawInAttempt.clear()
            avoidBundledDuaRawInAttempt = avoidRaw
            pausedByTransientFocusLoss = false

            val initialCandidate = resolveDuaSlot(slot, avoidBundledRawName = avoidRaw)
            if (tryStartDuaCandidates(slot, initialCandidate)) {
                return
            }

            // Exhausted every Streamed and Bundled candidate for this slot -> never wedge!
            // Advance immediately to the next queued slot without a 5-second gap.
            avoidRaw = null
            duaQueue = duaQueue.onActiveCompleted()
        }
    }

    private fun tryStartDuaCandidates(slot: PlannedDuaSlot, firstCandidate: AudioCandidate?): Boolean {
        var candidate = firstCandidate
        while (candidate != null) {
            val target = candidate.toPlatformTarget()
            if (!hasActiveDuaFocus) {
                platform.requestAudioFocus(AudioFocusMode.PERMANENT)
                hasActiveDuaFocus = true
            }
            val gain = targetDuaVolume(currentSettings)
            if (target != null && platform.play(target, gain)) {
                activeDuaCandidate = candidate
                _playbackState.value = PlaybackState.Dua(
                    audio = candidate.toActiveAudio(),
                    source = slot.source,
                    isPaused = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    queuedCount = duaQueue.pending.size,
                    isMuted = currentSettings.muted
                )
                startProgressTicker()
                return true
            }
            candidate = recordDuaFailureAndPickNextFallback(candidate, slot.duaId)
        }
        return false
    }

    private fun transitionToIdleFromDua(stopPlatform: Boolean) {
        cancelGap()
        cancelProgress()
        cancelFade()
        if (stopPlatform) {
            platform.stop()
        }
        if (hasActiveDuaFocus) {
            platform.abandonAudioFocus()
            hasActiveDuaFocus = false
        }
        duaQueue = DuaPlaybackQueueState()
        activeDuaCandidate = null
        pausedByTransientFocusLoss = false
        failedBundledDuaRawInAttempt.clear()
        _playbackState.value = PlaybackState.Idle(isMuted = currentSettings.muted)
    }

    private fun syncQueuedCountOnState() {
        when (val st = _playbackState.value) {
            is PlaybackState.Dua -> _playbackState.value = st.copy(queuedCount = duaQueue.pending.size)
            is PlaybackState.PendingDua -> _playbackState.value = st.copy(queuedCount = duaQueue.pending.size)
            else -> Unit
        }
    }

    // --- Platform signals ---

    private fun handlePlatformSignal(signal: PlatformAudioSignal) {
        when (signal) {
            is PlatformAudioSignal.Ready -> {
                when (val st = _playbackState.value) {
                    is PlaybackState.Adhan -> _playbackState.value = st.copy(durationMs = signal.durationMs)
                    is PlaybackState.Dua -> _playbackState.value = st.copy(durationMs = signal.durationMs)
                    else -> Unit
                }
            }

            PlatformAudioSignal.PlaybackEnded -> handlePlaybackEnded()

            is PlatformAudioSignal.PlaybackFailed -> handleAsyncPlaybackFailure()

            PlatformAudioSignal.RemoteDismissRequested -> {
                if (activeAdhanSession != null) {
                    finishActiveAdhan(AdhanEndReason.DISMISSED, stopPlatform = true)
                }
            }

            is PlatformAudioSignal.AudioFocusChanged -> handleFocusChange(signal.change)
        }
    }

    private fun handlePlaybackEnded() {
        when (_playbackState.value) {
            is PlaybackState.Adhan -> {
                finishActiveAdhan(AdhanEndReason.COMPLETED_NATURALLY, stopPlatform = false)
            }

            is PlaybackState.Dua -> {
                cancelProgress()
                duaQueue = duaQueue.onActiveCompleted()
                val nextSlot = duaQueue.active
                if (nextSlot == null) {
                    transitionToIdleFromDua(stopPlatform = false)
                } else {
                    activeDuaCandidate = null
                    pausedByTransientFocusLoss = false
                    _playbackState.value = PlaybackState.PendingDua(
                        nextDuaId = nextSlot.duaId,
                        queuedCount = duaQueue.pending.size,
                        isMuted = currentSettings.muted
                    )
                    val gapSeconds = duaQueue.pendingGapSeconds.coerceAtLeast(0L)
                    startGapTimer(gapSeconds * 1_000L)
                }
            }

            else -> Unit
        }
    }

    private fun handleAsyncPlaybackFailure() {
        when (_playbackState.value) {
            is PlaybackState.Adhan -> {
                val session = activeAdhanSession ?: return
                val failed = activeAdhanCandidate
                cancelFade()
                cancelProgress()
                if (failed?.tier == AudioTier.BUNDLED) {
                    failed.bundledRawName?.let { failedAdhanRawInAttempt.add(it) }
                }
                val isFajr = session.milestone == PrayerMilestone.FAJR
                val preferredLocalRaw = if (failed?.tier == AudioTier.STREAMED) failed.bundledRawName else null
                val nextCandidate = nextAdhanFallback(isFajr, preferredBundledRawName = preferredLocalRaw)
                startAdhanWithFallback(session, nextCandidate)
            }

            is PlaybackState.Dua -> {
                val slot = duaQueue.active
                val failed = activeDuaCandidate
                cancelProgress()
                if (slot == null || failed == null) {
                    transitionToIdleFromDua(stopPlatform = false)
                    return
                }
                val fallback = recordDuaFailureAndPickNextFallback(failed, slot.duaId)
                if (!tryStartDuaCandidates(slot, fallback)) {
                    // Exhausted all fallbacks for this Du'a -> advance without wedging!
                    duaQueue = duaQueue.onActiveCompleted()
                    startActiveDuaSlot()
                }
            }

            else -> Unit
        }
    }

    private fun handleFocusChange(change: PlatformFocusChange) {
        when (change) {
            PlatformFocusChange.LOSS_PERMANENT -> {
                if (_playbackState.value is PlaybackState.Dua || _playbackState.value is PlaybackState.PendingDua) {
                    transitionToIdleFromDua(stopPlatform = true)
                }
            }
            PlatformFocusChange.LOSS_TRANSIENT -> {
                val st = _playbackState.value
                if (st is PlaybackState.Dua && !st.isPaused) {
                    pausedByTransientFocusLoss = true
                    platform.pause()
                    _playbackState.value = st.copy(isPaused = true)
                    cancelProgress()
                }
            }
            PlatformFocusChange.GAIN -> {
                val st = _playbackState.value
                if (st is PlaybackState.Dua && st.isPaused && pausedByTransientFocusLoss) {
                    pausedByTransientFocusLoss = false
                    platform.resume()
                    _playbackState.value = st.copy(isPaused = false)
                    startProgressTicker()
                }
            }
        }
    }

    // --- Coroutine timers (serialized back through mailbox with generation tokens) ---

    private fun startAdhanFadeIn(targetVolume: Float) {
        cancelFade()
        if (targetVolume <= 0f) return
        val token = ++activeFadeToken
        fadeJob = scope.launch {
            var elapsed = 0L
            while (isActive && elapsed < ADHAN_FADE_IN_DURATION_MS) {
                delay(ADHAN_FADE_STEP_MS)
                elapsed += ADHAN_FADE_STEP_MS
                val gain = computeAdhanFadeGain(elapsed, targetVolume)
                mailbox.trySend(InternalEvent.ApplyFadeStep(token, gain))
            }
        }
    }

    private fun handleFadeStep(token: Long, gain: Float) {
        if (token != activeFadeToken) return
        if (_playbackState.value !is PlaybackState.Adhan) return
        platform.setVolume(gain)
    }

    private fun cancelFade() {
        activeFadeToken++
        fadeJob?.cancel()
        fadeJob = null
    }

    private fun startGapTimer(delayMs: Long) {
        cancelGap()
        val token = ++activeGapToken
        if (delayMs <= 0L) {
            mailbox.trySend(InternalEvent.GapElapsed(token))
            return
        }
        gapJob = scope.launch {
            delay(delayMs)
            mailbox.trySend(InternalEvent.GapElapsed(token))
        }
    }

    private fun handleGapElapsed(token: Long) {
        if (token != activeGapToken) return
        if (_playbackState.value !is PlaybackState.PendingDua) return
        startActiveDuaSlot()
    }

    private fun cancelGap() {
        activeGapToken++
        gapJob?.cancel()
        gapJob = null
    }

    private fun startProgressTicker() {
        cancelProgress()
        val token = ++activeProgressToken
        progressJob = scope.launch {
            while (isActive) {
                delay(PROGRESS_TICK_MS)
                mailbox.trySend(InternalEvent.ProgressTick(token))
            }
        }
    }

    private fun handleProgressTick(token: Long) {
        if (token != activeProgressToken) return
        val progress = platform.playbackProgress()
        when (val st = _playbackState.value) {
            is PlaybackState.Adhan -> {
                _playbackState.value = st.copy(
                    positionMs = progress.positionMs,
                    durationMs = if (progress.durationMs > 0L) progress.durationMs else st.durationMs
                )
            }
            is PlaybackState.Dua -> {
                if (!st.isPaused) {
                    _playbackState.value = st.copy(
                        positionMs = progress.positionMs,
                        durationMs = if (progress.durationMs > 0L) progress.durationMs else st.durationMs
                    )
                }
            }
            else -> Unit
        }
    }

    private fun cancelProgress() {
        activeProgressToken++
        progressJob?.cancel()
        progressJob = null
    }

    // --- Internalized Audio Tier resolution, Silent Fallback, and Volume/Fade math ---

    private fun resolvePreferredAdhan(isFajr: Boolean): AudioCandidate {
        val preferredId = if (isFajr && currentSettings.useSeparateFajrAdhan) {
            currentSettings.selectedFajrAdhanId
        } else {
            currentSettings.selectedAdhanId
        }
        val bundledMatch = bundledAdhanCandidates.firstOrNull { it.id == preferredId }
        // Allow Stream Catalog to override any named bundled Adhan slot (falling back to local copy first).
        currentCatalog.findAdhan(preferredId)?.let { remote ->
            return AudioCandidate(
                id = remote.id,
                titleAr = remote.titleAr.ifBlank { bundledMatch?.titleAr.orEmpty() },
                reciterAr = remote.reciterAr.ifBlank { bundledMatch?.reciterAr.orEmpty() },
                tier = AudioTier.STREAMED,
                bundledRawName = bundledMatch?.bundledRawName,
                streamUrl = remote.url
            )
        }
        if (bundledMatch != null) return bundledMatch
        return if (isFajr && currentSettings.useSeparateFajrAdhan) {
            bundledAdhanCandidates.first { it.id == ClockSettings.DEFAULT_FAJR_ADHAN_ID }
        } else {
            bundledAdhanCandidates.first { it.id == ClockSettings.DEFAULT_ADHAN_ID }
        }
    }

    private fun nextAdhanFallback(
        isFajr: Boolean,
        preferredBundledRawName: String? = null
    ): AudioCandidate? {
        if (preferredBundledRawName != null && preferredBundledRawName !in failedAdhanRawInAttempt) {
            bundledAdhanCandidates.firstOrNull { it.bundledRawName == preferredBundledRawName }?.let { return it }
        }
        val cascadeIds = if (isFajr && currentSettings.useSeparateFajrAdhan) {
            listOf(ClockSettings.DEFAULT_FAJR_ADHAN_ID, ClockSettings.DEFAULT_ADHAN_ID)
        } else {
            listOf(ClockSettings.DEFAULT_ADHAN_ID, ClockSettings.DEFAULT_FAJR_ADHAN_ID)
        }
        val nextId = cascadeIds.firstOrNull { it !in failedAdhanRawInAttempt } ?: return null
        return bundledAdhanCandidates.firstOrNull { it.id == nextId }
    }

    private fun resolveDuaSlot(
        slot: PlannedDuaSlot,
        avoidBundledRawName: String? = null
    ): AudioCandidate? {
        val remoteId = slot.remoteCatalogEntryId
        if (remoteId != null) {
            val remote = currentCatalog.findDua(remoteId)
            if (remote != null && remote.id !in failedStreamIdsInSession) {
                return remote.toStreamedCandidate(bundledFallbackRaw = null)
            }
            return nextBundledFallbackDua(
                failedBundledRawNames = failedBundledDuaRawInAttempt,
                avoidBundledRawName = avoidBundledRawName
            )
        }
        val duaId = slot.duaId
        val selectedReciterId = currentSettings.selectedReciterFor(duaId)

        // 1. Explicit remote Stream Catalog reciter ("stream:<entryId>")
        if (selectedReciterId.startsWith(STREAM_RECITER_PREFIX)) {
            val remoteEntryId = selectedReciterId.removePrefix(STREAM_RECITER_PREFIX)
            val remote = currentCatalog.findDua(remoteEntryId)
            if (remote != null && remote.id !in failedStreamIdsInSession) {
                return remote.toStreamedCandidate(
                    bundledFallbackRaw = duaId.bundledRawName,
                    defaultTitleAr = duaId.titleAr
                )
            }
        } else {
            // 2. Named Shia Du'a reciter slot (Stream Catalog match first, then local `<duaId>_<reciterId>`)
            val namedReciter = namedDuaReciters.firstOrNull { it.id == selectedReciterId }
            if (namedReciter != null) {
                val matchingEntries = currentCatalog.findDuasFor(duaId)
                val remoteMatch = findMatchingRemoteForReciter(duaId, namedReciter, matchingEntries)
                val reciterLocalRaw = bundledReciterRawName(duaId, namedReciter.id)
                if (remoteMatch != null && remoteMatch.id !in failedStreamIdsInSession) {
                    val preferredFallbackRaw = if (platform.hasBundledAsset(reciterLocalRaw)) {
                        reciterLocalRaw
                    } else {
                        duaId.bundledRawName
                    }
                    return remoteMatch.toStreamedCandidate(
                        bundledFallbackRaw = preferredFallbackRaw,
                        defaultTitleAr = duaId.titleAr
                    )
                }
                if (reciterLocalRaw !in failedBundledDuaRawInAttempt && platform.hasBundledAsset(reciterLocalRaw)) {
                    return AudioCandidate(
                        id = duaId.id,
                        titleAr = duaId.titleAr,
                        reciterAr = namedReciter.labelAr,
                        tier = AudioTier.BUNDLED,
                        bundledRawName = reciterLocalRaw
                    )
                }
                // No recording by this reciter and nothing bundled: play whichever one the catalog lists.
                if (remoteMatch == null && duaId.bundledRawName == null) {
                    val anyRemote = currentCatalog.findDuaFor(duaId)
                    if (anyRemote != null && anyRemote.id !in failedStreamIdsInSession) {
                        return anyRemote.toStreamedCandidate(
                            bundledFallbackRaw = duaId.bundledRawName,
                            defaultTitleAr = duaId.titleAr
                        )
                    }
                }
            }
        }

        // 3. Last resort: the Du'a's bundled recording, then the offline core
        val rawName = duaId.bundledRawName
        if (rawName != null && rawName !in failedBundledDuaRawInAttempt) {
            return duaId.toBundledCandidate()
        }
        return nextBundledFallbackDua(
            failedBundledRawNames = failedBundledDuaRawInAttempt,
            avoidBundledRawName = avoidBundledRawName
        )
    }

    private fun recordDuaFailureAndPickNextFallback(
        failed: AudioCandidate,
        slotDuaId: DuaId
    ): AudioCandidate? =
        when (failed.tier) {
            AudioTier.STREAMED -> {
                failedStreamIdsInSession.add(failed.id)
                nextBundledFallbackDua(
                    failedBundledRawNames = failedBundledDuaRawInAttempt,
                    preferredBundledRawName = failed.bundledRawName ?: slotDuaId.bundledRawName,
                    preferredDuaId = slotDuaId,
                    avoidBundledRawName = avoidBundledDuaRawInAttempt
                )
            }
            AudioTier.BUNDLED -> {
                failed.bundledRawName?.let { failedBundledDuaRawInAttempt.add(it) }
                nextBundledFallbackDua(
                    failedBundledRawNames = failedBundledDuaRawInAttempt,
                    preferredBundledRawName = slotDuaId.bundledRawName,
                    preferredDuaId = slotDuaId,
                    avoidBundledRawName = avoidBundledDuaRawInAttempt
                )
            }
        }

    private fun nextBundledFallbackDua(
        failedBundledRawNames: Set<String>,
        preferredBundledRawName: String? = null,
        preferredDuaId: DuaId? = null,
        avoidBundledRawName: String? = null
    ): AudioCandidate? {
        if (preferredBundledRawName != null &&
            preferredBundledRawName !in failedBundledRawNames &&
            preferredBundledRawName != avoidBundledRawName
        ) {
            val matching = DuaId.entries.firstOrNull { it.bundledRawName == preferredBundledRawName }
            if (matching != null) return matching.toBundledCandidate()
            if (preferredDuaId != null && platform.hasBundledAsset(preferredBundledRawName)) {
                val reciterLabel = namedDuaReciters
                    .firstOrNull { bundledReciterRawName(preferredDuaId, it.id) == preferredBundledRawName }
                    ?.labelAr.orEmpty()
                return AudioCandidate(
                    id = preferredDuaId.id,
                    titleAr = preferredDuaId.titleAr,
                    reciterAr = reciterLabel,
                    tier = AudioTier.BUNDLED,
                    bundledRawName = preferredBundledRawName
                )
            }
        }
        val distinct = BUNDLED_DUA_FALLBACK_ORDER.firstOrNull { dua ->
            val raw = dua.bundledRawName
            raw != null && raw !in failedBundledRawNames && raw != avoidBundledRawName
        }
        if (distinct != null) return distinct.toBundledCandidate()

        val fallback = BUNDLED_DUA_FALLBACK_ORDER.firstOrNull { dua ->
            val raw = dua.bundledRawName
            raw != null && raw !in failedBundledRawNames
        } ?: return null
        return fallback.toBundledCandidate()
    }

    private fun findMatchingRemoteForReciter(
        duaId: DuaId,
        reciter: NamedDuaReciter,
        candidates: List<StreamDuaEntry>
    ): StreamDuaEntry? {
        val isDefault = reciter.id == ClockSettings.defaultReciterFor(duaId)
        val expectedId = "${duaId.id}_${reciter.id}"
        // A catalog entry named after the Du'a itself overrides its own reciter, or the default if unnamed.
        return candidates.firstOrNull {
            (it.id == duaId.id || it.id == duaId.bundledRawName) &&
                (it.reciterAr.trim() == reciter.labelAr || (isDefault && it.reciterAr.isBlank()))
        }
            ?: candidates.firstOrNull { it.id.equals(expectedId, ignoreCase = true) }
            ?: candidates.firstOrNull { it.reciterAr.trim() == reciter.labelAr }
    }

    private fun resetStreamFailuresIfCityDayChanged() {
        val cityToday = clock.instant().atZone(currentSettings.activeZoneId).toLocalDate()
        if (failedStreamCityDate != cityToday) {
            failedStreamCityDate = cityToday
            failedStreamIdsInSession.clear()
        }
    }

    private fun targetAdhanVolume(isFajr: Boolean, settings: ClockSettings): Float {
        if (settings.muted) return 0f
        val vol = if (isFajr && settings.useSeparateFajrAdhan) {
            settings.fajrAdhanVolume
        } else {
            settings.adhanVolume
        }
        return vol.coerceIn(0f, 1f)
    }

    private fun targetDuaVolume(settings: ClockSettings): Float =
        if (settings.muted) 0f else settings.duaVolume.coerceIn(0f, 1f)

    private fun computeAdhanFadeGain(elapsedMs: Long, targetVolume: Float): Float {
        val clampedTarget = targetVolume.coerceIn(0f, 1f)
        if (clampedTarget <= 0f) return 0f
        if (elapsedMs >= ADHAN_FADE_IN_DURATION_MS) return clampedTarget
        val start = minOf(ADHAN_FADE_START_GAIN, clampedTarget)
        val fraction = (elapsedMs.coerceAtLeast(0L).toFloat() / ADHAN_FADE_IN_DURATION_MS.toFloat())
            .coerceIn(0f, 1f)
        return start + (clampedTarget - start) * fraction
    }

    private fun closeQuietly(closeable: AutoCloseable) {
        runCatching { closeable.close() }
    }

    // --- Internal data structures ---

    private data class NamedDuaReciter(
        val id: String,
        val labelAr: String
    )

    private data class ActiveAdhanSession(
        val sessionId: Long,
        val milestone: PrayerMilestone,
        val isTest: Boolean,
        val completion: CompletableDeferred<AdhanFinished>,
        val mediaSessionHandle: AutoCloseable
    )

    private data class AudioCandidate(
        val id: String,
        val titleAr: String,
        val reciterAr: String,
        val tier: AudioTier,
        val bundledRawName: String? = null,
        val streamUrl: String? = null,
        val streamEntry: StreamDuaEntry? = null
    ) {
        fun toPlatformTarget(): PlatformAudioTarget? = when (tier) {
            AudioTier.BUNDLED -> bundledRawName?.let { PlatformAudioTarget.BundledRaw(it) }
            AudioTier.STREAMED -> streamUrl?.let { PlatformAudioTarget.RemoteStream(it) }
        }

        fun toActiveAudio(): ActiveAudio = ActiveAudio(
            id = id,
            titleAr = titleAr,
            reciterAr = reciterAr,
            tier = tier,
            bundledRawName = bundledRawName,
            streamEntry = streamEntry
        )
    }

    private sealed interface InternalEvent {
        data class SettingsUpdated(val settings: ClockSettings) : InternalEvent
        data class CatalogUpdated(val catalog: StreamCatalog) : InternalEvent
        data class StartAdhan(
            val sessionId: Long,
            val milestone: PrayerMilestone,
            val isTest: Boolean,
            val completion: CompletableDeferred<AdhanFinished>
        ) : InternalEvent
        data object DismissAdhan : InternalEvent
        data class DismissAdhanIfSession(val sessionId: Long) : InternalEvent
        data class EnqueueDua(val slot: PlannedDuaSlot, val onlyIfIdle: Boolean) : InternalEvent
        data class PlayDuaNow(val request: DuaRequest) : InternalEvent
        data class ToggleDuaPlayPause(val ifIdle: () -> DuaRequest?) : InternalEvent
        data class SkipCurrentDua(val ifQueueEmpty: () -> DuaRequest?) : InternalEvent
        data object StopAll : InternalEvent
        data object RetryFailedStreams : InternalEvent
        data class PlatformSignal(val signal: PlatformAudioSignal) : InternalEvent
        data class ApplyFadeStep(val token: Long, val gain: Float) : InternalEvent
        data class GapElapsed(val token: Long) : InternalEvent
        data class ProgressTick(val token: Long) : InternalEvent
    }

    private fun DuaId.toBundledCandidate(): AudioCandidate = AudioCandidate(
        id = id,
        titleAr = titleAr,
        reciterAr = namedDuaReciters.firstOrNull { it.id == bundledReciterId }?.labelAr.orEmpty(),
        tier = AudioTier.BUNDLED,
        bundledRawName = bundledRawName
    )

    private fun StreamDuaEntry.toStreamedCandidate(
        bundledFallbackRaw: String?,
        defaultTitleAr: String = titleAr
    ): AudioCandidate = AudioCandidate(
        id = id,
        titleAr = titleAr.ifBlank { defaultTitleAr },
        reciterAr = reciterAr,
        tier = AudioTier.STREAMED,
        bundledRawName = bundledFallbackRaw,
        streamUrl = url,
        streamEntry = this
    )

    companion object {
        const val ADHAN_ABDULHAI_QAMBAR_ID: String = "adhan_abdulhai_qambar"
        const val ADHAN_ALI_HAMADI_ID: String = "adhan_ali_hamadi"
        const val ADHAN_ABAZAR_ID: String = "adhan_abazar"
        const val STREAM_RECITER_PREFIX: String = ClockSettings.STREAM_RECITER_PREFIX
        const val DUA_RECITER_ABAZAR_ID: String = "abazar"
        const val DUA_RECITER_MAYTHAM_ID: String = "maytham_altammar"
        const val DUA_RECITER_GHAREEB_ID: String = "hussain_ghareeb"
        const val DUA_RECITER_QAMBAR_ID: String = "abdulhai_qambar"
        const val DUA_RECITER_HAMADI_ID: String = "ali_hamadi"
        const val MAX_CACHE_BYTES: Long = 250L * 1024L * 1024L

        fun bundledReciterRawName(duaId: DuaId, reciterId: String): String =
            duaId.bundledRawName?.takeIf { reciterId == duaId.bundledReciterId } ?: "${duaId.id}_$reciterId"

        private val namedDuaReciters: List<NamedDuaReciter> = listOf(
            NamedDuaReciter(DUA_RECITER_ABAZAR_ID, "أباذر الحلواجي"),
            NamedDuaReciter(DUA_RECITER_MAYTHAM_ID, "ميثم التمار"),
            NamedDuaReciter(DUA_RECITER_GHAREEB_ID, "حسين غريب"),
            NamedDuaReciter(DUA_RECITER_QAMBAR_ID, "عبد الحي آل قمبر"),
            NamedDuaReciter(DUA_RECITER_HAMADI_ID, "علي حمادي")
        )

        private const val ADHAN_FADE_IN_DURATION_MS = 3_000L
        private const val ADHAN_FADE_STEP_MS = 100L
        private const val ADHAN_FADE_START_GAIN = 0.15f
        private const val OVERLAP_GAP_SECONDS = 5L
        private const val PROGRESS_TICK_MS = 500L

        private val bundledAdhanCandidates: List<AudioCandidate> = listOf(
            AudioCandidate(
                id = ADHAN_ABDULHAI_QAMBAR_ID,
                titleAr = "عبد الحي آل قمبر",
                reciterAr = "عبد الحي آل قمبر",
                tier = AudioTier.BUNDLED,
                bundledRawName = ADHAN_ABDULHAI_QAMBAR_ID
            ),
            AudioCandidate(
                id = ADHAN_ALI_HAMADI_ID,
                titleAr = "علي حمادي",
                reciterAr = "علي حمادي",
                tier = AudioTier.BUNDLED,
                bundledRawName = ADHAN_ALI_HAMADI_ID
            ),
            AudioCandidate(
                id = ADHAN_ABAZAR_ID,
                titleAr = "أباذر الحلواجي",
                reciterAr = "أباذر الحلواجي",
                tier = AudioTier.BUNDLED,
                bundledRawName = ADHAN_ABAZAR_ID
            )
        )

        private val BUNDLED_DUA_FALLBACK_ORDER: List<DuaId> = listOf(
            DuaId.ZIYARAT_ASHURA,
            DuaId.DUA_SABAH,
            DuaId.DUA_AHD,
            DuaId.DUA_FARAJ
        )

        val bundledAdhans: List<AdhanChoice> = bundledAdhanCandidates.map {
            AdhanChoice(
                id = it.id,
                titleAr = it.titleAr,
                reciterAr = it.reciterAr,
                tier = it.tier
            )
        }

        fun availableAdhans(catalog: StreamCatalog): List<AdhanChoice> {
            val bundledChoices = bundledAdhanCandidates.map { candidate ->
                val remoteOverride = catalog.findAdhan(candidate.id)
                if (remoteOverride != null) {
                    AdhanChoice(
                        id = candidate.id,
                        titleAr = remoteOverride.titleAr.ifBlank { candidate.titleAr },
                        reciterAr = remoteOverride.reciterAr.ifBlank { candidate.reciterAr },
                        tier = AudioTier.STREAMED
                    )
                } else {
                    AdhanChoice(
                        id = candidate.id,
                        titleAr = candidate.titleAr,
                        reciterAr = candidate.reciterAr,
                        tier = AudioTier.BUNDLED
                    )
                }
            }
            val knownIds = bundledAdhanCandidates.map { it.id }.toSet()
            val remoteExtras = catalog.adhans
                .filter { it.id !in knownIds }
                .map { remote ->
                    AdhanChoice(
                        id = remote.id,
                        titleAr = remote.titleAr,
                        reciterAr = remote.reciterAr,
                        tier = AudioTier.STREAMED
                    )
                }
            return bundledChoices + remoteExtras
        }
    }
}
