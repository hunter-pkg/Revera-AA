package com.music.spotui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import app.myspoti.engine.R
import app.myspoti.host.android.MyspotiRuntime
import com.music.spotui.data.api.LyricsApi
import com.music.spotui.data.entity.Lyrics
import com.music.spotui.data.offline.OfflineStore
import com.music.spotui.data.preferences.WidgetPrefs
import com.music.spotui.di.LocalPlayer
import com.music.spotui.di.SongPlayer
import com.music.spotui.extensions.ExtensionAudio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Shared state, cover cache, audio quality resolution, synced lyrics ticker, and click dispatch
 * for IMA's three home screen widgets:
 * - [CompactPlayerWidget] (1×1): album art, song title, play/pause, next.
 * - [QualityLyricsWidget] (2×1): album art, title/album, quality badge, 1-line lyrics, controls.
 * - [DashboardWidget] (4×2): header (song, quality, controls), up next queue, and synced lyrics.
 */
object MusicWidgetHub {
    const val ACTION_PREVIOUS = "app.myspoti.widget.ACTION_PREVIOUS"
    const val ACTION_TOGGLE = "app.myspoti.widget.ACTION_TOGGLE"
    const val ACTION_NEXT = "app.myspoti.widget.ACTION_NEXT"
    const val ACTION_SKIP_UP_NEXT = "app.myspoti.widget.ACTION_SKIP_UP_NEXT"

    private const val COVER_SIZE_PX = 168
    private const val COVER_CORNER_PX = 24f
    private const val NEXT_COVER_SIZE_PX = 96
    private const val NEXT_COVER_CORNER_PX = 16f
    private const val SPOTIFY_QUALITY_RETRIES = 12

    data class UpNextEntry(
        val title: String,
        val artist: String,
        val coverUrl: String?,
        val item: SongPlayer.QueueItem? = null,
    )

    data class Snapshot(
        val uri: String = "",
        val trackId: String = "",
        val title: String = "",
        val artist: String = "",
        val album: String = "",
        val coverUrl: String? = null,
        val playing: Boolean = false,
        val ad: Boolean = false,
        val durationMs: Long = 0L,
        val positionMs: Long = 0L,
        val positionAtElapsedMs: Long = 0L,
        val quality: QualityBadge = QualityBadge.Empty,
        val next: UpNextEntry? = null,
        val next2: UpNextEntry? = null,
        val lyrics: LyricWindow = LyricWindow.Empty,
        val lyricsStatus: LyricsStatus = LyricsStatus.IDLE,
    )

    enum class LyricsStatus { IDLE, LOADING, LOADED, NONE }

    @Volatile private var snapshot = Snapshot()
    @Volatile private var currentCover: Bitmap? = null
    @Volatile private var currentCoverUrl: String? = null
    @Volatile private var nextCover: Bitmap? = null
    @Volatile private var nextCoverUrl: String? = null
    @Volatile private var cachedLyricsKey: String = ""
    @Volatile private var cachedLyrics: Lyrics? = null
    @Volatile private var qualityUri: String = ""
    @Volatile private var appRef: Context? = null

    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    private val http by lazy { OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build() }

    private var lyricsJob: Job? = null
    @Volatile private var lyricsJobKey: String = ""
    private var tickerJob: Job? = null
    private var qualityJob: Job? = null
    private var currentCoverJob: Job? = null
    private var nextCoverJob: Job? = null
    @Volatile private var currentCoverLoadingUrl: String? = null
    @Volatile private var nextCoverLoadingUrl: String? = null
    @Volatile private var appVisible = false
    @Volatile private var screenReceiverRegistered = false
    private val screenOnReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_ON) {
                val app = appRef ?: context.applicationContext
                if (snapshot.playing && hasLyricsWidget(app)) syncTicker(app)
            }
        }
    }
    private fun ensureScreenOnReceiver(app: Context) {
        if (screenReceiverRegistered) return
        synchronized(this) {
            if (screenReceiverRegistered) return
            runCatching {
                val filter = android.content.IntentFilter(Intent.ACTION_SCREEN_ON)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    app.registerReceiver(screenOnReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    app.registerReceiver(screenOnReceiver, filter)
                }
                screenReceiverRegistered = true
            }
        }
    }
    private fun unregisterScreenOnReceiver(app: Context) {
        if (!screenReceiverRegistered) return
        synchronized(this) {
            if (!screenReceiverRegistered) return
            runCatching { app.unregisterReceiver(screenOnReceiver) }
            screenReceiverRegistered = false
        }
    }

    fun setAppVisible(context: Context, visible: Boolean) {
        val app = context.applicationContext
        appRef = app
        if (appVisible == visible) return
        appVisible = visible
        if (visible) {
            stopTicker()
        } else if (snapshot.playing && hasLyricsWidget(app)) {
            val cur = snapshot
            val lyr = activeSyncedLyrics(cur)
            if (WidgetPrefs.showLyrics && lyr != null) {
                val win = WidgetFormat.activeLyricWindow(lyr.lines, true, estimatedPositionMs(cur))
                if (win.activeIndex != cur.lyrics.activeIndex || win.current != cur.lyrics.current) {
                    snapshot = cur.copy(lyrics = win, lyricsStatus = LyricsStatus.LOADED)
                    renderQualityWidgets(app)
                }
            }
            syncTicker(app)
        }
    }

    fun markPaused(context: Context) {
        val app = context.applicationContext
        appRef = app
        stopTicker()
        val prev = snapshot
        if (prev.playing) {
            snapshot = prev.copy(
                playing = false,
                positionMs = estimatedPositionMs(prev),
                positionAtElapsedMs = SystemClock.elapsedRealtime(),
            )
        }
        if (hasAnyWidget(app)) renderAll(app)
    }

    fun showRestoredPaused(
        context: Context,
        uri: String,
        title: String,
        artist: String,
        album: String,
        coverUrl: String?,
        durationMs: Long,
        positionMs: Long,
        queueItems: List<SongPlayer.QueueItem>,
    ) {
        val app = context.applicationContext
        appRef = app
        stopTicker()
        val trackId = if (uri.startsWith("spotify:track:")) uri.removePrefix("spotify:track:").substringBefore('?') else ""
        val upNext = queueItems.take(2).map { q ->
            UpNextEntry(
                title = q.song.title,
                artist = q.song.singer,
                coverUrl = q.song.coverUri.ifBlank { null },
                item = q,
            )
        }
        snapshot = Snapshot(
            uri = uri,
            trackId = trackId,
            title = title,
            artist = artist,
            album = album,
            coverUrl = coverUrl,
            playing = false,
            ad = false,
            durationMs = durationMs,
            positionMs = positionMs,
            positionAtElapsedMs = SystemClock.elapsedRealtime(),
            quality = QualityBadge.Empty,
            next = upNext.getOrNull(0),
            next2 = upNext.getOrNull(1),
            lyrics = LyricWindow.Empty,
            lyricsStatus = LyricsStatus.IDLE,
        )
        if (!hasAnyWidget(app)) return
        renderAll(app)
        if (WidgetPrefs.showCover) {
            if (coverUrl != null && coverUrl != currentCoverUrl) fetchCurrentCover(app, coverUrl)
            val nextUrl = upNext.getOrNull(0)?.coverUrl
            if (nextUrl != null && nextUrl != nextCoverUrl && hasDashboardWidget(app)) fetchNextCover(app, nextUrl)
        }
    }

    fun currentSnapshot(): Snapshot = snapshot
    fun currentCoverBitmap(): Bitmap? = currentCover.takeIf { currentCoverUrl == snapshot.coverUrl }
    fun nextCoverBitmap(): Bitmap? = nextCover.takeIf { nextCoverUrl == snapshot.next?.coverUrl }

    internal interface Controls {
        fun isPlaying(): Boolean
        fun play()
        fun pause()
        fun next()
        fun previous()
        fun skipTo(item: SongPlayer.QueueItem)
    }

    internal var controls: Controls = object : Controls {
        override fun isPlaying(): Boolean = SongPlayer.isPlaying()
        override fun play() = SongPlayer.play(by = "widget")
        override fun pause() = SongPlayer.pause(by = "widget")
        override fun next() = SongPlayer.next(by = "widget")
        override fun previous() = SongPlayer.previous(by = "widget")
        override fun skipTo(item: SongPlayer.QueueItem) = SongPlayer.skipTo(item)
    }

    fun handleAction(context: Context, intent: Intent): Boolean {
        return when (intent.action) {
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                forceRefresh(context)
                true
            }
            ACTION_PREVIOUS -> {
                controls.previous()
                true
            }
            ACTION_TOGGLE -> {
                val nowPlaying = controls.isPlaying()
                if (nowPlaying) controls.pause() else controls.play()
                // Optimistic toggle so the button icon reacts immediately.
                val prev = snapshot
                if (prev.playing == nowPlaying) {
                    val pos = estimatedPositionMs(prev)
                    snapshot = prev.copy(
                        playing = !nowPlaying,
                        positionMs = pos,
                        positionAtElapsedMs = SystemClock.elapsedRealtime(),
                    )
                    renderAll(context.applicationContext)
                    syncTicker(context.applicationContext)
                }
                true
            }
            ACTION_NEXT -> {
                controls.next()
                true
            }
            ACTION_SKIP_UP_NEXT -> {
                val target = snapshot.next?.item
                if (target != null) controls.skipTo(target) else controls.next()
                true
            }
            else -> false
        }
    }

    internal fun setSnapshotForTest(s: Snapshot) {
        snapshot = s
    }

    /** Called from [SongPlayer.pushNotification] whenever track metadata, state, or position changes. */
    fun update(
        context: Context,
        uri: String,
        title: String,
        artist: String,
        album: String,
        coverUrl: String?,
        playing: Boolean,
        ad: Boolean,
        durationMs: Long,
        positionMs: Long,
        queueItems: List<SongPlayer.QueueItem>,
    ) {
        val app = context.applicationContext
        appRef = app

        val prev = snapshot
        val trackChanged = uri != prev.uri || title != prev.title || artist != prev.artist
        val seekJumped = !trackChanged && kotlin.math.abs(positionMs - estimatedPositionMs(prev)) > 2_000L
        val trackId = if (ad) "" else WidgetFormat.normalizeTrackId(uri)
        val upNext = if (ad) emptyList() else queueItems.take(2).map { q ->
            UpNextEntry(
                title = q.song.title,
                artist = q.song.singer,
                coverUrl = q.song.coverUri.ifBlank { null },
                item = q,
            )
        }
        val next1 = upNext.getOrNull(0)
        val next2 = upNext.getOrNull(1)

        val immediateQuality = if (ad) {
            QualityBadge.Empty
        } else {
            resolveImmediateQuality(app) ?: if (!trackChanged) prev.quality else QualityBadge.Empty
        }

        val trackKey = if (ad) "" else lyricsTrackKey(trackId, title, artist, album, durationMs)
        val hasCachedLyrics = !ad && trackKey.isNotBlank() && cachedLyricsKey == trackKey
        val activeLyrics = if (hasCachedLyrics) cachedLyrics else null
        val lyricWindow = if (activeLyrics != null) {
            WidgetFormat.activeLyricWindow(activeLyrics.lines, activeLyrics.synced, positionMs)
        } else {
            LyricWindow.Empty
        }
        val lyricsStatus = when {
            ad || title.isBlank() -> LyricsStatus.IDLE
            activeLyrics != null -> if (activeLyrics.isEmpty) LyricsStatus.NONE else LyricsStatus.LOADED
            !trackChanged -> prev.lyricsStatus
            else -> LyricsStatus.LOADING
        }

        val nextState = Snapshot(
            uri = uri,
            trackId = trackId,
            title = title,
            artist = artist,
            album = album,
            coverUrl = coverUrl,
            playing = playing,
            ad = ad,
            durationMs = durationMs,
            positionMs = positionMs,
            positionAtElapsedMs = SystemClock.elapsedRealtime(),
            quality = immediateQuality,
            next = next1,
            next2 = next2,
            lyrics = lyricWindow,
            lyricsStatus = lyricsStatus,
        )

        val changedVisually = trackChanged ||
            prev.playing != nextState.playing ||
            prev.ad != nextState.ad ||
            prev.album != nextState.album ||
            prev.coverUrl != nextState.coverUrl ||
            prev.quality != nextState.quality ||
            prev.next?.title != nextState.next?.title ||
            prev.next?.artist != nextState.next?.artist ||
            prev.next?.coverUrl != nextState.next?.coverUrl ||
            prev.next2?.title != nextState.next2?.title ||
            prev.lyrics.current != nextState.lyrics.current ||
            prev.lyrics.prev != nextState.lyrics.prev ||
            prev.lyrics.next != nextState.lyrics.next ||
            prev.lyricsStatus != nextState.lyricsStatus

        snapshot = nextState

        if (!hasAnyWidget(app)) {
            stopTicker()
            return
        }

        if (changedVisually) renderAll(app)

        // Cover art fetches.
        if (WidgetPrefs.showCover) {
            if (coverUrl != null && coverUrl != currentCoverUrl) fetchCurrentCover(app, coverUrl)
            val nextUrl = next1?.coverUrl
            if (nextUrl != null && nextUrl != nextCoverUrl && hasDashboardWidget(app)) fetchNextCover(app, nextUrl)
        }

        // Quality metadata probe for Spotify Web Player (async, retries until stream info arrives).
        if (!ad && uri.isNotBlank() && !LocalPlayer.active.value && (trackChanged || qualityUri != uri)) {
            qualityUri = uri
            fetchSpotifyQuality(app, uri)
        } else if (LocalPlayer.active.value) {
            qualityJob?.cancel()
            qualityUri = uri
        }

        // Lyrics fetch only when enabled and a lyrics-capable widget (2x1 or 4x2) is placed.
        if (WidgetPrefs.showLyrics && !ad && title.isNotBlank() && hasLyricsWidget(app)) {
            if (trackChanged || cachedLyricsKey != trackKey) {
                fetchLyrics(app, trackId, title, artist, album, durationMs, coverUrl.orEmpty(), trackKey)
            }
        }
        if (trackChanged || seekJumped) stopTicker()
        syncTicker(app)
    }

    /** Called when SongPlayer's queue changes without a track change (e.g. user adds/reorders queue). */
    fun onQueueChanged(queueItems: List<SongPlayer.QueueItem>) {
        val app = appRef ?: return
        val prev = snapshot
        if (prev.ad) return
        val upNext = queueItems.take(2).map { q ->
            UpNextEntry(
                title = q.song.title,
                artist = q.song.singer,
                coverUrl = q.song.coverUri.ifBlank { null },
                item = q,
            )
        }
        val next1 = upNext.getOrNull(0)
        val next2 = upNext.getOrNull(1)
        if (prev.next?.title == next1?.title &&
            prev.next?.artist == next1?.artist &&
            prev.next?.coverUrl == next1?.coverUrl &&
            prev.next2?.title == next2?.title
        ) return

        snapshot = prev.copy(next = next1, next2 = next2)
        if (!hasDashboardWidget(app)) return
        renderDashboardOnly(app)
        val nextUrl = next1?.coverUrl
        if (WidgetPrefs.showCover && nextUrl != null && nextUrl != nextCoverUrl) fetchNextCover(app, nextUrl)
    }

    /** Called when [ExtensionAudio] receives stream metadata for the current track. */
    fun refreshQuality() {
        val app = appRef ?: return
        scope.launch {
            if (!hasAnyWidget(app)) return@launch
            val prev = snapshot
            if (prev.ad) return@launch
            val updated = resolveImmediateQuality(app) ?: return@launch
            if (updated == prev.quality) return@launch
            snapshot = prev.copy(quality = updated)
            renderQualityWidgets(app)
        }
    }

    /** Called by any widget provider on `onUpdate` / `onEnabled`. */
    fun onWidgetUpdated(context: Context) {
        val app = context.applicationContext
        appRef = app
        val s = snapshot
        renderAll(app)
        if (WidgetPrefs.showCover) {
            if (s.coverUrl != null && s.coverUrl != currentCoverUrl) fetchCurrentCover(app, s.coverUrl)
            val nextUrl = s.next?.coverUrl
            if (nextUrl != null && nextUrl != nextCoverUrl && hasDashboardWidget(app)) fetchNextCover(app, nextUrl)
        }
        if (WidgetPrefs.showLyrics && !s.ad && s.title.isNotBlank() && hasLyricsWidget(app)) {
            val key = lyricsTrackKey(s.trackId, s.title, s.artist, s.album, s.durationMs)
            if (cachedLyricsKey != key) {
                fetchLyrics(app, s.trackId, s.title, s.artist, s.album, s.durationMs, s.coverUrl.orEmpty(), key)
            }
        }
        syncTicker(app)
    }

    fun onWidgetRemoved(context: Context) {
        val app = context.applicationContext
        if (!hasLyricsWidget(app)) {
            stopTicker()
            unregisterScreenOnReceiver(app)
        }
        if (!hasAnyWidget(app)) {
            qualityJob?.cancel()
            lyricsJob?.cancel()
            lyricsJobKey = ""
        }
    }

    private fun resolveImmediateQuality(context: Context): QualityBadge? = runCatching {
        if (SongPlayer.routing) {
            return@runCatching QualityBadge(
                label = context.getString(R.string.player_badge_lossless),
                shortLabel = "Lossless",
                tier = QualityTier.LOSSLESS,
                showLosslessIcon = true,
            )
        }
        if (!LocalPlayer.active.value) return@runCatching null
        val localTrack = LocalPlayer.current() ?: return@runCatching null
        if (localTrack.uri.scheme == ExtensionAudio.SCHEME) {
            val trackId = localTrack.uri.lastPathSegment.orEmpty()
            val stream = ExtensionAudio.streamOf(trackId) ?: return@runCatching QualityBadge(
                label = context.getString(R.string.player_badge_lossless),
                shortLabel = "Lossless",
                tier = QualityTier.LOSSLESS,
                showLosslessIcon = true,
            )
            return@runCatching WidgetFormat.classifyExtensionQuality(
                codec = stream.codec,
                mimeType = stream.mimeType,
                bitDepth = stream.bitDepth,
                sampleRate = stream.sampleRate,
                source = stream.source,
                hasManifest = stream.manifest != null,
            )
        }
        val fmt = if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            runCatching { LocalPlayer.audioFormat() }.getOrNull()
        } else null
        val offline = OfflineStore.byLocalId(localTrack.id)
        val ext = offline?.file?.substringAfterLast('.', "")
            ?: localTrack.uri.lastPathSegment?.substringAfterLast('.', "")
        val bps = fmt?.bitrate?.takeIf { it > 0 } ?: fmt?.averageBitrate?.takeIf { it > 0 } ?: 0
        WidgetFormat.classifyLocalFormatQuality(
            mimeType = fmt?.sampleMimeType,
            codec = fmt?.codecs,
            bitrateBps = bps,
            sampleRate = fmt?.sampleRate ?: 0,
            fileExt = ext,
            downloadedLabel = context.getString(R.string.player_source_downloaded),
        )
    }.getOrNull()

    private fun fetchSpotifyQuality(app: Context, uri: String) {
        qualityJob?.cancel()
        qualityJob = scope.launch {
            if (SongPlayer.activeDevice.value != null) return@launch
            repeat(SPOTIFY_QUALITY_RETRIES) { i ->
                delay(if (i == 0) 1500L else 2000L)
                if (snapshot.uri != uri || LocalPlayer.active.value) return@launch
                val (bitrate, mime) = try {
                    withContext(Dispatchers.IO) { MyspotiRuntime.spotify.player.audioInfo(uri) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    0 to ""
                }
                if (bitrate > 0 && mime.isNotBlank()) {
                    val badge = WidgetFormat.classifySpotifyQuality(bitrate, mime)
                    if (snapshot.uri == uri && snapshot.quality != badge) {
                        snapshot = snapshot.copy(quality = badge)
                        renderQualityWidgets(app)
                    }
                    return@launch
                }
            }
        }
    }

    private fun lyricsTrackKey(
        trackId: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
    ): String = LyricsApi.Track(
        trackId = trackId,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
    ).key

    private fun activeSyncedLyrics(s: Snapshot): Lyrics? {
        if (s.ad || s.title.isBlank()) return null
        val key = lyricsTrackKey(s.trackId, s.title, s.artist, s.album, s.durationMs)
        if (cachedLyricsKey != key) return null
        return cachedLyrics?.takeIf { it.synced && it.lines.isNotEmpty() }
    }

    private fun fetchLyrics(
        app: Context,
        trackId: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        coverUrl: String,
        trackKey: String,
    ) {
        if (lyricsJob?.isActive == true && lyricsJobKey == trackKey) return
        lyricsJob?.cancel()
        lyricsJobKey = trackKey
        val track = LyricsApi.Track(
            trackId = trackId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            coverUrl = coverUrl,
        )
        val cached = LyricsApi.cached(track)
        if (cached != null) {
            applyLyrics(app, trackKey, cached)
            if (LyricsApi.settled(track)) {
                lyricsJobKey = ""
                return
            }
        }
        lyricsJob = scope.launch {
            try {
                val fetched = try {
                    withContext(Dispatchers.IO) {
                        LyricsApi.fetch(track)?.let { LyricsApi.cached(track) ?: it }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
                val cur = snapshot
                val curKey = lyricsTrackKey(cur.trackId, cur.title, cur.artist, cur.album, cur.durationMs)
                if (curKey != trackKey) return@launch
                applyLyrics(app, trackKey, fetched)
            } finally {
                if (lyricsJobKey == trackKey) lyricsJobKey = ""
            }
        }
    }

    private fun applyLyrics(app: Context, trackKey: String, lyrics: Lyrics?) {
        cachedLyricsKey = trackKey
        cachedLyrics = lyrics
        val cur = snapshot
        val pos = estimatedPositionMs(cur)
        val window = if (lyrics != null && !lyrics.isEmpty) {
            WidgetFormat.activeLyricWindow(lyrics.lines, lyrics.synced, pos)
        } else {
            LyricWindow.Empty
        }
        val status = if (lyrics == null || lyrics.isEmpty) LyricsStatus.NONE else LyricsStatus.LOADED
        if (cur.lyrics != window || cur.lyricsStatus != status) {
            snapshot = cur.copy(lyrics = window, lyricsStatus = status)
            renderQualityWidgets(app)
        }
        syncTicker(app)
    }

    private fun syncTicker(app: Context) {
        val s = snapshot
        val lyrics = activeSyncedLyrics(s)
        val shouldTick = !appVisible &&
            WidgetPrefs.showLyrics &&
            s.playing &&
            lyrics != null &&
            hasLyricsWidget(app)

        if (!shouldTick) {
            stopTicker()
            return
        }
        val initialPm = app.getSystemService(android.os.PowerManager::class.java)
        if (initialPm != null && !initialPm.isInteractive) {
            ensureScreenOnReceiver(app)
            stopTicker()
            return
        }
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (true) {
                val cur = snapshot
                val lyr = activeSyncedLyrics(cur)
                if (appVisible || !cur.playing || lyr == null || !hasLyricsWidget(app)) break
                val pm = app.getSystemService(android.os.PowerManager::class.java)
                if (pm != null && !pm.isInteractive) {
                    ensureScreenOnReceiver(app)
                    break
                }
                val pos = estimatedPositionMs(cur)
                val win = WidgetFormat.activeLyricWindow(lyr.lines, true, pos)
                if (win.activeIndex != cur.lyrics.activeIndex || win.current != cur.lyrics.current) {
                    snapshot = cur.copy(lyrics = win, lyricsStatus = LyricsStatus.LOADED)
                    renderQualityWidgets(app)
                }
                val sleepMs = win.nextChangeDelayMs ?: break
                delay(sleepMs.coerceAtLeast(1_500L))
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun estimatedPositionMs(s: Snapshot): Long {
        if (!s.playing || s.positionAtElapsedMs <= 0L) return s.positionMs
        val delta = (SystemClock.elapsedRealtime() - s.positionAtElapsedMs).coerceAtLeast(0L)
        val raw = s.positionMs + delta
        return if (s.durationMs > 0L) raw.coerceAtMost(s.durationMs) else raw
    }

    private fun fetchCurrentCover(app: Context, url: String) {
        if (url == currentCoverUrl || url == currentCoverLoadingUrl) return
        currentCoverLoadingUrl = url
        currentCoverJob?.cancel()
        currentCoverJob = scope.launch {
            try {
                val bmp = withContext(Dispatchers.IO) { downloadRoundedBitmap(url, COVER_SIZE_PX, COVER_CORNER_PX) } ?: return@launch
                if (snapshot.coverUrl != url) return@launch
                currentCover = bmp
                currentCoverUrl = url
                renderAll(app)
            } finally {
                if (currentCoverLoadingUrl == url) currentCoverLoadingUrl = null
            }
        }
    }

    private fun fetchNextCover(app: Context, url: String) {
        if (url == nextCoverUrl || url == nextCoverLoadingUrl) return
        nextCoverLoadingUrl = url
        nextCoverJob?.cancel()
        nextCoverJob = scope.launch {
            try {
                val bmp = withContext(Dispatchers.IO) { downloadRoundedBitmap(url, NEXT_COVER_SIZE_PX, NEXT_COVER_CORNER_PX) } ?: return@launch
                if (snapshot.next?.coverUrl != url) return@launch
                nextCover = bmp
                nextCoverUrl = url
                renderDashboardOnly(app)
            } finally {
                if (nextCoverLoadingUrl == url) nextCoverLoadingUrl = null
            }
        }
    }

    private fun downloadRoundedBitmap(url: String, sizePx: Int, radiusPx: Float): Bitmap? = runCatching {
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) return@use null
            val raw = BitmapFactory.decodeStream(r.body.byteStream()) ?: return@use null
            val out = roundCenterCrop(raw, sizePx, radiusPx)
            if (out !== raw) raw.recycle()
            out
        }
    }.getOrNull()

    private fun roundCenterCrop(src: Bitmap, sizePx: Int, radiusPx: Float): Bitmap {
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = maxOf(sizePx.toFloat() / src.width, sizePx.toFloat() / src.height)
        val dx = (sizePx - src.width * scale) * 0.5f
        val dy = (sizePx - src.height * scale) * 0.5f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        shader.setLocalMatrix(matrix)
        paint.shader = shader
        canvas.drawRoundRect(RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()), radiusPx, radiusPx, paint)
        return output
    }

    private fun hasAnyWidget(context: Context): Boolean {
        val mgr = AppWidgetManager.getInstance(context)
        return idsOf(mgr, context, CompactPlayerWidget::class.java).isNotEmpty() ||
            idsOf(mgr, context, QualityLyricsWidget::class.java).isNotEmpty() ||
            idsOf(mgr, context, DashboardWidget::class.java).isNotEmpty()
    }

    private fun hasLyricsWidget(context: Context): Boolean {
        val mgr = AppWidgetManager.getInstance(context)
        return idsOf(mgr, context, QualityLyricsWidget::class.java).isNotEmpty() ||
            idsOf(mgr, context, DashboardWidget::class.java).isNotEmpty()
    }

    private fun hasDashboardWidget(context: Context): Boolean {
        val mgr = AppWidgetManager.getInstance(context)
        return idsOf(mgr, context, DashboardWidget::class.java).isNotEmpty()
    }

    private fun idsOf(mgr: AppWidgetManager, context: Context, cls: Class<*>): IntArray =
        mgr.getAppWidgetIds(ComponentName(context, cls))

    internal fun renderAll(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        val compactIds = idsOf(mgr, context, CompactPlayerWidget::class.java)
        if (compactIds.isNotEmpty()) CompactPlayerWidget.render(context, mgr, compactIds)
        val barIds = idsOf(mgr, context, QualityLyricsWidget::class.java)
        if (barIds.isNotEmpty()) QualityLyricsWidget.render(context, mgr, barIds)
        val dashIds = idsOf(mgr, context, DashboardWidget::class.java)
        if (dashIds.isNotEmpty()) DashboardWidget.render(context, mgr, dashIds)
    }

    private fun renderQualityWidgets(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        val barIds = idsOf(mgr, context, QualityLyricsWidget::class.java)
        if (barIds.isNotEmpty()) QualityLyricsWidget.render(context, mgr, barIds)
        val dashIds = idsOf(mgr, context, DashboardWidget::class.java)
        if (dashIds.isNotEmpty()) DashboardWidget.render(context, mgr, dashIds)
    }

    private fun renderDashboardOnly(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        val dashIds = idsOf(mgr, context, DashboardWidget::class.java)
        if (dashIds.isNotEmpty()) DashboardWidget.render(context, mgr, dashIds)
    }

    internal fun bindQualityBadge(
        views: RemoteViews,
        badge: QualityBadge,
        containerId: Int,
        iconId: Int,
        textId: Int,
        compact: Boolean,
    ) {
        val text = if (compact) badge.shortLabel else badge.label
        if (!WidgetPrefs.showQuality || text.isBlank() || badge.tier == QualityTier.NONE) {
            views.setViewVisibility(containerId, View.GONE)
            return
        }
        views.setViewVisibility(containerId, View.VISIBLE)
        views.setTextViewText(textId, text)
        val (bgRes, fgColor) = when (badge.tier) {
            QualityTier.HI_RES -> R.drawable.widget_quality_badge_hires to 0xFFFCD34D.toInt()
            QualityTier.LOSSLESS -> R.drawable.widget_quality_badge_lossless to 0xFF7DD3FC.toInt()
            QualityTier.HIGH -> R.drawable.widget_quality_badge_high to 0xFF6EE7B7.toInt()
            else -> R.drawable.widget_quality_badge_default to 0xFFE4E4E7.toInt()
        }
        views.setInt(containerId, "setBackgroundResource", bgRes)
        views.setTextColor(textId, fgColor)
        if (badge.showLosslessIcon) {
            views.setViewVisibility(iconId, View.VISIBLE)
            views.setImageViewResource(iconId, R.drawable.ic_bc_lossless)
            views.setInt(iconId, "setColorFilter", fgColor)
        } else {
            views.setViewVisibility(iconId, View.GONE)
        }
    }

    internal fun playPauseIcon(playing: Boolean): Int =
        if (playing) app.myspoti.host.android.R.drawable.msp_ic_pause
        else app.myspoti.host.android.R.drawable.msp_ic_play

    internal fun broadcastIntent(context: Context, cls: Class<*>, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, cls).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    internal fun openAppIntent(context: Context, requestCode: Int): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(
            context,
            requestCode,
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    internal fun lyricLineOrFallback(context: Context, s: Snapshot): String = when {
        s.ad -> context.getString(R.string.widget_lyrics_ad)
        s.lyrics.current.isNotBlank() -> s.lyrics.current
        s.lyricsStatus == LyricsStatus.LOADING -> context.getString(R.string.widget_lyrics_loading)
        s.title.isBlank() -> context.getString(R.string.widget_lyrics_empty)
        else -> context.getString(R.string.widget_lyrics_none)
    }

    /** Re-renders all placed widgets and updates lyrics ticker/fetches when a setting changes. */
    fun onPrefsChanged(context: Context) {
        val app = context.applicationContext
        appRef = app
        if (WidgetPrefs.showCover && snapshot.coverUrl != null && snapshot.coverUrl != currentCoverUrl) {
            fetchCurrentCover(app, snapshot.coverUrl!!)
        }
        if (WidgetPrefs.showCover && hasDashboardWidget(app)) {
            snapshot.next?.coverUrl?.takeIf { it != nextCoverUrl }?.let { fetchNextCover(app, it) }
        }
        if (!WidgetPrefs.showLyrics) {
            stopTicker()
            lyricsJob?.cancel()
        } else if (!snapshot.ad && snapshot.title.isNotBlank() && hasLyricsWidget(app)) {
            val s = snapshot
            val key = lyricsTrackKey(s.trackId, s.title, s.artist, s.album, s.durationMs)
            if (cachedLyricsKey != key) {
                fetchLyrics(app, s.trackId, s.title, s.artist, s.album, s.durationMs, s.coverUrl.orEmpty(), key)
            }
        }
        renderAll(app)
        syncTicker(app)
    }

    /** Re-reads quality, covers, lyrics, and redraws all placed widgets right now. */
    fun forceRefresh(context: Context) {
        val app = context.applicationContext
        appRef = app
        val prev = snapshot
        val updatedQuality = if (prev.ad) QualityBadge.Empty else resolveImmediateQuality(app) ?: prev.quality
        snapshot = prev.copy(quality = updatedQuality)
        currentCoverUrl = null
        nextCoverUrl = null
        currentCoverLoadingUrl = null
        nextCoverLoadingUrl = null
        cachedLyricsKey = ""
        onPrefsChanged(app)
    }

    /** Asks the launcher to pin [cls] to the home screen; returns false if unsupported. */
    fun requestPin(context: Context, cls: Class<*>): Boolean {
        val mgr = AppWidgetManager.getInstance(context)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        return runCatching { mgr.requestPinAppWidget(ComponentName(context, cls), null, null) }.getOrDefault(false)
    }
}
