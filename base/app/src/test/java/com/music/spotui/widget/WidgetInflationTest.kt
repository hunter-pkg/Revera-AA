package com.music.spotui.widget

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import app.myspoti.engine.R
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.preferences.WidgetPrefs
import com.music.spotui.di.SongPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies every home screen widget layout actually inflates AND applies all RemoteViews actions
 * through Android's RemoteViews engine (catching disallowed classes like `<View>` and any
 * mismatched IDs or setter actions that cause "Can't load widget" on real launchers like MIUI),
 * plus verifies song-change button actions and WidgetPrefs toggles.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class WidgetInflationTest {

    private val sampleNext = SongPlayer.QueueItem(
        song = SongsModel(
            id = 2,
            title = "Golden Hour Drift",
            album = "Coastal Tape II",
            singer = "Kaito Lin",
            coverUri = "https://example.com/next.jpg",
            url = "spotify:track:next123",
        ),
        uri = "spotify:track:next123",
        uid = "uid-next",
        provider = "spotify",
    )

    private val sampleSnapshot = MusicWidgetHub.Snapshot(
        uri = "spotify:track:curr123",
        trackId = "curr123",
        title = "Ye Tune Kya Kiya",
        artist = "Pritam, Javed Bashir",
        album = "Once Upon a Time in Mumbaai Dobara",
        coverUrl = "https://example.com/curr.jpg",
        playing = true,
        quality = QualityBadge(
            label = "Hi-Res · FLAC · 24-bit · 96 kHz",
            shortLabel = "Hi-Res",
            tier = QualityTier.HI_RES,
            showLosslessIcon = true,
        ),
        next = MusicWidgetHub.UpNextEntry("Golden Hour Drift", "Kaito Lin", "https://example.com/next.jpg", sampleNext),
        next2 = MusicWidgetHub.UpNextEntry("Velvet Telemetry", "Soraia", null, null),
        lyrics = LyricWindow(prev = "Line 1", current = "Hold the static till it turns to song", next = "Line 3", activeIndex = 1),
        lyricsStatus = MusicWidgetHub.LyricsStatus.LOADED,
    )

    @Test fun allWidgetLayoutsInflateViaRemoteViews() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val parent = FrameLayout(context)
        val layouts = listOf(
            R.layout.widget_now_playing,
            R.layout.widget_compact_player,
            R.layout.widget_quality_lyrics,
            R.layout.widget_quality_lyrics_wide,
            R.layout.widget_dashboard,
            R.layout.widget_dashboard_swapped,
            R.layout.widget_dashboard_compact,
            R.layout.widget_dashboard_compact_swapped,
        )
        for (layoutId in layouts) {
            val view = RemoteViews(context.packageName, layoutId).apply(context, parent)
            assertNotNull("Failed to inflate layout $layoutId", view)
        }
    }

    @Test fun allBuiltWidgetViewsApplyWithoutErrors() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val parent = FrameLayout(context)
        val cover = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val nextCover = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        try {
            for (showQuality in listOf(true, false)) {
                for (showLyrics in listOf(true, false)) {
                    for (swapped in listOf(false, true)) {
                        WidgetPrefs.setShowQuality(context, showQuality)
                        WidgetPrefs.setShowLyrics(context, showLyrics)
                        WidgetPrefs.setSwapDashboardSections(context, swapped)

                        val mini = CompactPlayerWidget.buildViews(context, sampleSnapshot, cover).apply(context, parent)
                        assertEquals("Ye Tune Kya Kiya", mini.findViewById<TextView>(R.id.widget_title).text.toString())

                        val barCompact = QualityLyricsWidget.buildViews(context, sampleSnapshot, cover, wide = false).apply(context, parent)
                        assertEquals(if (showQuality) View.VISIBLE else View.GONE, barCompact.findViewById<View>(R.id.widget_quality_pill).visibility)
                        assertEquals(if (showLyrics) View.VISIBLE else View.GONE, barCompact.findViewById<View>(R.id.widget_lyric_line).visibility)

                        val barWide = QualityLyricsWidget.buildViews(context, sampleSnapshot, null, wide = true).apply(context, parent)
                        assertEquals("Ye Tune Kya Kiya", barWide.findViewById<TextView>(R.id.widget_title).text.toString())
                        assertEquals(if (showQuality) View.VISIBLE else View.GONE, barWide.findViewById<View>(R.id.widget_quality_pill).visibility)

                        val dashWide = DashboardWidget.buildViews(context, sampleSnapshot, cover, nextCover, compact = false).apply(context, parent)
                        assertEquals("Ye Tune Kya Kiya", dashWide.findViewById<TextView>(R.id.widget_title).text.toString())
                        assertEquals("Golden Hour Drift", dashWide.findViewById<TextView>(R.id.widget_next_title).text.toString())
                        assertEquals(
                            if (showLyrics) "Hold the static till it turns to song" else context.getString(R.string.widget_lyrics_disabled),
                            dashWide.findViewById<TextView>(R.id.widget_lyric_current).text.toString(),
                        )

                        val dashCompact = DashboardWidget.buildViews(context, sampleSnapshot.copy(next = null, next2 = null), null, null, compact = true).apply(context, parent)
                        assertEquals(context.getString(R.string.widget_up_next_empty), dashCompact.findViewById<TextView>(R.id.widget_next_title).text.toString())
                    }
                }
            }
        } finally {
            WidgetPrefs.setShowQuality(context, true)
            WidgetPrefs.setShowLyrics(context, true)
            WidgetPrefs.setSwapDashboardSections(context, false)
            WidgetPrefs.setShowCover(context, true)
            cover.recycle()
            nextCover.recycle()
        }
    }

    @Test fun widgetButtonsChangeSongsAndTogglePlayback() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val origControls = MusicWidgetHub.controls
        val origSnapshot = MusicWidgetHub.currentSnapshot()
        val events = mutableListOf<String>()
        var mockPlaying = true

        MusicWidgetHub.controls = object : MusicWidgetHub.Controls {
            override fun isPlaying(): Boolean = mockPlaying
            override fun play() { mockPlaying = true; events += "play" }
            override fun pause() { mockPlaying = false; events += "pause" }
            override fun next() { events += "next" }
            override fun previous() { events += "previous" }
            override fun skipTo(item: SongPlayer.QueueItem) { events += "skipTo:${item.uri}" }
        }
        try {
            MusicWidgetHub.setSnapshotForTest(sampleSnapshot.copy(playing = true))

            assertTrue(MusicWidgetHub.handleAction(context, Intent(MusicWidgetHub.ACTION_NEXT)))
            assertTrue(MusicWidgetHub.handleAction(context, Intent(MusicWidgetHub.ACTION_PREVIOUS)))
            assertTrue(MusicWidgetHub.handleAction(context, Intent(MusicWidgetHub.ACTION_TOGGLE)))
            assertFalse("Optimistic toggle should mark snapshot paused", MusicWidgetHub.currentSnapshot().playing)
            assertTrue(MusicWidgetHub.handleAction(context, Intent(MusicWidgetHub.ACTION_TOGGLE)))
            assertTrue("Optimistic toggle should mark snapshot playing", MusicWidgetHub.currentSnapshot().playing)
            assertTrue(MusicWidgetHub.handleAction(context, Intent(MusicWidgetHub.ACTION_SKIP_UP_NEXT)))

            // Empty up-next falls back cleanly to next().
            MusicWidgetHub.setSnapshotForTest(sampleSnapshot.copy(next = null))
            assertTrue(MusicWidgetHub.handleAction(context, Intent(MusicWidgetHub.ACTION_SKIP_UP_NEXT)))

            // Package replaced triggers widget refresh.
            assertTrue(MusicWidgetHub.handleAction(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED)))

            assertEquals(
                listOf("next", "previous", "pause", "play", "skipTo:spotify:track:next123", "next"),
                events,
            )
        } finally {
            MusicWidgetHub.controls = origControls
            MusicWidgetHub.setSnapshotForTest(origSnapshot)
        }
    }

    @Test fun lyricFallbackNeverDuplicatesArtistOrAlbum() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val s = MusicWidgetHub.Snapshot(
            title = "Ye Tune Kya Kiya",
            artist = "Pritam, Javed Bashir",
            album = "Once Upon a Time in Mumbaai Dobara",
            lyricsStatus = MusicWidgetHub.LyricsStatus.NONE,
        )
        val fallback = MusicWidgetHub.lyricLineOrFallback(context, s)
        assertEquals(context.getString(R.string.widget_lyrics_none), fallback)
        assertNotEquals(s.artist, fallback)
        assertNotEquals(s.album, fallback)
    }
}
