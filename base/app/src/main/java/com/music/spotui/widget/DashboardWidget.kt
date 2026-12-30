package com.music.spotui.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import app.myspoti.engine.R

/**
 * Home screen widget (4×2, resizable down to 2×2):
 * - Top section: album art, song name, artist/album, music quality badge, and playback controls.
 * - Bottom-left section: Up Next track(s) (tap to skip directly to the next song).
 * - Bottom-right section: synced lyrics with previous, active, and upcoming lines.
 */
class DashboardWidget : AppWidgetProvider() {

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
        private const val REQ_PREV = 301
        private const val REQ_PLAY = 302
        private const val REQ_NEXT = 303
        private const val REQ_SKIP_UP_NEXT = 304
        private const val REQ_OPEN = 305

        fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val s = MusicWidgetHub.currentSnapshot()
            val showCover = com.music.spotui.data.preferences.WidgetPrefs.showCover
            val cover = if (showCover) MusicWidgetHub.currentCoverBitmap() else null
            val nextCover = if (showCover) MusicWidgetHub.nextCoverBitmap() else null
            val wideViews = buildViews(context, s, cover, nextCover, compact = false)
            val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val compactViews = buildViews(context, s, cover, nextCover, compact = true)
                RemoteViews(
                    mapOf(
                        SizeF(140f, 110f) to compactViews,
                        SizeF(250f, 110f) to wideViews,
                    ),
                )
            } else {
                wideViews
            }
            manager.updateAppWidget(ids, views)
        }

        internal fun buildViews(
            context: Context,
            s: MusicWidgetHub.Snapshot,
            cover: android.graphics.Bitmap?,
            nextCover: android.graphics.Bitmap?,
            compact: Boolean,
        ): RemoteViews {
            val swapped = com.music.spotui.data.preferences.WidgetPrefs.swapDashboardSections
            val layout = when {
                compact && swapped -> R.layout.widget_dashboard_compact_swapped
                compact -> R.layout.widget_dashboard_compact
                swapped -> R.layout.widget_dashboard_swapped
                else -> R.layout.widget_dashboard
            }
            val showLyrics = com.music.spotui.data.preferences.WidgetPrefs.showLyrics
            val currentLyric = if (showLyrics) {
                MusicWidgetHub.lyricLineOrFallback(context, s)
            } else {
                context.getString(R.string.widget_lyrics_disabled)
            }
            val next = s.next
            val next2 = s.next2
            return RemoteViews(context.packageName, layout).apply {
                setTextViewText(R.id.widget_title, s.title.ifBlank { context.getString(R.string.app_name) })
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
                    compact = compact,
                )
                setImageViewResource(R.id.widget_play, MusicWidgetHub.playPauseIcon(s.playing))
                setInt(R.id.widget_play, "setColorFilter", DARK_ICON_TINT)
                setOnClickPendingIntent(
                    R.id.widget_play,
                    MusicWidgetHub.broadcastIntent(context, DashboardWidget::class.java, MusicWidgetHub.ACTION_TOGGLE, REQ_PLAY),
                )

                // Up Next section.
                if (next != null) {
                    setTextViewText(R.id.widget_next_title, next.title)
                    setTextViewText(R.id.widget_next_artist, next.artist)
                    setOnClickPendingIntent(
                        R.id.widget_next_section,
                        MusicWidgetHub.broadcastIntent(context, DashboardWidget::class.java, MusicWidgetHub.ACTION_SKIP_UP_NEXT, REQ_SKIP_UP_NEXT),
                    )
                } else {
                    setTextViewText(R.id.widget_next_title, context.getString(R.string.widget_up_next_empty))
                    setTextViewText(R.id.widget_next_artist, "")
                    MusicWidgetHub.openAppIntent(context, REQ_OPEN)?.let { open ->
                        setOnClickPendingIntent(R.id.widget_next_section, open)
                    }
                }

                // Lyrics section.
                setTextViewText(R.id.widget_lyric_current, currentLyric)

                if (!compact) {
                    setTextViewText(R.id.widget_subtitle, WidgetFormat.formatArtistAndAlbum(s.artist, s.album))
                    setOnClickPendingIntent(
                        R.id.widget_previous,
                        MusicWidgetHub.broadcastIntent(context, DashboardWidget::class.java, MusicWidgetHub.ACTION_PREVIOUS, REQ_PREV),
                    )
                    setOnClickPendingIntent(
                        R.id.widget_next,
                        MusicWidgetHub.broadcastIntent(context, DashboardWidget::class.java, MusicWidgetHub.ACTION_NEXT, REQ_NEXT),
                    )
                    if (nextCover != null && next != null) {
                        setImageViewBitmap(R.id.widget_next_cover, nextCover)
                    } else {
                        setImageViewResource(R.id.widget_next_cover, R.mipmap.ic_launcher)
                    }
                    if (next2 != null && next2.title.isNotBlank()) {
                        val line = if (next2.artist.isNotBlank()) "2. ${next2.title} · ${next2.artist}" else "2. ${next2.title}"
                        setTextViewText(R.id.widget_next2_line, line)
                        setViewVisibility(R.id.widget_next2_line, View.VISIBLE)
                    } else {
                        setViewVisibility(R.id.widget_next2_line, View.GONE)
                    }

                    val showSurrounding = showLyrics && s.lyrics.current.isNotBlank() && !s.ad
                    if (showSurrounding && s.lyrics.prev.isNotBlank()) {
                        setTextViewText(R.id.widget_lyric_prev, s.lyrics.prev)
                        setViewVisibility(R.id.widget_lyric_prev, View.VISIBLE)
                    } else {
                        setViewVisibility(R.id.widget_lyric_prev, View.GONE)
                    }
                    if (showSurrounding && s.lyrics.next.isNotBlank()) {
                        setTextViewText(R.id.widget_lyric_next, s.lyrics.next)
                        setViewVisibility(R.id.widget_lyric_next, View.VISIBLE)
                    } else {
                        setViewVisibility(R.id.widget_lyric_next, View.GONE)
                    }
                }

                MusicWidgetHub.openAppIntent(context, REQ_OPEN)?.let { open ->
                    setOnClickPendingIntent(R.id.widget_root, open)
                    setOnClickPendingIntent(R.id.widget_header_section, open)
                    setOnClickPendingIntent(R.id.widget_lyrics_section, open)
                }
            }
        }
    }
}
