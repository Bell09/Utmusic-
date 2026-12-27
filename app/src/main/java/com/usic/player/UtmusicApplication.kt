package com.usic.player

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.usic.player.audio.UsicAudioEngine
import com.usic.player.data.AppHttpClient
import com.usic.player.data.ytm.YouTubeAuthManager

/**
 * Application-scoped container sharing the HTTP cache, Coil ImageLoader,
 * YouTube Music auth/session manager, and ExoPlayer audio engine between
 * the UI ViewModel and [com.usic.player.audio.UtmusicPlaybackService].
 */
class UtmusicApplication : Application(), ImageLoaderFactory {
    lateinit var ytmAuthManager: YouTubeAuthManager
        private set

    lateinit var audioEngine: UsicAudioEngine
        private set

    override fun onCreate() {
        super.onCreate()
        AppHttpClient.init(cacheDir)
        ytmAuthManager = YouTubeAuthManager(this)
        audioEngine = UsicAudioEngine(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { AppHttpClient.client }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("utmusic_image_cache"))
                    .maxSizeBytes(60L * 1024L * 1024L) // 60 MB
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
