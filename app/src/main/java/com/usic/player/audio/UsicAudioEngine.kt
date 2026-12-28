package com.usic.player.audio

import android.content.Context
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.net.Uri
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
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.DefaultHlsDataSourceFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.usic.player.model.AudioFx
import com.usic.player.model.EQ_FREQUENCIES
import com.usic.player.model.EqSettings
import com.usic.player.model.EqualizerMode
import com.usic.player.data.ytm.SabrStreamHandle
import com.usic.player.data.ytm.StreamTransport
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
 * Shared ExoPlayer + DSP audio engine backing both in-app playback and
 * [UtmusicPlaybackService] background MediaSessionService controls.
 */
class UsicAudioEngine(context: Context) {
    private val appContext = context.applicationContext

    private var player: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private var reverb: PresetReverb? = null
    private var virtualizer: Virtualizer? = null
    private val spectrumProcessor = SpectrumAudioProcessor()
    private val normalizationProcessor = NormalizationAudioProcessor()
    private val silenceSkippingProcessor = SilenceSkippingAudioProcessor().apply { setEnabled(false) }
    private val recoveryBudget = PlaybackRecoveryBudget()
    private val fadeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var volumeFadeJob: Job? = null
    private var attachedSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    private var currentFx = AudioFx()
    private var currentEq = EqSettings()
    private var masterVolume = 0.85f
    private var activeTrack: Track? = null
    private var refreshAttempts = 0
    private var attestationRefreshAttempted = false
    private var activeSabrInput: SabrInputStream? = null
    @Volatile
    private var lastPlaybackPositionMs = 0L

    var onEnded: (() -> Unit)? = null
    var onPlayStateChange: ((Boolean) -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    var onBufferingChange: ((Boolean) -> Unit)? = null
    var onStreamRefreshNeeded: ((track: Track, resumePositionMs: Long) -> Unit)? = null
    var onAttestationRefreshNeeded: ((track: Track, resumePositionMs: Long) -> Unit)? = null
    var onNextCommand: (() -> Unit)? = null
    var onPrevCommand: (() -> Unit)? = null

    fun getSpectrumLevels(): FloatArray = spectrumProcessor.getSpectrumSnapshot()

    fun setNormalizationEnabled(enabled: Boolean) {
        normalizationProcessor.setEnabled(enabled)
    }

    @OptIn(UnstableApi::class)
    fun setSkipSilenceEnabled(enabled: Boolean) {
        silenceSkippingProcessor.setEnabled(enabled)
    }

    fun resetRecoveryBudget() {
        recoveryBudget.reset()
    }

    fun recoveryAttemptsRemaining(): Int = recoveryBudget.remaining()

    /** Smoothly ramps ExoPlayer's gain to [targetFraction] of the user volume. */
    fun fadeVolumeTo(targetFraction: Float, durationMs: Long, onComplete: (() -> Unit)? = null) {
        val exo = player
        if (exo == null) {
            onComplete?.invoke()
            return
        }
        volumeFadeJob?.cancel()
        val target = (masterVolume * targetFraction.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        if (durationMs <= 0L) {
            exo.volume = target
            onComplete?.invoke()
            return
        }
        volumeFadeJob = fadeScope.launch {
            val start = exo.volume
            val steps = maxOf(1, (durationMs / 40L).toInt())
            for (i in 1..steps) {
                if (!isActive) return@launch
                exo.volume = start + (target - start) * (i.toFloat() / steps)
                delay(40L)
            }
            onComplete?.invoke()
        }
    }

    fun fadeInCurrent(durationMs: Long = 700L) {
        val exo = player ?: return
        volumeFadeJob?.cancel()
        exo.volume = 0f
        fadeVolumeTo(1f, durationMs)
    }

    fun cancelVolumeFadeAndRestore() {
        volumeFadeJob?.cancel()
        player?.volume = masterVolume
    }

    @OptIn(UnstableApi::class)
    fun getOrCreatePlayer(): ExoPlayer {
        player?.let { return it }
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
                    .setAudioProcessors(arrayOf(spectrumProcessor, normalizationProcessor, silenceSkippingProcessor))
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

        return ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(defaultDataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .also { exo ->
                exo.volume = masterVolume
                exo.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) {
                            refreshAttempts = 0
                            attestationRefreshAttempted = false
                        }
                        onPlayStateChange?.invoke(isPlaying)
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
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
                        val pos = newPosition.positionMs.coerceAtLeast(0L)
                        lastPlaybackPositionMs = pos
                        activeSabrInput?.updatePlaybackPosition(pos)
                    }

                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != attachedSessionId) {
                            attachAudioEffects(audioSessionId)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        val track = activeTrack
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
                        if (decision.recovery != PlaybackRecovery.REPORT_ERROR && !recoveryBudget.acquire()) {
                            onPlayStateChange?.invoke(false)
                            stopSabrInput()
                            onError?.invoke("Playback recovery limit reached. Tap play to try again.")
                            return
                        }
                        when (decision.recovery) {
                            PlaybackRecovery.REFRESH_ATTESTATION -> {
                                if (track != null) {
                                    attestationRefreshAttempted = true
                                    refreshAttempts++
                                    val pos = exo.currentPosition.coerceAtLeast(0L)
                                    stopSabrInput()
                                    val callback = onAttestationRefreshNeeded ?: onStreamRefreshNeeded
                                    callback?.invoke(track, pos)
                                    return
                                }
                            }
                            PlaybackRecovery.REFRESH_STREAM -> {
                                if (track != null) {
                                    refreshAttempts++
                                    val pos = exo.currentPosition.coerceAtLeast(0L)
                                    stopSabrInput()
                                    onStreamRefreshNeeded?.invoke(track, pos)
                                    return
                                }
                            }
                            PlaybackRecovery.REPORT_ERROR -> Unit
                        }
                        onPlayStateChange?.invoke(false)
                        stopSabrInput()
                        onError?.invoke(decision.message ?: "Unable to stream this track right now.")
                    }
                })
                player = exo
                if (exo.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                    attachAudioEffects(exo.audioSessionId)
                }
            }
    }

    private fun attachAudioEffects(sessionId: Int) {
        releaseEffects()
        attachedSessionId = sessionId
        runCatching {
            equalizer = Equalizer(0, sessionId).apply { enabled = currentEq.enabled }
        }
        runCatching {
            reverb = PresetReverb(0, sessionId).apply { enabled = currentFx.reverb > 0 }
        }
        runCatching {
            virtualizer = Virtualizer(0, sessionId).apply { enabled = currentFx.circle > 0 }
        }
        applyEq(currentEq)
        applyFx(currentFx)
    }

    private fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { reverb?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        reverb = null
        virtualizer = null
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
    ) {
        val safeStartMs = startMs.coerceAtLeast(0L)
        if (!isRefresh) {
            refreshAttempts = 0
            attestationRefreshAttempted = false
        }
        lastPlaybackPositionMs = safeStartMs
        stopSabrInput()

        val exo = getOrCreatePlayer()
        volumeFadeJob?.cancel()
        exo.volume = masterVolume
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
                return
            }
            activeTrack = track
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
            activeSabrInput = input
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
            exo.setMediaSource(source, safeStartMs)
            exo.prepare()
            applyPlaybackParams(exo, currentFx)
            exo.playWhenReady = autoPlay
            if (!autoPlay) exo.pause()
            return
        }

        val url = overrideUrl ?: track.audioUrl
        if (url.isNullOrBlank()) {
            onError?.invoke("No playable stream URL for this track.")
            return
        }
        activeTrack = track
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
        val needsCustomDataSource =
            isHttp && (requestHeaders.isNotEmpty() || rangeChunkBytes != null || transport == StreamTransport.HLS)
        if (needsCustomDataSource) {
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(requestHeaders["User-Agent"] ?: "UtmusicAndroid/1.0")
                .setDefaultRequestProperties(requestHeaders)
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
                    StreamTransport.SABR, StreamTransport.PROGRESSIVE ->
                        ProgressiveMediaSource.Factory(httpFactory).createMediaSource(mediaItem)
                }
            exo.setMediaSource(source, safeStartMs)
        } else {
            exo.setMediaItem(mediaItem, safeStartMs)
        }

        exo.prepare()
        applyPlaybackParams(exo, currentFx)
        exo.playWhenReady = autoPlay
        if (!autoPlay) {
            exo.pause()
        }
    }

    private fun stopSabrInput() {
        val input = activeSabrInput
        activeSabrInput = null
        if (input != null) runCatching { input.close() }
    }

    fun play() {
        val exo = player ?: return
        exo.playWhenReady = true
        exo.play()
    }

    fun pause() {
        player?.pause()
    }

    fun seekTo(ms: Long) {
        val exo = player ?: return
        val dur = exo.duration.takeIf { it > 0 && it != C.TIME_UNSET }
        val clamped = if (dur != null) ms.coerceIn(0L, dur) else ms.coerceAtLeast(0L)
        val sabr = activeSabrInput
        sabr?.beginPlaybackSeek(clamped)
        lastPlaybackPositionMs = clamped
        exo.seekTo(clamped)
        sabr?.endPlaybackSeek(clamped)
    }

    fun setVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1f)
        player?.volume = masterVolume
    }

    fun getPositionMs(): Long {
        val pos = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
        lastPlaybackPositionMs = pos
        activeSabrInput?.updatePlaybackPosition(pos)
        return pos
    }

    fun getDurationMs(fallbackMs: Long = 0L): Long {
        val d = player?.duration ?: C.TIME_UNSET
        return if (d != C.TIME_UNSET && d > 0L) d else fallbackMs
    }

    fun isPlaying(): Boolean = player?.isPlaying == true

    private fun applyPlaybackParams(exo: ExoPlayer, fx: AudioFx) {
        val speed = fx.speed.coerceIn(0.2f, 2.0f)
        val pitch = if (fx.pitchShift) speed else 1.0f
        runCatching {
            exo.playbackParameters = PlaybackParameters(speed, pitch)
        }
    }

    fun applyFx(fx: AudioFx) {
        currentFx = fx
        player?.let { applyPlaybackParams(it, fx) }

        reverb?.let { rv ->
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

        virtualizer?.let { vz ->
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

        applyEq(currentEq)
    }

    fun applyEq(eq: EqSettings) {
        currentEq = eq
        spectrumProcessor.setBalance(eq.balance)
        val eqUnit = equalizer ?: return
        runCatching {
            val active = eq.enabled || currentFx.muffle > 0
            eqUnit.enabled = active
            if (!active) return@runCatching

            val numBands = eqUnit.numberOfBands.toInt()
            val range = eqUnit.bandLevelRange
            val minMb = range[0].toFloat()
            val maxMb = range[1].toFloat()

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
        stopSabrInput()
        spectrumProcessor.clearSpectrum()
        releaseEffects()
        player?.release()
        player = null
        activeTrack = null
    }

    private companion object {
        const val MAX_STREAM_REFRESH_ATTEMPTS = 3
    }
}
