package com.finalflasher.sonora

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.finalflasher.sonora.model.Track
import com.finalflasher.sonora.ui.components.FloatingLiquidTabBar
import com.finalflasher.sonora.ui.components.SwipeableMiniPlayerBar
import com.finalflasher.sonora.ui.screens.EqualizerModalSheet
import com.finalflasher.sonora.ui.screens.HomeScreen
import com.finalflasher.sonora.ui.screens.LibraryScreen
import com.finalflasher.sonora.ui.screens.NowPlayingSheet
import com.finalflasher.sonora.ui.screens.SearchScreen
import com.finalflasher.sonora.ui.screens.SettingsModalSheet

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        val app = application as SonoraApplication
        setContent {
            SonoraRootApp(app)
        }
    }
}

@Composable
private fun SonoraRootApp(app: SonoraApplication) {
    val libState by app.library.state.collectAsState()
    val playerState by app.player.state.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showEQSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var playlistTargetTrack by remember { mutableStateOf<Track?>(null) }
    var newPlName by remember { mutableStateOf("") }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {}

    LaunchedEffect(Unit) {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.RECORD_AUDIO)
        }
        permLauncher.launch(perms.toTypedArray())
    }

    val bg = if (libState.oledBlackMode) Color.Black else Color(0xFF09090C)
    val theme = playerState.theme

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
    ) {
        // Keep all 3 tabs alive to preserve scroll state (matching ContentView.swift!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            HomeScreen(
                libraryState = libState,
                theme = theme,
                onPlayTrack = { t, q -> app.player.play(t, q) },
                onOpenEQ = { showEQSheet = true },
                onOpenSettings = { showSettingsSheet = true },
                modifier = Modifier
                    .alpha(if (selectedTab == 0) 1f else 0f)
                    .zIndex(if (selectedTab == 0) 1f else 0f)
            )
            LibraryScreen(
                store = app.library,
                libraryState = libState,
                currentTrackId = playerState.currentTrack?.id,
                theme = theme,
                onPlayTrack = { t, q -> app.player.play(t, q) },
                onAddToPlaylist = { playlistTargetTrack = it },
                onOpenSettings = { showSettingsSheet = true },
                modifier = Modifier
                    .alpha(if (selectedTab == 1) 1f else 0f)
                    .zIndex(if (selectedTab == 1) 1f else 0f)
            )
            SearchScreen(
                store = app.library,
                libraryState = libState,
                currentTrackId = playerState.currentTrack?.id,
                theme = theme,
                onPlayTrack = { t, q -> app.player.play(t, q) },
                onAddToPlaylist = { playlistTargetTrack = it },
                modifier = Modifier
                    .alpha(if (selectedTab == 2) 1f else 0f)
                    .zIndex(if (selectedTab == 2) 1f else 0f)
            )
        }

        // Floating Liquid Glass Stack: Swipeable MiniPlayer + 3-Tab Pill Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            playerState.currentTrack?.let { track ->
                val ratio = if (playerState.durationMs > 0) {
                    (playerState.currentPositionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                SwipeableMiniPlayerBar(
                    track = track,
                    isPlaying = playerState.isPlaying,
                    isLoading = playerState.isLoading,
                    progressRatio = ratio,
                    theme = theme,
                    onTap = { showNowPlaying = true },
                    onPlayPause = { app.player.togglePlayPause() },
                    onNext = { app.player.nextTrack() },
                    onPrev = { app.player.previousTrack() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                )
            }

            FloatingLiquidTabBar(
                selectedTab = selectedTab,
                accent = theme.accent,
                secondaryAccent = theme.secondaryAccent,
                onSelect = { selectedTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp)
            )
        }

        // Full-Screen Now Playing Sheet
        AnimatedVisibility(
            visible = showNowPlaying && playerState.currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.zIndex(10f)
        ) {
            NowPlayingSheet(
                state = playerState,
                libraryState = libState,
                store = app.library,
                player = app.player,
                onDismiss = { showNowPlaying = false },
                onOpenEQ = { showEQSheet = true },
                onAddToPlaylist = { playlistTargetTrack = it }
            )
        }
    }

    if (showEQSheet) {
        EqualizerModalSheet(
            libraryState = libState,
            store = app.library,
            player = app.player,
            accent = theme.accent
        ) { showEQSheet = false }
    }

    if (showSettingsSheet) {
        SettingsModalSheet(
            libraryState = libState,
            store = app.library,
            accent = theme.accent
        ) { showSettingsSheet = false }
    }

    playlistTargetTrack?.let { target ->
        AlertDialog(
            onDismissRequest = { playlistTargetTrack = null },
            containerColor = Color(0xFF18181F),
            title = { Text("Add to Playlist", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    libState.playlists.forEach { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    app.library.addTrackToPlaylist(target, pl.id)
                                    playlistTargetTrack = null
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = theme.accent)
                            Spacer(Modifier.width(10.dp))
                            Text(pl.name, color = Color.White, fontSize = 15.sp)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = newPlName,
                        onValueChange = { newPlName = it },
                        placeholder = { Text("New playlist name", color = Color.White.copy(0.45f)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = theme.accent,
                            unfocusedBorderColor = Color.White.copy(0.2f),
                            cursorColor = theme.accent
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newPlName.isNotBlank()) {
                        app.library.createPlaylist(newPlName, target)
                        newPlName = ""
                    }
                    playlistTargetTrack = null
                }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = theme.accent)
                    Spacer(Modifier.width(4.dp))
                    Text("Create & Add", color = theme.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistTargetTrack = null }) {
                    Text("Close", color = Color.White.copy(0.7f))
                }
            }
        )
    }
}
