package com.usic.player.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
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
 * Media3 [MediaLibraryService] providing lightweight background audio playback,
 * MediaStyle notification controls (Prev / Play-Pause / Next / Like / Repeat),
 * lock-screen artwork & seekbar, Bluetooth/headset media commands, and a minimal
 * browsable library (downloads + imported local files) for Android Auto.
 *
 * Notification refreshes are strictly deduplicated and coalesced so Media3's own
 * built-in player listener handles playback transitions with zero main-thread jank.
 */
class UtmusicPlaybackService : MediaLibraryService() {
    private var mediaSession: MediaLibraryService.MediaLibrarySession? = null
    private var activePlayerListener: Player.Listener? = null
    private var observedPlayer: Player? = null
    private var lastLayoutKey: String? = null
    private var lastNotifiedTrackId: String? = null
    private var lastNotifiedPlaying: Boolean = false
    private var lastPostedForeground: Boolean = false
    private var lastForceNotificationRefreshMs: Long = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingForceNotification = false
    private val refreshRunnable = Runnable {
        val force = pendingForceNotification
        pendingForceNotification = false
        applySessionUpdate(forceNotification = force)
    }

    // Pre-built reusable CommandButton instances (zero per-update allocations)
    private val btnLikeOn: CommandButton by lazy {
        CommandButton.Builder()
            .setDisplayName("Unlike")
            .setIconResId(R.drawable.ic_notif_heart_filled)
            .setSessionCommand(CMD_TOGGLE_LIKE)
            .build()
    }
    private val btnLikeOff: CommandButton by lazy {
        CommandButton.Builder()
            .setDisplayName("Like")
            .setIconResId(R.drawable.ic_notif_heart_outline)
            .setSessionCommand(CMD_TOGGLE_LIKE)
            .build()
    }
    private val btnRepeatOff: CommandButton by lazy {
        CommandButton.Builder()
            .setDisplayName("Repeat off")
            .setIconResId(R.drawable.ic_notif_repeat)
            .setSessionCommand(CMD_CYCLE_REPEAT)
            .build()
    }
    private val btnRepeatAll: CommandButton by lazy {
        CommandButton.Builder()
            .setDisplayName("Repeat all")
            .setIconResId(R.drawable.ic_notif_repeat)
            .setSessionCommand(CMD_CYCLE_REPEAT)
            .build()
    }
    private val btnRepeatOne: CommandButton by lazy {
        CommandButton.Builder()
            .setDisplayName("Repeat one")
            .setIconResId(R.drawable.ic_notif_repeat_one)
            .setSessionCommand(CMD_CYCLE_REPEAT)
            .build()
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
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
                        scheduleSessionUpdate(forceNotification = true, delayMs = 40L)
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    ACTION_CYCLE_REPEAT -> {
                        engine.onCycleRepeatCommand?.invoke()
                        scheduleSessionUpdate(forceNotification = true, delayMs = 40L)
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
        attachTrackTransitionListener(exoPlayer)

        engine.onActivePlayerChanged = { activePlayer ->
            attachTrackTransitionListener(activePlayer)
            mediaSession?.player = wrapPlayer(engine, activePlayer)
            scheduleSessionUpdate(forceNotification = false, delayMs = 80L)
        }
        engine.onSessionStateChanged = {
            scheduleSessionUpdate(forceNotification = true, delayMs = 120L)
        }
    }

    @OptIn(UnstableApi::class)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val result = super.onStartCommand(intent, flags, startId)
        val startedAsForeground = intent?.getBooleanExtra(EXTRA_STARTED_AS_FOREGROUND, false) == true
        val session = mediaSession
        if (startedAsForeground) {
            // Immediately satisfy Android's 5-second startForegroundService() contract synchronously
            // so RemoteServiceException / ForegroundServiceDidNotStartInTimeException cannot occur.
            var promoted = false
            if (session != null && session.player.currentMediaItem != null &&
                (session.player.isPlaying || session.player.playWhenReady)
            ) {
                promoted = runCatching {
                    onUpdateNotification(session, true)
                    true
                }.getOrDefault(false)
            }
            if (!promoted) {
                runCatching {
                    val notification = buildPlaceholderNotification()
                    val notifId = DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                    } else {
                        startForeground(notifId, notification)
                    }
                }
            }
        } else if (session != null && (session.player.isPlaying || session.player.playWhenReady)) {
            scheduleSessionUpdate(forceNotification = true, delayMs = 0L)
        }
        return result
    }

    private fun buildPlaceholderNotification(): Notification {
        val title = mediaSession?.player?.currentMediaItem?.mediaMetadata?.title?.toString()
            ?.takeIf { it.isNotBlank() } ?: "Utmusic"
        val artist = mediaSession?.player?.currentMediaItem?.mediaMetadata?.artist?.toString()
            ?.takeIf { it.isNotBlank() } ?: "Preparing playback…"
        val launchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_play)
            .setContentTitle(title)
            .setContentText(artist)
            .setContentIntent(launchIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .build()
    }

    // Sync notification when playback state, track, or custom action icons change.
    // State-change deduplication prevents redundant SystemUI Binder IPC bursts.
    private fun attachTrackTransitionListener(player: Player) {
        activePlayerListener?.let { old -> observedPlayer?.removeListener(old) }
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val active = player.isPlaying || player.playWhenReady
                scheduleSessionUpdate(forceNotification = active, delayMs = 80L)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                scheduleSessionUpdate(forceNotification = isPlaying || lastPostedForeground, delayMs = 60L)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady && player.currentMediaItem != null) {
                    scheduleSessionUpdate(forceNotification = true, delayMs = 80L)
                } else if (!playWhenReady && lastPostedForeground) {
                    scheduleSessionUpdate(forceNotification = true, delayMs = 100L)
                }
            }
        }
        player.addListener(listener)
        observedPlayer = player
        activePlayerListener = listener
    }

    private fun scheduleSessionUpdate(forceNotification: Boolean, delayMs: Long) {
        if (forceNotification) pendingForceNotification = true
        mainHandler.removeCallbacks(refreshRunnable)
        if (delayMs <= 0L) {
            mainHandler.post(refreshRunnable)
        } else {
            mainHandler.postDelayed(refreshRunnable, delayMs)
        }
    }

    @OptIn(UnstableApi::class)
    private fun applySessionUpdate(forceNotification: Boolean) {
        val session = mediaSession ?: return
        val engine = (application as? UtmusicApplication)?.audioEngine ?: return

        val trackId = engine.currentTrackId() ?: session.player.currentMediaItem?.mediaId
        val liked = !trackId.isNullOrBlank() && (engine.isTrackLiked?.invoke(trackId) == true)
        val repeatMode = engine.getRepeatMode?.invoke() ?: RepeatMode.OFF
        val layoutKey = "${trackId.orEmpty()}|$liked|${repeatMode.ordinal}"

        val layoutChanged = layoutKey != lastLayoutKey
        if (layoutChanged) {
            lastLayoutKey = layoutKey
            session.setCustomLayout(buildCustomLayoutForState(liked, repeatMode))
        }

        val hasMedia = session.player.currentMediaItem != null
        val isNowPlaying = session.player.isPlaying
        val shouldForeground = isNowPlaying || session.player.playWhenReady
        val stateChanged = (shouldForeground != lastPostedForeground) ||
            (trackId != lastNotifiedTrackId) ||
            (isNowPlaying != lastNotifiedPlaying)

        if (hasMedia && (stateChanged || forceNotification)) {
            val now = System.currentTimeMillis()
            if (stateChanged || layoutChanged || now - lastForceNotificationRefreshMs >= 350L) {
                lastForceNotificationRefreshMs = now
                lastPostedForeground = shouldForeground
                lastNotifiedTrackId = trackId
                lastNotifiedPlaying = isNowPlaying
                runCatching {
                    onUpdateNotification(session, shouldForeground)
                }
            }
        }
    }

    private fun buildCustomLayout(engine: UsicAudioEngine): ImmutableList<CommandButton> {
        val trackId = engine.currentTrackId() ?: mediaSession?.player?.currentMediaItem?.mediaId
        val liked = !trackId.isNullOrBlank() && (engine.isTrackLiked?.invoke(trackId) == true)
        val repeatMode = engine.getRepeatMode?.invoke() ?: RepeatMode.OFF
        lastLayoutKey = "${trackId.orEmpty()}|$liked|${repeatMode.ordinal}"
        return buildCustomLayoutForState(liked, repeatMode)
    }

    private fun buildCustomLayoutForState(liked: Boolean, repeatMode: RepeatMode): ImmutableList<CommandButton> {
        val likeBtn = if (liked) btnLikeOn else btnLikeOff
        val repeatBtn = when (repeatMode) {
            RepeatMode.OFF -> btnRepeatOff
            RepeatMode.ALL -> btnRepeatAll
            RepeatMode.ONE -> btnRepeatOne
        }
        return ImmutableList.of(likeBtn, repeatBtn)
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

    @OptIn(UnstableApi::class)
    override fun onDestroy() {
        isServiceRunning = false
        lastPostedForeground = false
        lastNotifiedTrackId = null
        lastNotifiedPlaying = false
        mainHandler.removeCallbacksAndMessages(null)
        activePlayerListener?.let { old -> observedPlayer?.removeListener(old) }
        activePlayerListener = null
        observedPlayer = null
        (application as? UtmusicApplication)?.audioEngine?.apply {
            onActivePlayerChanged = null
            onSessionStateChanged = null
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        runCatching {
            (getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
                ?.cancel(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID)
        }
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isServiceRunning: Boolean = false
            private set

        const val EXTRA_STARTED_AS_FOREGROUND = "extra_started_as_foreground"
        private const val LIBRARY_ROOT_ID = "utmusic_root"
        private const val CHANNEL_ID = "utmusic_playback_channel"
        private const val ACTION_TOGGLE_LIKE = "com.usic.player.action.TOGGLE_LIKE"
        private const val ACTION_CYCLE_REPEAT = "com.usic.player.action.CYCLE_REPEAT"
        private val CMD_TOGGLE_LIKE = SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY)
        private val CMD_CYCLE_REPEAT = SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY)
    }
}
