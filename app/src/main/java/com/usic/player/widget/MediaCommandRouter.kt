package com.usic.player.widget

import android.content.ComponentName
import android.content.Context
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.usic.player.audio.UtmusicPlaybackService

/**
 * Small helper that sends standard media commands to [UtmusicPlaybackService]'s
 * session without starting the UI. Used by the home-screen widget and the
 * Quick Settings tile.
 */
object MediaCommandRouter {
    const val ACTION_TOGGLE = "com.usic.player.action.TOGGLE_PLAYBACK"
    const val ACTION_NEXT = "com.usic.player.action.NEXT_TRACK"
    const val ACTION_PREV = "com.usic.player.action.PREV_TRACK"

    @Volatile
    private var controller: MediaController? = null

    @Volatile
    private var connecting = false

    /** Provides a connected [MediaController] once available; null if the session is unreachable. */
    fun withController(context: Context, ready: (MediaController?) -> Unit) {
        controller?.let {
            ready(it)
            return
        }
        if (connecting) return
        connecting = true
        val appContext = context.applicationContext
        runCatching {
            val token = SessionToken(appContext, ComponentName(appContext, UtmusicPlaybackService::class.java))
            val future = MediaController.Builder(appContext, token).buildAsync()
            future.addListener(
                {
                    runCatching {
                        val c = future.get()
                        controller = c
                        connecting = false
                        ready(c)
                    }.onFailure {
                        connecting = false
                        ready(null)
                    }
                },
                Runnable::run,
            )
        }.onFailure {
            connecting = false
            ready(null)
        }
    }

    fun send(context: Context, action: String) {
        withController(context) { c ->
            when (action) {
                ACTION_TOGGLE -> if (c != null) {
                    if (c.playWhenReady) c.pause() else c.play()
                }
                ACTION_NEXT -> c?.seekToNextMediaItem()
                ACTION_PREV -> c?.seekToPreviousMediaItem()
            }
        }
    }

    fun isConnected(): Boolean = controller != null
}
