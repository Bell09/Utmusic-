package com.usic.player

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.usic.player.audio.UsicAudioEngine
import com.usic.player.data.AppHttpClient
import com.usic.player.data.cache.AudioCacheManager
import com.usic.player.data.download.DownloadManager
import com.usic.player.data.lyrics.LyricsRepository
import com.usic.player.data.scrobble.ScrobbleManager
import com.usic.player.data.ytm.YouTubeAuthManager

/**
 * Application-scoped container sharing the HTTP cache, Coil ImageLoader,
 * YouTube Music auth/session manager, ExoPlayer audio engine, lyrics repository,
 * audio cache + download managers, and scrobble manager between the UI
 * ViewModel, [com.usic.player.audio.UtmusicPlaybackService], and
 * [com.usic.player.data.download.AudioDownloadService].
 */
class UtmusicApplication : Application(), ImageLoaderFactory {
    lateinit var ytmAuthManager: YouTubeAuthManager
        private set

    lateinit var audioEngine: UsicAudioEngine
        private set

    lateinit var lyricsRepository: LyricsRepository
        private set

    lateinit var audioCache: AudioCacheManager
        private set

    lateinit var downloadManager: DownloadManager
        private set

    lateinit var scrobbleManager: ScrobbleManager
        private set

    override fun onCreate() {
        super.onCreate()
        AppHttpClient.init(cacheDir)
        ytmAuthManager = YouTubeAuthManager(this)
        audioEngine = UsicAudioEngine(this)
        lyricsRepository = LyricsRepository(this)
        audioCache = AudioCacheManager(this)
        downloadManager = DownloadManager(this, audioCache)
        scrobbleManager = ScrobbleManager(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { AppHttpClient.client }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("utmusic_image_cache"))
                    .maxSizeBytes(80L * 1024L * 1024L) // 80 MB
                    .build()
            }
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .crossfade(180)
            .build()
    }
}
