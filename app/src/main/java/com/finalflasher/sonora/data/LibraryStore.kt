package com.finalflasher.sonora.data

import android.content.Context
import com.finalflasher.sonora.model.EQPreset
import com.finalflasher.sonora.model.ResolvedStream
import com.finalflasher.sonora.model.Track
import com.finalflasher.sonora.model.UserPlaylist
import com.finalflasher.sonora.service.YouTubeMusicService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class LibraryState(
    val savedTracks: List<Track> = emptyList(),
    val favoriteIds: Set<String> = emptySet(),
    val playlists: List<UserPlaylist> = emptyList(),
    val recentlyPlayed: List<Track> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val downloadedIds: Set<String> = emptySet(),
    val downloadingIds: Set<String> = emptySet(),
    val oledBlackMode: Boolean = false,
    val showVisualizer: Boolean = true,
    val visualizerBarCount: Int = 44,
    val visualizerSensitivity: Float = 1.0f,
    val visualizerOpacity: Float = 0.72f,
    val autoplayEnabled: Boolean = true,
    val filterAICovers: Boolean = true,
    val sponsorBlockEnabled: Boolean = true,
    val preferMaxQuality: Boolean = true,
    val eqPreset: EQPreset = EQPreset.FLAT,
    val eqBandGains: List<Float> = EQPreset.FLAT.gains.toList(),
    val bassBoostAmount: Float = 0f,
    val limiterEnabled: Boolean = true,
    val playbackSpeed: Float = 1.0f
)

class LibraryStore(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateFile = File(appContext.filesDir, "sonora_library_v1.json")
    private val offlineDir = File(appContext.filesDir, "offline_audio").apply { mkdirs() }
    private var saveJob: Job? = null

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    init {
        loadFromDisk()
        refreshDownloadedIds()
    }

    fun localAudioFile(trackId: String): File = File(offlineDir, "$trackId.m4a")

    fun isDownloaded(trackId: String): Boolean = _state.value.downloadedIds.contains(trackId)

    fun isFavorite(trackId: String): Boolean = _state.value.favoriteIds.contains(trackId)

    fun downloadedTracks(): List<Track> {
        val s = _state.value
        val seen = HashSet<String>()
        return (s.savedTracks + s.recentlyPlayed).filter { t ->
            s.downloadedIds.contains(t.id) && seen.add(t.id)
        }
    }

    fun favoriteTracks(): List<Track> {
        val s = _state.value
        val seen = HashSet<String>()
        return (s.savedTracks + s.recentlyPlayed).filter { t ->
            s.favoriteIds.contains(t.id) && seen.add(t.id)
        }
    }

    fun tracksForPlaylist(playlist: UserPlaylist): List<Track> {
        val s = _state.value
        val map = (s.savedTracks + s.recentlyPlayed).associateBy { it.id }
        return playlist.trackIds.mapNotNull { map[it] }
    }

    fun totalDownloadBytes(): Long =
        offlineDir.listFiles()?.filter { it.name.endsWith(".m4a") }?.sumOf { it.length() } ?: 0L

    fun toggleFavorite(track: Track) {
        update { s ->
            val favs = s.favoriteIds.toMutableSet()
            val saved = s.savedTracks.toMutableList()
            if (!favs.add(track.id)) {
                favs.remove(track.id)
            } else if (saved.none { it.id == track.id }) {
                saved.add(0, track)
            }
            s.copy(favoriteIds = favs, savedTracks = saved)
        }
    }

    fun saveTrack(track: Track) {
        update { s ->
            if (s.savedTracks.any { it.id == track.id }) s
            else s.copy(savedTracks = listOf(track) + s.savedTracks)
        }
    }

    fun recordPlayed(track: Track) {
        update { s ->
            val list = listOf(track) + s.recentlyPlayed.filterNot { it.id == track.id }
            s.copy(recentlyPlayed = list.take(40))
        }
    }

    fun recordSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        update { s ->
            val list = listOf(q) + s.recentSearches.filterNot { it.equals(q, true) }
            s.copy(recentSearches = list.take(10))
        }
    }

    fun clearRecentSearches() = update { it.copy(recentSearches = emptyList()) }

    fun createPlaylist(name: String, initialTrack: Track? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        update { s ->
            val saved = if (initialTrack != null && s.savedTracks.none { it.id == initialTrack.id }) {
                listOf(initialTrack) + s.savedTracks
            } else s.savedTracks
            val pl = UserPlaylist(name = trimmed, trackIds = if (initialTrack != null) listOf(initialTrack.id) else emptyList())
            s.copy(savedTracks = saved, playlists = listOf(pl) + s.playlists)
        }
    }

    fun addTrackToPlaylist(track: Track, playlistId: String) {
        update { s ->
            val saved = if (s.savedTracks.none { it.id == track.id }) listOf(track) + s.savedTracks else s.savedTracks
            val pls = s.playlists.map { pl ->
                if (pl.id == playlistId && track.id !in pl.trackIds) {
                    pl.copy(trackIds = pl.trackIds + track.id)
                } else pl
            }
            s.copy(savedTracks = saved, playlists = pls)
        }
    }

    fun deletePlaylist(playlistId: String) {
        update { s -> s.copy(playlists = s.playlists.filterNot { it.id == playlistId }) }
    }

    fun setOledBlackMode(enabled: Boolean) = update { it.copy(oledBlackMode = enabled) }
    fun setShowVisualizer(enabled: Boolean) = update { it.copy(showVisualizer = enabled) }
    fun setVisualizerBarCount(count: Int) = update { it.copy(visualizerBarCount = count.coerceIn(24, 60)) }
    fun setVisualizerSensitivity(v: Float) = update { it.copy(visualizerSensitivity = v.coerceIn(0.4f, 1.8f)) }
    fun setVisualizerOpacity(v: Float) = update { it.copy(visualizerOpacity = v.coerceIn(0.25f, 1.0f)) }
    fun setAutoplay(enabled: Boolean) = update { it.copy(autoplayEnabled = enabled) }
    fun setFilterAICovers(enabled: Boolean) = update { it.copy(filterAICovers = enabled) }
    fun setSponsorBlock(enabled: Boolean) = update { it.copy(sponsorBlockEnabled = enabled) }
    fun setPreferMaxQuality(enabled: Boolean) = update { it.copy(preferMaxQuality = enabled) }
    fun setEqPreset(preset: EQPreset) = update { it.copy(eqPreset = preset, eqBandGains = preset.gains.toList()) }
    fun setEqBandGain(index: Int, db: Float) = update { s ->
        val list = s.eqBandGains.toMutableList()
        if (index in list.indices) list[index] = db.coerceIn(-12f, 12f)
        s.copy(eqPreset = EQPreset.CUSTOM, eqBandGains = list)
    }
    fun setBassBoost(amount: Float) = update { it.copy(bassBoostAmount = amount.coerceIn(0f, 8f)) }
    fun setLimiter(enabled: Boolean) = update { it.copy(limiterEnabled = enabled) }
    fun setPlaybackSpeed(speed: Float) = update { it.copy(playbackSpeed = speed.coerceIn(0.75f, 1.25f)) }

    fun downloadTrack(track: Track) {
        if (isDownloaded(track.id) || track.id in _state.value.downloadingIds) return
        saveTrack(track)
        _state.value = _state.value.copy(downloadingIds = _state.value.downloadingIds + track.id)

        scope.launch {
            val ok = try {
                val stream: ResolvedStream? = YouTubeMusicService.resolveBestStream(track, _state.value.preferMaxQuality)
                if (stream != null && !stream.isHls) {
                    downloadToFile(stream, localAudioFile(track.id))
                } else false
            } catch (_: Exception) {
                false
            }
            val current = _state.value
            val dlSet = if (ok) current.downloadedIds + track.id else current.downloadedIds
            _state.value = current.copy(
                downloadedIds = dlSet,
                downloadingIds = current.downloadingIds - track.id
            )
            scheduleSave()
        }
    }

    fun deleteDownload(trackId: String) {
        localAudioFile(trackId).delete()
        update { it.copy(downloadedIds = it.downloadedIds - trackId) }
    }

    fun clearAllDownloads() {
        offlineDir.listFiles()?.forEach { it.delete() }
        update { it.copy(downloadedIds = emptySet()) }
    }

    private suspend fun downloadToFile(stream: ResolvedStream, dest: File): Boolean = withContext(Dispatchers.IO) {
        val part = File(dest.parentFile, "${dest.name}.part")
        try {
            val reqBuilder = Request.Builder().url(stream.url)
            stream.headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            downloadClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext false
                val body = resp.body ?: return@withContext false
                FileOutputStream(part).use { out ->
                    body.byteStream().copyTo(out, 32 * 1024)
                }
            }
            if (part.length() > 32_000L) {
                if (dest.exists()) dest.delete()
                part.renameTo(dest)
            } else {
                part.delete()
                false
            }
        } catch (_: Exception) {
            part.delete()
            false
        }
    }

    private fun update(transform: (LibraryState) -> LibraryState) {
        _state.value = transform(_state.value)
        scheduleSave()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        val snapshot = _state.value
        saveJob = scope.launch {
            delay(200)
            persistSnapshot(snapshot)
        }
    }

    private fun persistSnapshot(s: LibraryState) {
        try {
            val root = JSONObject().apply {
                put("savedTracks", JSONArray().apply { s.savedTracks.forEach { put(it.toJson()) } })
                put("favoriteIds", JSONArray(s.favoriteIds.toList()))
                put("playlists", JSONArray().apply { s.playlists.forEach { put(it.toJson()) } })
                put("recentlyPlayed", JSONArray().apply { s.recentlyPlayed.forEach { put(it.toJson()) } })
                put("recentSearches", JSONArray(s.recentSearches))
                put("oledBlackMode", s.oledBlackMode)
                put("showVisualizer", s.showVisualizer)
                put("visualizerBarCount", s.visualizerBarCount)
                put("visualizerSensitivity", s.visualizerSensitivity.toDouble())
                put("visualizerOpacity", s.visualizerOpacity.toDouble())
                put("autoplayEnabled", s.autoplayEnabled)
                put("filterAICovers", s.filterAICovers)
                put("sponsorBlockEnabled", s.sponsorBlockEnabled)
                put("preferMaxQuality", s.preferMaxQuality)
                put("eqPreset", s.eqPreset.name)
                put("eqBandGains", JSONArray(s.eqBandGains.map { it.toDouble() }))
                put("bassBoostAmount", s.bassBoostAmount.toDouble())
                put("limiterEnabled", s.limiterEnabled)
                put("playbackSpeed", s.playbackSpeed.toDouble())
            }
            val tmp = File(stateFile.parentFile, "${stateFile.name}.tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(stateFile)
        } catch (_: Exception) {
        }
    }

    private fun loadFromDisk() {
        try {
            if (!stateFile.exists()) return
            val root = JSONObject(stateFile.readText())
            fun parseTracks(key: String): List<Track> {
                val arr = root.optJSONArray(key) ?: return emptyList()
                return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(Track::fromJson) }
                    .filter { it.id.isNotEmpty() }
            }
            fun parseStrings(key: String): List<String> {
                val arr = root.optJSONArray(key) ?: return emptyList()
                return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotEmpty() }
            }
            val plsArr = root.optJSONArray("playlists") ?: JSONArray()
            val pls = (0 until plsArr.length()).mapNotNull { plsArr.optJSONObject(it)?.let(UserPlaylist::fromJson) }
            val eqName = root.optString("eqPreset", EQPreset.FLAT.name)
            val eqPreset = EQPreset.values().firstOrNull { it.name == eqName } ?: EQPreset.FLAT
            val gainsArr = root.optJSONArray("eqBandGains")
            val gains = if (gainsArr != null && gainsArr.length() == 10) {
                (0 until 10).map { gainsArr.optDouble(it, 0.0).toFloat() }
            } else eqPreset.gains.toList()

            _state.value = LibraryState(
                savedTracks = parseTracks("savedTracks"),
                favoriteIds = parseStrings("favoriteIds").toSet(),
                playlists = pls,
                recentlyPlayed = parseTracks("recentlyPlayed"),
                recentSearches = parseStrings("recentSearches"),
                oledBlackMode = root.optBoolean("oledBlackMode", false),
                showVisualizer = root.optBoolean("showVisualizer", true),
                visualizerBarCount = root.optInt("visualizerBarCount", 44).coerceIn(24, 60),
                visualizerSensitivity = root.optDouble("visualizerSensitivity", 1.0).toFloat(),
                visualizerOpacity = root.optDouble("visualizerOpacity", 0.72).toFloat(),
                autoplayEnabled = root.optBoolean("autoplayEnabled", true),
                filterAICovers = root.optBoolean("filterAICovers", true),
                sponsorBlockEnabled = root.optBoolean("sponsorBlockEnabled", true),
                preferMaxQuality = root.optBoolean("preferMaxQuality", true),
                eqPreset = eqPreset,
                eqBandGains = gains,
                bassBoostAmount = root.optDouble("bassBoostAmount", 0.0).toFloat(),
                limiterEnabled = root.optBoolean("limiterEnabled", true),
                playbackSpeed = root.optDouble("playbackSpeed", 1.0).toFloat()
            )
        } catch (_: Exception) {
        }
    }

    private fun refreshDownloadedIds() {
        val ids = offlineDir.listFiles()
            ?.filter { it.name.endsWith(".m4a") && it.length() > 32_000L }
            ?.map { it.name.removeSuffix(".m4a") }
            ?.toSet()
            ?: emptySet()
        _state.value = _state.value.copy(downloadedIds = ids)
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return "%.0f KB".format(kb)
            val mb = kb / 1024.0
            if (mb < 1024) return "%.1f MB".format(mb)
            return "%.2f GB".format(mb / 1024.0)
        }
    }
}
