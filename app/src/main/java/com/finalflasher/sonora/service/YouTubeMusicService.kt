package com.finalflasher.sonora.service

import com.finalflasher.sonora.model.HomeSection
import com.finalflasher.sonora.model.ResolvedStream
import com.finalflasher.sonora.model.SearchFilter
import com.finalflasher.sonora.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * YouTube Music InnerTube API client for Home discovery shelves, search, autocomplete,
 * radio autoplay, and audio stream resolution fallback.
 */
object YouTubeMusicService {
    private const val WEB_REMIX_BASE = "https://music.youtube.com/youtubei/v1"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val aiCoverRegex = Regex("\\b(ai cover|ai version|ai generated|suno ai|udio ai|cover by ai)\\b", RegexOption.IGNORE_CASE)
    private val durationRegex = Regex("^(\\d+):(\\d{2})(?::(\\d{2}))?$")

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    private fun webRemixContext(): JSONObject = JSONObject().apply {
        put("client", JSONObject().apply {
            put("clientName", "WEB_REMIX")
            put("clientVersion", "1.20250101.01.00")
            put("hl", "en")
            put("gl", "IN")
        })
    }

    private fun androidVRContext(): JSONObject = JSONObject().apply {
        put("client", JSONObject().apply {
            put("clientName", "ANDROID_VR")
            put("clientVersion", "1.60.19")
            put("androidSdkVersion", 34)
            put("hl", "en")
            put("gl", "IN")
        })
    }

    private fun postJson(url: String, body: JSONObject, ua: String = UA): JSONObject? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val txt = resp.body?.string() ?: return null
            JSONObject(txt)
        }
    }

    suspend fun fetchHomeSections(filterAICovers: Boolean = true): List<HomeSection> = coroutineScope {
        val queries = listOf(
            "trending" to ("Trending Now" to "top global hits songs 2025 2026"),
            "bollywood" to ("Bollywood Hits" to "latest bollywood romantic hit songs"),
            "punjabi" to ("Punjabi Wave" to "latest punjabi hit songs"),
            "chill" to ("Late Night Chill" to "late night chill ambient pop songs"),
            "workout" to ("Energy & Drive" to "high energy hip hop workout songs")
        )
        queries.map { (id, pair) ->
            async(Dispatchers.IO) {
                val tracks = searchTracks(pair.second, SearchFilter.SONGS, filterAICovers).take(14)
                if (tracks.isNotEmpty()) HomeSection(id = id, title = pair.first, tracks = tracks) else null
            }
        }.awaitAll().filterNotNull()
    }

    suspend fun fetchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        try {
            val body = JSONObject().apply {
                put("context", webRemixContext())
                put("input", q)
            }
            val root = postJson("$WEB_REMIX_BASE/music/get_search_suggestions?prettyPrint=false", body)
                ?: return@withContext emptyList()
            val out = mutableListOf<String>()
            extractSuggestions(root, out)
            out.distinct().take(8)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun searchTracks(
        query: String,
        filter: SearchFilter = SearchFilter.SONGS,
        filterAICovers: Boolean = true
    ): List<Track> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()

        // Direct YouTube URL support
        extractVideoId(q)?.let { vid ->
            return@withContext listOf(
                Track(
                    id = vid,
                    title = "YouTube Track",
                    artist = "Direct Link",
                    artworkUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
                )
            )
        }

        try {
            val body = JSONObject().apply {
                put("context", webRemixContext())
                put("query", q)
                if (filter == SearchFilter.SONGS) {
                    put("params", "EgWKAQIIAWoMEAMQBBAJEAoQBRAREBA%3D")
                }
            }
            val root = postJson("$WEB_REMIX_BASE/search?prettyPrint=false", body) ?: return@withContext emptyList()
            val tracks = mutableListOf<Track>()
            extractMusicTracks(root, tracks)
            val seen = HashSet<String>()
            tracks.filter { t ->
                t.id.length == 11 &&
                    seen.add(t.id) &&
                    (!filterAICovers || !aiCoverRegex.containsMatchIn("${t.title} ${t.artist}"))
            }.take(30)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchRadioUpNext(videoId: String, filterAICovers: Boolean = true): List<Track> =
        withContext(Dispatchers.IO) {
            try {
                val body = JSONObject().apply {
                    put("context", webRemixContext())
                    put("videoId", videoId)
                    put("playlistId", "RDAMVM$videoId")
                    put("isAudioOnly", true)
                }
                val root = postJson("$WEB_REMIX_BASE/next?prettyPrint=false", body) ?: return@withContext emptyList()
                val tracks = mutableListOf<Track>()
                extractPlaylistPanelTracks(root, tracks)
                val seen = HashSet<String>()
                tracks.filter { t ->
                    t.id != videoId && t.id.length == 11 && seen.add(t.id) &&
                        (!filterAICovers || !aiCoverRegex.containsMatchIn("${t.title} ${t.artist}"))
                }.take(18)
            } catch (_: Exception) {
                emptyList()
            }
        }

    /**
     * Best-quality audio stream resolver:
     * 1. JioSaavn 320 kbps AAC (fastest, cleanest, ad-free M4A)
     * 2. YouTube InnerTube ANDROID_VR audio-only adaptive format fallback
     */
    suspend fun resolveBestStream(track: Track, preferMaxQuality: Boolean = true): ResolvedStream? {
        if (preferMaxQuality) {
            JioSaavnService.resolve320Stream(
                title = track.title,
                artist = track.artist,
                expectedDurationSec = track.durationSeconds
            )?.let { return it }
        }
        return resolveInnerTubeAudio(track.id)
    }

    private suspend fun resolveInnerTubeAudio(videoId: String): ResolvedStream? = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("context", androidVRContext())
                put("videoId", videoId)
                put("racyCheckOk", true)
                put("contentCheckOk", true)
            }
            val root = postJson(
                "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                body,
                ua = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 14; en_US; Quest 3) gzip"
            ) ?: return@withContext null

            val streamingData = root.optJSONObject("streamingData") ?: return@withContext null
            val adaptive = streamingData.optJSONArray("adaptiveFormats") ?: JSONArray()
            var bestUrl: String? = null
            var bestBitrate = 0
            var bestMime = ""
            for (i in 0 until adaptive.length()) {
                val f = adaptive.optJSONObject(i) ?: continue
                val mime = f.optString("mimeType")
                val url = f.optString("url")
                if (!mime.startsWith("audio/") || url.isEmpty()) continue
                val br = f.optInt("bitrate", 0)
                // Prefer AAC/MP4 (hardware decode) or highest bitrate opus
                val bonus = if (mime.contains("mp4a")) 40_000 else 0
                if (br + bonus > bestBitrate) {
                    bestBitrate = br + bonus
                    bestUrl = url
                    bestMime = mime
                }
            }
            if (bestUrl != null) {
                val realKbps = maxOf(64, (bestBitrate - if (bestMime.contains("mp4a")) 40_000 else 0) / 1000)
                val codec = if (bestMime.contains("mp4a")) "AAC" else "Opus"
                return@withContext ResolvedStream(
                    url = bestUrl,
                    bitrateLabel = "$realKbps kbps $codec",
                    isHls = false,
                    headers = mapOf("User-Agent" to "com.google.android.apps.youtube.vr.oculus/1.60.19"),
                    sourceName = "InnerTube-$codec"
                )
            }
            val hls = streamingData.optString("hlsManifestUrl")
            if (hls.isNotEmpty()) {
                return@withContext ResolvedStream(
                    url = hls,
                    bitrateLabel = "HLS Audio",
                    isHls = true,
                    headers = mapOf("User-Agent" to UA),
                    sourceName = "InnerTube-HLS"
                )
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun extractVideoId(input: String): String? {
        val patterns = listOf(
            Regex("youtu\\.be/([A-Za-z0-9_-]{11})"),
            Regex("[?&]v=([A-Za-z0-9_-]{11})"),
            Regex("/shorts/([A-Za-z0-9_-]{11})")
        )
        for (p in patterns) {
            p.find(input)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return if (input.matches(Regex("^[A-Za-z0-9_-]{11}$"))) input else null
    }

    private fun extractSuggestions(node: Any?, out: MutableList<String>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("searchSuggestionRenderer")?.let { sr ->
                    val text = joinRuns(sr.optJSONObject("suggestion"))
                    if (text.isNotEmpty()) out.add(text)
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    extractSuggestions(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractSuggestions(node.opt(i), out)
                }
            }
        }
    }

    private fun extractMusicTracks(node: Any?, out: MutableList<Track>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicResponsiveListItemRenderer")?.let { item ->
                    parseResponsiveItem(item)?.let { out.add(it) }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    extractMusicTracks(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractMusicTracks(node.opt(i), out)
                }
            }
        }
    }

    private fun extractPlaylistPanelTracks(node: Any?, out: MutableList<Track>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("playlistPanelVideoRenderer")?.let { r ->
                    val vid = r.optString("videoId")
                    if (vid.length == 11) {
                        val title = joinRuns(r.optJSONObject("title"))
                        val artist = joinRuns(r.optJSONObject("shortBylineText"))
                        val durStr = joinRuns(r.optJSONObject("lengthText"))
                        val art = pickBestThumb(r.optJSONObject("thumbnail"))
                        if (title.isNotEmpty()) {
                            out.add(
                                Track(
                                    id = vid,
                                    title = title,
                                    artist = artist.ifEmpty { "Unknown Artist" },
                                    durationSeconds = parseDuration(durStr),
                                    artworkUrl = art
                                )
                            )
                        }
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    extractPlaylistPanelTracks(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractPlaylistPanelTracks(node.opt(i), out)
                }
            }
        }
    }

    private fun parseResponsiveItem(item: JSONObject): Track? {
        val vid = item.optJSONObject("playlistItemData")?.optString("videoId")
            ?: item.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")
            ?: return null
        if (vid.length != 11) return null

        val flexCols = item.optJSONArray("flexColumns") ?: return null
        val title = flexCols.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let { joinRuns(it) }
            .orEmpty()
        if (title.isEmpty()) return null

        val metaText = flexCols.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let { joinRuns(it) }
            .orEmpty()

        val parts = metaText.split("•").map { it.trim() }.filter { it.isNotEmpty() }
        var artist = "Unknown Artist"
        var album = ""
        var durSec = 0.0
        for (p in parts) {
            val d = parseDuration(p)
            if (d > 0) {
                durSec = d
            } else if (p.equals("Song", true) || p.equals("Video", true) || p.contains("views", true) || p.contains("plays", true)) {
                continue
            } else if (artist == "Unknown Artist") {
                artist = p
            } else if (album.isEmpty()) {
                album = p
            }
        }

        val thumb = item.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.let { pickBestThumb(it) }
            .orEmpty()

        return Track(
            id = vid,
            title = title,
            artist = artist,
            album = album,
            durationSeconds = durSec,
            artworkUrl = thumb
        )
    }

    private fun joinRuns(obj: JSONObject?): String {
        if (obj == null) return ""
        val runs = obj.optJSONArray("runs") ?: return obj.optString("simpleText")
        return buildString {
            for (i in 0 until runs.length()) {
                append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
        }
    }

    private fun pickBestThumb(thumbObj: JSONObject?): String {
        val arr = thumbObj?.optJSONArray("thumbnails") ?: return ""
        var best = ""
        var bestW = -1
        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            val w = t.optInt("width", 0)
            val u = t.optString("url")
            if (u.isNotEmpty() && w >= bestW) {
                bestW = w
                best = u
            }
        }
        return best
    }

    private fun parseDuration(text: String): Double {
        val m = durationRegex.matchEntire(text.trim()) ?: return 0.0
        val p1 = m.groupValues[1].toIntOrNull() ?: 0
        val p2 = m.groupValues[2].toIntOrNull() ?: 0
        val p3 = m.groupValues.getOrNull(3)?.toIntOrNull()
        return if (p3 != null) (p1 * 3600 + p2 * 60 + p3).toDouble() else (p1 * 60 + p2).toDouble()
    }
}
