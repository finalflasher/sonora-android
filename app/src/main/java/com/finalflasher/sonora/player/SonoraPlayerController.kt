package com.finalflasher.sonora.player

import android.content.ComponentName
import android.content.Context
import android.graphics.BitmapFactory
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Visualizer
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.finalflasher.sonora.data.LibraryStore
import com.finalflasher.sonora.model.MonotoneTheme
import com.finalflasher.sonora.model.RepeatMode
import com.finalflasher.sonora.model.SponsorSegment
import com.finalflasher.sonora.model.SyncedLyricLine
import com.finalflasher.sonora.model.Track
import com.finalflasher.sonora.service.LyricsService
import com.finalflasher.sonora.service.SponsorBlockService
import com.finalflasher.sonora.service.YouTubeMusicService
import com.finalflasher.sonora.ui.theme.ArtworkThemeExtractor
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
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class PlayerUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val qualityBadge: String = "AAC",
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isShuffleEnabled: Boolean = false,
    val theme: MonotoneTheme = MonotoneTheme.Default,
    val syncedLyrics: List<SyncedLyricLine> = emptyList(),
    val plainLyrics: String? = null,
    val isLoadingLyrics: Boolean = false,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val sponsorNotice: String? = null,
    val errorMessage: String? = null,
    val spectrumBars: List<Float> = List(40) { 0.06f }
)

class SonoraPlayerController(
    context: Context,
    private val library: LibraryStore
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val streamHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null
    private var audioVisualizer: Visualizer? = null
    private var useSimulatedSpectrum = true
    private var loadJob: Job? = null
    private var progressJob: Job? = null
    private var skippedSegmentStarts = HashSet<Double>()
    private var generation = 0
    private var simPhase = 0.0

    init {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> _state.value = _state.value.copy(isLoading = true)
                    Player.STATE_READY -> {
                        val dur = exoPlayer.duration.coerceAtLeast(0L)
                        _state.value = _state.value.copy(isLoading = false, durationMs = dur)
                        attachAudioEffectsIfNeeded()
                        applyDspSettings()
                    }
                    Player.STATE_ENDED -> onTrackEnded()
                    else -> {}
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    isPlaying = false,
                    errorMessage = "Playback failed — trying next track"
                )
            }
        })

        // Connect MediaSessionService lightly for background media controls
        try {
            val token = SessionToken(appContext, ComponentName(appContext, SonoraPlaybackService::class.java))
            MediaController.Builder(appContext, token).buildAsync().addListener(
                {},
                ContextCompat.getMainExecutor(appContext)
            )
        } catch (_: Exception) {
        }

        startProgressAndSpectrumLoop()
    }

    fun play(track: Track, inQueue: List<Track> = emptyList()) {
        val queue = if (inQueue.isNotEmpty()) inQueue else listOf(track)
        val idx = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        loadJob?.cancel()
        generation++
        val myGen = generation
        skippedSegmentStarts.clear()

        _state.value = _state.value.copy(
            currentTrack = track,
            queue = queue,
            currentIndex = idx,
            isLoading = true,
            isPlaying = false,
            currentPositionMs = 0L,
            durationMs = (track.durationSeconds * 1000).toLong(),
            errorMessage = null,
            sponsorNotice = null,
            syncedLyrics = emptyList(),
            plainLyrics = null,
            isLoadingLyrics = true,
            sponsorSegments = emptyList()
        )
        library.recordPlayed(track)

        // Fetch artwork palette, lyrics, SponsorBlock, and radio autoplay in parallel
        scope.launch { loadArtworkPalette(track, myGen) }
        scope.launch { loadLyrics(track, myGen) }
        if (library.state.value.sponsorBlockEnabled) {
            scope.launch { loadSponsorBlock(track.id, myGen) }
        }
        if (queue.size <= 2 && library.state.value.autoplayEnabled) {
            scope.launch { extendQueueWithRadio(track.id, myGen) }
        }

        loadJob = scope.launch {
            // 1. Offline local M4A?
            val localFile = library.localAudioFile(track.id)
            if (localFile.exists() && localFile.length() > 32_000L) {
                if (myGen != generation) return@launch
                startExoPlayback(Uri.fromFile(localFile), track, emptyMap(), "OFFLINE")
                return@launch
            }

            // 2. Resolve JioSaavn 320 kbps AAC -> InnerTube fallback
            val resolved = YouTubeMusicService.resolveBestStream(track, library.state.value.preferMaxQuality)
            if (myGen != generation) return@launch

            if (resolved == null) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorMessage = "Could not resolve audio stream for ${track.title}"
                )
                return@launch
            }
            startExoPlayback(Uri.parse(resolved.url), track, resolved.headers, resolved.bitrateLabel)
        }
    }

    private fun startExoPlayback(uri: Uri, track: Track, headers: Map<String, String>, badge: String) {
        val dsFactory = OkHttpDataSource.Factory(streamHttpClient).apply {
            if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
        }
        val mediaItem = MediaItem.Builder()
            .setUri(uri)
            .setMediaId(track.id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album.ifEmpty { "Sonora" })
                    .setArtworkUri(Uri.parse(track.highResArtworkUrl.ifEmpty { "https://i.ytimg.com/vi/${track.id}/hqdefault.jpg" }))
                    .build()
            )
            .build()

        val source = if (uri.scheme == "file") {
            DefaultMediaSourceFactory(appContext).createMediaSource(mediaItem)
        } else {
            DefaultMediaSourceFactory(dsFactory).createMediaSource(mediaItem)
        }

        exoPlayer.setMediaSource(source)
        exoPlayer.setPlaybackSpeed(library.state.value.playbackSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        _state.value = _state.value.copy(qualityBadge = badge)
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    fun seekTo(ms: Long) {
        exoPlayer.seekTo(ms.coerceAtLeast(0L))
        _state.value = _state.value.copy(currentPositionMs = ms.coerceAtLeast(0L))
    }

    fun nextTrack() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val nextIdx = if (s.isShuffleEnabled && s.queue.size > 1) {
            (s.queue.indices.filter { it != s.currentIndex }).random()
        } else {
            if (s.currentIndex + 1 < s.queue.size) s.currentIndex + 1
            else if (s.repeatMode == RepeatMode.ALL) 0
            else return
        }
        play(s.queue[nextIdx], s.queue)
    }

    fun previousTrack() {
        val s = _state.value
        if (exoPlayer.currentPosition > 3500L) {
            seekTo(0L)
            return
        }
        if (s.queue.isEmpty()) return
        val prevIdx = if (s.currentIndex - 1 >= 0) s.currentIndex - 1 else s.queue.lastIndex
        play(s.queue[prevIdx], s.queue)
    }

    fun playFromQueue(index: Int) {
        val s = _state.value
        if (index in s.queue.indices) play(s.queue[index], s.queue)
    }

    fun removeFromQueue(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices || index == s.currentIndex) return
        val updated = s.queue.toMutableList().apply { removeAt(index) }
        val newIdx = if (index < s.currentIndex) s.currentIndex - 1 else s.currentIndex
        _state.value = s.copy(queue = updated, currentIndex = newIdx)
    }

    fun toggleShuffle() {
        _state.value = _state.value.copy(isShuffleEnabled = !_state.value.isShuffleEnabled)
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _state.value = _state.value.copy(repeatMode = next)
    }

    fun applyDspSettings() {
        val lib = library.state.value
        exoPlayer.setPlaybackSpeed(lib.playbackSpeed)
        try {
            equalizer?.let { eq ->
                val range = eq.bandLevelRange
                val minMb = range[0].toFloat()
                val maxMb = range[1].toFloat()
                val bands = eq.numberOfBands.toInt()
                val gains = lib.eqBandGains
                for (b in 0 until bands) {
                    val mappedIdx = ((b.toFloat() / max(1, bands - 1)) * (gains.size - 1)).toInt().coerceIn(0, gains.lastIndex)
                    val db = (gains[mappedIdx] + if (b == 0) lib.bassBoostAmount * 0.5f else 0f).coerceIn(-12f, 12f)
                    val mb = ((db / 12f) * max(abs(minMb), abs(maxMb))).toInt().coerceIn(range[0].toInt(), range[1].toInt()).toShort()
                    eq.setBandLevel(b.toShort(), mb)
                }
                eq.enabled = true
            }
            bassBoost?.let { bb ->
                bb.setStrength(((lib.bassBoostAmount / 8f) * 1000f).toInt().coerceIn(0, 1000).toShort())
                bb.enabled = lib.bassBoostAmount > 0.1f
            }
            loudness?.let { le ->
                val maxBoost = lib.eqBandGains.maxOrNull() ?: 0f
                val targetGain = if (lib.limiterEnabled && maxBoost > 0.5f) (-maxBoost * 45).toInt() else 0
                le.setTargetGain(targetGain)
                le.enabled = lib.limiterEnabled
            }
        } catch (_: Exception) {
        }
    }

    private fun onTrackEnded() {
        val s = _state.value
        if (s.repeatMode == RepeatMode.ONE) {
            seekTo(0L)
            exoPlayer.play()
        } else {
            nextTrack()
        }
    }

    private fun attachAudioEffectsIfNeeded() {
        val sessionId = exoPlayer.audioSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0) return
        if (equalizer == null) {
            try { equalizer = Equalizer(0, sessionId) } catch (_: Exception) {}
            try { bassBoost = BassBoost(0, sessionId) } catch (_: Exception) {}
            try { loudness = LoudnessEnhancer(sessionId) } catch (_: Exception) {}
        }
        if (audioVisualizer == null) {
            try {
                audioVisualizer = Visualizer(sessionId).apply {
                    captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(512)
                    setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, rate: Int) {}
                        override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, rate: Int) {
                            if (fft == null || fft.size < 8) return
                            useSimulatedSpectrum = false
                            val bars = FloatArray(40)
                            val sens = library.state.value.visualizerSensitivity
                            val binsPerBar = max(1, (fft.size / 2 - 2) / 40)
                            for (i in 0 until 40) {
                                var sum = 0.0
                                for (j in 0 until binsPerBar) {
                                    val idx = (i * binsPerBar + j + 1) * 2
                                    if (idx + 1 < fft.size) {
                                        sum += hypot(fft[idx].toDouble(), fft[idx + 1].toDouble())
                                    }
                                }
                                val avg = (sum / binsPerBar) / 64.0
                                bars[i] = (avg * sens * 1.35).toFloat().coerceIn(0.05f, 1.0f)
                            }
                            _state.value = _state.value.copy(spectrumBars = bars.toList())
                        }
                    }, Visualizer.getMaxCaptureRate() / 2, false, true)
                    enabled = true
                }
            } catch (_: Exception) {
                useSimulatedSpectrum = true
            }
        }
    }

    private suspend fun loadArtworkPalette(track: Track, gen: Int) = withContext(Dispatchers.IO) {
        val url = track.highResArtworkUrl.ifEmpty { "https://i.ytimg.com/vi/${track.id}/hqdefault.jpg" }
        try {
            val req = Request.Builder().url(url).build()
            val bytes = streamHttpClient.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext
                r.body?.bytes() ?: return@withContext
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@withContext
            val theme = ArtworkThemeExtractor.extract(bmp, cacheKey = url)
            bmp.recycle()
            withContext(Dispatchers.Main) {
                if (gen == generation) _state.value = _state.value.copy(theme = theme)
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun loadLyrics(track: Track, gen: Int) {
        val (synced, plain) = LyricsService.fetchLyrics(track.title, track.artist, track.durationSeconds)
        if (gen == generation) {
            _state.value = _state.value.copy(syncedLyrics = synced, plainLyrics = plain, isLoadingLyrics = false)
        }
    }

    private suspend fun loadSponsorBlock(videoId: String, gen: Int) {
        val segs = SponsorBlockService.fetchSegments(videoId)
        if (gen == generation) _state.value = _state.value.copy(sponsorSegments = segs)
    }

    private suspend fun extendQueueWithRadio(videoId: String, gen: Int) {
        val radio = YouTubeMusicService.fetchRadioUpNext(videoId, library.state.value.filterAICovers)
        if (gen == generation && radio.isNotEmpty()) {
            val s = _state.value
            val existingIds = s.queue.map { it.id }.toSet()
            val extra = radio.filterNot { it.id in existingIds }
            if (extra.isNotEmpty()) _state.value = s.copy(queue = s.queue + extra)
        }
    }

    private fun startProgressAndSpectrumLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val s = _state.value
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.takeIf { it > 0 } ?: s.durationMs
                var notice = s.sponsorNotice

                if (s.isPlaying && s.sponsorSegments.isNotEmpty() && library.state.value.sponsorBlockEnabled) {
                    val sec = pos / 1000.0
                    val hit = s.sponsorSegments.firstOrNull { sec >= it.startSec && sec < it.endSec - 0.5 && it.startSec !in skippedSegmentStarts }
                    if (hit != null) {
                        skippedSegmentStarts.add(hit.startSec)
                        exoPlayer.seekTo((hit.endSec * 1000).toLong())
                        notice = "Skipped ${hit.category.replace("_", " ")}"
                    }
                }

                // Smooth rhythmic spectrum fallback when RECORD_AUDIO permission isn't granted
                val nextBars = if (useSimulatedSpectrum) {
                    if (s.isPlaying) {
                        simPhase += 0.19
                        val sens = library.state.value.visualizerSensitivity
                        List(40) { i ->
                            val x = i / 39.0
                            val env = 1.0 - abs(x - 0.42) * 0.85
                            val wave = (sin(simPhase * 1.3 + i * 0.42) * 0.5 + 0.5) * 0.6 +
                                (sin(simPhase * 2.7 - i * 0.71) * 0.5 + 0.5) * 0.4
                            (wave * env * sens * 0.78 + 0.06).toFloat().coerceIn(0.05f, 0.96f)
                        }
                    } else {
                        s.spectrumBars.map { (it * 0.82f).coerceAtLeast(0.05f) }
                    }
                } else s.spectrumBars

                _state.value = s.copy(
                    currentPositionMs = pos,
                    durationMs = dur,
                    sponsorNotice = notice,
                    spectrumBars = nextBars
                )
                delay(120)
            }
        }
    }

    fun release() {
        loadJob?.cancel()
        progressJob?.cancel()
        try { audioVisualizer?.release() } catch (_: Exception) {}
        try { equalizer?.release() } catch (_: Exception) {}
        try { bassBoost?.release() } catch (_: Exception) {}
        try { loudness?.release() } catch (_: Exception) {}
        exoPlayer.release()
    }
}
