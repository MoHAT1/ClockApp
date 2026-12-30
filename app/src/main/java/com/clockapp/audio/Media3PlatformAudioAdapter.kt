package com.clockapp.audio

import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Android / Media3 production adapter behind [PlatformAudioPort]:
 * - Keeps ExoPlayer, ForwardingPlayer, and MediaSession strictly private behind the seam.
 * - Routes Bundled Audio Tier raw resources through DefaultDataSource (bypassing SimpleCache).
 * - Routes Streamed Audio Tier HTTPS URLs through a 250 MB LRU SimpleCache (ADR-0004).
 * - Bridges AudioManager focus requests and callbacks onto [signals].
 */
@OptIn(UnstableApi::class)
class Media3PlatformAudioAdapter(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : PlatformAudioPort {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _signals = MutableSharedFlow<PlatformAudioSignal>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val signals: Flow<PlatformAudioSignal> = _signals.asSharedFlow()

    private val cacheLock = Any()
    private var simpleCache: SimpleCache? = null

    private var player: ExoPlayer? = null
    private var activeMediaSession: MediaSession? = null
    private var currentFocusRequest: AudioFocusRequest? = null

    private val localMediaSourceFactory: DefaultMediaSourceFactory by lazy {
        DefaultMediaSourceFactory(appContext)
            .setDataSourceFactory(DefaultDataSource.Factory(appContext))
    }

    private val streamMediaSourceFactory: DefaultMediaSourceFactory by lazy {
        DefaultMediaSourceFactory(appContext)
            .setDataSourceFactory(createCachedHttpDataSourceFactory())
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val p = player ?: return
            when (playbackState) {
                Player.STATE_READY -> {
                    val durationMs = p.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                    _signals.tryEmit(PlatformAudioSignal.Ready(durationMs))
                }
                Player.STATE_ENDED -> {
                    _signals.tryEmit(PlatformAudioSignal.PlaybackEnded)
                }
                else -> Unit
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "Media3 playback error (Silent Fallback active): ${error.errorCodeName}", error)
            _signals.tryEmit(PlatformAudioSignal.PlaybackFailed(error.errorCodeName))
        }
    }

    override fun play(target: PlatformAudioTarget, initialVolume: Float): Boolean {
        val mediaSource = when (target) {
            is PlatformAudioTarget.BundledRaw -> {
                val uri = resolveRawResourceUri(target.rawName) ?: return false
                localMediaSourceFactory.createMediaSource(MediaItem.fromUri(uri))
            }
            is PlatformAudioTarget.RemoteStream -> {
                val trimmed = target.url.trim()
                if (trimmed.isEmpty()) return false
                streamMediaSourceFactory.createMediaSource(MediaItem.fromUri(Uri.parse(trimmed)))
            }
        }
        val p = getOrCreatePlayer()
        p.stop()
        p.setMediaSource(mediaSource)
        p.volume = initialVolume.coerceIn(0f, 1f)
        p.prepare()
        p.play()
        return true
    }

    override fun hasBundledAsset(rawName: String): Boolean =
        resolveRawResourceUri(rawName) != null

    override fun pause() {
        player?.pause()
    }

    override fun resume() {
        player?.play()
    }

    override fun stop() {
        player?.stop()
        player?.clearMediaItems()
    }

    override fun setVolume(volume: Float) {
        player?.volume = volume.coerceIn(0f, 1f)
    }

    override fun playbackProgress(): PlaybackProgress {
        val p = player ?: return PlaybackProgress(0L, 0L)
        val pos = p.currentPosition.coerceAtLeast(0L)
        val dur = p.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        return PlaybackProgress(positionMs = pos, durationMs = dur)
    }

    override fun requestAudioFocus(mode: AudioFocusMode) {
        abandonAudioFocus()
        val gainType = when (mode) {
            AudioFocusMode.TRANSIENT -> AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            AudioFocusMode.PERMANENT -> AudioManager.AUDIOFOCUS_GAIN
        }
        val attrs = PlatformAudioAttributes.Builder()
            .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
            .setContentType(PlatformAudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val request = AudioFocusRequest.Builder(gainType)
            .setAudioAttributes(attrs)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS ->
                        _signals.tryEmit(PlatformAudioSignal.AudioFocusChanged(PlatformFocusChange.LOSS_PERMANENT))
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ->
                        _signals.tryEmit(PlatformAudioSignal.AudioFocusChanged(PlatformFocusChange.LOSS_TRANSIENT))
                    AudioManager.AUDIOFOCUS_GAIN ->
                        _signals.tryEmit(PlatformAudioSignal.AudioFocusChanged(PlatformFocusChange.GAIN))
                }
            }
            .build()
        currentFocusRequest = request
        audioManager.requestAudioFocus(request)
    }

    override fun abandonAudioFocus() {
        currentFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        currentFocusRequest = null
    }

    override fun attachAdhanDismissSession(): AutoCloseable {
        // Release any previous session before reusing the session ID.
        activeMediaSession?.let { old ->
            runCatching { old.release() }
            activeMediaSession = null
        }

        val dismissPlayer = object : ForwardingPlayer(getOrCreatePlayer()) {
            override fun pause() {
                _signals.tryEmit(PlatformAudioSignal.RemoteDismissRequested)
            }

            override fun stop() {
                _signals.tryEmit(PlatformAudioSignal.RemoteDismissRequested)
            }

            override fun setPlayWhenReady(playWhenReady: Boolean) {
                if (!playWhenReady) {
                    _signals.tryEmit(PlatformAudioSignal.RemoteDismissRequested)
                } else {
                    super.setPlayWhenReady(true)
                }
            }
        }

        val created = MediaSession.Builder(appContext, dismissPlayer)
            .setId(ADHAN_MEDIA_SESSION_ID)
            .build()
        activeMediaSession = created

        var closed = false
        return AutoCloseable {
            if (closed) return@AutoCloseable
            closed = true
            if (activeMediaSession === created) {
                activeMediaSession = null
            }
            runCatching { created.release() }
        }
    }

    override suspend fun cacheBytesUsed(): Long = withContext(ioDispatcher) {
        synchronized(cacheLock) {
            cacheBytesUsedLocked()
        }
    }

    override suspend fun clearCache(): Long = withContext(ioDispatcher) {
        synchronized(cacheLock) {
            val active = simpleCache
            if (active != null) {
                for (key in active.keys.toList()) {
                    runCatching { active.removeResource(key) }
                }
            } else {
                val cacheDir = File(appContext.cacheDir, CACHE_DIR_NAME)
                runCatching { cacheDir.deleteRecursively() }
            }
            cacheBytesUsedLocked()
        }
    }

    private fun getOrCreatePlayer(): ExoPlayer {
        player?.let { return it }

        val exoAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()

        return ExoPlayer.Builder(appContext)
            .setAudioAttributes(exoAttributes, false)
            .build()
            .also {
                it.addListener(playerListener)
                player = it
            }
    }

    private fun resolveRawResourceUri(rawName: String): Uri? {
        if (rawName.isBlank()) return null
        val resId = appContext.resources.getIdentifier(rawName, "raw", appContext.packageName)
        if (resId == 0) return null
        return Uri.Builder()
            .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
            .authority(appContext.packageName)
            .appendPath(resId.toString())
            .build()
    }

    private fun getOrCreateCache(): SimpleCache = synchronized(cacheLock) {
        simpleCache ?: run {
            val cacheDir = File(appContext.cacheDir, CACHE_DIR_NAME)
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val evictor = LeastRecentlyUsedCacheEvictor(ClockAudioEngine.MAX_CACHE_BYTES)
            val dbProvider = StandaloneDatabaseProvider(appContext)
            SimpleCache(cacheDir, evictor, dbProvider).also { simpleCache = it }
        }
    }

    private fun createCachedHttpDataSourceFactory(): DataSource.Factory {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(STREAM_TIMEOUT_MS)
            .setReadTimeoutMs(STREAM_TIMEOUT_MS)
            .setAllowCrossProtocolRedirects(true)

        return CacheDataSource.Factory()
            .setCache(getOrCreateCache())
            .setUpstreamDataSourceFactory(httpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private fun cacheBytesUsedLocked(): Long =
        simpleCache?.cacheSpace ?: run {
            val cacheDir = File(appContext.cacheDir, CACHE_DIR_NAME)
            if (!cacheDir.exists()) 0L
            else cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }

    companion object {
        private const val TAG = "Media3AudioAdapter"
        private const val ADHAN_MEDIA_SESSION_ID = "clockapp_adhan_session"
        private const val CACHE_DIR_NAME = "shia_audio_lru_cache"
        private const val STREAM_TIMEOUT_MS = 8_000
    }
}
