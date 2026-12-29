package com.usic.player.util

/**
 * Pauses playback when the device's media stream becomes muted and resumes once
 * volume is restored. Adapted from Metrolist's PauseOnMuteController (GPL-3.0,
 * https://github.com/MetrolistGroup/Metrolist).
 */
class PauseOnMuteController {
    private var wasMuted: Boolean? = null
    var isPausedByMute: Boolean = false
        private set

    fun reset(muted: Boolean? = null) {
        wasMuted = muted
        cancelResume()
    }

    fun cancelResume() {
        isPausedByMute = false
    }

    fun onVolumeChanged(
        muted: Boolean,
        enabled: Boolean,
        playing: Boolean,
        pause: () -> Unit,
        resume: () -> Unit,
    ) {
        val previouslyMuted = wasMuted
        wasMuted = muted
        if (!enabled || playing) cancelResume()
        if (!enabled || previouslyMuted == null || previouslyMuted == muted) return

        if (muted && playing) {
            pause()
            isPausedByMute = true
        } else if (!muted && isPausedByMute) {
            cancelResume()
            resume()
        }
    }
}
