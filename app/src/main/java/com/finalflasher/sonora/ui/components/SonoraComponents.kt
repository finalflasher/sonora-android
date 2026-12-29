package com.finalflasher.sonora.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.finalflasher.sonora.model.MonotoneTheme
import com.finalflasher.sonora.model.Track
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun SonoraArtwork(
    url: String,
    videoId: String? = null,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    var useFallback by remember(url) { mutableStateOf(false) }
    val effectiveUrl = remember(url, useFallback, videoId) {
        when {
            useFallback && url.contains("maxresdefault.jpg") -> url.replace("maxresdefault.jpg", "hqdefault.jpg")
            url.isNotEmpty() -> url
            !videoId.isNullOrEmpty() -> "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            else -> ""
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF242429), Color(0xFF141418))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        if (effectiveUrl.isNotEmpty()) {
            SubcomposeAsyncImage(
                model = effectiveUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(22.dp)
                    )
                },
                error = {
                    if (!useFallback && url.contains("maxresdefault.jpg")) {
                        useFallback = true
                    }
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.25f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun FloatingLiquidTabBar(
    selectedTab: Int,
    accent: Color,
    secondaryAccent: Color,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = remember {
        listOf(
            Triple(0, "Home", Icons.Rounded.Home),
            Triple(1, "Library", Icons.Rounded.LibraryMusic),
            Triple(2, "Search", Icons.Rounded.Search)
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .height(58.dp)
            .shadow(18.dp, RoundedCornerShape(999.dp))
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xD916161C))
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(listOf(Color.White.copy(0.24f), Color.White.copy(0.06f))),
                shape = RoundedCornerShape(999.dp)
            )
            .padding(5.dp)
    ) {
        val slotWidth = maxWidth / items.size
        val offsetX by animateDpAsState(
            targetValue = slotWidth * selectedTab,
            animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
            label = "tabPillOffset"
        )

        // Sliding Liquid Glass lens bubble
        Box(
            modifier = Modifier
                .offset(x = offsetX)
                .width(slotWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.24f), secondaryAccent.copy(alpha = 0.14f))
                    )
                )
                .border(
                    width = 0.8.dp,
                    brush = Brush.verticalGradient(listOf(Color.White.copy(0.36f), Color.White.copy(0.08f))),
                    shape = RoundedCornerShape(999.dp)
                )
        )

        Row(modifier = Modifier.fillMaxSize()) {
            items.forEach { (idx, label, icon) ->
                val active = selectedTab == idx
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSelect(idx) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (active) accent else Color.White.copy(alpha = 0.56f),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) accent else Color.White.copy(alpha = 0.56f)
                    )
                }
            }
        }
    }
}

@Composable
fun SwipeableMiniPlayerBar(
    track: Track,
    isPlaying: Boolean,
    isLoading: Boolean,
    progressRatio: Float,
    theme: MonotoneTheme,
    onTap: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    modifier: Modifier = Modifier
) {
    var dragX by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .offset { IntOffset(dragX.roundToInt(), 0) }
            .shadow(18.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xE61E1E26), theme.deepTint.copy(alpha = 0.94f))
                )
            )
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(listOf(Color.White.copy(0.22f), Color.White.copy(0.06f))),
                shape = RoundedCornerShape(22.dp)
            )
            .clickable { onTap() }
            .pointerInput(track.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragX < -120f) onNext()
                        else if (dragX > 120f) onPrev()
                        dragX = 0f
                    },
                    onDragCancel = { dragX = 0f },
                    onHorizontalDrag = { _, delta ->
                        dragX = (dragX + delta).coerceIn(-180f, 180f)
                    }
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SonoraArtwork(
                url = track.highResArtworkUrl,
                videoId = track.id,
                cornerRadius = 10.dp,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isLoading) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(20.dp)
                )
            } else {
                IconButton(onClick = onPlayPause) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        // Subtle inset progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .padding(horizontal = 16.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progressRatio.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(listOf(theme.accent, theme.secondaryAccent))
                    )
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
fun AlbumCard(
    track: Track,
    size: Dp = 152.dp,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(size)
            .clickable { onClick() }
    ) {
        SonoraArtwork(
            url = track.highResArtworkUrl,
            videoId = track.id,
            cornerRadius = 14.dp,
            modifier = Modifier
                .size(size)
                .shadow(10.dp, RoundedCornerShape(14.dp))
        )
        Spacer(Modifier.height(7.dp))
        Text(
            text = track.title,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = track.artist,
            fontSize = 11.5.sp,
            color = Color.White.copy(alpha = 0.56f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TrackRow(
    track: Track,
    accent: Color,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isCurrent: Boolean = false,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SonoraArtwork(
            url = track.highResArtworkUrl,
            videoId = track.id,
            cornerRadius = 10.dp,
            modifier = Modifier.size(50.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                fontSize = 15.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isCurrent) accent else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isDownloaded) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                val meta = listOfNotNull(track.artist, track.formattedDuration.takeIf { it.isNotEmpty() }).joinToString(" · ")
                Text(
                    text = meta,
                    fontSize = 12.5.sp,
                    color = Color.White.copy(alpha = 0.58f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Favorite",
                tint = if (isFavorite) accent else Color.White.copy(alpha = 0.48f),
                modifier = Modifier.size(20.dp)
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                if (isDownloading) {
                    CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More",
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.background(Color(0xFF1C1C22))
            ) {
                DropdownMenuItem(
                    text = { Text(if (isDownloaded) "Downloaded Offline" else "Download 320 kbps", color = Color.White) },
                    leadingIcon = {
                        Icon(
                            if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                            contentDescription = null,
                            tint = accent
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        if (!isDownloaded) onDownload()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to Playlist", color = Color.White) },
                    leadingIcon = {
                        Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, tint = Color.White)
                    },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    }
                )
            }
        }
    }
}

/**
 * Full-Artwork Overlaid Gradient Spectrum Visualizer (matching AudioSpectrumVisualizerView in sonora-ios).
 */
@Composable
fun SpectrumVisualizerOverlay(
    bars: List<Float>,
    isPlaying: Boolean,
    accent: Color,
    secondaryAccent: Color,
    barCount: Int,
    opacityLevel: Float,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        // Subtle bottom fade scrim so thin bars stay crisp over vivid album covers
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.18f * opacityLevel),
                            Color.Black.copy(alpha = 0.58f * opacityLevel)
                        )
                    )
                )
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val srcCount = bars.size
            val count = barCount.coerceIn(20, 60)
            if (srcCount == 0 || size.width <= 0f || size.height <= 0f) return@Canvas

            val insetX = 14.dp.toPx()
            val usableW = (size.width - insetX * 2f).coerceAtLeast(1f)
            val barW = (if (count >= 48) 2.2f else 2.8f).dp.toPx()
            val totalBarsW = count * barW
            val spacing = ((usableW - totalBarsW) / (count - 1).coerceAtLeast(1)).coerceAtLeast(1.5.dp.toPx())
            val maxH = size.height * 0.85f
            val minH = 3.dp.toPx()

            val brush = Brush.horizontalGradient(
                colors = listOf(accent, secondaryAccent),
                startX = insetX,
                endX = size.width - insetX
            )

            for (i in 0 until count) {
                val pos = if (count > 1) i * (srcCount - 1).toFloat() / (count - 1) else 0f
                val lo = floor(pos).toInt()
                val hi = (lo + 1).coerceAtMost(srcCount - 1)
                val frac = pos - lo
                val sampled = bars[lo] * (1f - frac) + bars[hi] * frac
                val raw = if (isPlaying) sampled.coerceIn(0.05f, 1.0f) else 0.05f
                val h = (raw * maxH).coerceAtLeast(minH)
                val x = insetX + i * (barW + spacing)
                val y = size.height - h - 8.dp.toPx()
                val alpha = ((0.28f + raw * 0.62f) * opacityLevel).coerceIn(0.05f, 1.0f)
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(x, y),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                    alpha = alpha
                )
            }
        }
    }
}
