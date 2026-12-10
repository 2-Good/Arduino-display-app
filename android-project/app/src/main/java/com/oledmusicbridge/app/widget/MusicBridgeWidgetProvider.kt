package com.oledmusicbridge.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import com.oledmusicbridge.app.MainActivity
import com.oledmusicbridge.app.OledBridgeApplication
import com.oledmusicbridge.app.R
import com.oledmusicbridge.app.model.NowPlayingInfo

class MusicBridgeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val currentTrack = (context.applicationContext as? OledBridgeApplication)
            ?.bridgeCoordinator
            ?.effectiveNowPlaying
            ?.value
            ?: NowPlayingInfo()
        updateWidgets(context, appWidgetManager, appWidgetIds, currentTrack)
    }

    companion object {
        fun updateAllWidgets(context: Context, track: NowPlayingInfo) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val component = ComponentName(context, MusicBridgeWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids == null || ids.isEmpty()) return
            updateWidgets(context, manager, ids, track)
        }

        private fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            widgetIds: IntArray,
            track: NowPlayingInfo
        ) {
            val launchIntent = Intent(context, MainActivity::class.java)
            val launchPending = PendingIntent.getActivity(
                context,
                100,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val hasTrack = track.isActive
            val titleText = if (hasTrack) track.title.ifBlank { "Untitled Song" } else "Play any song"
            val artistText = if (hasTrack) track.artist.ifBlank { "Unknown Artist" } else "Waiting for music player"

            val progressPermille = if (track.durationMs > 0L) {
                ((track.positionMs * 1000L) / track.durationMs).toInt().coerceIn(0, 1000)
            } else {
                0
            }

            val scaledBitmap = downscaleBitmapSafely(track.artwork, maxPx = 360)

            for (widgetId in widgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_music_compact)
                views.setTextViewText(R.id.widget_title, titleText)
                views.setTextViewText(R.id.widget_artist, artistText)
                views.setProgressBar(R.id.widget_progress, 1000, progressPermille, false)

                if (scaledBitmap != null) {
                    views.setImageViewBitmap(R.id.widget_artwork, scaledBitmap)
                } else {
                    views.setImageViewResource(R.id.widget_artwork, R.drawable.ic_launcher_foreground)
                }

                views.setOnClickPendingIntent(R.id.widget_root, launchPending)
                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun downscaleBitmapSafely(source: Bitmap?, maxPx: Int): Bitmap? {
            if (source == null || source.isRecycled) return null
            return try {
                val w = source.width
                val h = source.height
                if (w <= maxPx && h <= maxPx) {
                    source
                } else {
                    val scale = maxPx.toFloat() / maxOf(w, h).toFloat()
                    Bitmap.createScaledBitmap(
                        source,
                        (w * scale).toInt().coerceAtLeast(1),
                        (h * scale).toInt().coerceAtLeast(1),
                        true
                    )
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
