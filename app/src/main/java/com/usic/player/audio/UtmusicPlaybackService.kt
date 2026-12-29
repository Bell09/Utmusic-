package com.usic.player.audio

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.usic.player.MainActivity
import com.usic.player.UtmusicApplication
import com.usic.player.model.Track

/**
 * Media3 [MediaLibraryService] providing reliable background audio playback,
 * lock-screen/notification controls, Bluetooth/headset media commands, and a
 * minimal browsable library (downloads + imported local files) for Android Auto.
 *
 * Remote YouTube Music streams are intentionally not exposed to Auto because
 * they require the in-app stream-resolution pipeline; downloaded and local
 * files play directly through the shared engine.
 */
class UtmusicPlaybackService : MediaLibraryService() {
    private var mediaSession: MediaLibraryService.MediaLibrarySession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val app = application as UtmusicApplication
        val engine = app.audioEngine
        val exoPlayer = engine.getOrCreatePlayer()
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val callback = object : MediaLibraryService.MediaLibrarySession.Callback {
            override fun onGetLibraryRoot(
                session: MediaLibraryService.MediaLibrarySession,
                controller: MediaSession.ControllerInfo,
                params: MediaLibraryService.LibraryParams?,
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val root = MediaItem.Builder()
                    .setMediaId(LIBRARY_ROOT_ID)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle("Utmusic")
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .build(),
                    )
                    .build()
                return Futures.immediateFuture(LibraryResult.ofItem(root, params))
            }

            override fun onGetChildren(
                session: MediaLibraryService.MediaLibrarySession,
                controller: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: MediaLibraryService.LibraryParams?,
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                if (parentId != LIBRARY_ROOT_ID) {
                    return Futures.immediateFuture(LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE))
                }
                val items = browsableMediaItems()
                val fromIndex = (page * pageSize).coerceIn(0, items.size)
                val toIndex = if (pageSize > 0) (fromIndex + pageSize).coerceAtMost(items.size) else items.size
                val pageItems = if (pageSize > 0) items.subList(fromIndex, toIndex) else items
                return Futures.immediateFuture(LibraryResult.ofItemList(pageItems, params))
            }

            override fun onGetItem(
                session: MediaLibraryService.MediaLibrarySession,
                controller: MediaSession.ControllerInfo,
                itemId: String,
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val match = browsableMediaItems().firstOrNull { it.mediaId == itemId }
                return if (match == null) {
                    Futures.immediateFuture(LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE))
                } else {
                    Futures.immediateFuture(LibraryResult.ofItem(match, null))
                }
            }

            override fun onSetMediaItems(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: List<MediaItem>,
                startIndex: Int,
                startPositionMs: Long,
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                // Items served by this library already carry playable URIs.
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs),
                )
            }
        }

        val session = MediaLibraryService.MediaLibrarySession.Builder(this, wrapPlayer(engine, exoPlayer), callback)
            .setSessionActivity(sessionActivity)
            .build()
        mediaSession = session
        engine.onActivePlayerChanged = { activePlayer ->
            mediaSession?.player = wrapPlayer(engine, activePlayer)
        }
    }

    @OptIn(UnstableApi::class)
    private fun wrapPlayer(engine: UsicAudioEngine, player: Player): ForwardingPlayer {
        return object : ForwardingPlayer(player) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun seekToNext() {
                val cb = engine.onNextCommand
                if (cb != null) cb() else super.seekToNext()
            }

            override fun seekToNextMediaItem() {
                val cb = engine.onNextCommand
                if (cb != null) cb() else super.seekToNextMediaItem()
            }

            override fun seekToPrevious() {
                val cb = engine.onPrevCommand
                if (cb != null) cb() else super.seekToPrevious()
            }

            override fun seekToPreviousMediaItem() {
                val cb = engine.onPrevCommand
                if (cb != null) cb() else super.seekToPreviousMediaItem()
            }
        }
    }

    private fun browsableMediaItems(): List<MediaItem> {
        val app = application as UtmusicApplication
        val items = mutableListOf<MediaItem>()
        app.audioCache.downloadedTracks().forEach { track ->
            val file = app.audioCache.findFile(track.id) ?: return@forEach
            items.add(mediaItemFor(track, Uri.fromFile(file)))
        }
        return items
    }

    private fun mediaItemFor(track: Track, uri: Uri?): MediaItem {
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .apply { track.artworkUrl?.let { setArtworkUri(Uri.parse(it)) } }
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build(),
            )
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibraryService.MediaLibrarySession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        (application as? UtmusicApplication)?.audioEngine?.onActivePlayerChanged = null
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    private companion object {
        const val LIBRARY_ROOT_ID = "utmusic_root"
    }
}
