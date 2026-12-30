package com.clockapp.audio

import kotlinx.coroutines.flow.Flow

/**
 * Target audio recording routed across the platform audio seam.
 * Bundled resources always bypass the LRU disk cache; remote streams use the 250 MB LRU cache.
 */
sealed interface PlatformAudioTarget {
    data class BundledRaw(val rawName: String) : PlatformAudioTarget
    data class RemoteStream(val url: String) : PlatformAudioTarget
}

enum class AudioFocusMode {
    TRANSIENT,
    PERMANENT
}

enum class PlatformFocusChange {
    GAIN,
    LOSS_TRANSIENT,
    LOSS_PERMANENT
}

data class PlaybackProgress(
    val positionMs: Long,
    val durationMs: Long
)

/**
 * Thread-safe asynchronous signals emitted from the platform playback, audio focus,
 * and remote MediaSession controls into [ClockAudioEngine].
 */
sealed interface PlatformAudioSignal {
    data class Ready(val durationMs: Long) : PlatformAudioSignal
    data object PlaybackEnded : PlatformAudioSignal
    data class PlaybackFailed(val detail: String = "") : PlatformAudioSignal
    data class AudioFocusChanged(val change: PlatformFocusChange) : PlatformAudioSignal
    data object RemoteDismissRequested : PlatformAudioSignal
}

/**
 * Single cohesive platform port isolating all Android / Media3 runtime I/O behind
 * [ClockAudioEngine]'s seam: ExoPlayer transport, res/raw/ lookup, 250 MB SimpleCache,
 * AudioManager focus, and dismiss-on-Pause/Stop MediaSession attachment.
 */
interface PlatformAudioPort {
    val signals: Flow<PlatformAudioSignal>

    /**
     * Loads and starts [target] at [initialVolume] in 0f..1f.
     * Returns false if [target] cannot be resolved synchronously (for example, a missing
     * res/raw/ asset or blank URL), without emitting [PlatformAudioSignal.PlaybackFailed].
     * Asynchronous load, network, or decode failures emit [PlatformAudioSignal.PlaybackFailed].
     */
    fun play(target: PlatformAudioTarget, initialVolume: Float): Boolean

    /** Returns true if a Bundled Audio Tier raw resource with [rawName] is present in the APK. */
    fun hasBundledAsset(rawName: String): Boolean

    fun pause()
    fun resume()
    fun stop()
    fun setVolume(volume: Float)
    fun playbackProgress(): PlaybackProgress

    fun requestAudioFocus(mode: AudioFocusMode)
    fun abandonAudioFocus()

    /**
     * Attaches a dismiss-on-Pause/Stop MediaSession backed by the private player.
     * TV remote Pause/Stop emits [PlatformAudioSignal.RemoteDismissRequested] without
     * mutating player state directly. Closing the returned handle releases only that session.
     */
    fun attachAdhanDismissSession(): AutoCloseable

    suspend fun cacheBytesUsed(): Long
    suspend fun clearCache(): Long
}
