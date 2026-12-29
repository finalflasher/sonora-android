package com.finalflasher.sonora.service

import com.finalflasher.sonora.model.SponsorSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object SponsorBlockService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun fetchSegments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        try {
            val cats = URLEncoder.encode("""["music_offtopic","intro","outro","sponsor","selfpromo"]""", "UTF-8")
            val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=$cats"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val arr = JSONArray(resp.body?.string() ?: return@withContext emptyList())
                val out = mutableListOf<SponsorSegment>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val seg = obj.optJSONArray("segment") ?: continue
                    if (seg.length() != 2) continue
                    val start = seg.optDouble(0, 0.0)
                    val end = seg.optDouble(1, 0.0)
                    if (end > start + 1.0) {
                        out.add(SponsorSegment(start, end, obj.optString("category", "sponsor")))
                    }
                }
                out.sortedBy { it.startSec }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
