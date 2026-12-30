package com.clockapp.data

import com.clockapp.domain.dua.DuaId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StreamCatalogParserTest {

    @Test
    fun parsesValidStreamCatalogRejectsCleartextHttpAndResolvesByScheduleKey() {
        val raw = """
            {
              "version": 1,
              "updatedAt": "2026-12-20",
              "adhans": [
                {
                  "id": "adhan_moazzenzadeh",
                  "titleAr": "أذان مؤذن زاده أردبيلي",
                  "reciterAr": "رحيم مؤذن زاده أردبيلي",
                  "url": "https://example.com/adhan.mp3",
                  "durationSec": 210
                },
                {
                  "id": "adhan_cleartext",
                  "titleAr": "رابط غير آمن",
                  "url": "http://example.com/insecure.mp3"
                },
                {
                  "id": "adhan_bad",
                  "titleAr": "رابط غير صالح",
                  "url": "file:///etc/passwd"
                }
              ],
              "duas": [
                {
                  "id": "custom_kumayl_id",
                  "titleAr": "دعاء كميل",
                  "reciterAr": "أباذر الحلواجي",
                  "category": "SCHEDULED_WEEKLY",
                  "scheduleKey": "THURSDAY_NIGHT",
                  "url": "https://example.com/kumayl.mp3",
                  "durationSec": 1140,
                  "textAssetId": "dua_kumayl",
                  "textInlineAr": null
                },
                {
                  "id": "dua_extra_remote",
                  "titleAr": "مناجاة الشاكرين",
                  "reciterAr": "قارئ",
                  "category": "ROTATION_POOL",
                  "url": "https://example.com/shakirin.mp3",
                  "textInlineAr": "إلهي أذهلني عن إقامة شكرك"
                }
              ]
            }
        """.trimIndent()

        val catalog = StreamCatalogParser.parseOrNull(raw)
        assertNotNull(catalog)
        assertEquals(1, catalog!!.adhans.size)
        assertEquals("adhan_moazzenzadeh", catalog.adhans.first().id)
        assertEquals(2, catalog.duas.size)
        assertEquals("custom_kumayl_id", catalog.findDuaFor(DuaId.DUA_KUMAYL)?.id)
        assertEquals(1, catalog.rotationPoolEntries().size)
        assertEquals("dua_extra_remote", catalog.rotationPoolEntries().first().id)

        // Empty offline catalog returns all 4 bundled core Du'as (no unplayable stream-only placeholders)
        val offlineRotation = StreamCatalog().combinedRotationEntries()
        assertEquals(
            listOf(DuaId.DUA_SABAH, DuaId.DUA_AHD, DuaId.DUA_FARAJ, DuaId.ZIYARAT_ASHURA),
            offlineRotation.map { it.first }
        )

        // Loaded catalog appends playable remote ROTATION_POOL entries after bundled cores
        val combinedRotation = catalog.combinedRotationEntries()
        assertEquals(5, combinedRotation.size)
        assertTrue(combinedRotation.any { it.second == "dua_extra_remote" })
    }

    @Test
    fun builtInCatalogCoversNamedRecitersWithoutReplacingBundledDefaults() {
        val raw = File("src/main/assets/stream_catalog_default.json").readText()
        val texts = DuaTextParser.parseBundle(File("src/main/assets/duas_text/duas_text_bundle.json").readText())
        val catalog = StreamCatalogParser.parseOrNull(raw)!!
        assertEquals(72, catalog.duas.size)
        assertEquals(72, catalog.duas.map { it.id }.toSet().size)

        val reciters = setOf("abazar", "maytham_altammar", "hussain_ghareeb", "abdulhai_qambar")
        catalog.duas.forEach { entry ->
            val dua = DuaId.entries.single { entry.id.startsWith("${it.id}_") }
            val reciter = entry.id.removePrefix("${dua.id}_")
            assertTrue(entry.id, reciter in reciters && ClockSettings.isDuaReciterAvailable(dua, reciter))
            assertTrue(entry.id, texts.containsKey(entry.textAssetId))
        }

        // Every reciter offered for a Du'a has a recording, so none is left waiting for a file.
        DuaId.entries.forEach { dua ->
            reciters.filter { ClockSettings.isDuaReciterAvailable(dua, it) }.forEach { reciter ->
                assertTrue("${dua.id}_$reciter", reciter == dua.bundledReciterId || catalog.findDua("${dua.id}_$reciter") != null)
            }
        }

        // Every Du'a without offline audio now has a streamed default; offline defaults stay offline.
        DuaId.entries.forEach { dua ->
            if (dua.isBundledCore) assertNull(dua.id, catalog.findDuaFor(dua))
            else assertEquals("${dua.id}_abazar", catalog.findDuaFor(dua)?.id)
        }

        // Each Du'a appears once in the rotation, not once per reciter.
        val rotation = catalog.combinedRotationEntries()
        assertEquals(8, rotation.size)
        assertTrue(rotation.all { it.second == null })
    }

    @Test
    fun remoteCatalogOverridesBuiltInEntriesAndKeepsTheRest() {
        fun entry(id: String, url: String) = StreamDuaEntry(id = id, titleAr = id, url = url)
        val builtIn = StreamCatalog(duas = listOf(entry("a", "https://b/a"), entry("b", "https://b/b")))
        val remote = StreamCatalog(duas = listOf(entry("b", "https://r/b"), entry("c", "https://r/c")))

        val merged = builtIn.mergedWith(remote)
        assertEquals(setOf("a", "b", "c"), merged.duas.map { it.id }.toSet())
        assertEquals("https://r/b", merged.findDua("b")?.url)
        assertEquals(builtIn.duas, builtIn.mergedWith(StreamCatalog()).duas)
    }

    @Test
    fun malformedOrBlankCatalogReturnsNullGracefully() {
        assertNull(StreamCatalogParser.parseOrNull(""))
        assertNull(StreamCatalogParser.parseOrNull("   "))
        assertNull(StreamCatalogParser.parseOrNull("{broken json"))
    }

    @Test
    fun duaTextResolverPrefersInlineRemoteTextAndFallsBackToBundledAndRawKey() {
        val bundled = DuaTextParser.parseBundle(
            """
            {
              "version": 1,
              "duas": {
                "dua_kumayl": {
                  "titleAr": "دعاء كميل",
                  "attributionAr": "أمير المؤمنين (ع)",
                  "textAr": "نص دعاء كميل المدمج"
                },
                "dua_fallback_core": {
                  "titleAr": "زيارة عاشوراء",
                  "textAr": "السلام عليك يا أبا عبد الله"
                }
              }
            }
            """.trimIndent()
        )
        assertTrue(bundled.containsKey("dua_kumayl"))

        val assetOnlyEntry = StreamDuaEntry(
            id = "dua_kumayl",
            titleAr = "دعاء كميل",
            url = "https://example.com/kumayl.mp3",
            textAssetId = "dua_kumayl",
            textInlineAr = null
        )
        assertEquals("نص دعاء كميل المدمج", DuaTextParser.resolveText("dua_kumayl", assetOnlyEntry, bundled)?.textAr)

        // Fallback asset key resolves ziyarat_ashura -> dua_fallback_core
        assertEquals(
            "السلام عليك يا أبا عبد الله",
            DuaTextParser.resolveText("ziyarat_ashura", null, bundled, fallbackAssetKey = "dua_fallback_core")?.textAr
        )

        val inlineEntry = StreamDuaEntry(
            id = "dua_custom_new",
            titleAr = "دعاء جديد",
            reciterAr = "قارئ",
            url = "https://example.com/new.mp3",
            textInlineAr = "نص مضاف عن بعد"
        )
        val fromInline = DuaTextParser.resolveText("dua_custom_new", inlineEntry, bundled)
        assertEquals("نص مضاف عن بعد", fromInline?.textAr)
        assertEquals("دعاء جديد", fromInline?.titleAr)
    }
}
