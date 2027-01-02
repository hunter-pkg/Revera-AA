package com.music.spotui.widget

import com.music.spotui.data.entity.LyricLine
import java.util.Locale

enum class QualityTier { NONE, STANDARD, HIGH, LOSSLESS, HI_RES }

/**
 * Formatted audio quality metadata for home screen widgets.
 * [label] fits roomy layouts (e.g. 4x2 header: "Hi-Res · 24-bit · 96 kHz"),
 * [shortLabel] fits tight pills (e.g. 2x1 bar: "Hi-Res", "Lossless", "320k").
 */
data class QualityBadge(
    val label: String,
    val shortLabel: String,
    val tier: QualityTier,
    val showLosslessIcon: Boolean = false,
) {
    companion object {
        val Empty = QualityBadge(label = "", shortLabel = "", tier = QualityTier.NONE, showLosslessIcon = false)
    }
}

data class LyricWindow(
    val prev: String = "",
    val current: String = "",
    val next: String = "",
    val next2: String = "",
    val activeIndex: Int = -1,
    val nextChangeDelayMs: Long? = null,
) {
    companion object {
        val Empty = LyricWindow()
    }
}

internal object WidgetFormat {
    private const val MIN_LYRIC_DELAY_MS = 400L
    private const val MAX_LYRIC_DELAY_MS = 5_000L

    fun codecDisplayName(mimeOrCodec: String): String {
        val v = mimeOrCodec.lowercase(Locale.ROOT)
        return when {
            "flac" in v -> "FLAC"
            "alac" in v -> "ALAC"
            "wav" in v || "pcm" in v -> "WAV"
            "mp4a" in v || "aac" in v || "m4a" in v -> "AAC"
            "opus" in v -> "Opus"
            "vorbis" in v || "ogg" in v -> "Ogg"
            "mpeg" in v || "mp3" in v -> "MP3"
            else -> mimeOrCodec.substringBefore(';').substringAfter('/').trim().uppercase(Locale.ROOT)
                .takeIf { it.isNotBlank() && it.length <= 8 } ?: ""
        }
    }

    fun formatSampleRateKhz(hz: Int): String {
        if (hz <= 0) return ""
        return if (hz % 1000 == 0) "${hz / 1000} kHz" else "%.1f kHz".format(Locale.ROOT, hz / 1000.0)
    }

    fun classifyExtensionQuality(
        codec: String?,
        mimeType: String?,
        bitDepth: Int?,
        sampleRate: Int?,
        source: String?,
        hasManifest: Boolean = false,
    ): QualityBadge {
        val c = codec.orEmpty()
        val m = mimeType.orEmpty()
        val s = source.orEmpty()
        val displayCodec = codecDisplayName(c.ifBlank { m })
        val isLossless = hasManifest ||
            c.contains("flac", ignoreCase = true) ||
            c.contains("alac", ignoreCase = true) ||
            c.contains("wav", ignoreCase = true) ||
            m.contains("flac", ignoreCase = true) ||
            m.contains("alac", ignoreCase = true) ||
            s.contains("flac", ignoreCase = true) ||
            s.contains("alac", ignoreCase = true) ||
            s.contains("lossless", ignoreCase = true)

        if (isLossless) {
            val isHiRes = (bitDepth ?: 0) > 16 ||
                (sampleRate ?: 0) > 48_000 ||
                s.contains("24-bit", ignoreCase = true) ||
                s.contains("88.2 kHz", ignoreCase = true) ||
                s.contains("96 kHz", ignoreCase = true) ||
                s.contains("192 kHz", ignoreCase = true)
            val detail = listOfNotNull(
                displayCodec.ifBlank { null },
                bitDepth?.takeIf { it > 0 }?.let { "$it-bit" },
                sampleRate?.takeIf { it > 0 }?.let(::formatSampleRateKhz)?.ifBlank { null },
            ).joinToString(" · ")
            return if (isHiRes) {
                QualityBadge(
                    label = if (detail.isNotBlank()) "Hi-Res · $detail" else "Hi-Res Lossless",
                    shortLabel = "Hi-Res",
                    tier = QualityTier.HI_RES,
                    showLosslessIcon = true,
                )
            } else {
                QualityBadge(
                    label = if (detail.isNotBlank()) "Lossless · $detail" else "Lossless",
                    shortLabel = "Lossless",
                    tier = QualityTier.LOSSLESS,
                    showLosslessIcon = true,
                )
            }
        }

        if (s.equals("Lossy", ignoreCase = true)) {
            val label = if (displayCodec.isNotBlank()) "Lossy · $displayCodec" else "Lossy"
            return QualityBadge(
                label = label,
                shortLabel = displayCodec.ifBlank { "Lossy" },
                tier = QualityTier.STANDARD,
                showLosslessIcon = false,
            )
        }

        val label = listOfNotNull(
            displayCodec.ifBlank { null },
            sampleRate?.takeIf { it > 0 }?.let(::formatSampleRateKhz)?.ifBlank { null },
        ).joinToString(" · ").ifBlank { s.ifBlank { "Very High" } }

        return QualityBadge(
            label = label,
            shortLabel = displayCodec.ifBlank { "HQ" },
            tier = QualityTier.HIGH,
            showLosslessIcon = false,
        )
    }

    fun classifyLocalFormatQuality(
        mimeType: String?,
        codec: String?,
        bitrateBps: Int,
        sampleRate: Int,
        fileExt: String?,
        downloadedLabel: String = "Offline",
    ): QualityBadge {
        val ext = fileExt?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val displayCodec = codecDisplayName(codec?.ifBlank { null } ?: mimeType?.ifBlank { null } ?: ext)
        val kbps = if (bitrateBps > 0) bitrateBps / 1000 else 0
        val isLossless = displayCodec == "FLAC" || displayCodec == "ALAC" || displayCodec == "WAV"
        val isHiRes = isLossless && sampleRate > 48_000
        val rate = formatSampleRateKhz(sampleRate)
        val detail = listOfNotNull(
            displayCodec.ifBlank { null },
            if (isLossless) rate.ifBlank { null } else kbps.takeIf { it > 0 }?.let { "$it kbps" },
        ).joinToString(" · ")
        val tier = when {
            isHiRes -> QualityTier.HI_RES
            isLossless -> QualityTier.LOSSLESS
            kbps >= 250 -> QualityTier.HIGH
            detail.isNotBlank() -> QualityTier.STANDARD
            else -> QualityTier.STANDARD
        }
        val shortLabel = when {
            isHiRes -> "Hi-Res"
            isLossless -> "Lossless"
            kbps > 0 -> "${kbps}k"
            displayCodec.isNotBlank() -> displayCodec
            else -> downloadedLabel
        }
        return QualityBadge(
            label = detail.ifBlank { downloadedLabel },
            shortLabel = shortLabel,
            tier = tier,
            showLosslessIcon = isLossless,
        )
    }

    fun classifySpotifyQuality(bitrateBps: Int, mime: String?): QualityBadge {
        if (bitrateBps <= 0 && mime.isNullOrBlank()) return QualityBadge.Empty
        val kbps = if (bitrateBps > 0) bitrateBps / 1000 else 0
        val codec = mime?.let(::codecDisplayName).orEmpty()
        val detail = listOfNotNull(
            codec.ifBlank { null },
            kbps.takeIf { it > 0 }?.let { "$it kbps" },
        ).joinToString(" · ")
        val isHigh = kbps >= 250
        val shortLabel = when {
            kbps > 0 -> "${kbps}k"
            codec.isNotBlank() -> codec
            else -> "HQ"
        }
        return QualityBadge(
            label = detail.ifBlank { "Spotify" },
            shortLabel = shortLabel,
            tier = if (isHigh) QualityTier.HIGH else QualityTier.STANDARD,
            showLosslessIcon = false,
        )
    }

    fun activeLyricWindow(lines: List<LyricLine>, synced: Boolean, positionMs: Long): LyricWindow {
        if (lines.isEmpty()) return LyricWindow.Empty
        if (!synced) {
            val nonBlank = lines.map { it.text.trim() }.filter { it.isNotBlank() }
            if (nonBlank.isEmpty()) return LyricWindow.Empty
            return LyricWindow(
                prev = "",
                current = nonBlank[0],
                next = nonBlank.getOrElse(1) { "" },
                next2 = nonBlank.getOrElse(2) { "" },
                activeIndex = 0,
                nextChangeDelayMs = null,
            )
        }
        val pos = positionMs.coerceAtLeast(0L)
        var idx = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= pos) idx = i else break
        }
        val nextIdx = (idx + 1).takeIf { it in lines.indices }
        val delay = nextIdx?.let { (lines[it].timeMs - pos).coerceIn(MIN_LYRIC_DELAY_MS, MAX_LYRIC_DELAY_MS) }

        fun textAt(i: Int): String = lines.getOrNull(i)?.text?.trim().orEmpty()

        val activeText = if (idx >= 0) textAt(idx) else ""
        // Before the first timed line, show upcoming line cleanly as preview instead of blank.
        return if (idx < 0) {
            LyricWindow(
                prev = "",
                current = textAt(0),
                next = textAt(1),
                next2 = textAt(2),
                activeIndex = -1,
                nextChangeDelayMs = delay,
            )
        } else {
            LyricWindow(
                prev = textAt(idx - 1),
                current = activeText,
                next = textAt(idx + 1),
                next2 = textAt(idx + 2),
                activeIndex = idx,
                nextChangeDelayMs = delay,
            )
        }
    }

    fun normalizeTrackId(uri: String): String = when {
        uri.startsWith("spotify:track:") -> uri.removePrefix("spotify:track:")
        uri.startsWith("spotify:episode:") -> uri.removePrefix("spotify:episode:")
        uri.startsWith("catalog:") -> uri.removePrefix("catalog:")
        else -> uri
    }

    fun formatTitleWithAlbum(title: String, album: String): String {
        val t = title.trim()
        val a = album.trim()
        return when {
            t.isBlank() -> a
            a.isBlank() || a.equals(t, ignoreCase = true) -> t
            else -> "$t · $a"
        }
    }

    fun formatArtistAndAlbum(artist: String, album: String): String {
        val ar = artist.trim()
        val al = album.trim()
        return when {
            ar.isBlank() -> al
            al.isBlank() || al.equals(ar, ignoreCase = true) -> ar
            else -> "$ar · $al"
        }
    }
}
