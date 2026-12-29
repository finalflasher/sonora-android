package com.finalflasher.sonora.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finalflasher.sonora.data.LibraryState
import com.finalflasher.sonora.data.LibraryStore
import com.finalflasher.sonora.model.MonotoneTheme
import com.finalflasher.sonora.model.Track
import com.finalflasher.sonora.model.UserPlaylist
import com.finalflasher.sonora.ui.components.TrackRow

private enum class LibrarySubPage { ROOT, DOWNLOADS, FAVORITES, SONGS, PLAYLIST }

@Composable
fun LibraryScreen(
    store: LibraryStore,
    libraryState: LibraryState,
    currentTrackId: String?,
    theme: MonotoneTheme,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var subPage by remember { mutableStateOf(LibrarySubPage.ROOT) }
    var activePlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val bgColor = if (libraryState.oledBlackMode) Color.Black else Color(0xFF09090C)

    if (showNewPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showNewPlaylistDialog = false },
            containerColor = Color(0xFF18181F),
            title = { Text("New Playlist", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text("Playlist name", color = Color.White.copy(0.45f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = theme.accent,
                        unfocusedBorderColor = Color.White.copy(0.2f),
                        cursorColor = theme.accent
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    store.createPlaylist(newPlaylistName)
                    newPlaylistName = ""
                    showNewPlaylistDialog = false
                }) { Text("Create", color = theme.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showNewPlaylistDialog = false }) { Text("Cancel", color = Color.White.copy(0.7f)) }
            }
        )
    }

    if (subPage != LibrarySubPage.ROOT) {
        val (title, tracks) = when (subPage) {
            LibrarySubPage.DOWNLOADS -> "Downloads" to store.downloadedTracks()
            LibrarySubPage.FAVORITES -> "Favorites" to store.favoriteTracks()
            LibrarySubPage.SONGS -> "Songs" to libraryState.savedTracks
            LibrarySubPage.PLAYLIST -> {
                val pl = libraryState.playlists.firstOrNull { it.id == activePlaylist?.id } ?: activePlaylist
                (pl?.name ?: "Playlist") to (pl?.let { store.tracksForPlaylist(it) } ?: emptyList())
            }
            LibrarySubPage.ROOT -> "" to emptyList()
        }

        Column(modifier = modifier.fillMaxSize().background(bgColor)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { subPage = LibrarySubPage.ROOT }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                if (tracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White)
                            .clickable { onPlayTrack(tracks.first(), tracks) }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (tracks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(bottom = 140.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (subPage == LibrarySubPage.DOWNLOADS) "Tap download on any song to listen offline." else "No tracks here yet.",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 160.dp)) {
                    items(tracks, key = { it.id }) { track ->
                        TrackRow(
                            track = track,
                            accent = theme.accent,
                            isFavorite = track.id in libraryState.favoriteIds,
                            isDownloaded = track.id in libraryState.downloadedIds,
                            isDownloading = track.id in libraryState.downloadingIds,
                            isCurrent = track.id == currentTrackId,
                            onClick = { onPlayTrack(track, tracks) },
                            onToggleFavorite = { store.toggleFavorite(track) },
                            onDownload = { store.downloadTrack(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) }
                        )
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor),
        contentPadding = PaddingValues(top = 14.dp, bottom = 160.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Library", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White)
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        item {
            val dlBytes = remember(libraryState.downloadedIds) { store.totalDownloadBytes() }
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.055f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
            ) {
                LibraryMenuRow(
                    icon = Icons.Rounded.DownloadDone,
                    title = "Downloads",
                    subtitle = if (libraryState.downloadingIds.isNotEmpty()) "Downloading ${libraryState.downloadingIds.size}…"
                    else "${libraryState.downloadedIds.size} songs · ${LibraryStore.formatBytes(dlBytes)}",
                    accent = theme.accent,
                    onClick = { subPage = LibrarySubPage.DOWNLOADS }
                )
                Box(Modifier.fillMaxWidth().height(0.5.dp).padding(start = 54.dp).background(Color.White.copy(0.08f)))
                LibraryMenuRow(
                    icon = Icons.Rounded.Favorite,
                    title = "Favorites",
                    subtitle = "${libraryState.favoriteIds.size} songs",
                    accent = theme.accent,
                    onClick = { subPage = LibrarySubPage.FAVORITES }
                )
                Box(Modifier.fillMaxWidth().height(0.5.dp).padding(start = 54.dp).background(Color.White.copy(0.08f)))
                LibraryMenuRow(
                    icon = Icons.Rounded.MusicNote,
                    title = "Songs",
                    subtitle = "${libraryState.savedTracks.size} saved",
                    accent = theme.accent,
                    onClick = { subPage = LibrarySubPage.SONGS }
                )
            }
            Spacer(Modifier.height(24.dp))
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Playlists", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(theme.accent.copy(alpha = 0.16f))
                        .clickable { showNewPlaylistDialog = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = theme.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New", color = theme.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        items(libraryState.playlists, key = { it.id }) { pl ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        activePlaylist = pl
                        subPage = LibrarySubPage.PLAYLIST
                    }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(theme.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = theme.accent)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(pl.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("${pl.trackIds.size} songs", color = Color.White.copy(alpha = 0.52f), fontSize = 12.sp)
                }
                IconButton(onClick = { store.deletePlaylist(pl.id) }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color.White.copy(alpha = 0.42f), modifier = Modifier.size(19.dp))
                }
            }
        }
    }
}

@Composable
private fun LibraryMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color.White.copy(alpha = 0.52f), fontSize = 12.sp)
        }
    }
}
