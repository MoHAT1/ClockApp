package com.clockapp.data

import com.clockapp.domain.dua.DuaId
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class StreamCatalog(
    val version: Int = 1,
    val updatedAt: String = "",
    val adhans: List<StreamAdhanEntry> = emptyList(),
    val duas: List<StreamDuaEntry> = emptyList()
) {
    fun findAdhan(id: String): StreamAdhanEntry? = adhans.firstOrNull { it.id == id }

    fun findDua(id: String): StreamDuaEntry? = duas.firstOrNull { it.id == id }

    fun findDuaFor(duaId: DuaId): StreamDuaEntry? =
        duas.firstOrNull { it.id == duaId.id }
            ?: duaId.bundledRawName?.let { raw -> duas.firstOrNull { it.id == raw } }
            ?: duaId.scheduleKey?.let { key -> duas.firstOrNull { it.scheduleKey.equals(key, ignoreCase = true) } }
            // No offline default exists, so the first listed reciter becomes the default.
            ?: duas.firstOrNull {
                duaId.bundledRawName == null && it.id.startsWith("${duaId.id}_", ignoreCase = true)
            }

    /** Layers [overrides] on top of this catalog: same-ID entries are replaced and new ones come first. */
    fun mergedWith(overrides: StreamCatalog): StreamCatalog = copy(
        version = maxOf(version, overrides.version),
        updatedAt = overrides.updatedAt.ifBlank { updatedAt },
        adhans = (overrides.adhans + adhans).distinctBy { it.id },
        duas = (overrides.duas + duas).distinctBy { it.id }
    )

    /**
     * Returns all Stream Catalog entries matching [duaId] (supporting multiple reciters per Du'a
     * via exact ID, `<duaId>_<reciterId>` ID prefix, bundled raw name, or matching scheduleKey).
     */
    fun findDuasFor(duaId: DuaId): List<StreamDuaEntry> =
        duas.filter { entry ->
            entry.id == duaId.id ||
                entry.id.startsWith("${duaId.id}_", ignoreCase = true) ||
                (duaId.bundledRawName != null && entry.id == duaId.bundledRawName) ||
                (duaId.scheduleKey != null && entry.scheduleKey.equals(duaId.scheduleKey, ignoreCase = true))
        }

    fun rotationPoolEntries(): List<StreamDuaEntry> =
        duas.filter { it.category.equals("ROTATION_POOL", ignoreCase = true) }

    /**
     * Builds the playable Rotation Pool list:
     * 1. All 4 Bundled offline core Du'as (so offline rotation and Next Du'a cycle across distinct audio).
     * 2. Extended default Rotation Pool Du'as that have a remote stream entry in this catalog.
     * 3. Any extra remote Stream Catalog entries tagged `category == "ROTATION_POOL"`.
     */
    fun combinedRotationEntries(): List<Pair<DuaId, String?>> {
        val bundledCores = listOf(
            DuaId.DUA_SABAH,
            DuaId.DUA_AHD,
            DuaId.DUA_FARAJ,
            DuaId.ZIYARAT_ASHURA
        ).map { it to null }
        val bundledIds = bundledCores.map { it.first }.toSet()

        val playableExtended = DuaId.defaultRotationPool
            .filter { it !in bundledIds && findDuaFor(it) != null }
            .map { it to null }

        val builtInIds = DuaId.entries.flatMap { listOfNotNull(it.id, it.bundledRawName) }.toSet()
        val extras = rotationPoolEntries()
            .filter { entry ->
                // Per-reciter entries of a default pool Du'a are already covered by that Du'a itself.
                entry.id !in builtInIds &&
                    DuaId.defaultRotationPool.none { entry.id.startsWith("${it.id}_", ignoreCase = true) }
            }
            .map { DuaId.ZIYARAT_ASHURA to it.id }

        return bundledCores + playableExtended + extras
    }
}

@Serializable
data class StreamAdhanEntry(
    val id: String,
    val titleAr: String,
    val reciterAr: String = "",
    val url: String,
    val durationSec: Int = 0
)

@Serializable
data class StreamDuaEntry(
    val id: String,
    val titleAr: String,
    val reciterAr: String = "",
    val category: String = "ROTATION_POOL",
    val scheduleKey: String? = null,
    val url: String,
    val durationSec: Int = 0,
    val textAssetId: String? = null,
    val textInlineAr: String? = null
)

object StreamCatalogParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parseOrNull(rawJson: String): StreamCatalog? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val catalog = json.decodeFromString(StreamCatalog.serializer(), rawJson)
            catalog.copy(
                adhans = catalog.adhans.filter { it.id.isNotBlank() && isSupportedHttpsUrl(it.url) },
                duas = catalog.duas.filter { it.id.isNotBlank() && isSupportedHttpsUrl(it.url) }
            )
        }.getOrNull()
    }

    fun encode(catalog: StreamCatalog): String =
        json.encodeToString(StreamCatalog.serializer(), catalog)

    fun isSupportedHttpsUrl(url: String): Boolean =
        url.trim().startsWith("https://", ignoreCase = true)
}
