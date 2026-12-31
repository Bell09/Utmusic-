package com.usic.player.audio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.usic.player.MainActivity
import com.usic.player.R
import com.usic.player.UtmusicApplication
import com.usic.player.model.RepeatMode
import com.usic.player.model.Track

/**
 * Media3 [MediaLibraryService] providing reliable background audio playback,
 * rich MediaStyle notification controls (Prev / Play-Pause / Next / Like / Repeat),
 * lock-screen artwork & seekbar, Bluetooth/headset media commands, and a minimal
 * browsable library (downloads + imported local files) for Android Auto.
 */
class UtmusicPlaybackService : MediaLibraryService() {
    private var mediaSession: MediaLibraryService.MediaLibrarySession? = null
    private var activePlayerListener: Player.Listener? = null
    private var observedPlayer: Player? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.playback_notification_channel_name)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_widget_play)
            }
        setMediaNotificationProvider(notificationProvider)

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
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                    .buildUpon()
                    .add(CMD_TOGGLE_LIKE)
                    .add(CMD_CYCLE_REPEAT)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    ACTION_TOGGLE_LIKE -> {
                        val trackId = engine.currentTrackId()
                            ?: session.player.currentMediaItem?.mediaId
                        if (!trackId.isNullOrBlank()) {
                            engine.onToggleLikeCommand?.invoke(trackId)
                        }
                        refreshCustomLayoutAndNotification(engine)
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    ACTION_CYCLE_REPEAT -> {
                        engine.onCycleRepeatCommand?.invoke()
                        refreshCustomLayoutAndNotification(engine)
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }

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
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs),
                )
            }
        }

        val session = MediaLibraryService.MediaLibrarySession.Builder(this, wrapPlayer(engine, exoPlayer), callback)
            .setSessionActivity(sessionActivity)
            .setCustomLayout(buildCustomLayout(engine))
            .build()
        mediaSession = session
        addSession(session)
        attachPlayerListener(exoPlayer, engine)

        engine.onActivePlayerChanged = { activePlayer ->
            attachPlayerListener(activePlayer, engine)
            mediaSession?.player = wrapPlayer(engine, activePlayer)
            refreshCustomLayoutAndNotification(engine)
        }
        engine.onSessionStateChanged = {
            refreshCustomLayoutAndNotification(engine)
        }
    }

    @OptIn(UnstableApi::class)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val result = super.onStartCommand(intent, flags, startId)
        val engine = (application as? UtmusicApplication)?.audioEngine
        if (engine != null) {
            refreshCustomLayoutAndNotification(engine)
        }
        return result
    }

    private fun attachPlayerListener(player: Player, engine: UsicAudioEngine) {
        activePlayerListener?.let { old -> observedPlayer?.removeListener(old) }
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                refreshCustomLayoutAndNotification(engine)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                refreshCustomLayoutAndNotification(engine)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                refreshCustomLayoutAndNotification(engine)
            }
        }
        player.addListener(listener)
        observedPlayer = player
        activePlayerListener = listener
    }

    @OptIn(UnstableApi::class)
    private fun refreshCustomLayoutAndNotification(engine: UsicAudioEngine) {
        val session = mediaSession ?: return
        session.setCustomLayout(buildCustomLayout(engine))
        val shouldForeground = session.player.isPlaying ||
            session.player.playWhenReady ||
            session.player.currentMediaItem != null
        runCatching {
            onUpdateNotification(session, shouldForeground)
        }
    }

    private fun buildCustomLayout(engine: UsicAudioEngine): ImmutableList<CommandButton> {
        val trackId = engine.currentTrackId() ?: mediaSession?.player?.currentMediaItem?.mediaId
        val liked = !trackId.isNullOrBlank() && (engine.isTrackLiked?.invoke(trackId) == true)
        val repeatMode = engine.getRepeatMode?.invoke() ?: RepeatMode.OFF

        val likeButton = CommandButton.Builder()
            .setDisplayName(if (liked) "Unlike" else "Like")
            .setIconResId(if (liked) R.drawable.ic_notif_heart_filled else R.drawable.ic_notif_heart_outline)
            .setSessionCommand(CMD_TOGGLE_LIKE)
            .build()

        val repeatIcon = if (repeatMode == RepeatMode.ONE) {
            R.drawable.ic_notif_repeat_one
        } else {
            R.drawable.ic_notif_repeat
        }
        val repeatLabel = when (repeatMode) {
            RepeatMode.OFF -> "Repeat off"
            RepeatMode.ALL -> "Repeat all"
            RepeatMode.ONE -> "Repeat one"
        }
        val repeatButton = CommandButton.Builder()
            .setDisplayName(repeatLabel)
            .setIconResId(repeatIcon)
            .setSessionCommand(CMD_CYCLE_REPEAT)
            .build()

        return ImmutableList.of(likeButton, repeatButton)
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.playback_notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Active audio playback controls"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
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
        activePlayerListener?.let { old -> observedPlayer?.removeListener(old) }
        activePlayerListener = null
        observedPlayer = null
        (application as? UtmusicApplication)?.audioEngine?.apply {
            onActivePlayerChanged = null
            onSessionStateChanged = null
        }
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    private companion object {
        const val LIBRARY_ROOT_ID = "utmusic_root"
        const val CHANNEL_ID = "utmusic_playback_channel"
        const val ACTION_TOGGLE_LIKE = "com.usic.player.action.TOGGLE_LIKE"
        const val ACTION_CYCLE_REPEAT = "com.usic.player.action.CYCLE_REPEAT"
        val CMD_TOGGLE_LIKE = SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY)
        val CMD_CYCLE_REPEAT = SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY)
    }
}
