package com.clockapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

sealed interface CatalogSyncStatus {
    data object Idle : CatalogSyncStatus
    data object Loading : CatalogSyncStatus
    data class Loaded(val adhanCount: Int, val duaCount: Int, val fromCache: Boolean) : CatalogSyncStatus
    data class Failed(val reasonAr: String) : CatalogSyncStatus
}

class StreamCatalogRepository(private val context: Context) {

    private val cacheFile: File
        get() = File(context.filesDir, CACHE_FILE_NAME)

    /** Catalog shipped in the APK, so named reciters stream without configuring a remote URL. */
    private val builtInCatalog: StreamCatalog = loadBuiltInCatalog()

    /** Last good catalog from the user's own URL (empty when none is configured). */
    @Volatile
    private var remoteCatalog: StreamCatalog = loadPersistedCatalog()

    private val _catalog = MutableStateFlow(builtInCatalog.mergedWith(remoteCatalog))
    val catalog: StateFlow<StreamCatalog> = _catalog.asStateFlow()

    private val _syncStatus = MutableStateFlow<CatalogSyncStatus>(CatalogSyncStatus.Idle)
    val syncStatus: StateFlow<CatalogSyncStatus> = _syncStatus.asStateFlow()

    suspend fun refreshFromUrl(url: String): Boolean = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            clearCatalog()
            return@withContext false
        }
        if (!StreamCatalogParser.isSupportedHttpsUrl(trimmed)) {
            _syncStatus.value = CatalogSyncStatus.Failed("يجب أن يبدأ الرابط بـ https:// فقط")
            return@withContext false
        }
        _syncStatus.value = CatalogSyncStatus.Loading
        val body = runCatching { HttpTextClient.getUtf8(trimmed, TIMEOUT_MS) }.getOrNull()
        val parsed = body?.let { StreamCatalogParser.parseOrNull(it) }
        if (parsed != null) {
            runCatching { cacheFile.writeText(StreamCatalogParser.encode(parsed)) }
            remoteCatalog = parsed
            _catalog.value = builtInCatalog.mergedWith(parsed)
            _syncStatus.value = CatalogSyncStatus.Loaded(
                adhanCount = parsed.adhans.size,
                duaCount = parsed.duas.size,
                fromCache = false
            )
            true
        } else {
            val cached = remoteCatalog
            _syncStatus.value = if (cached.duas.isNotEmpty() || cached.adhans.isNotEmpty()) {
                CatalogSyncStatus.Loaded(cached.adhans.size, cached.duas.size, fromCache = true)
            } else {
                CatalogSyncStatus.Failed("تعذر تحميل فهرس الصوتيات؛ يتم الاعتماد على الصوتيات المدمجة")
            }
            false
        }
    }

    suspend fun clearCatalog() = withContext(Dispatchers.IO) {
        runCatching { if (cacheFile.exists()) cacheFile.delete() }
        remoteCatalog = StreamCatalog()
        _catalog.value = builtInCatalog
        _syncStatus.value = CatalogSyncStatus.Idle
    }

    private fun loadBuiltInCatalog(): StreamCatalog {
        val raw = runCatching {
            context.assets.open(BUILT_IN_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
        return StreamCatalogParser.parseOrNull(raw) ?: StreamCatalog()
    }

    private fun loadPersistedCatalog(): StreamCatalog {
        val raw = runCatching {
            if (cacheFile.exists()) cacheFile.readText() else ""
        }.getOrDefault("")
        return StreamCatalogParser.parseOrNull(raw) ?: StreamCatalog()
    }

    companion object {
        private const val BUILT_IN_ASSET = "stream_catalog_default.json"
        private const val CACHE_FILE_NAME = "stream_catalog_cache.json"
        private const val TIMEOUT_MS = 8_000
    }
}
