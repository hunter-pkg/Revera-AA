package com.music.spotui.extensions
import app.myspoti.host.android.AppLog

import android.net.Uri
import app.myspoti.extensions.AudioStream
import app.myspoti.extensions.TrackInfo
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.local.LocalTrack
import com.music.spotui.data.offline.OfflineStore
import com.music.spotui.di.LocalPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * The `audio-source` hook: a list's songs play in Myspoti's own player, like downloads, from
 * where an extension says their audio is (docs/extensions/API.md §3). Each song is a
 * `myspoti-ext://track/<id>?…` item; the player's data source ([resolve]) asks the extensions
 * when it opens it, on its loading thread. A song no extension has audio for is played by Spotify.
 */
object ExtensionAudio {
    const val SCHEME = "myspoti-ext"
    /**
     * An answer is reused for seeks and replays a while, then asked again (addresses expire): at
     * most this long, less when the extension says when it expires ([AudioStream.expiresInMs]).
     */
    private const val KEEP_MS = 10 * 60_000L

    private class Known(val stream: AudioStream, val at: Long = System.currentTimeMillis()) {
        val fresh get() = System.currentTimeMillis() - at < stream.keepMs(KEEP_MS)
    }
    private val known = ConcurrentHashMap<String, Known>()

    /** Drops every remembered answer (an extension was removed: none of them may keep playing from it). */
    fun forgetAll() = known.clear()

    internal fun allowed(trackId: String): Boolean = known[trackId]?.stream
        ?.let(com.music.spotui.data.preferences.LosslessWifiPref::allows) ?: false

    /**
     * Drops the answers kept for every song but [playing] (the audio sources changed: the songs
     * after it are asked again, in the new order; the one playing keeps its stream for seeks).
     */
    fun forgetAllBut(playing: String?) { known.keys.removeIf { it != playing } }

    fun uri(s: SongsModel): Uri = Uri.Builder().scheme(SCHEME).authority("track").appendPath(s.spotifyTrackId)
        .appendQueryParameter("title", s.title).appendQueryParameter("artist", s.singer)
        .appendQueryParameter("album", s.album).appendQueryParameter("duration", s.durationMs.toString())
        .appendQueryParameter("cover", s.coverUri).build()

    private fun track(u: Uri): TrackInfo = Extensions.trackInfo(
        u.lastPathSegment.orEmpty(), u.getQueryParameter("title").orEmpty(), u.getQueryParameter("artist").orEmpty(),
        u.getQueryParameter("album").orEmpty(), u.getQueryParameter("duration")?.toLongOrNull() ?: 0, u.getQueryParameter("cover"),
    )

    /**
     * Where the sound of [t] comes from, for the player: "<extension> · FLAC · 24-bit · 96 kHz" for
     * a stream (the name in its manifest, then the quality it announced, nothing it did not say),
     * "Downloaded · <FLAC, MP3…> · <source> · <extension>" for a download; "" for the phone's own files and while
     * the stream's answer is not known yet.
     */
    fun sourceLabel(t: LocalTrack, downloaded: String): String {
        OfflineStore.byLocalId(t.id)?.takeIf { t.uri.scheme == "file" }?.let { o ->
            return listOfNotNull(downloaded, o.file.substringAfterLast('.', "").uppercase().ifBlank { null }, o.source.ifBlank { null }, extensionName(o.providerId)).distinct().joinToString(" · ")
        }
        if (t.uri.scheme != SCHEME) return ""
        val s = known[t.uri.lastPathSegment.orEmpty()]?.stream ?: return ""
        return listOfNotNull(extensionName(s.providerId), s.qualityLabel()).joinToString(" · ")
    }

    /** The name (from its manifest) of the extension streaming [t], or null (a file, not answered yet). */
    fun streamedBy(t: LocalTrack): String? =
        t.uri.takeIf { it.scheme == SCHEME }?.let { known[it.lastPathSegment.orEmpty()]?.stream?.providerId }?.let(::extensionName)

    private fun extensionName(id: String?): String? = id?.let { BuiltinAudioSources.name(it) ?: Extensions.registry.value.find(it)?.name }

    /** Bumped with each answer kept: the player's source line reads it to show an answer that came after the song changed. */
    val answers = androidx.compose.runtime.mutableIntStateOf(0)

    private fun keep(trackId: String, stream: AudioStream) {
        // Another file than the one cached for the song: its cached bytes go before it is read.
        if (stream.webVideoId == null) com.music.spotui.data.offline.ExtStreamCache.answered(com.music.spotui.di.Graph.app, trackId, stream)
        known[trackId] = Known(stream)
        answers.intValue++
        Saved.put(trackId, stream)
        com.music.spotui.widget.MusicWidgetHub.refreshQuality()
    }

    /**
     * The last few answers, kept on disk with when they came: an app relaunched within their life
     * ([AudioStream.keepMs]) plays the song where it was at once, without waiting for the extension
     * to start and answer again (reported: the resume after a relaunch fell back to Spotify). An
     * address refused by then is asked again ([AudioRoute.openStream]), as any expired one.
     */
    private object Saved {
        private const val PREFS = "extension_answers"
        private const val MAX = 4
        private val prefs get() = com.music.spotui.di.Graph.app.getSharedPreferences(PREFS, 0)
        @Volatile private var loaded = false

        fun put(trackId: String, s: AudioStream) {
            // A transformed file (decrypted, remuxed) is not replayed from a bare address.
            if (s.transform != null || s.webVideoId != null || trackId.isBlank()) return
            val json = kotlinx.serialization.json.buildJsonObject {
                put("at", kotlinx.serialization.json.JsonPrimitive(System.currentTimeMillis()))
                put("url", kotlinx.serialization.json.JsonPrimitive(s.url))
                put("headers", kotlinx.serialization.json.JsonObject(s.headers.mapValues { kotlinx.serialization.json.JsonPrimitive(it.value) }))
                s.mimeType?.let { put("mime", kotlinx.serialization.json.JsonPrimitive(it)) }
                s.durationMs?.let { put("duration", kotlinx.serialization.json.JsonPrimitive(it)) }
                s.providerId?.let { put("provider", kotlinx.serialization.json.JsonPrimitive(it)) }
                s.manifest?.let { put("manifest", kotlinx.serialization.json.JsonPrimitive(it)) }
                s.expiresInMs?.let { put("expires", kotlinx.serialization.json.JsonPrimitive(it)) }
                s.bitDepth?.let { put("bits", kotlinx.serialization.json.JsonPrimitive(it)) }
                s.sampleRate?.let { put("rate", kotlinx.serialization.json.JsonPrimitive(it)) }
                s.codec?.let { put("codec", kotlinx.serialization.json.JsonPrimitive(it)) }
                s.source?.let { put("source", kotlinx.serialization.json.JsonPrimitive(it)) }
                s.recordingId?.let { put("recordingId", kotlinx.serialization.json.JsonPrimitive(it)) }
            }.toString()
            runCatching {
                val p = prefs
                val order = p.getString("order", "").orEmpty().split(',').filter { it.isNotBlank() && it != trackId } + trackId
                val keep = order.takeLast(MAX)
                p.edit().apply {
                    order.dropLast(MAX).forEach { remove("a:$it") }
                    putString("a:$trackId", json); putString("order", keep.joinToString(","))
                }.apply()
            }
        }

        /** Puts the answers still good back in [known], once, before the first use of an answer. */
        fun load() {
            if (loaded) return
            loaded = true
            runCatching {
                val p = prefs
                for (id in p.getString("order", "").orEmpty().split(',').filter { it.isNotBlank() }) {
                    val o = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(p.getString("a:$id", null) ?: continue) as kotlinx.serialization.json.JsonObject }.getOrNull() ?: continue
                    fun str(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
                    fun num(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull()
                    val headers = (o["headers"] as? kotlinx.serialization.json.JsonObject)?.mapValues { (it.value as kotlinx.serialization.json.JsonPrimitive).content }.orEmpty()
                    val s = AudioStream(str("url").orEmpty(), headers, str("mime"), num("duration"), str("provider"), str("manifest"),
                        num("expires"), num("bits")?.toInt(), num("rate")?.toInt(), str("codec"), str("source"), recordingId = str("recordingId"))
                    val k = Known(s, num("at") ?: 0L)
                    if (k.fresh && known[id] == null && (s.providerId != BuiltinAudioSources.YTM || com.music.spotui.data.preferences.YtmAudioSourcePref.on)) known[id] = k
                }
            }
        }
    }

    /** [stream], from the source picked for it in the player (SongPlayer.switchSource), is the song [trackId]'s audio from now on. */
    fun use(trackId: String, stream: AudioStream) = keep(trackId, stream)

    internal fun hasFreshAnswer(trackId: String): Boolean {
        Saved.load()
        return known[trackId]?.let { it.fresh && com.music.spotui.data.preferences.LosslessWifiPref.allows(it.stream) } == true
    }

    internal data class Handoff(val tracks: List<LocalTrack>, val index: Int, val stream: AudioStream)

    /** Resolve in the ordinary provider order, without changing the active player or answer cache. */
    internal suspend fun prepareHandoff(trackId: String, songs: List<SongsModel>?, song: SongsModel?): Handoff? {
        picking.incrementAndGet()
        try {
            return withContext(Dispatchers.IO) {
                val list = AudioRoute.songsFor(trackId, songs) { song ?: lookup(trackId) } ?: return@withContext null
                val picked = list.first { it.spotifyTrackId == trackId }
                if (!Extensions.hasAudioSource() && !Extensions.awaitStarted(START_WAIT_MS)) return@withContext null
                val info = Extensions.trackInfo(trackId, picked.title, picked.singer, picked.album, picked.durationMs.toLong(), picked.coverUri)
                val stream = Extensions.audio(info) ?: return@withContext null
                if (!com.music.spotui.data.preferences.LosslessWifiPref.allows(stream)) return@withContext null
                if (com.music.spotui.data.preferences.AutoLosslessPref.on && stream.webVideoId == null) {
                    val job = this.coroutineContext[kotlinx.coroutines.Job]
                    val deadline = System.currentTimeMillis() + HANDOFF_WARM_MS
                    val manifest = stream.manifest
                    runCatching {
                        if (manifest != null) {
                            com.music.spotui.data.offline.DashLive.open(
                                manifest, stream.headers, com.music.spotui.data.offline.OfflineDownloader.DownloadUa,
                            ).warm()
                        } else if (stream.transform == null && stream.url.isNotBlank() &&
                            !com.music.spotui.data.offline.StreamHead.hasFresh(trackId, stream.url) &&
                            !com.music.spotui.data.offline.ExtStreamCache.isCachedPrefix(
                                com.music.spotui.di.Graph.app, uri(picked), com.music.spotui.data.offline.StreamHead.BYTES.toLong(),
                            )
                        ) {
                            com.music.spotui.data.offline.StreamHead.fetch(
                                trackId, stream.url, stream.headers, System.currentTimeMillis() + stream.keepMs(KEEP_MS),
                            ) {
                                job?.isActive != false && System.currentTimeMillis() < deadline &&
                                    com.music.spotui.data.preferences.LosslessWifiPref.allows(stream)
                            }
                        }
                    }
                }
                val (queue, index) = AudioRoute.queue(list, picked)
                Handoff(queue.map(::localTrack), index, stream)
            }
        } finally {
            picking.decrementAndGet()
        }
    }

    private val warming = ConcurrentHashMap.newKeySet<String>()
    /** How long a song asked right after launch waits for the extensions to finish starting. */
    private const val START_WAIT_MS = 20_000L
    private const val HANDOFF_WARM_MS = 2_500L
    /** Taps being answered ([playList]): asking ahead waits, the extension's one thread is theirs. */
    private val picking = java.util.concurrent.atomic.AtomicInteger()

    /**
     * A page just opened: the first of its [songs] are asked ahead, and a DASH answer's index and
     * first segment fetched, so a tap starts at once. 3 songs on Wi-Fi, 1 on mobile data; none
     * offline or with the data saver on. A song asked a moment ago is not asked again.
     */
    suspend fun warm(songs: List<SongsModel>) {
        if (!Extensions.hasAudioSource() || com.music.spotui.data.DataSaver.active || !OfflineStore.isOnline(com.music.spotui.di.Graph.app)) return
        if (!com.music.spotui.data.preferences.PrefetchPref.allows(com.music.spotui.data.DataSaver.metered)) return
        if (com.music.spotui.di.SongPlayer.activeDevice.value != null) return
        val count = if (com.music.spotui.data.DataSaver.metered) 1 else 3
        songs.asSequence()
            .filter { it.spotifyTrackId.isNotBlank() && it.playable && !OfflineStore.isDownloaded(it.spotifyTrackId) }
            .filter { known[it.spotifyTrackId]?.fresh != true }
            .take(count).toList()
            .forEach { s ->
                // A tap came meanwhile: its song is asked, not these (a slow source held the tap
                // behind three asks ahead of up to 15 s each, seen with a large Liked Songs).
                if (picking.get() > 0) return
                if (!warming.add(s.spotifyTrackId)) return@forEach
                try {
                    val a = withContext(Dispatchers.IO) {
                        Extensions.audio(Extensions.trackInfo(s.spotifyTrackId, s.title, s.singer, s.album, s.durationMs.toLong(), s.coverUri), timeoutMs = Extensions.PICK_AUDIO_MS)
                    } ?: return@forEach
                    if (!com.music.spotui.data.preferences.LosslessWifiPref.allows(a)) return@forEach
                    keep(s.spotifyTrackId, a)
                    val manifest = a.manifest
                    if (manifest != null) {
                        withContext(Dispatchers.IO) {
                            runCatching { com.music.spotui.data.offline.DashLive.open(manifest, a.headers, com.music.spotui.data.offline.OfflineDownloader.DownloadUa).warm() }
                        }
                    } else if (com.music.spotui.data.preferences.AutoLosslessPref.on && !com.music.spotui.data.DataSaver.metered &&
                        a.transform == null && a.webVideoId == null && a.url.isNotBlank()
                    ) {
                        withContext(Dispatchers.IO) {
                            val job = this.coroutineContext[kotlinx.coroutines.Job]
                            val deadline = System.currentTimeMillis() + HANDOFF_WARM_MS
                            if (!com.music.spotui.data.offline.StreamHead.hasFresh(s.spotifyTrackId, a.url) &&
                                !com.music.spotui.data.offline.ExtStreamCache.isCachedPrefix(
                                    com.music.spotui.di.Graph.app, uri(s), com.music.spotui.data.offline.StreamHead.BYTES.toLong(),
                                )
                            ) {
                                runCatching {
                                    com.music.spotui.data.offline.StreamHead.fetch(
                                        s.spotifyTrackId, a.url, a.headers, System.currentTimeMillis() + a.keepMs(KEEP_MS),
                                    ) {
                                        job?.isActive != false && picking.get() == 0 && System.currentTimeMillis() < deadline &&
                                            com.music.spotui.data.preferences.LosslessWifiPref.allows(a)
                                    }
                                }
                            }
                        }
                    }
                } finally {
                    warming.remove(s.spotifyTrackId)
                }
            }
    }

    /** The extension that gave the audio of the song with Spotify id [trackId] last, or null. */
    fun providerOf(trackId: String): String? = known[trackId]?.stream?.providerId

    /** The answer kept for the song [trackId] (what the extension announced about its audio), or null. */
    fun streamOf(trackId: String): AudioStream? = known[trackId]?.stream

    /** The quality the extension announced for the song [trackId] ("FLAC · 24-bit · 96 kHz"), or null. */
    fun qualityOf(trackId: String): String? = known[trackId]?.stream?.qualityLabel()

    /** The length the extension announced for the song [trackId]'s audio, ms, or null (none said, not answered). */
    fun announcedLengthOf(trackId: String): Long? = known[trackId]?.stream?.durationMs

    /** How the audio of the song [trackId] comes, for the diagnostic ("dash", "url audio/flac"), or null. */
    fun deliveryOf(trackId: String): String? =
        known[trackId]?.stream?.let { if (it.manifest != null) "dash" else "url ${it.mimeType ?: "untyped"}" }

    /**
     * For the player's data source: the audio of a `myspoti-ext:` item, or null. Blocks.
     * [again]: the answer kept is dropped and the extensions are asked anew (its address was refused).
     * [ahead]: asked before the song plays (the extension is told so).
     */
    fun resolve(u: Uri, again: Boolean = false, ahead: Boolean = false): AudioStream? {
        Saved.load()
        val key = u.lastPathSegment.orEmpty()
        if (again) {
            known.remove(key)
            // Its address was refused: the attempt says so, the new ask is an attempt of its own.
            Extensions.noteAttempt(key) { it.copy(fallback = "asked the extensions again: its address was refused (expired or gone)") }
        }
        known[key]?.takeIf { it.fresh && com.music.spotui.data.preferences.LosslessWifiPref.allows(it.stream) }?.let { return nativeStream(it.stream) }
        // The song skipped to while its ask ahead is still out: that answer is waited for rather
        // than a second ask (which cost the source a request and the song seconds); only a miss
        // ahead is asked again, as the song now plays.
        if (!again) asking[key]?.let { pending ->
            runCatching { pending.get(Extensions.AUDIO_MS, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull()
                ?.takeIf { com.music.spotui.data.preferences.LosslessWifiPref.allows(it) }?.let { return nativeStream(it) }
        }
        val mine = java.util.concurrent.CompletableFuture<AudioStream?>()
        asking[key] = mine
        val info = track(u)
        return try {
            Extensions.audioBlocking(info, ahead)
                ?.takeIf { com.music.spotui.data.preferences.LosslessWifiPref.allows(it) }
                ?.takeIf { stream ->
                    val check = com.music.spotui.di.PlaybackDurationGuard.check(info.durationMs, stream.durationMs ?: 0L)
                    if (check.verdict == com.music.spotui.di.PlaybackDurationGuard.Verdict.LIKELY_PREVIEW) {
                        AppLog.d("audio: rejected likely preview for $key (${stream.durationMs}ms vs ${info.durationMs}ms)")
                        false
                    } else true
                }
                ?.also { keep(key, it) }.also { mine.complete(it) }?.let(::nativeStream)
        } catch (t: Throwable) {
            mine.complete(null); throw t
        } finally {
            asking.remove(key, mine)
        }
    }

    private fun nativeStream(stream: AudioStream): AudioStream {
        val video = stream.webVideoId
        if (stream.providerId == BuiltinAudioSources.YTM && video != null)
            throw WebAudioRequired(video)
        return stream
    }

    /** The asks out now, by song: a second ask of the same song waits for the first. */
    private val asking = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.CompletableFuture<AudioStream?>>()

    /**
     * Plays [songs] from [picked] in the local player when an extension has the picked song's
     * audio (asked first, so a miss falls back to Spotify at once); the rest of [songs] is the
     * queue (see [AudioRoute.queue]). Downloaded songs play from their file, the picked one without
     * the extensions being asked. False: no extension
     * had it, the caller plays through Spotify. [isLatest] false once the answer came: a newer
     * song was asked for meanwhile, nothing plays (see SongPlayer.playThroughExtensions).
     * [startMs]: where in the picked song it starts (a resume).
     */
    suspend fun playList(
        songs: List<SongsModel>, picked: SongsModel, context: String, shuffle: Boolean, contextUri: String = "",
        isLatest: () -> Boolean = { true }, startMs: Long = 0L,
    ): Boolean {
        if (picked.spotifyTrackId.isBlank() || !Extensions.hasAudioSource()) return false
        // Another Spotify Connect device plays: the song goes there, played by Spotify.
        if (com.music.spotui.di.SongPlayer.activeDevice.value != null) return false
        // A song asked ahead (the next one of the queue) is not asked again: the extension would
        // take a second ask for a refused address and resolve it anew.
        // A downloaded song plays from its file whatever the extensions have: asked first, a miss (after
        // up to 13 s) sent a song marked downloaded to Spotify's stream.
        Saved.load()
        if (!OfflineStore.isDownloaded(picked.spotifyTrackId)) {
            // A tap waits [Extensions.PICK_AUDIO_MS] for the extensions, then Spotify plays the song.
            // The outer bound also covers a wait in the extension's queue or for extensions still loading.
            // The direct path has no safe handoff after fallback; do not detach the resolution.
            picking.incrementAndGet()
            val cached = known[picked.spotifyTrackId]?.takeIf { it.fresh }?.stream
            // Right after a launch the extension may still be starting: its "none" then only means it
            // was not asked. It is asked again once started (reported: a resume after a relaunch went to
            // Spotify, and the song was then held there for the whole session).
            val wasStarting = Extensions.starting()
            val info = Extensions.trackInfo(picked.spotifyTrackId, picked.title, picked.singer, picked.album, picked.durationMs.toLong(), picked.coverUri)
            val first = try {
                cached ?: withTimeoutOrNull(Extensions.PICK_AUDIO_MS + 1_000) {
                    Extensions.audio(info, timeoutMs = Extensions.AUDIO_MS)
                        ?: if (wasStarting && Extensions.awaitStarted(START_WAIT_MS)) Extensions.audio(info, timeoutMs = Extensions.AUDIO_MS) else null
                }
            } finally { picking.decrementAndGet() } ?: run {
                AppLog.d("audio: no timely extension answer for ${picked.title}")
                return false
            }
            val durCheck = com.music.spotui.di.PlaybackDurationGuard.check(picked.durationMs.toLong(), first.durationMs ?: 0L)
            if (durCheck.verdict == com.music.spotui.di.PlaybackDurationGuard.Verdict.LIKELY_PREVIEW) {
                AppLog.d("audio: rejected likely preview for ${picked.title} (${first.durationMs}ms vs ${picked.durationMs}ms)")
                return false
            }
            if (cached == null) withContext(Dispatchers.Main) { if (isLatest()) keep(picked.spotifyTrackId, first) }
        }
        // A newer tap answered meanwhile: nothing to build. The queue of a list of thousands (Liked
        // Songs) is built off the main thread: built on it, it held the screen until an ANR (#.money0).
        if (!withContext(Dispatchers.Main) { isLatest() }) {
            AppLog.d("audio: ${picked.title} answered after a newer pick, not played")
            return true
        }
        val video = if (OfflineStore.isDownloaded(picked.spotifyTrackId)) null else known[picked.spotifyTrackId]?.stream?.webVideoId
        if (video != null) return withContext(Dispatchers.Main) {
            if (isLatest()) com.music.spotui.di.YtmWebPlayback.startSource(picked, songs, video, contextUri, context, startMs, shuffle)
            true
        }
        val (list, at) = withContext(Dispatchers.Default) { AudioRoute.queue(songs, picked) }
        val tracks = withContext(Dispatchers.Default) { list.map(::localTrack) }
        return withContext(Dispatchers.Main) {
            if (isLatest()) {
                com.music.spotui.di.YtmWebPlayback.stop()
                com.music.spotui.di.YtmWebPlayback.awaitStopped()
                if (isLatest()) {
                    val keepMixed = list.size == 1 && com.music.spotui.di.MixedPlaylistQueue.owns(picked)
                    LocalPlayer.play(tracks, at, shuffle = shuffle, context = context,
                        contextUri = contextUri, startMs = startMs, continues = !keepMixed, keepMixedQueue = keepMixed)
                }
            } else AppLog.d("audio: ${picked.title} answered after a newer pick, not played")
            true
        }
    }

    /** The rest of the list [uri] came after it was picked: see [LocalPlayer.listGrew]. */
    suspend fun listGrew(uri: String, songs: List<SongsModel>) {
        if (!LocalPlayer.active.value || LocalPlayer.contextUri != uri) return
        val tracks = withContext(Dispatchers.Default) {
            songs.filter { it.spotifyTrackId.isNotBlank() && it.playable }.distinctBy { it.spotifyTrackId }.map(::localTrack)
        }
        withContext(Dispatchers.Main) { LocalPlayer.listGrew(uri, tracks) }
    }

    /** The local player's item for [s]: its file when downloaded, else asked to the extensions when it plays. */
    fun localTrack(s: SongsModel): LocalTrack =
        OfflineStore.tracks[s.spotifyTrackId]?.takeIf { OfflineStore.isDownloaded(s.spotifyTrackId) }?.let(OfflineStore::toLocalTrack) ?: LocalTrack(
            id = OfflineStore.localIdOf(s.spotifyTrackId), uri = uri(s), title = s.title, artist = s.singer,
            album = s.album, durationMs = s.durationMs.toLong(), artUri = Uri.parse(s.coverUri),
            speech = com.music.spotui.data.offline.episodeKeyOf(s) != null || s.url.startsWith("spotify:episode:"),
        )

    /**
     * Any play of the song [trackId] (SongPlayer.playSong): [songs] when the caller has the list
     * or the song, else the song as Spotify describes it ([shown] once known), then [playList].
     * False: Spotify plays.
     */
    suspend fun route(
        trackId: String, songs: List<SongsModel>?, context: String, shuffle: Boolean, contextUri: String,
        isLatest: () -> Boolean = { true }, shown: (SongsModel) -> Unit = {}, startMs: Long = 0L,
    ): Boolean {
        val list = AudioRoute.songsFor(trackId, songs) { lookup(trackId) }
            ?: run { AppLog.d("audio: $trackId not found on Spotify, the extensions are not asked"); return false }
        val picked = list.first { it.spotifyTrackId == trackId }
        if (songs?.any { it.spotifyTrackId == trackId } != true) shown(picked)
        return playList(list, picked, context, shuffle, contextUri, isLatest, startMs)
    }

    /**
     * "Play next" / "Add to queue" while the local player plays: the song joins its queue (its
     * download, else the extension's stream). False: neither has it, Spotify's queue takes it.
     */
    suspend fun enqueue(trackId: String, next: Boolean): Boolean {
        val downloaded = OfflineStore.tracks[trackId]?.takeIf { OfflineStore.isDownloaded(trackId) }?.let(OfflineStore::toLocalTrack)
        val track = downloaded ?: if (Extensions.hasAudioSource()) lookup(trackId)?.let(::localTrack) else null
        track ?: return false
        withContext(Dispatchers.Main) { LocalPlayer.enqueue(track, next) }
        return true
    }

    /**
     * [enqueue] for a song the caller already has (a list being queued): no look-up. Its download,
     * else the extension's stream; null when neither has it, Spotify's queue takes it then.
     */
    fun queueTrack(s: SongsModel): LocalTrack? =
        OfflineStore.tracks[s.spotifyTrackId]?.takeIf { OfflineStore.isDownloaded(s.spotifyTrackId) }?.let(OfflineStore::toLocalTrack)
            ?: if (Extensions.hasAudioSource()) localTrack(s) else null

    /** The song's title, artists, album and length from Spotify, for a play that knows only its uri. */
    private suspend fun lookup(trackId: String): SongsModel? = try {
        withTimeoutOrNull(LOOKUP_MS) {
            val api = app.myspoti.host.android.MyspotiRuntime.api
            api.ready.first { it }
            com.music.spotui.di.Graph.api.songOf(api.catalog.track("spotify:track:$trackId"))
        }
    } catch (e: CancellationException) { throw e }
    catch (_: Exception) { null }

    private const val LOOKUP_MS = 10_000L
}
