package com.finalflasher.sonora.service

import android.util.Base64
import com.finalflasher.sonora.model.ResolvedStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs
import kotlin.math.max

/**
 * Native 320 kbps AAC resolver via JioSaavn public API — exact port of JioSaavnService.swift
 * (DES-ECB decrypt with key "38346591", Jaccard title/artist/duration scoring, remix penalty).
 */
object JioSaavnService {
    private const val DES_KEY = "38346591"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val noiseRegex = Regex("\\s*[\\(\\[][^\\)\\]]*(official|video|audio|lyric|lyrics|hd|4k|full song|music video|visualizer|mv|hq)[^\\)\\]]*[\\)\\]]", RegexOption.IGNORE_CASE)
    private val ftRegex = Regex("\\s*(ft\\.|feat\\.|featuring).*$", RegexOption.IGNORE_CASE)
    private val nonAlnumRegex = Regex("[^a-z0-9\\s]+")
    private val spaceRegex = Regex("\\s+")

    suspend fun resolve320Stream(
        title: String,
        artist: String,
        expectedDurationSec: Double
    ): ResolvedStream? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQueryTitle(title)
        val cleanArtist = cleanArtistName(artist)
        if (cleanTitle.isEmpty()) return@withContext null

        val query = if (cleanArtist.isEmpty()) cleanTitle else "$cleanTitle $cleanArtist"
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.jiosaavn.com/api.php?__call=search.getResults&_format=json&_marker=0&cc=in&includeMetaTags=1&n=8&p=1&q=$encoded"

        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", UA)
                .header("Referer", "https://www.jiosaavn.com/")
                .build()

            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                resp.body?.string() ?: return@withContext null
            }

            val root = JSONObject(body)
            val results = root.optJSONArray("results") ?: return@withContext null
            if (results.length() == 0) return@withContext null

            val targetTitleTokens = tokensOf(cleanTitle)
            val targetArtistTokens = tokensOf(cleanArtist)

            var bestUrl: String? = null
            var bestKbps = 0
            var bestScore = -1.0

            val modifiers = listOf("remix", "lofi", "lo-fi", "slowed", "reverb", "instrumental", "karaoke", "unplugged")
            val tLow = cleanTitle.lowercase()

            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val rawName = decodeHtml(item.optString("song").ifEmpty { item.optString("title") })
                val more = item.optJSONObject("more_info")
                val encUrl = more?.optString("encrypted_media_url").orEmpty()
                    .ifEmpty { item.optString("encrypted_media_url") }
                if (rawName.isEmpty() || encUrl.isEmpty()) continue

                val primaryArtists = decodeHtml(
                    more?.optString("music").orEmpty()
                        .ifEmpty { item.optString("primary_artists") }
                        .ifEmpty { item.optString("singers") }
                        .ifEmpty { item.optString("subtitle") }
                )
                val durStr = more?.optString("duration").orEmpty().ifEmpty { item.optString("duration", "0") }
                val durSec = durStr.toDoubleOrNull() ?: 0.0

                val titleOverlap = jaccard(targetTitleTokens, tokensOf(cleanQueryTitle(rawName)))
                if (titleOverlap < 0.55) continue

                val artistOverlap = if (targetArtistTokens.isEmpty()) 0.5 else jaccard(targetArtistTokens, tokensOf(primaryArtists))
                var score = titleOverlap * 2.0 + artistOverlap * 1.2

                if (expectedDurationSec > 30 && durSec > 30) {
                    val diff = abs(expectedDurationSec - durSec)
                    if (diff > 45) continue
                    score += max(0.0, 1.0 - diff / 45.0) * 0.6
                }

                val cLow = rawName.lowercase()
                for (mod in modifiers) {
                    if (cLow.contains(mod) != tLow.contains(mod)) {
                        score -= 1.2
                    }
                }
                if (score < 1.5) continue

                val decrypted = decryptMediaUrl(encUrl) ?: continue
                val has320 = (more?.optString("320kbps").orEmpty().ifEmpty { item.optString("320kbps", "true") }).equals("true", true)
                val (upgraded, kbps) = if (has320) {
                    decrypted.replace("_96.mp4", "_320.mp4").replace("_160.mp4", "_320.mp4") to 320
                } else {
                    decrypted.replace("_96.mp4", "_160.mp4") to 160
                }
                val secure = upgraded.replace("http://", "https://")
                if (score > bestScore) {
                    bestScore = score
                    bestUrl = secure
                    bestKbps = kbps
                }
            }

            val winner = bestUrl ?: return@withContext null
            if (probeUrl(winner)) {
                val label = if (bestKbps >= 300) "320 kbps AAC" else "$bestKbps kbps AAC"
                return@withContext ResolvedStream(
                    url = winner,
                    bitrateLabel = label,
                    isHls = false,
                    headers = mapOf("User-Agent" to UA),
                    sourceName = "JioSaavn-$bestKbps"
                )
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun probeUrl(url: String): Boolean {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-1023")
                .header("User-Agent", UA)
                .build()
            client.newCall(req).execute().use { resp -> resp.code in 200..299 }
        } catch (_: Exception) {
            false
        }
    }

    private fun decryptMediaUrl(encryptedBase64: String): String? {
        return try {
            val keySpec = SecretKeySpec(DES_KEY.toByteArray(Charsets.UTF_8), "DES")
            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec)
            val decoded = Base64.decode(encryptedBase64, Base64.DEFAULT)
            String(cipher.doFinal(decoded), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun cleanQueryTitle(raw: String): String {
        var s = raw
        if (s.contains(" - ")) s = s.substringAfter(" - ")
        if (s.contains(" | ")) s = s.substringBefore(" | ")
        s = noiseRegex.replace(s, "")
        s = ftRegex.replace(s, "")
        return s.trim()
    }

    private fun cleanArtistName(raw: String): String =
        raw.substringBefore("•").substringBefore(",").substringBefore("&").trim()

    private fun tokensOf(text: String): Set<String> =
        spaceRegex.split(nonAlnumRegex.replace(text.lowercase(), " ").trim())
            .filter { it.length >= 2 }
            .toSet()

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.intersect(b).size.toDouble()
        val union = a.union(b).size.toDouble()
        return if (union > 0) inter / union else 0.0
    }

    private fun decodeHtml(s: String): String = s
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}
