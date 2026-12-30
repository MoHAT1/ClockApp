package com.clockapp.data

import java.net.HttpURLConnection
import java.net.URL

internal object HttpTextClient {
    fun getUtf8(urlString: String, timeoutMs: Int): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                error("HTTP ${conn.responseCode}")
            }
        } finally {
            conn.disconnect()
        }
    }
}
