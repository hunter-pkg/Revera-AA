package com.music.spotui.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.myspoti.engine.R

/**
 * Home screen widget (1×1): simple player with album art, current song title, play/pause and next.
 */
class CompactPlayerWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        MusicWidgetHub.onWidgetUpdated(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        MusicWidgetHub.onWidgetUpdated(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        MusicWidgetHub.onWidgetRemoved(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (!MusicWidgetHub.handleAction(context, intent)) {
            super.onReceive(context, intent)
        }
    }

    companion object {
        private const val DARK_ICON_TINT = 0xFF0E0E11.toInt()
        private const val REQ_PLAY = 101
        private const val REQ_NEXT = 102
        private const val REQ_OPEN = 103

        fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val s = MusicWidgetHub.currentSnapshot()
            val bmp = if (com.music.spotui.data.preferences.WidgetPrefs.showCover) MusicWidgetHub.currentCoverBitmap() else null
            manager.updateAppWidget(ids, buildViews(context, s, bmp))
        }

        internal fun buildViews(
            context: Context,
            s: MusicWidgetHub.Snapshot,
            bmp: android.graphics.Bitmap?,
        ): RemoteViews = RemoteViews(context.packageName, R.layout.widget_compact_player).apply {
            setTextViewText(R.id.widget_title, s.title.ifBlank { context.getString(R.string.app_name) })
            setTextViewText(R.id.widget_artist, s.artist)
            if (bmp != null) {
                setImageViewBitmap(R.id.widget_cover, bmp)
            } else {
                setImageViewResource(R.id.widget_cover, R.mipmap.ic_launcher)
            }
            setImageViewResource(R.id.widget_play, MusicWidgetHub.playPauseIcon(s.playing))
            setInt(R.id.widget_play, "setColorFilter", DARK_ICON_TINT)
            setOnClickPendingIntent(
                R.id.widget_play,
                MusicWidgetHub.broadcastIntent(context, CompactPlayerWidget::class.java, MusicWidgetHub.ACTION_TOGGLE, REQ_PLAY),
            )
            setOnClickPendingIntent(
                R.id.widget_next,
                MusicWidgetHub.broadcastIntent(context, CompactPlayerWidget::class.java, MusicWidgetHub.ACTION_NEXT, REQ_NEXT),
            )
            MusicWidgetHub.openAppIntent(context, REQ_OPEN)?.let { open ->
                setOnClickPendingIntent(R.id.widget_root, open)
            }
        }
    }
}
