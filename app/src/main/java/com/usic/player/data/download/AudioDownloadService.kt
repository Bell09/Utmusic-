package com.usic.player.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.usic.player.MainActivity
import com.usic.player.R
import com.usic.player.UtmusicApplication
import com.usic.player.data.OfflineMode
import com.usic.player.data.ytm.StreamResolutionResult
import com.usic.player.data.ytm.YtmSearchFilter
import com.usic.player.model.Track
import com.usic.player.model.TrackSource
import com.usic.player.audio.UtmusicPlaybackService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * Foreground service that drains [DownloadManager]'s persistent queue, resolving tracks
 * through the same YouTube Music/InnerTubeX/auth stack used for streaming and storing
 * completed files in [com.usic.player.data.cache.AudioCacheManager].
 */
class AudioDownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var worker: Job? = null
    private val lastNotifyAt = AtomicLong(0L)

    private val app: UtmusicApplication get() = application as UtmusicApplication
    private val manager: DownloadManager get() = app.downloadManager
    private val cache get() = app.audioCache

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            worker?.cancel()
            manager.clearQueue()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val initial = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Utmusic downloads")
            .setContentText("Preparing queue…")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(0, 0, true)
            .addAction(0, "Cancel", cancelPendingIntent())
            .setContentIntent(contentPendingIntent())
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, initial)
        }
        if (worker?.isActive != true) {
            worker = scope.launch { processQueue() }
        }
        return START_STICKY
    }

    private suspend fun processQueue() {
        try {
            while (true) {
                val track = manager.nextPending() ?: break
                manager.setActive(track)
                updateNotification(track, 0f, "Starting…")
                if (cache.findEntry(track.id)?.downloaded == true) {
                    manager.complete(track)
                    continue
                }
                try {
                    if (OfflineMode.enabled) {
                        manager.fail(track, "Offline mode is on")
                        continue
                    }
                    val result = downloadTrack(track)
                    result.fold(
                        onSuccess = { manager.complete(track) },
                        onFailure = { err -> manager.fail(track, err.message ?: "Download failed") },
                    )
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    manager.fail(track, e.message ?: "Download failed")
                }
            }
        } finally {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun downloadTrack(track: Track): Result<Unit> {
        val ytm = app.ytmAuthManager.client
        val streamResult: StreamResolutionResult = when {
            track.source == TrackSource.YOUTUBE && !track.youtubeVideoId.isNullOrBlank() ->
                ytm.resolveAudioStream(track.youtubeVideoId!!, forceRefresh = true)

            track.source == TrackSource.ITUNES -> {
                val found = ytm.search("${track.title} ${track.artist}", YtmSearchFilter.SONGS).songs
                    .firstOrNull { !it.youtubeVideoId.isNullOrBlank() }
                val videoId = found?.youtubeVideoId
                if (videoId.isNullOrBlank()) {
                    StreamResolutionResult.Error(
                        reason = "NO_MATCH",
                        userMessage = "Couldn't find a full YouTube Music match for this preview.",
                    )
                } else {
                    ytm.resolveAudioStream(videoId, forceRefresh = true)
                }
            }

            !track.audioUrl.isNullOrBlank() && track.audioUrl.startsWith("http") -> {
                val fileResult = cache.downloadFromUrl(
                    track = track,
                    url = track.audioUrl,
                    mimeType = "audio/mpeg",
                    downloaded = true,
                    provider = track.source.name,
                    onProgress = { p ->
                        manager.setProgress(p)
                        notifyProgressThrottled(track, p)
                    },
                )
                return fileResult.map { Unit }
            }

            else -> StreamResolutionResult.Error(
                reason = "UNSUPPORTED",
                userMessage = "This track can't be downloaded.",
            )
        }

        return when (streamResult) {
            is StreamResolutionResult.Success -> {
                val stream = streamResult.stream
                cache.downloadStream(
                    track = track,
                    stream = stream,
                    downloaded = true,
                    provider = stream.clientUsed.ifBlank { "YouTube Music" },
                    onProgress = { p ->
                        manager.setProgress(p)
                        notifyProgressThrottled(track, p)
                    },
                ).map { Unit }
            }
            is StreamResolutionResult.Error -> Result.failure(IllegalStateException(streamResult.userMessage))
        }
    }

    private fun notifyProgressThrottled(track: Track, progress: Float) {
        val now = System.currentTimeMillis()
        val last = lastNotifyAt.get()
        if (progress >= 1f || now - last >= 500L) {
            if (lastNotifyAt.compareAndSet(last, now) || progress >= 1f) {
                updateNotification(track, progress, "${(progress * 100).toInt()}%")
            }
        }
    }

    private fun updateNotification(track: Track, progress: Float, text: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading ${track.title}")
            .setContentText("${track.artist} · $text")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, (progress.coerceIn(0f, 1f) * 100f).toInt(), false)
            .addAction(0, "Cancel", cancelPendingIntent())
            .setContentIntent(contentPendingIntent())
            .build()
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Downloads",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { description = "Offline music downloads" }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun contentPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            100,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun cancelPendingIntent(): PendingIntent {
        val intent = Intent(this, AudioDownloadService::class.java).apply { action = ACTION_CANCEL }
        return PendingIntent.getService(
            this,
            101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    override fun onDestroy() {
        worker?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_CANCEL = "com.usic.player.action.CANCEL_DOWNLOADS"
        private const val CHANNEL_ID = "utmusic_downloads"
        private const val NOTIFICATION_ID = 4102

        fun start(context: Context) {
            runCatching {
                androidx.core.content.ContextCompat.startForegroundService(
                    context,
                    Intent(context, AudioDownloadService::class.java),
                )
            }
        }
    }
}
