package com.usic.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.usic.player.MainActivity
import com.usic.player.R
import com.usic.player.model.Track

/**
 * Compact home-screen widget (Phase D): shows the current track and offers
 * previous / play-pause / next buttons. Real track state is pushed by the
 * ViewModel through [pushUpdate]; the widget works even after process death
 * via media commands routed through the playback service session.
 */
class UtmusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // Draw the last remembered state instantly; the ViewModel pushes live state shortly.
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, buildViews(context, track = null, isPlaying = false))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            MediaCommandRouter.ACTION_TOGGLE,
            MediaCommandRouter.ACTION_NEXT,
            MediaCommandRouter.ACTION_PREV,
            -> MediaCommandRouter.send(context, intent.action.orEmpty())
        }
    }

    companion object {
        private const val PREFS = "utmusic_widget_state"

        /** Called by the ViewModel whenever the current track or play state changes. */
        fun pushUpdate(context: Context, track: Track?, isPlaying: Boolean) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, UtmusicWidgetProvider::class.java))
            if (ids.isEmpty()) return
            appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("title", track?.title.orEmpty())
                .putString("artist", track?.artist.orEmpty())
                .putBoolean("playing", isPlaying)
                .putBoolean("hasTrack", track != null)
                .apply()
            val views = buildViews(appContext, track, isPlaying)
            ids.forEach { id -> manager.updateAppWidget(id, views) }
        }

        private fun buildViews(context: Context, track: Track?, isPlaying: Boolean): RemoteViews {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val hasTrack = track != null || prefs.getBoolean("hasTrack", false)
            val title = (track?.title ?: prefs.getString("title", "").orEmpty())
                .ifBlank { if (hasTrack) "Untitled" else "Utmusic" }
            val artist = (track?.artist ?: prefs.getString("artist", "").orEmpty())
                .ifBlank { if (hasTrack) "" else "Tap to open your music" }
            val playing = if (track != null) isPlaying else prefs.getBoolean("playing", false)

            val views = RemoteViews(context.packageName, R.layout.widget_utmusic)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_artist, artist)
            views.setImageViewResource(
                R.id.widget_play_pause,
                if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            views.setOnClickPendingIntent(R.id.widget_root, contentPendingIntent(context))
            views.setOnClickPendingIntent(R.id.widget_play_pause, controlPendingIntent(context, MediaCommandRouter.ACTION_TOGGLE, 1))
            views.setOnClickPendingIntent(R.id.widget_next, controlPendingIntent(context, MediaCommandRouter.ACTION_NEXT, 2))
            views.setOnClickPendingIntent(R.id.widget_prev, controlPendingIntent(context, MediaCommandRouter.ACTION_PREV, 3))
            return views
        }

        private fun controlPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, UtmusicWidgetProvider::class.java).apply { this.action = action }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun contentPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                10,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
