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
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.usic.player.model.AudioFx
import com.usic.player.model.EQ_FREQUENCIES
import com.usic.player.model.EqSettings
import com.usic.player.model.EqualizerMode
import com.usic.player.model.Track
import kotlin.math.abs
import kotlin.math.min

class UsicAudioEngine(context: Context) {
    private val appContext = context.applicationContext

    private var player: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private var reverb: PresetReverb? = null
    private var virtualizer: Virtualizer? = null
    private val spectrumProcessor = SpectrumAudioProcessor()
    private var attachedSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    private var currentFx = AudioFx()
    private var currentEq = EqSettings()
    private var masterVolume = 0.85f

    var onEnded: (() -> Unit)? = null
    var onPlayStateChange: ((Boolean) -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    var onBufferingChange: ((Boolean) -> Unit)? = null

    fun getSpectrumLevels(): FloatArray = spectrumProcessor.getSpectrumSnapshot()

    @OptIn(UnstableApi::class)
    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(spectrumProcessor))
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }

        return ExoPlayer.Builder(appContext, renderersFactory)
            .setAudioAttributes(attrs, true)
            .build()
            .also { exo ->
                exo.volume = masterVolume
                exo.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        onPlayStateChange?.invoke(isPlaying)
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        onBufferingChange?.invoke(playbackState == Player.STATE_BUFFERING)
                        if (playbackState == Player.STATE_ENDED) {
                            onPlayStateChange?.invoke(false)
                            onEnded?.invoke()
                        }
                    }

                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != attachedSessionId) {
                            attachAudioEffects(audioSessionId)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        onPlayStateChange?.invoke(false)
                        onError?.invoke("Unable to stream this track right now.")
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

    fun loadTrack(track: Track, autoPlay: Boolean, startMs: Long = 0L) {
        val url = track.audioUrl
        if (url.isNullOrBlank()) {
            onError?.invoke("No playable stream URL for this track.")
            return
        }
        val exo = ensurePlayer()
        val uri = if (url.startsWith("file://") || url.startsWith("content://") || url.startsWith("http")) {
            Uri.parse(url)
        } else {
            Uri.parse("file://$url")
        }
        exo.setMediaItem(MediaItem.fromUri(uri))
        exo.prepare()
        if (startMs > 0L) {
            exo.seekTo(startMs)
        }
        applyPlaybackParams(exo, currentFx)
        exo.playWhenReady = autoPlay
        if (!autoPlay) {
            exo.pause()
        }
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
        exo.seekTo(clamped)
    }

    fun setVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1f)
        player?.volume = masterVolume
    }

    fun getPositionMs(): Long = player?.currentPosition?.coerceAtLeast(0L) ?: 0L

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

        // Apply muffle low-pass approximation via EQ high bands when active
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
                // Map device band frequency to closest virtual 7-band index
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
        spectrumProcessor.clearSpectrum()
        releaseEffects()
        player?.release()
        player = null
    }
}
