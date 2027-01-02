package com.music.spotui.di

import android.net.Uri
import app.myspoti.host.android.PlaybackService
import app.myspoti.power.EnergySettings
import com.music.spotui.cache.BackgroundBudget
import com.music.spotui.cache.PrefetchCandidate
import com.music.spotui.cache.PrefetchPolicy
import com.music.spotui.cache.QueuePrefetcher
import com.music.spotui.cache.ResolvedPrefetchStream
import com.music.spotui.cache.ThermalGuard
import com.music.spotui.cast.CastPlayback
import com.music.spotui.data.AppStorage
import com.music.spotui.data.DataSaver
import com.music.spotui.data.local.LocalTrack
import com.music.spotui.data.offline.DashLive
import com.music.spotui.data.offline.ExtStreamCache
import com.music.spotui.data.offline.OfflineDownloader
import com.music.spotui.data.offline.OfflineStore
import com.music.spotui.data.offline.StreamHead
import com.music.spotui.data.preferences.HiddenSongs
import com.music.spotui.data.preferences.AutoLosslessPref
import com.music.spotui.data.preferences.LosslessWifiPref
import com.music.spotui.data.preferences.PrefetchMode
import com.music.spotui.data.preferences.PrefetchPref
import com.music.spotui.data.preferences.YtmAudioSourcePref
import com.music.spotui.extensions.ExtensionAudio
import com.music.spotui.extensions.Extensions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Production binding between [LocalPlayer] and [QueuePrefetcher].
 * Keeps multi-track lookahead isolated from [LocalPlayer]'s media timeline plumbing.
 */
internal object LocalQueuePrefetch {
    private const val HEAD_KEEP_MS = 10 * 60_000L
    private const val COLD_START_QUIET_MS = 6_000L
    private val startedAtMs by lazy {
        runCatching { android.os.Process.getStartElapsedRealtime() }
            .getOrElse { android.os.SystemClock.elapsedRealtime() }
    }
    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private val coldStartLock = Any()
    private var pendingColdStart: Runnable? = null

    private fun cancelColdStart() {
        synchronized(coldStartLock) {
            pendingColdStart?.let(mainHandler::removeCallbacks)
            pendingColdStart = null
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val thermalGuard by lazy { ThermalGuard.fromContext(Graph.app) }
    private val budget = BackgroundBudget()

    private val prefetcher by lazy {
        QueuePrefetcher(
            scope = scope,
            thermalGuard = thermalGuard,
            budget = budget,
            policyProvider = ::currentPolicy,
            resolveStream = ::resolveStream,
            warmDash = ::warmDash,
            warmHead = ::warmHead,
            cacheBody = ::cacheBody,
            onNetworkLoad = { PlaybackService.noteNetworkLoad() },
            steadyDelayMs = 80L,
            rapidSkipDelayMs = 350L,
        )
    }

    fun schedule(
        tracks: List<LocalTrack>,
        currentIndex: Int,
        repeatMode: Int,
        remainingCurrentMs: Long,
        forceRestart: Boolean = false,
    ) {
        cancelColdStart()
        val quietLeft = COLD_START_QUIET_MS - (android.os.SystemClock.elapsedRealtime() - startedAtMs)
        if (!forceRestart && quietLeft > 500L && remainingCurrentMs > quietLeft + 15_000L) {
            val deferred = object : Runnable {
                override fun run() {
                    synchronized(coldStartLock) {
                        if (pendingColdStart !== this) return
                        pendingColdStart = null
                    }
                    if (!LocalPlayer.active.value || CastPlayback.active) return
                    scheduleNow(tracks, currentIndex, repeatMode, (remainingCurrentMs - quietLeft).coerceAtLeast(0L), forceRestart = false)
                }
            }
            synchronized(coldStartLock) {
                pendingColdStart = deferred
                mainHandler.postDelayed(deferred, quietLeft)
            }
            return
        }
        scheduleNow(tracks, currentIndex, repeatMode, remainingCurrentMs, forceRestart)
    }

    private fun scheduleNow(
        tracks: List<LocalTrack>,
        currentIndex: Int,
        repeatMode: Int,
        remainingCurrentMs: Long,
        forceRestart: Boolean,
    ) {
        preloadCovers(tracks, currentIndex)
        val candidates = QueuePrefetcher.selectUpcoming(
            queue = tracks,
            currentIndex = currentIndex,
            depth = PrefetchPref.depth,
            repeatMode = repeatMode,
            remainingCurrentMs = remainingCurrentMs,
            isHidden = { HiddenSongs.isHidden(LocalPlayer.spotifyIdOf(it)) },
            toCandidate = { track, waitMs ->
                if (track.uri.scheme != ExtensionAudio.SCHEME) {
                    null
                } else {
                    val id = track.uri.lastPathSegment.orEmpty()
                    if (id.isBlank()) null else PrefetchCandidate(id, track.uri.toString(), waitMs)
                }
            },
            durationMs = { it.durationMs },
        )
        prefetcher.schedule(candidates, forceRestart = forceRestart)
    }

    private val preloadedCovers = java.util.Collections.synchronizedSet(LinkedHashSet<String>())

    private fun preloadCovers(tracks: List<LocalTrack>, currentIndex: Int) {
        if (DataSaver.active || EnergySettings.state.value.policy.saverEnabled || EnergySettings.thermalLightOrWorse || !OfflineStore.isOnline(Graph.app)) return
        val count = if (DataSaver.metered) 1 else 3
        val urls = (1..count).mapNotNull { o ->
            tracks.getOrNull(currentIndex + o)?.artUri?.toString()?.takeIf { it.startsWith("http") }
                ?.let(app.myspoti.host.android.Covers::large)
        }.filter { preloadedCovers.add(it) }
        if (urls.isEmpty()) return
        if (preloadedCovers.size > 120) synchronized(preloadedCovers) {
            while (preloadedCovers.size > 80) preloadedCovers.iterator().let { it.next(); it.remove() }
        }
        mainHandler.post {
            runCatching {
                val rm = com.bumptech.glide.Glide.with(Graph.app)
                urls.forEach { rm.load(it).diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.ALL).centerCrop().preload(640, 640) }
            }
        }
    }

    fun cancel(clearHeads: Boolean = false) {
        cancelColdStart()
        prefetcher.cancel()
        if (clearHeads) StreamHead.clear()
    }

    fun reset(clearHeads: Boolean = false) {
        cancelColdStart()
        prefetcher.reset()
        if (clearHeads) StreamHead.clear()
    }

    private fun currentPolicy(): PrefetchPolicy {
        val energy = EnergySettings.state.value
        val bodyCap = (AppStorage.mediaCacheLimit() / 2L).coerceAtLeast(QueuePrefetcher.MIN_BODY_CACHE_BYTES)
        val effectiveMode = if (AutoLosslessPref.on || YtmAudioSourcePref.on) PrefetchPref.mode else PrefetchMode.OFF
        return PrefetchPolicy(
            mode = effectiveMode,
            depth = PrefetchPref.depth,
            metered = DataSaver.metered,
            dataSaverActive = DataSaver.active,
            online = OfflineStore.isOnline(Graph.app),
            casting = CastPlayback.active,
            energySaver = energy.policy.saverEnabled,
            bodyCacheCapBytes = bodyCap,
            sourcesAvailable = { trackId ->
                ExtensionAudio.hasFreshAnswer(trackId) || Extensions.hasAvailableAudioSource(trackId)
            },
        )
    }

    private fun resolveStream(candidate: PrefetchCandidate): ResolvedPrefetchStream? {
        val uri = Uri.parse(candidate.uri)
        val stream = ExtensionAudio.resolve(uri, ahead = true) ?: return null
        return ResolvedPrefetchStream(
            url = stream.url,
            headers = stream.headers,
            manifest = stream.manifest,
            keepMs = stream.keepMs(HEAD_KEEP_MS),
            expiresInMs = stream.expiresInMs,
            hasTransform = stream.transform != null,
            allowedByPolicy = LosslessWifiPref.allows(stream),
        )
    }

    private fun warmDash(candidate: PrefetchCandidate, stream: ResolvedPrefetchStream): Long {
        val manifest = stream.manifest ?: return 0L
        val live = DashLive.open(manifest, stream.headers, OfflineDownloader.DownloadUa)
        if (!ExtensionAudio.allowed(candidate.trackId)) return 0L
        return live.warm()
    }

    private fun warmHead(
        candidate: PrefetchCandidate,
        stream: ResolvedPrefetchStream,
        untilMs: Long,
        keepGoing: () -> Boolean,
    ): Long {
        if (StreamHead.hasFresh(candidate.trackId, stream.url)) return 0L
        val uri = Uri.parse(candidate.uri)
        if (ExtStreamCache.isCachedPrefix(Graph.app, uri, StreamHead.BYTES.toLong())) return 0L
        return StreamHead.fetch(candidate.trackId, stream.url, stream.headers, untilMs) {
            keepGoing() && ExtensionAudio.allowed(candidate.trackId)
        }
    }

    private fun cacheBody(
        candidate: PrefetchCandidate,
        maxBytes: Long,
        keepGoing: () -> Boolean,
    ): Long {
        val uri = Uri.parse(candidate.uri)
        return ExtStreamCache.cacheAhead(Graph.app, uri, maxBytes = maxBytes) {
            keepGoing() && ExtensionAudio.allowed(candidate.trackId)
        }
    }
}
