package com.clockapp.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class DuaReadingText(
    val titleAr: String,
    val attributionAr: String = "",
    val textAr: String
)

@Serializable
private data class DuaTextBundleFile(
    val version: Int = 1,
    val duas: Map<String, DuaReadingText> = emptyMap()
)

object DuaTextParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseBundle(rawJson: String): Map<String, DuaReadingText> {
        if (rawJson.isBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString(DuaTextBundleFile.serializer(), rawJson).duas
        }.getOrDefault(emptyMap())
    }

    fun resolveText(
        duaId: String,
        streamEntry: StreamDuaEntry?,
        bundledTexts: Map<String, DuaReadingText>,
        fallbackAssetKey: String? = null
    ): DuaReadingText? {
        val inline = streamEntry?.textInlineAr?.trim()
        if (!inline.isNullOrEmpty()) {
            return DuaReadingText(
                titleAr = streamEntry.titleAr,
                attributionAr = streamEntry.reciterAr,
                textAr = inline
            )
        }
        val assetKey = streamEntry?.textAssetId?.takeIf { it.isNotBlank() }
        return assetKey?.let { bundledTexts[it] }
            ?: bundledTexts[duaId]
            ?: fallbackAssetKey?.let { bundledTexts[it] }
    }
}

class DuaTextRepository(private val context: Context) {
    private val bundledTexts: Map<String, DuaReadingText> by lazy {
        val raw = runCatching {
            context.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
        DuaTextParser.parseBundle(raw)
    }

    fun getReadingText(
        duaId: String,
        streamEntry: StreamDuaEntry? = null,
        fallbackAssetKey: String? = null
    ): DuaReadingText? = DuaTextParser.resolveText(duaId, streamEntry, bundledTexts, fallbackAssetKey)

    companion object {
        private const val ASSET_PATH = "duas_text/duas_text_bundle.json"
    }
}
