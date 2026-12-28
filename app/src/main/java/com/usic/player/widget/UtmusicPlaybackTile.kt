package com.usic.player.widget

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.usic.player.R

/**
 * Quick Settings playback tile (Phase D): toggles play/pause through the
 * same media session the widget uses. Track metadata mirrors the last state
 * pushed by the ViewModel to the widget store.
 */
class UtmusicPlaybackTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        MediaCommandRouter.send(this, MediaCommandRouter.ACTION_TOGGLE)
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val prefs = getSharedPreferences("utmusic_widget_state", MODE_PRIVATE)
        val hasTrack = prefs.getBoolean("hasTrack", false)
        val playing = prefs.getBoolean("playing", false)
        val title = prefs.getString("title", "").orEmpty()
        tile.state = when {
            playing -> Tile.STATE_ACTIVE
            hasTrack -> Tile.STATE_INACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.icon = android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_widget_play)
        tile.subtitle = if (title.isBlank()) "Utmusic" else title.take(20)
        tile.updateTile()
    }
}
