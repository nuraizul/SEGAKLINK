package dev.caraalink.lyrics

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

sealed class LyricsResult {
    data class Found(val text: String) : LyricsResult()
    object NotFound : LyricsResult()
    data class Error(val message: String) : LyricsResult()
}

/**
 * Looks up plain (unsynced) lyrics for a track from LRCLIB (lrclib.net), a free
 * open API. Results are kept in memory only for the current app session.
 */
object LyricsRepository {
    private const val BASE = "https://lrclib.net/api"
    private const val USER_AGENT = "SEGAKLINK/1.1.3 (https://github.com/nuraizul/SEGAKLINK)"

    private val cache = object : LinkedHashMap<String, LyricsResult>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LyricsResult>?): Boolean = size > 30
    }

    @Synchronized private fun cached(key: String): LyricsResult? = cache[key]
    @Synchronized private fun store(key: String, result: LyricsResult) { cache[key] = result }

    /** Blocking network call: run on a background thread only. */
    fun fetch(title: String, artist: String?, durationMs: Long): LyricsResult {
        val key = "$title|${artist.orEmpty()}"
        cached(key)?.let { return it }
        val result = try {
            lookupExact(title, artist, durationMs) ?: lookupSearch(title, artist) ?: LyricsResult.NotFound
        } catch (e: IOException) {
            return LyricsResult.Error("Tak dapat sambung ke pelayan lirik. Semak internet telefon.")
        } catch (e: Exception) {
            return LyricsResult.Error("Lirik tak dapat dibaca untuk lagu ni.")
        }
        store(key, result)
        return result
    }

    private fun lookupExact(title: String, artist: String?, durationMs: Long): LyricsResult? {
        val url = "$BASE/get?track_name=${enc(title)}&artist_name=${enc(artist.orEmpty())}&duration=${durationMs / 1000}"
        val body = get(url) ?: return null
        val plain = JSONObject(body).optString("plainLyrics")
        return if (plain.isNotBlank()) LyricsResult.Found(plain) else null
    }

    private fun lookupSearch(title: String, artist: String?): LyricsResult? {
        val url = "$BASE/search?track_name=${enc(title)}&artist_name=${enc(artist.orEmpty())}"
        val body = get(url) ?: return null
        val items: JSONArray = JSONArray(body)
        for (i in 0 until items.length()) {
            val plain = items.getJSONObject(i).optString("plainLyrics")
            if (plain.isNotBlank()) return LyricsResult.Found(plain)
        }
        return null
    }

    /** Returns null for "not found" (404); throws IOException on network errors. */
    private fun get(url: String): String? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            if (conn.responseCode == 404) return null
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
