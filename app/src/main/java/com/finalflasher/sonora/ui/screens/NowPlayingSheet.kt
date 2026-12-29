package com.finalflasher.sonora.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finalflasher.sonora.data.LibraryState
import com.finalflasher.sonora.data.LibraryStore
import com.finalflasher.sonora.model.EQPreset
import com.finalflasher.sonora.model.RepeatMode
import com.finalflasher.sonora.model.Track
import com.finalflasher.sonora.player.PlayerUiState
import com.finalflasher.sonora.player.SonoraPlayerController
import com.finalflasher.sonora.ui.components.SonoraArtwork
import com.finalflasher.sonora.ui.components.SpectrumVisualizerOverlay
import kotlin.math.roundToInt

private enum class NowPlayingMode { ARTWORK, LYRICS }

@Composable
fun NowPlayingSheet(
    state: PlayerUiState,
    libraryState: LibraryState,
    store: LibraryStore,
    player: SonoraPlayerController,
    onDismiss: () -> Unit,
    onOpenEQ: () -> Unit,
    onAddToPlaylist: (Track) -> Unit
) {
    val track = state.currentTrack ?: return
    var mode by remember { mutableStateOf(NowPlayingMode.ARTWORK) }
    var showQueue by remember { mutableStateOf(false) }
    var showVisualizerSheet by remember { mutableStateOf(false) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderPos by remember { mutableFloatStateOf(0f) }

    val theme = state.theme
    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.88f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "artScale"
    )

    val durationMs = state.durationMs.coerceAtLeast(1L)
    val displayedPosMs = if (isDraggingSlider) (sliderPos * durationMs).toLong() else state.currentPositionMs
    val progress = (displayedPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragY.roundToInt()) }
            .background(if (libraryState.oledBlackMode) Color.Black else Color(0xFF06060A))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragY > 220f) onDismiss()
                        dragY = 0f
                    },
                    onDragCancel = { dragY = 0f },
                    onVerticalDrag = { _, delta ->
                        if (!isDraggingSlider && delta > -40f) {
                            dragY = (dragY + delta * 0.9f).coerceAtLeast(0f)
                        }
                    }
                )
            }
    ) {
        // Dual-contrast ambient radial bloom (pure #000000 in OLED mode)
        if (!libraryState.oledBlackMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(theme.midGlow.copy(alpha = 0.86f), theme.deepTint, Color(0xFF050508))
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(theme.accent.copy(alpha = 0.28f), Color.Transparent),
                            center = Offset(350f, 420f),
                            radius = 900f
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(theme.secondaryAccent.copy(alpha = 0.20f), Color.Transparent),
                            center = Offset(820f, 950f),
                            radius = 780f
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Grabber pill
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 14.dp)
                    .width(40.dp)
                    .height(4.5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.34f))
                    .clickable { onDismiss() }
            )

            if (mode == NowPlayingMode.ARTWORK) {
                Spacer(Modifier.weight(0.5f))

                // Hero Artwork + Live Overlaid Spectrum Visualizer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .scale(artScale)
                        .shadow(if (state.isPlaying) 28.dp else 12.dp, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .border(0.7.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                ) {
                    SonoraArtwork(
                        url = track.highResArtworkUrl,
                        videoId = track.id,
                        cornerRadius = 18.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (libraryState.showVisualizer) {
                        SpectrumVisualizerOverlay(
                            bars = state.spectrumBars,
                            isPlaying = state.isPlaying,
                            accent = theme.accent,
                            secondaryAccent = theme.secondaryAccent,
                            barCount = libraryState.visualizerBarCount,
                            opacityLevel = libraryState.visualizerOpacity,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .align(Alignment.BottomCenter)
                        )
                    }
                }

                Spacer(Modifier.weight(0.7f))

                // Track Info + Heart + Download + Playlist
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = track.artist,
                                fontSize = 15.5.sp,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(
                                text = state.qualityBadge,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = theme.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(theme.accent.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    val fav = track.id in libraryState.favoriteIds
                    IconButton(onClick = { store.toggleFavorite(track) }) {
                        Icon(
                            if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (fav) theme.accent else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    val dl = track.id in libraryState.downloadedIds
                    IconButton(onClick = { if (!dl) store.downloadTrack(track) }) {
                        Icon(
                            if (dl) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                            contentDescription = "Download",
                            tint = if (dl) theme.accent else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(onClick = { onAddToPlaylist(track) }) {
                        Icon(
                            Icons.Rounded.PlaylistAdd,
                            contentDescription = "Add to Playlist",
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            } else {
                // Compact Header + Synced Tap-to-Seek Lyrics
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SonoraArtwork(
                        url = track.highResArtworkUrl,
                        videoId = track.id,
                        cornerRadius = 10.dp,
                        modifier = Modifier.size(52.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, fontSize = 13.sp, color = Color.White.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { mode = NowPlayingMode.ARTWORK }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Lyrics", tint = Color.White.copy(0.75f))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        state.isLoadingLyrics -> {
                            CircularProgressIndicator(color = theme.accent, modifier = Modifier.align(Alignment.Center))
                        }
                        state.syncedLyrics.isNotEmpty() -> {
                            val currentSec = state.currentPositionMs / 1000.0
                            val activeIdx = remember(currentSec, state.syncedLyrics) {
                                state.syncedLyrics.indexOfLast { it.timeSec <= currentSec + 0.25 }.coerceAtLeast(0)
                            }
                            val listState = rememberLazyListState()
                            LaunchedEffect(activeIdx) {
                                listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
                            }
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(vertical = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                itemsIndexed(state.syncedLyrics) { idx, line ->
                                    val active = idx == activeIdx
                                    Text(
                                        text = line.text,
                                        fontSize = if (active) 24.sp else 19.sp,
                                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (active) Color.White else Color.White.copy(alpha = if (idx < activeIdx) 0.34f else 0.48f),
                                        lineHeight = 30.sp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { player.seekTo((line.timeSec * 1000).toLong()) }
                                    )
                                }
                            }
                        }
                        !state.plainLyrics.isNullOrBlank() -> {
                            Text(
                                text = state.plainLyrics,
                                fontSize = 18.sp,
                                lineHeight = 28.sp,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp)
                            )
                        }
                        else -> {
                            Text("No lyrics available for this track.", color = Color.White.copy(0.55f), fontSize = 15.sp, modifier = Modifier.align(Alignment.Center))
                        }
                    }
                }
            }

            // SponsorBlock notice
            state.sponsorNotice?.let { notice ->
                Text(
                    text = notice,
                    fontSize = 11.sp,
                    color = theme.accent,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            Spacer(Modifier.height(10.dp))

            // Interactive SeekBar
            Slider(
                value = progress,
                onValueChange = {
                    isDraggingSlider = true
                    sliderPos = it
                },
                onValueChangeFinished = {
                    player.seekTo((sliderPos * durationMs).toLong())
                    isDraggingSlider = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth().offset(y = (-8).dp)) {
                Text(formatMs(displayedPosMs), color = Color.White.copy(0.62f), fontSize = 11.5.sp)
                Spacer(Modifier.weight(1f))
                Text(formatMs(durationMs), color = Color.White.copy(0.62f), fontSize = 11.5.sp)
            }

            Spacer(Modifier.height(8.dp))

            // Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { player.toggleShuffle() }) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.isShuffleEnabled) theme.accent else Color.White.copy(0.62f),
                        modifier = Modifier.size(23.dp)
                    )
                }
                IconButton(onClick = { player.previousTrack() }, modifier = Modifier.size(54.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(38.dp))
                }
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable { player.togglePlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                    } else {
                        Icon(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.Black,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }
                IconButton(onClick = { player.nextTrack() }, modifier = Modifier.size(54.dp)) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(38.dp))
                }
                IconButton(onClick = { player.cycleRepeatMode() }) {
                    Icon(
                        if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (state.repeatMode != RepeatMode.OFF) theme.accent else Color.White.copy(0.62f),
                        modifier = Modifier.size(23.dp)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Floating Liquid Glass Bottom Dock (Lyrics • EQ • Visualizer • Queue)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                val eqActive = libraryState.eqPreset != EQPreset.FLAT || libraryState.bassBoostAmount > 0.1f || libraryState.playbackSpeed != 1.0f
                DockButton(Icons.Rounded.Lyrics, "Lyrics", mode == NowPlayingMode.LYRICS, theme.accent) {
                    mode = if (mode == NowPlayingMode.LYRICS) NowPlayingMode.ARTWORK else NowPlayingMode.LYRICS
                }
                DockButton(Icons.Rounded.Equalizer, "EQ", eqActive, theme.accent) { onOpenEQ() }
                DockButton(Icons.Rounded.GraphicEq, "Visual", libraryState.showVisualizer, theme.accent) { showVisualizerSheet = true }
                DockButton(Icons.Rounded.QueueMusic, "Up Next", false, theme.accent) { showQueue = true }
            }

            Spacer(Modifier.height(14.dp))
        }
    }

    if (showQueue) {
        QueueModalSheet(state = state, themeAccent = theme.accent, onPlayIndex = { player.playFromQueue(it) }, onRemove = { player.removeFromQueue(it) }) {
            showQueue = false
        }
    }
    if (showVisualizerSheet) {
        VisualizerModalSheet(libraryState = libraryState, store = store, accent = theme.accent) {
            showVisualizerSheet = false
        }
    }
}

@Composable
private fun DockButton(icon: ImageVector, label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) accent.copy(alpha = 0.22f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = if (active) accent else Color.White.copy(0.75f), modifier = Modifier.size(19.dp))
        Text(label, fontSize = 10.sp, color = if (active) accent else Color.White.copy(0.68f), fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueModalSheet(
    state: PlayerUiState,
    themeAccent: Color,
    onPlayIndex: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF131318)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text("Up Next (${state.queue.size})", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
            LazyColumn(modifier = Modifier.height(380.dp)) {
                itemsIndexed(state.queue) { idx, t ->
                    val current = idx == state.currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayIndex(idx) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SonoraArtwork(url = t.highResArtworkUrl, videoId = t.id, cornerRadius = 8.dp, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t.title, color = if (current) themeAccent else Color.White, fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.artist, color = Color.White.copy(0.55f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (!current) {
                            IconButton(onClick = { onRemove(idx) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = Color.White.copy(0.45f), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisualizerModalSheet(
    libraryState: LibraryState,
    store: LibraryStore,
    accent: Color,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF131318)) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).padding(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Live Spectrum Visualizer", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Switch(
                    checked = libraryState.showVisualizer,
                    onCheckedChange = { store.setShowVisualizer(it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = accent)
                )
            }
            Text("Sensitivity: ${"%.2fx".format(libraryState.visualizerSensitivity)}", color = Color.White.copy(0.7f), fontSize = 13.sp)
            Slider(value = libraryState.visualizerSensitivity, onValueChange = { store.setVisualizerSensitivity(it) }, valueRange = 0.4f..1.8f, colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent))
            Text("Opacity: ${(libraryState.visualizerOpacity * 100).toInt()}%", color = Color.White.copy(0.7f), fontSize = 13.sp)
            Slider(value = libraryState.visualizerOpacity, onValueChange = { store.setVisualizerOpacity(it) }, valueRange = 0.25f..1.0f, colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent))
            Text("Bars: ${libraryState.visualizerBarCount}", color = Color.White.copy(0.7f), fontSize = 13.sp)
            Slider(value = libraryState.visualizerBarCount.toFloat(), onValueChange = { store.setVisualizerBarCount(it.toInt()) }, valueRange = 24f..60f, colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerModalSheet(
    libraryState: LibraryState,
    store: LibraryStore,
    player: SonoraPlayerController,
    accent: Color,
    onDismiss: () -> Unit
) {
    val freqLabels = listOf("32", "64", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF131318)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Equalizer & Dolby DSP", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EQPreset.values()) { preset ->
                    val active = libraryState.eqPreset == preset
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (active) accent else Color.White.copy(0.08f))
                            .clickable {
                                store.setEqPreset(preset)
                                player.applyDspSettings()
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(preset.label, color = if (active) Color.Black else Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Bass Boost & Speed
            Text("Deep Bass Boost: +${"%.1f".format(libraryState.bassBoostAmount)} dB", color = Color.White.copy(0.8f), fontSize = 13.sp)
            Slider(
                value = libraryState.bassBoostAmount,
                onValueChange = { store.setBassBoost(it); player.applyDspSettings() },
                valueRange = 0f..8f,
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )
            Text("Playback Speed: ${"%.2fx".format(libraryState.playbackSpeed)}", color = Color.White.copy(0.8f), fontSize = 13.sp)
            Slider(
                value = libraryState.playbackSpeed,
                onValueChange = { store.setPlaybackSpeed(it); player.applyDspSettings() },
                valueRange = 0.75f..1.25f,
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Dolby Auto-Preamp Limiter", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(
                    checked = libraryState.limiterEnabled,
                    onCheckedChange = { store.setLimiter(it); player.applyDspSettings() },
                    colors = SwitchDefaults.colors(checkedTrackColor = accent)
                )
            }

            // 10-Band EQ Sliders
            freqLabels.forEachIndexed { idx, label ->
                val gain = libraryState.eqBandGains.getOrElse(idx) { 0f }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${label}Hz", color = Color.White.copy(0.65f), fontSize = 12.sp, modifier = Modifier.width(46.dp))
                    Slider(
                        value = gain,
                        onValueChange = { store.setEqBandGain(idx, it); player.applyDspSettings() },
                        valueRange = -12f..12f,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                        modifier = Modifier.weight(1f)
                    )
                    Text("${if (gain >= 0) "+" else ""}${"%.1f".format(gain)}", color = Color.White.copy(0.75f), fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsModalSheet(
    libraryState: LibraryState,
    store: LibraryStore,
    accent: Color,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF131318)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Sonora Settings", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            SettingsToggleRow("OLED Black Mode (#000000)", libraryState.oledBlackMode, accent) { store.setOledBlackMode(it) }
            SettingsToggleRow("Autoplay Radio Queue", libraryState.autoplayEnabled, accent) { store.setAutoplay(it) }
            SettingsToggleRow("Prefer 320 kbps AAC (JioSaavn)", libraryState.preferMaxQuality, accent) { store.setPreferMaxQuality(it) }
            SettingsToggleRow("Filter AI-Generated Covers", libraryState.filterAICovers, accent) { store.setFilterAICovers(it) }
            SettingsToggleRow("SponsorBlock Auto-Skip", libraryState.sponsorBlockEnabled, accent) { store.setSponsorBlock(it) }
            SettingsToggleRow("Live Spectrum Visualizer", libraryState.showVisualizer, accent) { store.setShowVisualizer(it) }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Sonora Android v3.2.0 · 1:1 Port of sonora-ios",
                color = Color.White.copy(0.42f),
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(title: String, checked: Boolean, accent: Color, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(title, color = Color.White, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = accent))
    }
}

private fun formatMs(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(total / 60, total % 60)
}
