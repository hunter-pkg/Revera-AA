package com.music.spotui.widget

import com.music.spotui.data.entity.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetFormatTest {

    @Test fun classifiesHiResExtensionStream() {
        val badge = WidgetFormat.classifyExtensionQuality(
            codec = "flac",
            mimeType = "audio/flac",
            bitDepth = 24,
            sampleRate = 96_000,
            source = null,
            hasManifest = false,
        )
        assertEquals(QualityTier.HI_RES, badge.tier)
        assertEquals("Hi-Res", badge.shortLabel)
        assertEquals("Hi-Res · FLAC · 24-bit · 96 kHz", badge.label)
        assertTrue(badge.showLosslessIcon)
    }

    @Test fun classifiesStandardLosslessExtensionStream() {
        val badge = WidgetFormat.classifyExtensionQuality(
            codec = "flac",
            mimeType = "audio/flac",
            bitDepth = 16,
            sampleRate = 44_100,
            source = null,
        )
        assertEquals(QualityTier.LOSSLESS, badge.tier)
        assertEquals("Lossless", badge.shortLabel)
        assertEquals("Lossless · FLAC · 16-bit · 44.1 kHz", badge.label)
        assertTrue(badge.showLosslessIcon)
    }

    @Test fun classifiesLossyExtensionStream() {
        val badge = WidgetFormat.classifyExtensionQuality(
            codec = "aac",
            mimeType = "audio/mp4",
            bitDepth = null,
            sampleRate = null,
            source = "Lossy",
        )
        assertEquals(QualityTier.STANDARD, badge.tier)
        assertEquals("AAC", badge.shortLabel)
        assertEquals("Lossy · AAC", badge.label)
        assertFalse(badge.showLosslessIcon)
    }

    @Test fun classifiesSpotifyQualityByBitrate() {
        val high = WidgetFormat.classifySpotifyQuality(320_000, "audio/vorbis")
        assertEquals(QualityTier.HIGH, high.tier)
        assertEquals("320k", high.shortLabel)
        assertEquals("Ogg · 320 kbps", high.label)
        assertFalse(high.showLosslessIcon)

        val std = WidgetFormat.classifySpotifyQuality(128_000, "audio/mp4a-latm")
        assertEquals(QualityTier.STANDARD, std.tier)
        assertEquals("128k", std.shortLabel)
        assertEquals("AAC · 128 kbps", std.label)
    }

    @Test fun classifiesLocalFiles() {
        val flac = WidgetFormat.classifyLocalFormatQuality("audio/flac", null, 0, 96_000, "flac")
        assertEquals(QualityTier.HI_RES, flac.tier)
        assertEquals("Hi-Res", flac.shortLabel)
        assertTrue(flac.showLosslessIcon)

        val mp3 = WidgetFormat.classifyLocalFormatQuality("audio/mpeg", null, 320_000, 44_100, "mp3")
        assertEquals(QualityTier.HIGH, mp3.tier)
        assertEquals("320k", mp3.shortLabel)
        assertEquals("MP3 · 320 kbps", mp3.label)
        assertFalse(mp3.showLosslessIcon)
    }

    @Test fun tracksSyncedLyricWindowAndClampsDelay() {
        val lines = listOf(
            LyricLine(timeMs = 5_000L, text = "First line"),
            LyricLine(timeMs = 10_000L, text = "Second line"),
            LyricLine(timeMs = 10_200L, text = "Quick third"),
            LyricLine(timeMs = 25_000L, text = "Far fourth"),
        )
        val before = WidgetFormat.activeLyricWindow(lines, synced = true, positionMs = 0L)
        assertEquals(-1, before.activeIndex)
        assertEquals("First line", before.current)
        assertEquals(5_000L, before.nextChangeDelayMs)

        val mid = WidgetFormat.activeLyricWindow(lines, synced = true, positionMs = 10_050L)
        assertEquals(1, mid.activeIndex)
        assertEquals("First line", mid.prev)
        assertEquals("Second line", mid.current)
        assertEquals("Quick third", mid.next)
        assertEquals("Far fourth", mid.next2)
        assertEquals(400L, mid.nextChangeDelayMs)

        val tail = WidgetFormat.activeLyricWindow(lines, synced = true, positionMs = 11_000L)
        assertEquals(2, tail.activeIndex)
        assertEquals(5_000L, tail.nextChangeDelayMs)

        val last = WidgetFormat.activeLyricWindow(lines, synced = true, positionMs = 26_000L)
        assertEquals(3, last.activeIndex)
        assertEquals("Far fourth", last.current)
        assertNull(last.nextChangeDelayMs)
    }

    @Test fun handlesUnsyncedLyricsGracefully() {
        val lines = listOf(
            LyricLine(timeMs = 0L, text = "  "),
            LyricLine(timeMs = 0L, text = "Line A"),
            LyricLine(timeMs = 0L, text = "Line B"),
        )
        val win = WidgetFormat.activeLyricWindow(lines, synced = false, positionMs = 99_000L)
        assertEquals("Line A", win.current)
        assertEquals("Line B", win.next)
        assertNull(win.nextChangeDelayMs)
    }

    @Test fun normalizesTrackIdsAndSubtitles() {
        assertEquals("abc123", WidgetFormat.normalizeTrackId("spotify:track:abc123"))
        assertEquals("ep9", WidgetFormat.normalizeTrackId("spotify:episode:ep9"))
        assertEquals("ytm1", WidgetFormat.normalizeTrackId("catalog:ytm1"))
        assertEquals("Artist · Album", WidgetFormat.formatArtistAndAlbum("Artist", "Album"))
        assertEquals("Same", WidgetFormat.formatArtistAndAlbum("Same", "Same"))
        assertEquals("Artist", WidgetFormat.formatArtistAndAlbum("Artist", ""))
    }
}
