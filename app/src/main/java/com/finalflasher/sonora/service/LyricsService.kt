package com.finalflasher.sonora.service

import com.finalflasher.sonora.model.SyncedLyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object LyricsService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val lrcRegex = Regex("""^\[(\d{2}):(\d{2})(?:\.(\d{2,3}))?]\s*(.*)$""")
    private val removals = listOf("(Official Video)", "(Official Audio)", "(Lyric Video)", "[Official Video]", "(From ", "ft.", "feat.")

    suspend fun fetchLyrics(
        title: String,
        artist: String,
        durationSec: Double
    ): Pair<List<SyncedLyricLine>, String?> = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQuery(title)
        val cleanArtist = cleanQuery(artist)
        val encTitle = URLEncoder.encode(cleanTitle, "UTF-8")
        val encArtist = URLEncoder.encode(cleanArtist, "UTF-8")

        val getUrl = buildString {
            append("https://lrclib.net/api/get?track_name=$encTitle&artist_name=$encArtist")
            if (durationSec > 10) append("&duration=${durationSec.toInt()}")
        }
        requestSingle(getUrl)?.let { return@withContext it }

        val encQ = URLEncoder.encode("$cleanTitle $cleanArtist", "UTF-8")
        requestSearch("https://lrclib.net/api/search?q=$encQ")?.let { return@withContext it }

        emptyList<SyncedLyricLine>() to null
    }

    private fun requestSingle(url: String): Pair<List<SyncedLyricLine>, String?>? {
        return try {
            val req = Request.Builder().url(url).header("User-Agent", "Sonora/3.2.0 (Android)").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val obj = JSONObject(resp.body?.string() ?: return null)
                val synced = parseLrc(obj.optString("syncedLyrics"))
                val plain = obj.optString("plainLyrics").ifBlank { null }
                if (synced.isNotEmpty() || plain != null) synced to plain else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun requestSearch(url: String): Pair<List<SyncedLyricLine>, String?>? {
        return try {
            val req = Request.Builder().url(url).header("User-Agent", "Sonora/3.2.0 (Android)").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val arr = JSONArray(resp.body?.string() ?: return null)
                var bestPlain: String? = null
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val sRaw = obj.optString("syncedLyrics")
                    val pRaw = obj.optString("plainLyrics").ifBlank { null }
                    if (sRaw.isNotBlank()) {
                        return parseLrc(sRaw) to pRaw
                    }
                    if (bestPlain == null && pRaw != null) bestPlain = pRaw
                }
                if (bestPlain != null) emptyList<SyncedLyricLine>() to bestPlain else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun cleanQuery(raw: String): String {
        var s = raw
        for (r in removals) {
            val idx = s.indexOf(r, ignoreCase = true)
            if (idx >= 0) s = s.substring(0, idx)
        }
        return s.trim()
    }

    private fun parseLrc(lrc: String): List<SyncedLyricLine> {
        if (lrc.isBlank()) return emptyList()
        val lines = mutableListOf<SyncedLyricLine>()
        for (rawLine in lrc.lineSequence()) {
            val m = lrcRegex.matchEntire(rawLine.trim()) ?: continue
            val min = m.groupValues[1].toDoubleOrNull() ?: 0.0
            val sec = m.groupValues[2].toDoubleOrNull() ?: 0.0
            val fracStr = m.groupValues[3]
            val frac = if (fracStr.isEmpty()) 0.0 else (fracStr.toDoubleOrNull() ?: 0.0) / (if (fracStr.length == 3) 1000.0 else 100.0)
            val text = m.groupValues[4].trim()
            if (text.isNotEmpty()) lines.add(SyncedLyricLine(min * 60.0 + sec + frac, text))
        }
        return lines.sortedBy { it.timeSec }
    }
}
