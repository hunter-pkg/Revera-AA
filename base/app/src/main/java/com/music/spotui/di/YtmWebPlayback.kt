package com.music.spotui.di

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.os.SystemClock
import android.widget.Toast
import app.myspoti.host.android.AppLog
import app.myspoti.host.android.MyspotiRuntime
import app.myspoti.web.PageState
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.di.SongPlayer.QueueItem
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/** Audible YTM account player. The page's own autoplay is guarded; Revera owns the queue. */
object YtmWebPlayback {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var active by androidx.compose.runtime.mutableStateOf(false)
        private set
    private var job: Job? = null
    private var cleanup: Job? = null
    private val autoplay = YtmAutoplayRequest(scope,
        allowed = { radioEnabled() && !com.music.spotui.data.DataSaver.active },
        load = { seed -> if (sourceMode) Graph.api.getRecommendations(listOf(seed.substringAfterLast(':'))) else YtmRuntime.account.actions.radio(seed).map(Graph.api::songOf) })
    private var recovery: Job? = null
    private var generation = 0L
    private var observing = false
    private var readyForState = false
    private var intended = false
    private var pendingPaused: Boolean? = null
    private var control: Job? = null
    private var list = emptyList<SongsModel>()
    private var sourceMode = false
    val isSource: Boolean get() = active && sourceMode
    val playWhenReady: Boolean get() = intended
    private val sourceVideos = object : LinkedHashMap<String, String>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 256
    }
    private var index = 0
    private var queueIds = emptyList<String>()
    private val manual = mutableSetOf<String>()
    private val radioOrigins = mutableMapOf<String, String>()
    private var radioLoading = false
    private var radioFailed = false
    private var waitingForRadio = false
    private var radioTriedSeed: String? = null
    val loadingRadio: Boolean get() = radioLoading
    val failedRadio: Boolean get() = radioFailed
    val radioSeedTitle: String get() {
        val seed = queueIds.drop(index + 1).firstNotNullOfOrNull { uid ->
            if (uid in manual) null else radioOrigins[uid]
        } ?: return if (context.startsWith("ytmusic:radio:")) name else ""
        return list.firstOrNull { uri(it) == seed }?.title.orEmpty()
    }
    private var context = ""
    private var name = ""
    private var lastState: PageState? = null
    private var shuffle = false
    private var repeat = 0
    private fun radioEnabled() = com.music.spotui.data.preferences.AutoplayPref.on &&
        (sourceMode || ytmContinueAfterPlaylist(context, com.music.spotui.data.preferences.YtmPlaylistAutoplayPref.on))
    private val page get() = YtmRuntime.account.page
    private fun uri(song: SongsModel) = if (song.spotifyTrackId.isNotBlank()) "spotify:track:${song.spotifyTrackId}" else song.url.removePrefix("catalog:")
    private fun id(song: SongsModel) = if (sourceMode) sourceVideos[song.spotifyTrackId].orEmpty() else uri(song).substringAfterLast(':')
    private val picked get() = list.getOrNull(index)
    val position: Long get() = lastState?.positionAt(System.currentTimeMillis()) ?: 0L

    fun start(key: String, songs: List<SongsModel>? = null, contextUri: String = "", contextName: String = "", positionMs: Long = 0L, shuffle: Boolean = false, queueIndex: Int? = null, source: Boolean = false, paused: Boolean = false) {
        if (!YtmRuntime.chosen && !(source && com.music.spotui.data.preferences.YtmAudioSourcePref.on)) return
        if (!source && !paused && !MixedPlaylistQueue.dispatching && songs != null && MixedPlaylistQueue.hasDownloads(songs)) {
            val target = key.removePrefix("catalog:").substringBefore('|')
            val picked = songs.firstOrNull { it.url.removePrefix("catalog:").substringBefore('|') == target }
            if (picked != null) {
                MixedPlaylistQueue.start(songs, picked, shuffle, contextName, contextUri, positionMs)
                return
            }
        }
        if (com.music.spotui.data.DataSaver.active) {
            Toast.makeText(Graph.app, app.myspoti.engine.R.string.data_saver_blocked, Toast.LENGTH_SHORT).show()
            return
        }
        if (!com.music.spotui.data.NetworkStatus.isOnline(Graph.app)) {
            Toast.makeText(Graph.app, app.myspoti.engine.R.string.no_internet_connection, Toast.LENGTH_SHORT).show()
            return
        }
        val takingOwnership = !active
        val target = key.removePrefix("catalog:").substringBefore('|')
        if (!target.startsWith(if (source) "spotify:track:" else "ytmusic:track:")) return
        sourceMode = source
        autoplay.cancel()
        radioLoading = false; radioFailed = false; waitingForRadio = false; radioTriedSeed = null
        job?.cancel()
        recovery?.cancel()
        control?.cancel()
        pendingPaused = null
        val mine = ++generation
        active = true
        YtmRuntime.host.setPlaybackVisible(true)
        readyForState = false
        lastState = null
        intended = !paused
        context = contextUri
        name = contextName
        if (queueIndex == null) this.shuffle = shuffle
        val knownSong = songs?.firstOrNull { uri(it) == target }
        if (queueIndex != null) index = queueIndex
        else {
            list = emptyList(); queueIds = emptyList(); manual.clear(); radioOrigins.clear()
            if (knownSong != null) selectQueue(knownSong, songs.orEmpty())
        }
        if (source && knownSong != null) lastState = PageState(id(knownSong), true, false,
            positionMs, System.currentTimeMillis(), knownSong.durationMs.toLong())
        SongPlayer.prepareYtmPlayback()
        publish(lastState, loading = true)
        observe()
        job = scope.launch {
            try {
                com.music.spotui.data.NetworkStatus.read {
                    cleanup?.join()
                    AccountSync.listen.stop("YouTube Music is the audible account player")
                    AccountSync.listen.awaitEnded()
                    // Queue steps do not wake or command Spotify's WebView again.
                    if (takingOwnership && MyspotiRuntime.spotify.ready.value) withTimeoutOrNull(3_000) {
                        try { MyspotiRuntime.spotify.player.pause() }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { /* The previous account may already be disconnected. */ }
                    }
                    val song = knownSong ?: Graph.api.songOf(YtmRuntime.account.metadata.track(target))
                    if (mine != generation) return@read
                    if (queueIndex == null && knownSong == null) selectQueue(song, songs.orEmpty())
                    publish(lastState, loading = true)
                    prefetchRadio()
                    SongPlayer.requestSaved(target)
                    if (sourceMode && id(song).isBlank()) error("YouTube Music match missing")
                    if (!YtmRuntime.account.refreshSignIn()) error("YouTube Music is signed out")
                    if (!page.ready.value) {
                        YtmRuntime.account.open()
                        withTimeout(30_000) { page.ready.first { it } }
                    }
                    if (mine != generation) return@read
                    page.setAudible(intended)
                    page.play(id(song)) { positionMs }
                    if (mine != generation) return@read
                    page.setAudible(intended)
                    if (mine != generation) return@read
                    readyForState = true
                    if (!intended) page.pause()
                    page.state.value?.let(::onState)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (mine == generation) {
                    val keepPaused = !intended
                    intended = false
                    AppLog.d("ytmusic playback failed: ${e.javaClass.simpleName}: ${e.message}")
                    publish(lastState?.copy(paused = true), loading = false)
                    Toast.makeText(Graph.app, app.myspoti.engine.R.string.ytm_playback_failed, Toast.LENGTH_LONG).show()
                    runCatching { page.pause() }
                    if (sourceMode) {
                        val original = picked
                        val queue = list
                        if (original != null && mine == generation) SongPlayer.webSourceFailed(original, queue, context, positionMs, keepPaused)
                    }
                }
            }
        }
    }

    fun startSource(song: SongsModel, songs: List<SongsModel>, videoId: String, contextUri: String,
        contextName: String, positionMs: Long = 0L, shuffle: Boolean = false, paused: Boolean = false) {
        if (!app.myspoti.ytmusic.Ytm.isVideoId(videoId)) return
        if (!com.music.spotui.data.preferences.YtmAudioSourcePref.on || !YtmRuntime.signedIn) {
            SongPlayer.webSourceFailed(song, songs, contextUri, positionMs, paused)
            return
        }
        sourceVideos[song.spotifyTrackId] = videoId
        val originalQueued = SongPlayer.engineQueue.value.queued
        val sameQueue = sourceMode && context == contextUri && list.map(::uri) == songs.map(::uri)
        val at = if (sameQueue) (index.takeIf { list.getOrNull(it)?.spotifyTrackId == song.spotifyTrackId } ?: list.indexOfFirst { it.spotifyTrackId == song.spotifyTrackId }).takeIf { it >= 0 } else null
        start("spotify:track:${song.spotifyTrackId}", songs, contextUri, contextName, positionMs, shuffle,
            queueIndex = at, source = true, paused = paused)
        if (!sameQueue && originalQueued.isNotEmpty()) {
            val expected = originalQueued.map { uri(it.song) }
            if (list.drop(index + 1).take(expected.size).map(::uri) == expected) {
                manual += queueIds.drop(index + 1).take(expected.size)
                SongPlayer.onYtmQueueChanged()
            }
        }
    }

    /** Select immediately so another Next tap advances from the requested row, not the old song. */
    private fun selectQueue(song: SongsModel, songs: List<SongsModel>) {
        val candidates = songs.filter { if (sourceMode) it.spotifyTrackId.isNotBlank() else uri(it).startsWith("ytmusic:track:") }.ifEmpty { listOf(song) }
        list = if (shuffle) listOf(song) + candidates.filter { uri(it) != uri(song) }.shuffled() else candidates
        queueIds = list.map { java.util.UUID.randomUUID().toString() }
        index = list.indexOfFirst { uri(it) == uri(song) }.coerceAtLeast(0)
    }

    private fun observe() {
        if (observing) return
        observing = true
        scope.launch {
            androidx.compose.runtime.snapshotFlow {
                radioEnabled() && !com.music.spotui.data.DataSaver.active
            }.collect { allowed ->
                if (!allowed) {
                    val wasWaiting = waitingForRadio
                    autoplay.cancel()
                    radioLoading = false; waitingForRadio = false
                    if (!radioEnabled()) dropRadioTail()
                    if (wasWaiting) finishQueue() else SongPlayer.onYtmQueueChanged()
                } else { radioTriedSeed = null; prefetchRadio() }
            }
        }
        scope.launch { page.state.collect { if (active && readyForState && it != null) onState(it) } }
        scope.launch {
            page.ready.collect { ready ->
                if (active && readyForState && !ready) {
                    readyForState = false
                    val song = picked ?: return@collect
                    val mine = generation
                    val at = position
                    recovery?.cancel()
                    recovery = scope.launch {
                        try {
                            withTimeout(30_000) { page.ready.first { it } }
                            if (!active || mine != generation) return@launch
                            page.setAudible(intended)
                            page.play(id(song)) { at }
                            if (!active || mine != generation) return@launch
                            page.setAudible(intended)
                            if (!active || mine != generation) return@launch
                            if (!intended) page.pause()
                            readyForState = true
                            page.state.value?.let(::onState)
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) {
                            if (active && mine == generation) {
                                intended = false
                                publish(lastState?.copy(paused = true), false)
                                AppLog.d("ytmusic recovery failed: ${e.javaClass.simpleName}")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun onState(state: PageState) {
        val song = picked ?: return
        if (state.ad) { publish(state.copy(positionMs = position, durationMs = song.durationMs.toLong()), loading = false); return }
        if (state.trackId != id(song)) return
        lastState = state
        if (state.ended) {
            if (intended && pendingPaused != true && MixedPlaylistQueue.onYtmEnded(uri(song))) return
            if (!radioEnabled()) dropRadioTail()
            readyForState = false
            when (ytmQueueEnd(intended && pendingPaused != true, index < list.lastIndex, repeat,
                radioEnabled(), com.music.spotui.data.DataSaver.active)) {
                YtmQueueEnd.REPEAT_TRACK -> playIndex(index)
                YtmQueueEnd.REPEAT_ONCE -> { repeat = 0; SongPlayer.setRepeatMode(0); playIndex(index) }
                YtmQueueEnd.NEXT -> playIndex(index + 1)
                YtmQueueEnd.REPEAT_QUEUE -> playIndex(0)
                YtmQueueEnd.RADIO -> continueWithRadio()
                YtmQueueEnd.STOP -> finishQueue()
            }
            return
        }
        val pending = pendingPaused
        if (pending != null && state.paused != pending) {
            publish(state.copy(paused = pending), loading = !pending)
            return
        }
        pendingPaused = null
        intended = ytmPlayIntent(intended, state.paused, state.positionMs, state.durationMs)
        publish(state, loading = state.buffering)
        prefetchRadio()
    }

    private fun finishQueue() {
        intended = false
        publish(lastState?.copy(paused = true, buffering = false), loading = false)
    }

    /** Request the last track's radio while it is still playing, so the queue is known in advance. */
    private fun prefetchRadio() {
        val song = picked ?: return
        val seed = uri(song)
        if (!active || index < list.lastIndex || repeat != 0 || autoplay.pending || radioTriedSeed == seed ||
            !radioEnabled() || com.music.spotui.data.DataSaver.active) return
        val mine = generation
        radioTriedSeed = seed; radioLoading = true; radioFailed = false
        SongPlayer.onYtmQueueChanged()
        val accepted = autoplay.start(seed,
            current = { active && mine == generation && picked?.let(::uri) == seed && repeat == 0 },
            completed = { candidates ->
                radioLoading = false
                if (index == list.lastIndex) {
                    val fresh = if (sourceMode) com.music.spotui.extensions.AudioRoute.continuation(candidates, list.take(index + 1).map { it.spotifyTrackId })
                        else com.music.spotui.data.entity.freshYtmAutoplay(seed, list.take(index + 1), candidates)
                    val ids = fresh.map { java.util.UUID.randomUUID().toString() }
                    list = list + fresh; queueIds = queueIds + ids
                    ids.forEach { radioOrigins[it] = seed }
                }
                // Publish the entire new tail before changing the current song.
                SongPlayer.onYtmQueueChanged()
                if (waitingForRadio) advanceFromRadioWait()
            }, stopped = {
                radioLoading = false
                SongPlayer.onYtmQueueChanged()
                if (waitingForRadio) { waitingForRadio = false; finishQueue() }
            }, failed = { error ->
                radioLoading = false; radioFailed = true
                AppLog.d("ytmusic radio failed: ${error.javaClass.simpleName}")
                SongPlayer.onYtmQueueChanged()
                if (waitingForRadio) advanceFromRadioWait()
            })
        if (!accepted) {
            radioLoading = false
            SongPlayer.onYtmQueueChanged()
            if (waitingForRadio) { waitingForRadio = false; finishQueue() }
        }
    }
    private fun continueWithRadio() {
        waitingForRadio = true
        if (index < list.lastIndex) { advanceFromRadioWait(); return }
        publish(lastState?.copy(paused = false, buffering = true, ended = false), loading = true)
        if (!autoplay.pending) { radioTriedSeed = null; prefetchRadio() }
    }
    private fun advanceFromRadioWait() {
        waitingForRadio = false
        if (intended && index < list.lastIndex) playIndex(index + 1) else finishQueue()
    }
    fun retryRadio() { radioTriedSeed = null; prefetchRadio() }
    private fun dropRadioTail() {
        val keep = ytmWithoutAutoplayTail(index, queueIds, radioOrigins.keys, manual)
        list = keep.map { list[it] }; queueIds = keep.map { queueIds[it] }
        radioOrigins.keys.retainAll(queueIds.toSet())
    }

    private fun publish(state: PageState?, loading: Boolean) {
        val song = picked ?: return
        YtmRuntime.host.setPlaybackVisible(loading || state?.paused == false)
        SongPlayer.onYtmPlayback(song, context, name, state, state?.paused == false,
            loading, list.getOrNull(index - 1), list.getOrNull(index + 1), list.drop(index + 1))
    }

    private fun playIndex(at: Int) {
        val song = list.getOrNull(at) ?: return
        queueIds.getOrNull(at)?.let(radioOrigins::get)?.let { seed ->
            val title = list.firstOrNull { uri(it) == seed }?.title.orEmpty()
            context = if (sourceMode) "" else "ytmusic:radio:${seed.substringAfterLast(':')}"
            name = if (sourceMode) Graph.app.getString(app.myspoti.engine.R.string.song_radio_name, title) else title
        }
        if (sourceMode) {
            // Re-evaluate the ordinary source order on every new recording, including after Settings changes.
            index = at
            SongPlayer.playSong("spotify:track:${song.spotifyTrackId}", contextUri = context.ifBlank { null }, songs = list, spotifyFirst = false)
        } else start(song.url, list, context, name, queueIndex = at)
    }
    private var lastRestartAtMs = 0L
    private var lastRestartIndex = -1
    fun step(forward: Boolean, restartAllowed: Boolean = true) {
        if (!ensureQueue()) return
        val now = System.currentTimeMillis()
        val recentRestart = lastRestartIndex == index && now - lastRestartAtMs <= 3_000L
        if (!forward && restartAllowed && !com.music.spotui.data.preferences.ImmediatePreviousPref.on && position > 3_000 && !recentRestart) {
            lastRestartAtMs = now
            lastRestartIndex = index
            seek(0)
            return
        }
        lastRestartAtMs = 0L
        lastRestartIndex = -1
        val next = index + if (forward) 1 else -1
        when {
            next in list.indices -> playIndex(next)
            forward && repeat == 1 && list.isNotEmpty() -> playIndex(0)
            !forward && LocalRepeat.wrapsPrevious(repeat, list.size) -> playIndex(list.lastIndex)
            !forward && list.isNotEmpty() -> playIndex(0)
            forward && radioEnabled() && !com.music.spotui.data.DataSaver.active -> {
                intended = true
                continueWithRadio()
            }
            else -> pause()
        }
    }
    fun pause() {
        setPaused(true)
    }
    fun resume() {
        intended = true
        if (autoplay.pending && waitingForRadio) return
        if (lastState?.ended == true && index == list.lastIndex && repeat == 0 &&
            radioEnabled() && !com.music.spotui.data.DataSaver.active) {
            continueWithRadio(); return
        }
        if (!readyForState && job?.isActive != true) picked?.let { start(uri(it), list, context, name, position, queueIndex = index, source = sourceMode) }
        else setPaused(false)
    }
    private fun setPaused(paused: Boolean) {
        intended = !paused
        if (paused && waitingForRadio) {
            autoplay.cancel(); radioLoading = false; waitingForRadio = false
            SongPlayer.onYtmQueueChanged()
        }
        control?.cancel()
        pendingPaused = paused
        publish(lastState?.copy(paused = paused, positionMs = position, timestampMs = System.currentTimeMillis()), loading = !paused)
        if (!readyForState) {
            val mine = generation
            if (paused) control = scope.launch {
                if (active && mine == generation && !intended) runCatching { page.setAudible(false) }
            }
            return // start/recovery applies the latest intent once the page is ready.
        }
        val mine = generation
        control = scope.launch {
            try {
                page.setAudible(!paused)
                if (paused) page.pause() else page.resume()
                withTimeoutOrNull(2_000) { page.state.first { it != null && it.trackId == picked?.let(::id) && it.paused == paused } }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { AppLog.d("ytmusic transport failed: ${e.javaClass.simpleName}") }
            if (active && mine == generation) {
                pendingPaused = null
                page.state.value?.let(::onState)
            }
        }
    }
    fun seek(ms: Long) {
        if (waitingForRadio) {
            autoplay.cancel(); intended = false; radioLoading = false; waitingForRadio = false
            SongPlayer.onYtmQueueChanged()
        }
        val target = ms.coerceIn(0, picked?.durationMs?.toLong()?.takeIf { it > 0 } ?: Long.MAX_VALUE)
        lastState = lastState?.copy(positionMs = target, timestampMs = System.currentTimeMillis())
        publish(lastState, loading = true)
        command { page.seek(target) }
    }
    fun setRepeat(mode: Int) {
        repeat = mode
        val wasWaiting = waitingForRadio
        if (mode != 0) {
            autoplay.cancel(); radioLoading = false; waitingForRadio = false
            dropRadioTail()
            if (wasWaiting) finishQueue() else SongPlayer.onYtmQueueChanged()
        } else { radioTriedSeed = null; prefetchRadio() }
    }
    fun setShuffle(on: Boolean) {
        shuffle = on
        if (on) {
            val tail = list.zip(queueIds).drop(index + 1).shuffled()
            list = list.take(index + 1) + tail.map { it.first }
            queueIds = queueIds.take(index + 1) + tail.map { it.second }
        }
        publish(lastState, false)
    }
    fun queueItems(): Pair<List<QueueItem>, List<QueueItem>> {
        val rows = list.drop(index + 1).mapIndexed { i, song ->
            QueueItem(song, uri(song), queueIds.getOrElse(index + 1 + i) { "" }, "ytmusic")
        }
        return rows.filter { it.uid in manual } to rows.filter { it.uid !in manual }
    }
    fun enqueue(songs: List<SongsModel>, next: Boolean): Int {
        val valid = songs.filter { if (sourceMode) it.spotifyTrackId.isNotBlank() && !it.isEpisode && !it.isChapter else uri(it).startsWith("ytmusic:track:") }
        if (valid.isEmpty()) return 0
        if (!ensureQueue()) return 0
        val ids = valid.map { java.util.UUID.randomUUID().toString() }
        val at = if (next) index + 1 else (queueIds.indexOfLast { it in manual } + 1).coerceAtLeast(index + 1)
        list = list.take(at) + valid + list.drop(at)
        queueIds = queueIds.take(at) + ids + queueIds.drop(at)
        manual += ids
        publish(lastState, false)
        return valid.size
    }
    /** Change only YTM's suggested tail; the current track and explicit queue stay intact. */
    fun replaceRecommendations(songs: List<SongsModel>): Int {
        if (!ensureQueue()) return 0
        autoplay.cancel(); radioLoading = false; radioFailed = false; waitingForRadio = false
        val kept = list.zip(queueIds).drop(index + 1).filter { it.second in manual }
        val fresh = if (sourceMode) com.music.spotui.extensions.AudioRoute.continuation(songs,
            (listOfNotNull(picked) + kept.map { it.first }).map { it.spotifyTrackId })
            else com.music.spotui.data.entity.freshYtmRecommendations(uri(picked!!), kept.map { it.first }, songs)
        list = list.take(index + 1) + kept.map { it.first } + fresh
        queueIds = queueIds.take(index + 1) + kept.map { it.second } + fresh.map { java.util.UUID.randomUUID().toString() }
        manual.retainAll(kept.map { it.second }.toSet())
        radioOrigins.keys.retainAll(queueIds.take(index + 1).toSet())
        publish(lastState, false)
        return fresh.size
    }
    private fun ensureQueue(): Boolean {
        if (active) return picked != null
        val previous = SongPlayer.engineQueue.value
        val current = previous.current ?: return false
        if (!uri(current).startsWith("ytmusic:track:")) return false
        val at = SongPlayer.getCurrentPosition()
        val duration = SongPlayer.getDuration()
        list = listOf(current) + previous.queued.map { it.song } + previous.nextUp.map { it.song }
        queueIds = list.map { java.util.UUID.randomUUID().toString() }
        manual.clear(); manual += queueIds.drop(1).take(previous.queued.size)
        index = 0; active = true; intended = false; readyForState = false
        context = SongPlayer.nowPlaying.value.contextUri
        name = SongPlayer.nowPlaying.value.contextName
        lastState = PageState(id(current), true, false, at, System.currentTimeMillis(), duration)
        return true
    }
    fun skipTo(uid: String) { queueIds.indexOf(uid).takeIf { it >= 0 }?.let(::playIndex) }
    fun remove(uid: String) {
        val at = queueIds.indexOf(uid)
        if (at <= index) return
        list = list.filterIndexed { i, _ -> i != at }
        queueIds = queueIds.filterIndexed { i, _ -> i != at }
        manual -= uid; radioOrigins.remove(uid); publish(lastState, false)
    }
    fun clearQueued() {
        val keep = queueIds.indices.filter { it <= index || queueIds[it] !in manual }
        list = keep.map { list[it] }; queueIds = keep.map { queueIds[it] }
        manual.clear(); publish(lastState, false)
    }
    fun move(uid: String, target: String?, after: Boolean, intoQueue: Boolean = false) {
        val at = queueIds.indexOf(uid)
        if (at <= index) return
        val rows = list.zip(queueIds).toMutableList()
        val row = rows.removeAt(at)
        val anchor = rows.indexOfFirst { it.second == target }
        val destination = if (target == null) index + 1 else if (anchor > index) anchor + (if (after) 1 else 0) else return
        rows.add(destination.coerceAtMost(rows.size), row)
        list = rows.map { it.first }; queueIds = rows.map { it.second }
        if (intoQueue) { manual += uid; radioOrigins.remove(uid) }
        publish(lastState, false)
    }
    private fun command(action: suspend () -> Unit) = scope.launch {
        if (!active || !readyForState) return@launch
        try { action() } catch (e: CancellationException) { throw e }
        catch (e: Exception) { AppLog.d("ytmusic command failed: ${e.javaClass.simpleName}") }
    }
    suspend fun awaitStopped() { cleanup?.join() }

    fun stop() {
        if (!active) return
        SongPlayer.onYtmStopped()
        active = false
        YtmRuntime.host.setPlaybackVisible(false)
        readyForState = false
        intended = false
        generation++
        autoplay.cancel()
        radioLoading = false; waitingForRadio = false
        job?.cancel()
        recovery?.cancel()
        control?.cancel()
        pendingPaused = null
        cleanup = scope.launch { runCatching { page.setAudible(false); page.pause() }; if (!YtmRuntime.available) YtmRuntime.host.unload() }
    }
}
