package com.finalflasher.sonora

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.finalflasher.sonora.data.LibraryStore
import com.finalflasher.sonora.player.SonoraPlayerController

class SonoraApplication : Application(), ImageLoaderFactory {
    lateinit var library: LibraryStore
        private set
    lateinit var player: SonoraPlayerController
        private set

    override fun onCreate() {
        super.onCreate()
        library = LibraryStore(this)
        player = SonoraPlayerController(this, library)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.22)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("coil_artwork_cache"))
                .maxSizeBytes(150L * 1024 * 1024)
                .build()
        }
        .crossfade(true)
        .build()
}
