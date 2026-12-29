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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finalflasher.sonora.data.LibraryState
import com.finalflasher.sonora.data.LibraryStore
import com.finalflasher.sonora.model.MonotoneTheme
import com.finalflasher.sonora.model.SearchFilter
import com.finalflasher.sonora.model.Track
import com.finalflasher.sonora.service.YouTubeMusicService
import com.finalflasher.sonora.ui.components.TrackRow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    store: LibraryStore,
    libraryState: LibraryState,
    currentTrackId: String?,
    theme: MonotoneTheme,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(SearchFilter.SONGS) }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var hasSubmitted by remember { mutableStateOf(false) }
    var suggestJob by remember { mutableStateOf<Job?>(null) }

    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val bgColor = if (libraryState.oledBlackMode) Color.Black else Color(0xFF09090C)

    fun runSearch(target: String = query) {
        val q = target.trim()
        if (q.isEmpty()) return
        query = q
        hasSubmitted = true
        suggestions = emptyList()
        isSearching = true
        focus.clearFocus()
        store.recordSearch(q)
        scope.launch {
            results = YouTubeMusicService.searchTracks(q, filter, libraryState.filterAICovers)
            isSearching = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        Text(
            text = "Search",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 12.dp)
        )

        // Capsule Search Bar (matching SearchView.swift)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.8.dp, if (query.isNotEmpty()) theme.accent.copy(0.55f) else Color.White.copy(0.14f), RoundedCornerShape(999.dp))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = if (query.isNotEmpty()) theme.accent else Color.White.copy(0.55f), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text("Songs, artists, or YouTube link", color = Color.White.copy(0.42f), fontSize = 15.5.sp)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { newVal ->
                        query = newVal
                        hasSubmitted = false
                        suggestJob?.cancel()
                        if (newVal.trim().length >= 2) {
                            suggestJob = scope.launch {
                                delay(220)
                                suggestions = YouTubeMusicService.fetchSuggestions(newVal)
                            }
                        } else {
                            suggestions = emptyList()
                            if (newVal.isEmpty()) results = emptyList()
                        }
                    },
                    textStyle = TextStyle(color = Color.White, fontSize = 15.5.sp),
                    singleLine = true,
                    cursorBrush = SolidColor(theme.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = {
                        query = ""
                        results = emptyList()
                        suggestions = emptyList()
                        hasSubmitted = false
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = Color.White.copy(0.55f), modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Filter Pills (Songs / Top Results)
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SearchFilter.values().forEach { f ->
                val active = filter == f
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) theme.accent else Color.White.copy(alpha = 0.08f))
                        .border(0.7.dp, if (active) Color.Transparent else Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                        .clickable {
                            filter = f
                            if (hasSubmitted && query.isNotBlank()) runSearch()
                        }
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = f.label,
                        color = if (active) Color.Black else Color.White.copy(alpha = 0.78f),
                        fontSize = 13.5.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        when {
            suggestions.isNotEmpty() && !hasSubmitted -> {
                LazyColumn(contentPadding = PaddingValues(bottom = 160.dp)) {
                    items(suggestions) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { runSearch(item) }
                                .padding(horizontal = 18.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(0.45f), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(item, color = Color.White, fontSize = 15.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            isSearching -> {
                Box(modifier = Modifier.fillMaxSize().padding(bottom = 160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = theme.accent, strokeWidth = 2.5.dp)
                }
            }
            results.isNotEmpty() -> {
                LazyColumn(contentPadding = PaddingValues(bottom = 160.dp)) {
                    items(results, key = { it.id }) { track ->
                        TrackRow(
                            track = track,
                            accent = theme.accent,
                            isFavorite = track.id in libraryState.favoriteIds,
                            isDownloaded = track.id in libraryState.downloadedIds,
                            isDownloading = track.id in libraryState.downloadingIds,
                            isCurrent = track.id == currentTrackId,
                            onClick = { onPlayTrack(track, results) },
                            onToggleFavorite = { store.toggleFavorite(track) },
                            onDownload = { store.downloadTrack(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) }
                        )
                    }
                }
            }
            hasSubmitted -> {
                Box(modifier = Modifier.fillMaxSize().padding(bottom = 160.dp), contentAlignment = Alignment.Center) {
                    Text("No songs found for \"$query\"", color = Color.White.copy(0.55f), fontSize = 14.sp)
                }
            }
            libraryState.recentSearches.isNotEmpty() -> {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent Searches", color = Color.White.copy(0.75f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            "Clear",
                            color = theme.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { store.clearRecentSearches() }.padding(6.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(libraryState.recentSearches) { term ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(0.08f))
                                    .clickable { runSearch(term) }
                                    .padding(horizontal = 13.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, tint = Color.White.copy(0.55f), modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(term, color = Color.White, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            else -> {
                Box(modifier = Modifier.fillMaxSize().padding(bottom = 160.dp), contentAlignment = Alignment.Center) {
                    Text("Search millions of ad-free songs in 320 kbps", color = Color.White.copy(0.45f), fontSize = 14.sp)
                }
            }
        }
    }
}
