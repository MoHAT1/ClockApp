package com.clockapp.data

import com.clockapp.domain.city.City
import com.clockapp.domain.city.CityCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.ZoneId
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class DetectedLocation(
    val matchedCatalogCity: City?,
    val cityName: String,
    val latitude: Double,
    val longitude: Double,
    val timezoneId: String
)

object IpLocationParser {
    private val json = Json { ignoreUnknownKeys = true }
    private const val NEAREST_CITY_MAX_KM = 65.0

    fun parseResponse(rawJson: String): DetectedLocation? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            val lat = obj["latitude"]?.jsonPrimitive?.doubleOrNull
                ?: obj["lat"]?.jsonPrimitive?.doubleOrNull
                ?: return null
            val lon = obj["longitude"]?.jsonPrimitive?.doubleOrNull
                ?: obj["lon"]?.jsonPrimitive?.doubleOrNull
                ?: return null
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null

            val tzRaw = extractTimezone(obj)
            val validTz = runCatching { ZoneId.of(tzRaw).id }.getOrDefault(ZoneId.systemDefault().id)
            val cityName = obj["city"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "موقع مكتشف"
            val matched = findNearestCatalogCity(lat, lon)

            DetectedLocation(
                matchedCatalogCity = matched,
                cityName = matched?.nameAr ?: cityName,
                latitude = lat,
                longitude = lon,
                timezoneId = matched?.timezoneId ?: validTz
            )
        }.getOrNull()
    }

    private fun extractTimezone(obj: JsonObject): String {
        val tzElement = obj["timezone"] ?: return ZoneId.systemDefault().id
        return runCatching {
            tzElement.jsonObject["id"]?.jsonPrimitive?.content
        }.getOrNull() ?: runCatching {
            tzElement.jsonPrimitive.content
        }.getOrDefault(ZoneId.systemDefault().id)
    }

    fun findNearestCatalogCity(latitude: Double, longitude: Double): City? {
        var bestCity: City? = null
        var bestDistanceKm = Double.MAX_VALUE
        for (city in CityCatalog.allCities) {
            val d = haversineKm(latitude, longitude, city.latitude, city.longitude)
            if (d < bestDistanceKm) {
                bestDistanceKm = d
                bestCity = city
            }
        }
        return if (bestDistanceKm <= NEAREST_CITY_MAX_KM) bestCity else null
    }

    internal fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}

object IpLocationDetector {
    private val endpoints = listOf(
        "https://ipwho.is/",
        "https://ipapi.co/json/"
    )

    suspend fun detect(): DetectedLocation? = withContext(Dispatchers.IO) {
        for (urlStr in endpoints) {
            val body = runCatching { HttpTextClient.getUtf8(urlStr, TIMEOUT_MS) }.getOrNull() ?: continue
            val parsed = IpLocationParser.parseResponse(body)
            if (parsed != null) return@withContext parsed
        }
        null
    }

    private const val TIMEOUT_MS = 6_000
}
