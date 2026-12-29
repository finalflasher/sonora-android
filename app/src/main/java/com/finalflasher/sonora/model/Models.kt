package com.finalflasher.sonora.model

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object ArtworkURLUpgrader {
    private val whRegex = Regex("=w\\d+-h\\d+[^\\s]*")
    private val sRegex = Regex("=s\\d+[^\\s]*")

    fun upgrade(raw: String, videoId: String? = null): String {
        val trimmed = raw.trim()
        if (trimmed.contains("lh3.googleusercontent.com") ||
            trimmed.contains("yt3.ggpht.com") ||
            trimmed.contains("googleusercontent.com")
        ) {
            var s = trimmed
            if (whRegex.containsMatchIn(s)) {
                s = whRegex.replace(s, "=w1200-h1200-l90-rj")
            } else if (sRegex.containsMatchIn(s)) {
                s = sRegex.replace(s, "=w1200-h1200-l90-rj")
            } else if (s.contains("=")) {
                s = s.substringBeforeLast("=") + "=w1200-h1200-l90-rj"
            }
            return s
        }
        if (trimmed.contains("i.ytimg.com/vi/")) {
            return trimmed
                .replace("/default.jpg", "/maxresdefault.jpg")
                .replace("/mqdefault.jpg", "/maxresdefault.jpg")
                .replace("/hqdefault.jpg", "/maxresdefault.jpg")
                .replace("/sddefault.jpg", "/maxresdefault.jpg")
        }
        if (trimmed.isNotEmpty()) return trimmed
        if (!videoId.isNullOrEmpty()) return "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        return ""
    }
}

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSeconds: Double = 0.0,
    val artworkUrl: String = "",
    val isExplicit: Boolean = false
) {
    val highResArtworkUrl: String
        get() = ArtworkURLUpgrader.upgrade(artworkUrl, id)

    val formattedDuration: String
        get() {
            if (durationSeconds <= 0) return ""
            val total = durationSeconds.toInt()
            return "%d:%02d".format(total / 60, total % 60)
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("artist", artist)
        put("album", album)
        put("durationSeconds", durationSeconds)
        put("artworkUrl", artworkUrl)
        put("isExplicit", isExplicit)
    }

    companion object {
        fun fromJson(obj: JSONObject): Track = Track(
            id = obj.optString("id"),
            title = obj.optString("title"),
            artist = obj.optString("artist"),
            album = obj.optString("album"),
            durationSeconds = obj.optDouble("durationSeconds", 0.0),
            artworkUrl = obj.optString("artworkUrl"),
            isExplicit = obj.optBoolean("isExplicit", false)
        )
    }
}

data class UserPlaylist(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val trackIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("trackIds", JSONArray(trackIds))
        put("createdAt", createdAt)
    }

    companion object {
        fun fromJson(obj: JSONObject): UserPlaylist {
            val arr = obj.optJSONArray("trackIds") ?: JSONArray()
            val ids = (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotEmpty() }
            return UserPlaylist(
                id = obj.optString("id", UUID.randomUUID().toString()),
                name = obj.optString("name", "Playlist"),
                trackIds = ids,
                createdAt = obj.optLong("createdAt", System.currentTimeMillis())
            )
        }
    }
}

data class HomeSection(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val tracks: List<Track>
)

data class SyncedLyricLine(
    val timeSec: Double,
    val text: String
)

data class SponsorSegment(
    val startSec: Double,
    val endSec: Double,
    val category: String
)

enum class RepeatMode { OFF, ALL, ONE }

enum class SearchFilter(val label: String) {
    SONGS("Songs"),
    TOP_RESULTS("Top Results")
}

enum class EQPreset(val label: String, val gains: FloatArray) {
    FLAT("Flat", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    DOLBY_DYNAMIC("Dolby Dynamic", floatArrayOf(4.5f, 3.8f, 2.2f, 0.5f, -0.5f, 0.8f, 2.4f, 3.4f, 3.8f, 3.0f)),
    DOLBY_CINEMA("Dolby Cinema", floatArrayOf(5.5f, 4.5f, 2.5f, 0f, -1f, 1.2f, 2.8f, 3.0f, 2.5f, 2.0f)),
    BASS_BOOST("Deep Bass", floatArrayOf(6.5f, 5.5f, 4.0f, 1.8f, 0f, 0f, 0.8f, 1.5f, 2.0f, 2.0f)),
    VOCAL("Vocal Clarity", floatArrayOf(-1.5f, -1.0f, 0f, 1.5f, 3.5f, 4.5f, 3.5f, 2.0f, 1.0f, 0f)),
    STUDIO_REF("Studio Ref", floatArrayOf(1.5f, 1.0f, 0.5f, 0f, 0f, 0.5f, 1.0f, 1.5f, 1.5f, 1.0f)),
    CAR("Car Audio", floatArrayOf(5.0f, 4.0f, 2.0f, -1.0f, -0.5f, 1.0f, 2.5f, 3.5f, 3.0f, 2.0f)),
    LATE_NIGHT("Late Night", floatArrayOf(3.0f, 2.5f, 1.0f, 0f, -0.5f, -0.5f, 0.5f, 1.0f, 1.5f, 1.0f)),
    CUSTOM("Custom", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f))
}

data class ResolvedStream(
    val url: String,
    val bitrateLabel: String,
    val isHls: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val sourceName: String
)

data class MonotoneTheme(
    val accent: Color,
    val secondaryAccent: Color,
    val midGlow: Color,
    val deepTint: Color
) {
    companion object {
        val Default = MonotoneTheme(
            accent = Color(0xFFF55770),
            secondaryAccent = Color(0xFF70B8FA),
            midGlow = Color(0xFF331824),
            deepTint = Color(0xFF100E14)
        )
    }
}
