package com.music.spotui.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews
import app.myspoti.engine.R

/**
 * Home screen widget (2×1, resizable horizontally): album art, song/album title, audio quality badge,
 * one-line synced lyrics, and playback controls. Uses a wider layout on Android 12+ when resized
 * to 3×1 or 4×1 (or placed on wide tablet grids).
 */
class QualityLyricsWidget : AppWidgetProvider() {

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
        private const val REQ_PREV = 201
        private const val REQ_PLAY = 202
        private const val REQ_NEXT = 203
        private const val REQ_OPEN = 204

        fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val s = MusicWidgetHub.currentSnapshot()
            val bmp = if (com.music.spotui.data.preferences.WidgetPrefs.showCover) MusicWidgetHub.currentCoverBitmap() else null
            val compactViews = buildViews(context, s, bmp, wide = false)
            val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val wideViews = buildViews(context, s, bmp, wide = true)
                RemoteViews(
                    mapOf(
                        SizeF(110f, 48f) to compactViews,
                        SizeF(230f, 48f) to wideViews,
                    ),
                )
            } else {
                compactViews
            }
            manager.updateAppWidget(ids, views)
        }

        internal fun buildViews(
            context: Context,
            s: MusicWidgetHub.Snapshot,
            cover: android.graphics.Bitmap?,
            wide: Boolean,
        ): RemoteViews {
            val layout = if (wide) R.layout.widget_quality_lyrics_wide else R.layout.widget_quality_lyrics
            val subtitle = if (wide) {
                WidgetFormat.formatArtistAndAlbum(s.artist, s.album)
            } else {
                s.album.ifBlank { s.artist }
            }
            val showLyrics = com.music.spotui.data.preferences.WidgetPrefs.showLyrics
            val lyricText = if (showLyrics) MusicWidgetHub.lyricLineOrFallback(context, s) else ""
            return RemoteViews(context.packageName, layout).apply {
                setTextViewText(R.id.widget_title, s.title.ifBlank { context.getString(R.string.app_name) })
                setTextViewText(R.id.widget_subtitle, subtitle)
                if (showLyrics) {
                    setViewVisibility(R.id.widget_lyric_line, android.view.View.VISIBLE)
                    setTextViewText(R.id.widget_lyric_line, lyricText)
                } else {
                    setViewVisibility(R.id.widget_lyric_line, android.view.View.GONE)
                }
                if (cover != null) {
                    setImageViewBitmap(R.id.widget_cover, cover)
                } else {
                    setImageViewResource(R.id.widget_cover, R.mipmap.ic_launcher)
                }
                MusicWidgetHub.bindQualityBadge(
                    views = this,
                    badge = s.quality,
                    containerId = R.id.widget_quality_pill,
                    iconId = R.id.widget_quality_icon,
                    textId = R.id.widget_quality_text,
                    compact = true,
                )
                setImageViewResource(R.id.widget_play, MusicWidgetHub.playPauseIcon(s.playing))
                setInt(R.id.widget_play, "setColorFilter", DARK_ICON_TINT)
                if (wide) {
                    setOnClickPendingIntent(
                        R.id.widget_previous,
                        MusicWidgetHub.broadcastIntent(context, QualityLyricsWidget::class.java, MusicWidgetHub.ACTION_PREVIOUS, REQ_PREV),
                    )
                }
                setOnClickPendingIntent(
                    R.id.widget_play,
                    MusicWidgetHub.broadcastIntent(context, QualityLyricsWidget::class.java, MusicWidgetHub.ACTION_TOGGLE, REQ_PLAY),
                )
                setOnClickPendingIntent(
                    R.id.widget_next,
                    MusicWidgetHub.broadcastIntent(context, QualityLyricsWidget::class.java, MusicWidgetHub.ACTION_NEXT, REQ_NEXT),
                )
                MusicWidgetHub.openAppIntent(context, REQ_OPEN)?.let { open ->
                    setOnClickPendingIntent(R.id.widget_root, open)
                }
            }
        }
    }
}
