package com.usic.player.audio

import android.content.Context
import android.media.AudioAttributes as SystemAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.hls.DefaultHlsDataSourceFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import com.usic.player.data.ytm.PlaybackFailureCategory
import com.usic.player.data.ytm.PlaybackFailureClassifier
import com.usic.player.data.ytm.SabrStreamHandle
import com.usic.player.data.ytm.StreamTransport
import com.usic.player.data.ytm.WebPoTokenHealth
import com.usic.player.model.AudioFx
import com.usic.player.nativebridge.DspParamsNative
import com.usic.player.nativebridge.RustCoreBridge
import com.usic.player.model.CrossfadeCurve
import com.usic.player.model.EQ_FREQUENCIES
import com.usic.player.model.EqSettings
import com.usic.player.model.EqualizerMode
import com.usic.player.model.RepeatMode
import com.usic.player.model.Track
import com.usic.player.model.TrackSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/**
 * Shared dual-deck ExoPlayer + DSP audio engine backing both in-app playback and
 * [UtmusicPlaybackService] background MediaSessionService controls.
 *
 * Uses a single lazily-created second deck during overlapping crossfades so both
 * tracks decode simultaneously through isolated audio processor pipelines with
 * unified audio-focus management.
 */
data class StreamFailureContext(
    val profileId: String? = null,
    val clientUsed: String? = null,
    val transport: StreamTransport? = null,
    val httpStatusCode: Int? = null,
    val refreshAttempt: Int = 0,
    val category: PlaybackFailureCategory = PlaybackFailureCategory.UNKNOWN,
)

class UsicAudioEngine(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    @OptIn(UnstableApi::class)
    private class PlayerDeck(
        val spectrumProcessor: SpectrumAudioProcessor,
        val normalizationProcessor: NormalizationAudioProcessor,
        val silenceSkippingProcessor: SilenceSkippingAudioProcessor,
    ) {
        lateinit var exo: ExoPlayer
        var equalizer: Equalizer? = null
        var reverb: PresetReverb? = null
        var virtualizer: Virtualizer? = null
        var attachedSessionId: Int = C.AUDIO_SESSION_ID_UNSET
        var sabrInput: SabrInputStream? = null
        var track: Track? = null
        var streamProfileId: String? = null
        var streamClientUsed: String? = null
        var streamTransport: StreamTransport? = null
        var streamSuccessReported: Boolean = false

        fun stopSabr() {
            val input = sabrInput
            sabrInput = null
            if (input != null) runCatching { input.close() }
        }

        fun releaseEffects() {
            runCatching { equalizer?.release() }
            runCatching { reverb?.release() }
            runCatching { virtualizer?.release() }
            equalizer = null
            reverb = null
            virtualizer = null
            attachedSessionId = C.AUDIO_SESSION_ID_UNSET
        }

        fun release() {
            stopSabr()
            spectrumProcessor.clearSpectrum()
            releaseEffects()
            runCatching {
                exo.stop()
                exo.clearMediaItems()
                exo.release()
            }
        }
    }

    private var activeDeck: PlayerDeck? = null
    private var outgoingDeck: PlayerDeck? = null
    private val recoveryBudget = PlaybackRecoveryBudget()
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var volumeFadeJob: Job? = null
    private var crossfadeJob: Job? = null
    @Volatile
    private var crossfadePaused = false
    @Volatile
    private var isCrossfading = false
    private var currentCrossfadeOutGain = 0f
    private var currentCrossfadeInGain = 1f

    private var currentFx = AudioFx()
    private var currentEq = EqSettings()
    private var normalizationEnabled = false
    private var skipSilenceEnabled = false
    @Volatile
    private var gaplessPlaybackEnabled = true
    private var masterVolume = 0.85f
    private var duckFactor = 1f
    private var hasAudioFocus = false
    private var resumeOnFocusGain = false
    private var focusRequest: AudioFocusRequest? = null

    private var refreshAttempts = 0
    private var attestationRefreshAttempted = false
    @Volatile
    private var lastPlaybackPositionMs = 0L

    var onEnded: (() -> Unit)? = null
    var onPlayStateChange: ((Boolean) -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    var onBufferingChange: ((Boolean) -> Unit)? = null
    var onStreamPlaybackStarted: ((profileId: String?, clientUsed: String?) -> Unit)? = null
    var onStreamRefreshNeeded: ((track: Track, resumePositionMs: Long, failure: StreamFailureContext) -> Unit)? = null
    var onAttestationRefreshNeeded: ((track: Track, resumePositionMs: Long, failure: StreamFailureContext) -> Unit)? = null
    var onNextCommand: (() -> Unit)? = null
    var onPrevCommand: (() -> Unit)? = null
    var onToggleLikeCommand: ((String) -> Unit)? = null
    var onCycleRepeatCommand: (() -> Unit)? = null
    var isTrackLiked: ((String) -> Boolean)? = null
    var getRepeatMode: (() -> RepeatMode)? = null
    var onSessionStateChanged: (() -> Unit)? = null
    var onActivePlayerChanged: ((ExoPlayer) -> Unit)? = null
    var onCrossfadeStateChange: ((Boolean) -> Unit)? = null

    fun currentTrackId(): String? = activeDeck?.track?.id

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                duckFactor = 1f
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false
                    activeDeck?.exo?.play()
                    if (isCrossfading) {
                        crossfadePaused = false
                        outgoingDeck?.exo?.play()
                    }
                    onPlayStateChange?.invoke(true)
                }
                applyEffectiveVolumes()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                duckFactor = 0.25f
                applyEffectiveVolumes()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasAudioFocus = false
                val wasPlaying = activeDeck?.exo?.isPlaying == true || isCrossfading
                resumeOnFocusGain = wasPlaying
                activeDeck?.exo?.pause()
                outgoingDeck?.exo?.pause()
                crossfadePaused = true
                if (wasPlaying) onPlayStateChange?.invoke(false)
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                resumeOnFocusGain = false
                cancelCrossfadeAndRestore()
                activeDeck?.exo?.pause()
                onPlayStateChange?.invoke(false)
            }
        }
    }

    private fun effectiveMasterVolume(): Float = (masterVolume * duckFactor).coerceIn(0f, 1f)

    private fun applyEffectiveVolumes() {
        val effective = effectiveMasterVolume()
        if (isCrossfading) {
            outgoingDeck?.exo?.volume = (effective * currentCrossfadeOutGain).coerceIn(0f, 1f)
            activeDeck?.exo?.volume = (effective * currentCrossfadeInGain).coerceIn(0f, 1f)
        } else {
            activeDeck?.exo?.volume = effective
        }
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        if (hasAudioFocus) return true
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    SystemAudioAttributes.Builder()
                        .setUsage(SystemAudioAttributes.USAGE_MEDIA)
                        .setContentType(SystemAudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
                .also { focusRequest = it }
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN,
            )
        }
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        hasAudioFocus = false
        resumeOnFocusGain = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(focusChangeListener)
        }
    }

    fun getSpectrumLevels(): FloatArray = activeDeck?.spectrumProcessor?.getSpectrumSnapshot() ?: FloatArray(0)

    @OptIn(UnstableApi::class)
    fun setNormalizationEnabled(enabled: Boolean) {
        normalizationEnabled = enabled
        activeDeck?.normalizationProcessor?.setEnabled(enabled)
        outgoingDeck?.normalizationProcessor?.setEnabled(enabled)
    }

    @OptIn(UnstableApi::class)
    fun setSkipSilenceEnabled(enabled: Boolean) {
        skipSilenceEnabled = enabled
        activeDeck?.silenceSkippingProcessor?.setEnabled(enabled)
        outgoingDeck?.silenceSkippingProcessor?.setEnabled(enabled)
    }

    fun setGaplessPlaybackEnabled(enabled: Boolean) {
        gaplessPlaybackEnabled = enabled
        activeDeck?.exo?.let(::applyGaplessConfig)
        outgoingDeck?.exo?.let(::applyGaplessConfig)
    }

    private fun applyGaplessConfig(exo: ExoPlayer) {
        exo.pauseAtEndOfMediaItems = false
    }

    fun resetRecoveryBudget() {
        recoveryBudget.reset()
    }

    fun recoveryAttemptsRemaining(): Int = recoveryBudget.remaining()

    fun isCrossfadingNow(): Boolean = isCrossfading

    /** Smoothly ramps active ExoPlayer gain to [targetFraction] of the user volume. */
    fun fadeVolumeTo(targetFraction: Float, durationMs: Long, onComplete: (() -> Unit)? = null) {
        val exo = activeDeck?.exo
        if (exo == null) {
            onComplete?.invoke()
            return
        }
        volumeFadeJob?.cancel()
        val target = (effectiveMasterVolume() * targetFraction.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        if (durationMs <= 0L) {
            exo.volume = target
            onComplete?.invoke()
            return
        }
        volumeFadeJob = engineScope.launch {
            val start = exo.volume
            val steps = maxOf(1, (durationMs / 32L).toInt())
            for (i in 1..steps) {
                if (!isActive) return@launch
                exo.volume = start + (target - start) * (i.toFloat() / steps)
                delay(32L)
            }
            onComplete?.invoke()
        }
    }

    fun fadeInCurrent(durationMs: Long = 700L) {
        val exo = activeDeck?.exo ?: return
        volumeFadeJob?.cancel()
        exo.volume = 0f
        fadeVolumeTo(1f, durationMs)
    }

    fun cancelVolumeFadeAndRestore() {
        volumeFadeJob?.cancel()
        cancelCrossfadeAndRestore()
    }

    private fun cancelCrossfadeAndRestore() {
        crossfadeJob?.cancel()
        crossfadeJob = null
        crossfadePaused = false
        val wasCrossfading = isCrossfading
        isCrossfading = false
        currentCrossfadeOutGain = 0f
        currentCrossfadeInGain = 1f
        releaseOutgoingDeck()
        activeDeck?.exo?.volume = effectiveMasterVolume()
        if (wasCrossfading) {
            onCrossfadeStateChange?.invoke(false)
        }
    }

    private fun releaseOutgoingDeck() {
        val out = outgoingDeck
        outgoingDeck = null
        out?.release()
    }

    fun getOrCreatePlayer(): ExoPlayer {
        activeDeck?.let { return it.exo }
        val deck = createDeck(initialVolume = effectiveMasterVolume())
        activeDeck = deck
        return deck.exo
    }

    @OptIn(UnstableApi::class)
    private fun createDeck(initialVolume: Float): PlayerDeck {
        val spectrum = SpectrumAudioProcessor()
        val normalizer = NormalizationAudioProcessor().apply { setEnabled(normalizationEnabled) }
        val silenceSkipper = SilenceSkippingAudioProcessor().apply { setEnabled(skipSilenceEnabled) }
        val deck = PlayerDeck(spectrum, normalizer, silenceSkipper)

        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 45_000,
                /* bufferForPlaybackMs = */ 1_500,
                /* bufferForPlaybackAfterRebufferMs = */ 3_500,
            )
            .setBackBuffer(/* backBufferDurationMs = */ 10_000, /* retainBackBufferFromKeyframe = */ false)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(spectrum, normalizer, silenceSkipper))
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }

        val defaultHttpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("UtmusicAndroid/1.0")
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(18_000)
            .setAllowCrossProtocolRedirects(true)

        val defaultDataSourceFactory = DefaultDataSource.Factory(appContext, defaultHttpFactory)
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)

        val exo = ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(defaultDataSourceFactory, extractorsFactory))
            .setLoadControl(loadControl)
            // Single shared AudioFocus controller avoids Track B stealing focus from Track A during crossfade.
            .setAudioAttributes(attrs, false)
            .setPauseAtEndOfMediaItems(false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        deck.exo = exo
        applyGaplessConfig(exo)
        exo.volume = initialVolume.coerceIn(0f, 1f)
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (deck !== activeDeck) return
                if (isPlaying) {
                    refreshAttempts = 0
                    attestationRefreshAttempted = false
                    if (!deck.streamSuccessReported) {
                        deck.streamSuccessReported = true
                        onStreamPlaybackStarted?.invoke(deck.streamProfileId, deck.streamClientUsed)
                    }
                }
                onPlayStateChange?.invoke(isPlaying)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (deck !== activeDeck) {
                    if (deck === outgoingDeck && playbackState == Player.STATE_ENDED) {
                        // Outgoing track finished naturally while incoming track continues fading in.
                        deck.stopSabr()
                    }
                    return
                }
                onBufferingChange?.invoke(playbackState == Player.STATE_BUFFERING)
                if (playbackState == Player.STATE_ENDED) {
                    onPlayStateChange?.invoke(false)
                    onEnded?.invoke()
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (deck !== activeDeck) return
                val pos = newPosition.positionMs.coerceAtLeast(0L)
                lastPlaybackPositionMs = pos
                deck.sabrInput?.updatePlaybackPosition(pos)
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != deck.attachedSessionId) {
                    attachAudioEffects(deck, audioSessionId)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (deck !== activeDeck) {
                    if (deck === outgoingDeck) {
                        releaseOutgoingDeck()
                    }
                    return
                }
                val track = deck.track
                val kind =
                    when (error.errorCode) {
                        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> PlaybackFailureKind.BAD_HTTP_STATUS
                        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> PlaybackFailureKind.FILE_NOT_FOUND
                        PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> PlaybackFailureKind.IO_UNSPECIFIED
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ->
                            PlaybackFailureKind.NETWORK_CONNECTION
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                            PlaybackFailureKind.NETWORK_TIMEOUT
                        PlaybackException.ERROR_CODE_DECODING_FAILED -> PlaybackFailureKind.DECODING
                        else -> PlaybackFailureKind.OTHER
                    }
                val httpStatus = findHttpStatusCode(error)
                val failureCategory = PlaybackFailureClassifier.fromHttpStatusAndError(error, httpStatus)
                if (failureCategory == PlaybackFailureCategory.SABR_ATTESTATION ||
                    (
                        failureCategory in setOf(
                            PlaybackFailureCategory.CDN_FORBIDDEN,
                            PlaybackFailureCategory.TOKEN,
                        ) && deck.streamProfileId?.endsWith("__po") == true
                    )
                ) {
                    WebPoTokenHealth.recordRejection()
                }
                Log.w(
                    TAG,
                    "Playback error code=${error.errorCode} http=$httpStatus kind=$kind category=$failureCategory " +
                        "client=${deck.streamClientUsed} profile=${deck.streamProfileId} " +
                        "transport=${deck.streamTransport} attempt=$refreshAttempts",
                )
                val decision =
                    PlaybackFailurePolicy.decide(
                        kind = kind,
                        isYouTubeTrack = track?.source == TrackSource.YOUTUBE,
                        hasVideoId = !track?.youtubeVideoId.isNullOrBlank(),
                        thrown = error,
                        refreshAttempts = refreshAttempts,
                        maxRefreshAttempts = MAX_STREAM_REFRESH_ATTEMPTS,
                        attestationRefreshAttempted = attestationRefreshAttempted,
                    )
                val failureContext = StreamFailureContext(
                    profileId = deck.streamProfileId,
                    clientUsed = deck.streamClientUsed,
                    transport = deck.streamTransport,
                    httpStatusCode = httpStatus,
                    refreshAttempt = refreshAttempts + 1,
                    category = failureCategory,
                )
                if (decision.recovery != PlaybackRecovery.REPORT_ERROR && !recoveryBudget.acquire()) {
                    onPlayStateChange?.invoke(false)
                    deck.stopSabr()
                    onError?.invoke("Playback recovery limit reached. Tap play to try again.")
                    return
                }
                when (decision.recovery) {
                    PlaybackRecovery.REFRESH_ATTESTATION -> {
                        if (track != null) {
                            attestationRefreshAttempted = true
                            refreshAttempts++
                            val pos = exo.currentPosition.coerceAtLeast(0L)
                            deck.stopSabr()
                            val callback = onAttestationRefreshNeeded ?: onStreamRefreshNeeded
                            callback?.invoke(track, pos, failureContext)
                            return
                        }
                    }
                    PlaybackRecovery.REFRESH_STREAM -> {
                        if (track != null) {
                            refreshAttempts++
                            val pos = exo.currentPosition.coerceAtLeast(0L)
                            deck.stopSabr()
                            onStreamRefreshNeeded?.invoke(track, pos, failureContext)
                            return
                        }
                    }
                    PlaybackRecovery.REPORT_ERROR -> Unit
                }
                if (isCrossfading) {
                    cancelCrossfadeAndRestore()
                }
                onPlayStateChange?.invoke(false)
                deck.stopSabr()
                onError?.invoke(decision.message ?: "Unable to stream this track right now.")
            }
        })

        if (exo.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            attachAudioEffects(deck, exo.audioSessionId)
        }
        return deck
    }

    private fun attachAudioEffects(deck: PlayerDeck, sessionId: Int) {
        deck.releaseEffects()
        deck.attachedSessionId = sessionId
        runCatching {
            deck.equalizer = Equalizer(0, sessionId).apply { enabled = currentEq.enabled }
        }
        runCatching {
            deck.reverb = PresetReverb(0, sessionId).apply { enabled = currentFx.reverb > 0 }
        }
        runCatching {
            deck.virtualizer = Virtualizer(0, sessionId).apply { enabled = currentFx.circle > 0 }
        }
        applyEqToDeck(deck, currentEq)
        applyFxToDeck(deck, currentFx)
    }

    @OptIn(UnstableApi::class)
    fun loadTrack(
        track: Track,
        autoPlay: Boolean,
        startMs: Long = 0L,
        overrideUrl: String? = null,
        requestHeaders: Map<String, String> = emptyMap(),
        isRefresh: Boolean = false,
        rangeChunkBytes: Long? = null,
        contentLength: Long? = null,
        transport: StreamTransport =
            if (rangeChunkBytes != null) StreamTransport.BOUNDED_RANGE else StreamTransport.PROGRESSIVE,
        mimeType: String? = null,
        sabr: SabrStreamHandle? = null,
        profileId: String? = null,
        clientUsed: String? = null,
    ): Boolean {
        volumeFadeJob?.cancel()
        cancelCrossfadeAndRestore()
        val deck = activeDeck ?: createDeck(effectiveMasterVolume()).also { activeDeck = it }
        if (autoPlay) requestAudioFocus()
        return loadIntoDeck(
            deck = deck,
            track = track,
            autoPlay = autoPlay,
            startMs = startMs,
            initialVolume = effectiveMasterVolume(),
            overrideUrl = overrideUrl,
            requestHeaders = requestHeaders,
            isRefresh = isRefresh,
            rangeChunkBytes = rangeChunkBytes,
            contentLength = contentLength,
            transport = transport,
            mimeType = mimeType,
            sabr = sabr,
            profileId = profileId,
            clientUsed = clientUsed,
        )
    }

    /**
     * Smoothly overlaps the currently playing track into a new incoming track using two isolated
     * ExoPlayer decks and the configured [CrossfadeCurve]. Keeps the outgoing track playing at full
     * volume until the incoming track starts producing audio (up to 4.5s guard), then crossfades.
     */
    @OptIn(UnstableApi::class)
    fun crossfadeToTrack(
        track: Track,
        crossfadeDurationMs: Long,
        curve: CrossfadeCurve,
        startMs: Long = 0L,
        overrideUrl: String? = null,
        requestHeaders: Map<String, String> = emptyMap(),
        rangeChunkBytes: Long? = null,
        contentLength: Long? = null,
        transport: StreamTransport =
            if (rangeChunkBytes != null) StreamTransport.BOUNDED_RANGE else StreamTransport.PROGRESSIVE,
        mimeType: String? = null,
        sabr: SabrStreamHandle? = null,
        profileId: String? = null,
        clientUsed: String? = null,
    ) {
        val current = activeDeck
        val safeDurationMs = crossfadeDurationMs.coerceIn(500L, 15_000L)
        if (current == null || !current.exo.isPlaying) {
            loadTrack(
                track = track,
                autoPlay = true,
                startMs = startMs,
                overrideUrl = overrideUrl,
                requestHeaders = requestHeaders,
                rangeChunkBytes = rangeChunkBytes,
                contentLength = contentLength,
                transport = transport,
                mimeType = mimeType,
                sabr = sabr,
                profileId = profileId,
                clientUsed = clientUsed,
            )
            return
        }

        volumeFadeJob?.cancel()
        crossfadeJob?.cancel()
        releaseOutgoingDeck()

        // Keep current track playing seamlessly as the outgoing deck.
        outgoingDeck = current
        val incoming = createDeck(initialVolume = 0f)
        activeDeck = incoming
        isCrossfading = true
        crossfadePaused = false
        currentCrossfadeOutGain = 1f
        currentCrossfadeInGain = 0f
        onActivePlayerChanged?.invoke(incoming.exo)
        onCrossfadeStateChange?.invoke(true)

        requestAudioFocus()
        val loaded = loadIntoDeck(
            deck = incoming,
            track = track,
            autoPlay = true,
            startMs = startMs,
            initialVolume = 0f,
            overrideUrl = overrideUrl,
            requestHeaders = requestHeaders,
            isRefresh = false,
            rangeChunkBytes = rangeChunkBytes,
            contentLength = contentLength,
            transport = transport,
            mimeType = mimeType,
            sabr = sabr,
            profileId = profileId,
            clientUsed = clientUsed,
        )
        if (!loaded) {
            cancelCrossfadeAndRestore()
            return
        }

        crossfadeJob = engineScope.launch {
            // Hold outgoing track at full volume until incoming track begins playing (zero dead air).
            val waitStart = SystemClock.elapsedRealtime()
            while (isActive && activeDeck === incoming && !incoming.exo.isPlaying) {
                if (incoming.exo.playbackState == Player.STATE_ENDED ||
                    (incoming.exo.playbackState == Player.STATE_IDLE && !incoming.exo.playWhenReady)
                ) {
                    break
                }
                if (SystemClock.elapsedRealtime() - waitStart >= INCOMING_READY_TIMEOUT_MS) {
                    break
                }
                delay(20L)
            }
            if (!isActive || activeDeck !== incoming) return@launch

            if (!incoming.exo.isPlaying) {
                // Incoming stream timed out or failed before starting; finish cleanly without hanging.
                releaseOutgoingDeck()
                incoming.exo.volume = effectiveMasterVolume()
                isCrossfading = false
                currentCrossfadeOutGain = 0f
                currentCrossfadeInGain = 1f
                onCrossfadeStateChange?.invoke(false)
                return@launch
            }

            var elapsedMs = 0L
            var lastTickMs = SystemClock.elapsedRealtime()
            while (isActive && activeDeck === incoming && elapsedMs < safeDurationMs) {
                val now = SystemClock.elapsedRealtime()
                val delta = (now - lastTickMs).coerceIn(0L, 120L)
                lastTickMs = now
                if (!crossfadePaused) {
                    elapsedMs = (elapsedMs + delta).coerceAtMost(safeDurationMs)
                    val progress = elapsedMs.toFloat() / safeDurationMs.toFloat()
                    val gains = RustCoreBridge.computeCrossfadeGains(progress, curve)
                    val outGain = gains.outgoing
                    val inGain = gains.incoming
                    currentCrossfadeOutGain = outGain
                    currentCrossfadeInGain = inGain
                    val effective = effectiveMasterVolume()
                    outgoingDeck?.exo?.volume = (effective * outGain).coerceIn(0f, 1f)
                    incoming.exo.volume = (effective * inGain).coerceIn(0f, 1f)
                }
                delay(CROSSFADE_STEP_MS)
            }

            if (activeDeck === incoming) {
                currentCrossfadeOutGain = 0f
                currentCrossfadeInGain = 1f
                incoming.exo.volume = effectiveMasterVolume()
                releaseOutgoingDeck()
                isCrossfading = false
                crossfadePaused = false
                onCrossfadeStateChange?.invoke(false)
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun loadIntoDeck(
        deck: PlayerDeck,
        track: Track,
        autoPlay: Boolean,
        startMs: Long,
        initialVolume: Float,
        overrideUrl: String?,
        requestHeaders: Map<String, String>,
        isRefresh: Boolean,
        rangeChunkBytes: Long?,
        contentLength: Long?,
        transport: StreamTransport,
        mimeType: String?,
        sabr: SabrStreamHandle?,
        profileId: String? = null,
        clientUsed: String? = null,
    ): Boolean {
        val safeStartMs = startMs.coerceAtLeast(0L)
        if (!isRefresh) {
            refreshAttempts = 0
            attestationRefreshAttempted = false
        }
        lastPlaybackPositionMs = safeStartMs
        deck.stopSabr()
        deck.streamProfileId = profileId
        deck.streamClientUsed = clientUsed
        deck.streamTransport = transport
        deck.streamSuccessReported = false
        deck.exo.volume = initialVolume.coerceIn(0f, 1f)

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .apply {
                track.artworkUrl
                    ?.takeIf { it.startsWith("http") || it.startsWith("content://") || it.startsWith("file://") }
                    ?.let { setArtworkUri(Uri.parse(it)) }
            }
            .build()

        if (transport == StreamTransport.SABR) {
            val handle = sabr
            if (handle == null) {
                onError?.invoke("No playable SABR stream for this track.")
                return false
            }
            deck.track = track
            val input =
                SabrInputStream(
                    mediaSize = handle.bootstrap.contentLengthBytes ?: contentLength,
                    expectedDurationMs =
                        handle.bootstrap.durationMs.takeIf { it > 0L }
                            ?: track.durationMs.takeIf { it > 0L },
                    streamFactory = { initialPlayerTimeMs, playbackPositionMs ->
                        handle.chunkFlow(initialPlayerTimeMs, playbackPositionMs)
                    },
                    tempDirectory = appContext.cacheDir,
                    initialPlayerTimeMs = safeStartMs,
                )
            deck.sabrInput = input
            val uri: Uri =
                overrideUrl?.takeIf { it.startsWith("sabr://") }?.let(Uri::parse)
                    ?: Uri.parse("sabr://${track.youtubeVideoId ?: track.id}")
            val mediaItem =
                MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(uri)
                    .setMimeType(mimeType?.takeIf { it.isNotBlank() } ?: handle.bootstrap.mimeType)
                    .setMediaMetadata(metadata)
                    .build()
            val source =
                ProgressiveMediaSource.Factory(DataSource.Factory { SabrDataSource(input) })
                    .createMediaSource(mediaItem)
            deck.exo.setMediaSource(source, safeStartMs)
            deck.exo.prepare()
            applyPlaybackParams(deck.exo, currentFx)
            deck.exo.playWhenReady = autoPlay
            if (!autoPlay) deck.exo.pause()
            return true
        }

        val url = overrideUrl ?: track.audioUrl
        if (url.isNullOrBlank()) {
            onError?.invoke("No playable stream URL for this track.")
            return false
        }
        deck.track = track
        val uri = if (url.startsWith("file://") || url.startsWith("content://") || url.startsWith("http")) {
            Uri.parse(url)
        } else {
            Uri.parse("file://$url")
        }
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
            ?: if (transport == StreamTransport.HLS) MimeTypes.APPLICATION_M3U8 else null
        val mediaItem = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri)
            .apply { if (resolvedMime != null) setMimeType(resolvedMime) }
            .setMediaMetadata(metadata)
            .build()

        val isHttp = url.startsWith("http://") || url.startsWith("https://")
        val useFallbackBoundedRange =
            isRefresh &&
                transport == StreamTransport.PROGRESSIVE &&
                rangeChunkBytes == null &&
                url.contains("googlevideo.com", ignoreCase = true)
        val needsCustomDataSource =
            isHttp && (
                requestHeaders.isNotEmpty() ||
                    rangeChunkBytes != null ||
                    useFallbackBoundedRange ||
                    transport == StreamTransport.HLS
                )
        if (needsCustomDataSource) {
            val resolvedUserAgent = requestHeaders.entries
                .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
                ?.value
                ?.takeIf { it.isNotBlank() }
                ?: "UtmusicAndroid/1.0"
            val filteredHeaders = requestHeaders.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(resolvedUserAgent)
                .setDefaultRequestProperties(filteredHeaders)
                .setConnectTimeoutMs(12_000)
                .setReadTimeoutMs(18_000)
                .setAllowCrossProtocolRedirects(true)
            val source: MediaSource =
                when (transport) {
                    StreamTransport.HLS ->
                        HlsMediaSource.Factory(DefaultHlsDataSourceFactory(httpFactory))
                            .setAllowChunklessPreparation(true)
                            .createMediaSource(mediaItem)
                    StreamTransport.BOUNDED_RANGE -> {
                        val chunkSize = rangeChunkBytes
                        if (chunkSize != null) {
                            ProgressiveMediaSource.Factory(
                                DataSource.Factory {
                                    BoundedRangeDataSource(httpFactory.createDataSource(), chunkSize, contentLength)
                                },
                            ).createMediaSource(mediaItem)
                        } else {
                            ProgressiveMediaSource.Factory(httpFactory).createMediaSource(mediaItem)
                        }
                    }
                    StreamTransport.SABR, StreamTransport.PROGRESSIVE -> {
                        if (useFallbackBoundedRange) {
                            ProgressiveMediaSource.Factory(
                                DataSource.Factory {
                                    BoundedRangeDataSource(
                                        httpFactory.createDataSource(),
                                        DEFAULT_FALLBACK_RANGE_CHUNK_BYTES,
                                        contentLength,
                                    )
                                },
                            ).createMediaSource(mediaItem)
                        } else {
                            ProgressiveMediaSource.Factory(httpFactory).createMediaSource(mediaItem)
                        }
                    }
                }
            deck.exo.setMediaSource(source, safeStartMs)
        } else {
            deck.exo.setMediaItem(mediaItem, safeStartMs)
        }

        deck.exo.prepare()
        applyPlaybackParams(deck.exo, currentFx)
        deck.exo.playWhenReady = autoPlay
        if (!autoPlay) {
            deck.exo.pause()
        }
        return true
    }

    fun play() {
        val deck = activeDeck ?: return
        requestAudioFocus()
        deck.exo.playWhenReady = true
        deck.exo.play()
        if (isCrossfading) {
            crossfadePaused = false
            outgoingDeck?.exo?.play()
        }
    }

    fun pause() {
        activeDeck?.exo?.pause()
        if (isCrossfading) {
            crossfadePaused = true
            outgoingDeck?.exo?.pause()
        }
    }

    fun seekTo(ms: Long) {
        val deck = activeDeck ?: return
        if (isCrossfading) {
            cancelCrossfadeAndRestore()
        }
        val dur = deck.exo.duration.takeIf { it > 0 && it != C.TIME_UNSET }
        val clamped = if (dur != null) ms.coerceIn(0L, dur) else ms.coerceAtLeast(0L)
        val sabr = deck.sabrInput
        sabr?.beginPlaybackSeek(clamped)
        lastPlaybackPositionMs = clamped
        deck.exo.seekTo(clamped)
        sabr?.endPlaybackSeek(clamped)
    }

    fun setVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1f)
        applyEffectiveVolumes()
    }

    fun getPositionMs(): Long {
        val deck = activeDeck ?: return 0L
        val pos = deck.exo.currentPosition.coerceAtLeast(0L)
        lastPlaybackPositionMs = pos
        deck.sabrInput?.updatePlaybackPosition(pos)
        return pos
    }

    fun getDurationMs(fallbackMs: Long = 0L): Long {
        val d = activeDeck?.exo?.duration ?: C.TIME_UNSET
        return if (d != C.TIME_UNSET && d > 0L) d else fallbackMs
    }

    fun isPlaying(): Boolean = activeDeck?.exo?.isPlaying == true

    fun isBuffering(): Boolean = activeDeck?.exo?.playbackState == Player.STATE_BUFFERING

    /** Stops previous playback cleanly while a new non-crossfade track stream is being resolved. */
    fun stopForLoading() {
        volumeFadeJob?.cancel()
        cancelCrossfadeAndRestore()
        lastPlaybackPositionMs = 0L
        val deck = activeDeck ?: return
        deck.stopSabr()
        deck.track = null
        deck.streamProfileId = null
        deck.streamClientUsed = null
        deck.streamTransport = null
        deck.streamSuccessReported = false
        deck.spectrumProcessor.clearSpectrum()
        runCatching {
            deck.exo.playWhenReady = false
            deck.exo.pause()
            deck.exo.stop()
            deck.exo.clearMediaItems()
        }
    }

    /** Stops all playback cleanly, abandons audio focus, and clears active media so nothing is playing. */
    fun stopPlayback() {
        volumeFadeJob?.cancel()
        cancelCrossfadeAndRestore()
        lastPlaybackPositionMs = 0L
        resumeOnFocusGain = false
        abandonAudioFocus()
        val deck = activeDeck
        if (deck != null) {
            deck.stopSabr()
            deck.track = null
            deck.streamProfileId = null
            deck.streamClientUsed = null
            deck.streamTransport = null
            deck.streamSuccessReported = false
            deck.spectrumProcessor.clearSpectrum()
            runCatching {
                deck.exo.playWhenReady = false
                deck.exo.pause()
                deck.exo.stop()
                deck.exo.clearMediaItems()
            }
        }
        onBufferingChange?.invoke(false)
        onPlayStateChange?.invoke(false)
        onSessionStateChanged?.invoke()
    }

    fun hasLoadedTrack(): Boolean =
        activeDeck?.track != null && (activeDeck?.exo?.mediaItemCount ?: 0) > 0

    private fun applyPlaybackParams(exo: ExoPlayer, fx: AudioFx) {
        val speed = fx.speed.coerceIn(0.2f, 2.0f)
        val pitch = if (fx.pitchShift) speed else 1.0f
        runCatching {
            exo.playbackParameters = PlaybackParameters(speed, pitch)
        }
    }

    fun applyFx(fx: AudioFx) {
        currentFx = fx
        activeDeck?.let { applyFxToDeck(it, fx) }
    }

    private fun applyFxToDeck(deck: PlayerDeck, fx: AudioFx) {
        applyPlaybackParams(deck.exo, fx)

        deck.reverb?.let { rv ->
            runCatching {
                if (fx.reverb <= 0) {
                    rv.enabled = false
                } else {
                    rv.preset = when {
                        fx.reverb < 30 -> PresetReverb.PRESET_SMALLROOM
                        fx.reverb < 60 -> PresetReverb.PRESET_MEDIUMHALL
                        fx.reverb < 85 -> PresetReverb.PRESET_LARGEHALL
                        else -> PresetReverb.PRESET_PLATE
                    }
                    rv.enabled = true
                }
            }
        }

        deck.virtualizer?.let { vz ->
            runCatching {
                if (fx.circle <= 0) {
                    vz.enabled = false
                } else {
                    if (vz.strengthSupported) {
                        vz.setStrength((fx.circle * 10).coerceIn(0, 1000).toShort())
                    }
                    vz.enabled = true
                }
            }
        }

        applyEqToDeck(deck, currentEq)
    }

    fun applyEq(eq: EqSettings) {
        currentEq = eq
        activeDeck?.let { applyEqToDeck(it, eq) }
        outgoingDeck?.let { applyEqToDeck(it, eq) }
    }

    private fun applyEqToDeck(deck: PlayerDeck, eq: EqSettings) {
        val virtualGainsDb = FloatArray(7) { idx ->
            if (!eq.enabled) {
                0f
            } else if (eq.mode == EqualizerMode.MANUAL) {
                eq.bands.getOrElse(idx) { 0f }
            } else {
                val positions = listOf(-1f, -0.66f, -0.33f, 0f, 0.33f, 0.66f, 1f)
                val p = positions[idx]
                val spread = if (eq.focused) 1.35f else 0.9f
                val tilt = p * eq.toneX * 6.5f
                val midShape = (1f - min(1f, abs(p) * spread)) * eq.toneY * 7.5f - abs(p) * eq.toneY * 2f
                (tilt + midShape).coerceIn(-12f, 12f)
            }
        }
        deck.spectrumProcessor.updateDspParams(
            DspParamsNative(
                eqEnabled = eq.enabled,
                eqBandsDb = virtualGainsDb.toList(),
                reverbMix = (currentFx.reverb / 100f).coerceIn(0f, 1f),
                muffleAmount = (currentFx.muffle / 100f).coerceIn(0f, 1f),
                spatialPanDepth = (currentFx.circle / 100f).coerceIn(0f, 1f),
                balance = eq.balance.coerceIn(-1f, 1f),
            )
        )
        val eqUnit = deck.equalizer ?: return
        runCatching {
            val active = eq.enabled || currentFx.muffle > 0
            eqUnit.enabled = active
            if (!active) return@runCatching

            val numBands = eqUnit.numberOfBands.toInt()
            val range = eqUnit.bandLevelRange
            val minMb = range[0].toFloat()
            val maxMb = range[1].toFloat()

            val muffleNorm = currentFx.muffle / 100f
            for (b in 0 until numBands) {
                val centerHz = eqUnit.getCenterFreq(b.toShort()) / 1000
                var bestIdx = 0
                var bestDist = Int.MAX_VALUE
                EQ_FREQUENCIES.forEachIndexed { idx, freq ->
                    val d = abs(freq - centerHz)
                    if (d < bestDist) {
                        bestDist = d
                        bestIdx = idx
                    }
                }
                var db = virtualGainsDb[bestIdx]
                if (muffleNorm > 0f && centerHz >= 900) {
                    val factor = ((centerHz - 900f) / 8000f).coerceIn(0.25f, 1f)
                    db -= muffleNorm * 14f * factor
                }
                val mb = (db * 100f).coerceIn(minMb, maxMb).toInt().toShort()
                eqUnit.setBandLevel(b.toShort(), mb)
            }
        }
    }

    fun release() {
        volumeFadeJob?.cancel()
        crossfadeJob?.cancel()
        isCrossfading = false
        abandonAudioFocus()
        releaseOutgoingDeck()
        activeDeck?.release()
        activeDeck = null
    }

    private fun findHttpStatusCode(error: Throwable?): Int? {
        var current = error
        var depth = 0
        while (current != null && depth < 6) {
            if (current is HttpDataSource.InvalidResponseCodeException) {
                return current.responseCode
            }
            current = current.cause
            depth++
        }
        return null
    }

    private companion object {
        const val TAG = "UsicAudioEngine"
        const val MAX_STREAM_REFRESH_ATTEMPTS = 4
        const val DEFAULT_FALLBACK_RANGE_CHUNK_BYTES = 1_048_576L
        const val CROSSFADE_STEP_MS = 20L
        const val INCOMING_READY_TIMEOUT_MS = 4_500L
    }
}
