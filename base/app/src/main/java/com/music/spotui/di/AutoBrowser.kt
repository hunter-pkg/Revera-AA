package com.music.spotui.di

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat.MediaItem
import android.support.v4.media.MediaDescriptionCompat
import app.myspoti.engine.R
import app.myspoti.host.android.MyspotiRuntime
import com.music.spotui.data.api.Response
import com.music.spotui.data.entity.ContextPageModel
import com.music.spotui.data.entity.HomeItem
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.offline.LocalPlayPlan
import com.music.spotui.data.offline.OfflineCollections
import com.music.spotui.data.offline.OfflineStore
import com.music.spotui.data.offline.OfflineTrack
import app.myspoti.api.MediaKind
import app.myspoti.api.best
import app.myspoti.api.groupRecents
import com.music.spotui.data.DataSaver
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The hidden player did not come up in time (cold start, no network). The browse answer is
 * an empty folder then — MediaBrowserCompat has no error reply — and the log says why.
 */
class AudioNotReady(what: String) : IllegalStateException("player not ready: $what")

/**
 * Android Auto / media browser tree, built from the app's own data (not the web page).
 *
 * Root tabs (Auto allows four): Home (recently played, then the home feed's shelves, each a titled
 * group), Library (Liked Songs, playlists, albums, artists), Podcasts (New episodes, then the
 * followed shows), Downloads (served from the files, no network needed). Search answers songs,
 * playlists, albums, artists, podcasts and episodes as titled groups.
 * Tapping a song plays it in its context, the way the album / playlist screens do: a downloaded
 * song plays the local copy (see [playTrack]). "Start radio" items start Spotify's radio.
 *
 * Media ids: "home", "library", "podcasts", "downloads" (tabs); "liked", "playlists", "albums", "artists",
 * "dsongs", "newep" (lists); "pl:<id>", "al:<id>", "ar:<id>|<name>", "dl:<list uri>", "sh:<show id>" (contexts);
 * "t|<context uri>|<play key>" (a song), "d|<list uri or empty>|<track id>" (a downloaded song),
 * "radio|<seed uri>|<fallback song uri>" (start a radio).
 */
object AutoBrowser {
    const val ROOT = "root"
    private const val TIMEOUT_MS = 15_000L
    /**
     * The most one folder lists. A library of thousands of liked songs, each with a cover the car
     * fetches through [ArtworkProvider] (a binder thread held per image), is what froze Android
     * Auto's screen; the car shows no more than a page of a list while driving anyway.
     */
    private const val MAX_ITEMS = 300
    /** Cold start: the car binds before the hidden Web Player is up; browse waits this long. */
    private const val READY_WAIT_MS = 25_000L
    /** Home: how many recents, shelves and items per shelf (the car pages through a long tab slowly). */
    private const val HOME_RECENTS = 8
    private const val HOME_SHELVES = 6
    private const val HOME_PER_SHELF = 10

    private const val STYLE_LIST = 1
    private const val STYLE_GRID = 2
    private const val KEY_BROWSABLE = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
    private const val KEY_PLAYABLE = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
    private const val KEY_GROUP = "android.media.browse.CONTENT_STYLE_GROUP_TITLE_HINT"

    // Contexts recently listed, so a tap plays with the right queue: the last few only, in the order used.
    private val pages: MutableMap<String, ContextPageModel> = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, ContextPageModel>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ContextPageModel>) = size > MAX_PAGES
        })
    private const val MAX_PAGES = 30
    /** How long a long list keeps coming in after its first page was shown ([contextPage]). */
    private const val FULL_LIST_MS = 120_000L
    private const val LIKED_URI = "spotify:collection:tracks"
    /** [ContextPageModel.type] of a show's episodes listed here. */
    private const val SHOW = "show"

    /** The account signs out: nothing it listed stays for the next one. */
    fun clearSession() = pages.clear()
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    /**
     * Browse for [parentId]. The tabs, the Library list and the Downloads answer at once (no
     * session, no network); every other node needs the session, and waits for it instead of
     * returning an empty list, which Android Auto keeps as the folder's content until it
     * unsubscribes (issue #41, cold start).
     */
    suspend fun children(context: Context, parentId: String): List<MediaItem> {
        when {
            parentId == ROOT -> return listOfNotNull(
                tab(context, "home", R.string.aa_home, "aa_ic_home", STYLE_GRID),
                tab(context, "library", R.string.aa_library, "aa_ic_library", STYLE_LIST),
                if (com.music.spotui.data.api.Features.PODCASTS) tab(context, "podcasts", R.string.recents_filter_podcasts, "aa_ic_podcasts", STYLE_LIST) else null,
                tab(context, "downloads", R.string.aa_downloads, "aa_ic_downloads", STYLE_LIST),
            )
            parentId == "library" -> return libraryTab(context)
            parentId == "downloads" -> return downloadsTab(context)
            parentId == "dsongs" -> return downloadedSongs("")
            parentId.startsWith("dl:") -> return downloadedSongs(parentId.removePrefix("dl:"))
        }
        // No connection: a downloaded list opens from its files, the web page is not needed.
        if (!OfflineStore.isOnline(context)) offlineContext(parentId)?.let { return it }
        if (!awaitPlayer()) throw AudioNotReady("browse $parentId")
        return when {
            parentId == "home" -> homeTab(context)
            parentId == "playlists" || parentId == "albums" -> {
                val wantPlaylists = parentId == "playlists"
                val entries = (firstResult { Graph.api.getLibrary() } ?: emptyList())
                    .filter { it.isPlaylist == wantPlaylists && it.spotifyId != com.music.spotui.data.api.Api.HomeCache.LIKED_SONGS_ID }
                entries.take(MAX_ITEMS).map { e ->
                    browsable(if (wantPlaylists) "pl:${e.spotifyId}" else "al:${e.spotifyId}", e.name, art(e.coverUri), subtitle = e.subtitle)
                }
            }
            parentId == "artists" -> Graph.api.getFollowedArtists().filter { it.id.isNotBlank() }.take(MAX_ITEMS).map { a ->
                browsable("ar:${a.id}|${a.name}", a.name, art(a.coverUri))
            }
            parentId == "podcasts" -> podcastsTab(context)
            parentId == "newep" -> Graph.api.getNewEpisodes().take(MAX_ITEMS).map { playable("", it) }
            parentId.startsWith("sh:") -> showEpisodes(parentId.removePrefix("sh:"))
            parentId == "liked" || parentId.startsWith("pl:") || parentId.startsWith("al:") -> tracksOf(context, contextPage(parentId))
            parentId.startsWith("ar:") -> {
                val (id, name) = parentId.removePrefix("ar:").split("|", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                val overview = firstResult { Graph.api.getArtistOverview(name, id) } ?: return emptyList()
                val songs = context.getString(R.string.aa_songs)
                listOf(radioItem(context, "spotify:artist:$id", "", name)) +
                    overview.topTracks.map { playable("spotify:artist:$id", it.song, songs) } +
                    overview.popularReleases.filter { it.spotifyId.isNotBlank() }.take(12).map {
                        browsable("al:${it.spotifyId}", it.name, art(it.coverUri), subtitle = it.year, group = context.getString(R.string.aa_albums))
                    }
            }
            else -> emptyList()
        }
    }

    // ── Tabs ──

    private fun tab(context: Context, id: String, title: Int, icon: String, style: Int): MediaItem {
        val d = MediaDescriptionCompat.Builder().setMediaId(id).setTitle(context.getString(title))
            .setIconUri(Uri.parse("android.resource://${context.packageName}/drawable/$icon"))
            .setExtras(hints(style, null)).build()
        return MediaItem(d, MediaItem.FLAG_BROWSABLE)
    }

    private fun libraryTab(context: Context): List<MediaItem> = listOf(
        browsable("liked", context.getString(R.string.collection_liked_songs_title), resource(context, "aa_ic_liked"), grid = false),
        browsable("playlists", context.getString(R.string.aa_playlists), resource(context, "aa_ic_playlists"), grid = false),
        browsable("albums", context.getString(R.string.aa_albums), resource(context, "aa_ic_albums"), grid = false),
        browsable("artists", context.getString(R.string.aa_artists), resource(context, "aa_ic_artists"), grid = false),
    )

    /**
     * "New episodes" (the episodes not played yet of the followed shows), then the followed shows
     * (the phone's Library > Podcasts). Spotify not answering is an error, not an empty tab.
     */
    private suspend fun podcastsTab(context: Context): List<MediaItem> {
        val entries = Graph.api.followedShows().getOrElse { throw AudioNotReady("podcasts: ${it.message}") }
        val shows = context.getString(R.string.recents_filter_podcasts)
        return entries.take(MAX_ITEMS).mapNotNull { e ->
            val showPrefix = com.music.spotui.data.api.Api.SHOW_PREFIX
            when {
                e.spotifyId == com.music.spotui.data.api.Api.NEW_EPISODES_ID ->
                    browsable("newep", e.name, art(e.coverUri), subtitle = e.subtitle, grid = false)
                e.spotifyId.startsWith(showPrefix) ->
                    browsable("sh:" + e.spotifyId.removePrefix(showPrefix), e.name, art(e.coverUri), subtitle = e.subtitle, grid = false, group = shows)
                else -> null
            }
        }
    }

    /** A show's latest episodes (the first page, newest first); a tap plays the episode in its show, as the show screen does. */
    private suspend fun showEpisodes(showId: String): List<MediaItem> {
        val episodes = firstResult { Graph.api.getShowEpisodes(showId) }.orEmpty()
        if (episodes.isEmpty()) return emptyList()
        val page = ContextPageModel(uri = "spotify:show:$showId", type = SHOW, name = episodes.first().album,
            coverUri = episodes.first().coverUri, tracks = episodes.take(MAX_ITEMS))
        pages[page.uri] = page
        return page.tracks.map { playable(page.uri, it) }
    }

    /** Recently played, then the home feed's shelves (mixes, jump back in, …), each a titled group. */
    private suspend fun homeTab(context: Context): List<MediaItem> = kotlinx.coroutines.coroutineScope {
        val recents = async { runCatching { recentItems(context) }.getOrDefault(emptyList()) }
        val feed = async { runCatching { firstResult { Graph.api.getHomeFeed() } }.getOrNull() }
        val out = ArrayList<MediaItem>(recents.await())
        feed.await()?.sections?.take(HOME_SHELVES)?.forEach { section ->
            val title = section.title.ifBlank { context.getString(R.string.aa_home) }
            section.items.mapNotNull { homeItem(it, title) }.take(HOME_PER_SHELF).let(out::addAll)
        }
        out
    }

    private fun likedIcon(url: String?, context: Context = Graph.app): Uri? =
        art(url?.takeIf { it.isNotBlank() } ?: LIKED_COVER_URL) ?: resource(context, "aa_ic_liked")

    private fun homeItem(item: HomeItem, group: String): MediaItem? = when (item) {
        is HomeItem.Playlist -> {
            val isLiked = item.id == com.music.spotui.data.api.Api.HomeCache.LIKED_SONGS_ID
            val icon = if (isLiked) likedIcon(item.imageUrl) else art(item.imageUrl)
            browsable(if (isLiked) "liked" else "pl:${item.id}", item.name, icon, group = group)
                .takeIf { item.id.isNotBlank() }
        }
        is HomeItem.Album -> browsable("al:${item.id}", item.name, art(item.imageUrl), subtitle = item.artists, group = group).takeIf { item.id.isNotBlank() }
        is HomeItem.Artist -> browsable("ar:${item.id}|${item.name}", item.name, art(item.imageUrl), group = group).takeIf { item.id.isNotBlank() }
        else -> null
    }

    /** The account's recents (all devices): playlists, albums, artists and Liked Songs, as a group. */
    private suspend fun recentItems(context: Context): List<MediaItem> {
        val entries = withTimeoutOrNull(TIMEOUT_MS) { MyspotiRuntime.api.recents.recentEntries(0, 50).items } ?: return emptyList()
        val title = context.getString(R.string.aa_recent)
        val seen = HashSet<String>()
        return groupRecents(entries).flatMap { it.groups }.filter { it.music }.mapNotNull { g ->
            val c = g.context
            val id = c.uri.substringAfterLast(':')
            val mediaId = when {
                c.kind == MediaKind.PLAYLIST -> "pl:$id"
                c.kind == MediaKind.ALBUM -> "al:$id"
                c.kind == MediaKind.ARTIST -> "ar:$id|${c.title}"
                c.kind == MediaKind.COLLECTION && c.uri == "spotify:collection:tracks" -> "liked"
                else -> return@mapNotNull null
            }
            if (id.isBlank() || !seen.add(mediaId)) return@mapNotNull null
            val icon = if (mediaId == "liked") likedIcon(c.images.best(300)?.url, context) else art(c.images.best(300)?.url)
            browsable(mediaId, c.title, icon, subtitle = c.subtitle.orEmpty(), group = title)
        }.take(HOME_RECENTS)
    }

    // ── Downloads (from the files, no session) ──

    private fun downloadsTab(context: Context): List<MediaItem> {
        val out = ArrayList<MediaItem>()
        val songs = OfflineStore.list()
        if (songs.isNotEmpty()) out += browsable(
            "dsongs", context.getString(R.string.aa_downloaded_songs), downloadedCover(context, songs.first()),
            subtitle = songs.size.toString(), grid = false,
        )
        val lists = context.getString(R.string.aa_downloaded_lists)
        OfflineCollections.collections.values.sortedBy { it.name.lowercase() }.take(MAX_ITEMS).forEach { c ->
            val first = c.trackIds.firstNotNullOfOrNull { OfflineStore.tracks[it] }
            out += browsable("dl:${c.uri}", c.name, first?.let { downloadedCover(context, it) }, group = lists)
        }
        return out
    }

    /** The downloaded songs of the list at [listUri] (all of them when empty), as local-play items. */
    private fun downloadedSongs(listUri: String): List<MediaItem> =
        downloadedIds(listUri).take(MAX_ITEMS).mapNotNull { OfflineStore.tracks[it] }.map { t ->
            val d = MediaDescriptionCompat.Builder().setMediaId("d|$listUri|${t.trackId}")
                .setTitle(t.title).setSubtitle(t.artist).setIconUri(ArtworkProvider.uriForDownloaded(t))
                .setExtras(hints(STYLE_LIST, null)).build()
            MediaItem(d, MediaItem.FLAG_PLAYABLE)
        }

    /** Track ids of the downloaded songs of a list in its order, or of every download (newest first). */
    private fun downloadedIds(listUri: String): List<String> {
        if (listUri.isBlank()) return OfflineStore.list().map { it.trackId }
        val c = OfflineCollections.collections[listUri] ?: return emptyList()
        val ordered = OfflineCollections.offlinePage(listUri)?.tracks?.map { it.spotifyTrackId.ifBlank { it.url } }.orEmpty()
        return (ordered + c.trackIds).distinct().filter(OfflineStore::isDownloaded)
    }

    private fun downloadedCover(context: Context, t: OfflineTrack): Uri? = ArtworkProvider.uriForDownloaded(t)

    /** Offline, a downloaded list (or Liked Songs) opens from its stored page; null when it was never downloaded. */
    private fun offlineContext(parentId: String): List<MediaItem>? {
        val uri = when {
            parentId == "liked" -> "spotify:collection:tracks"
            parentId.startsWith("pl:") -> "spotify:playlist:${parentId.removePrefix("pl:")}"
            parentId.startsWith("al:") -> "spotify:album:${parentId.removePrefix("al:")}"
            else -> return null
        }
        if (!OfflineCollections.isDownloaded(uri)) return null
        return downloadedSongs(uri)
    }

    // ── Search ──

    private const val LIKED_COVER_URL = "https://misc.scdn.co/liked-songs/liked-songs-640.png"
    private val PLAYLIST_KEYWORD_REGEX = Regex(
        """\b(playlist|playlists|hits?|mix|mixes|daylist|daily\s+mix|top\s+\d+|top\s+hits|best\s+of|essentials|vibes|party|workout|chill|lofi|lo\s+fi|beats|collection|liked\s+songs|charts?|trending|favorites|favourites|evergreen|melodies|classics|nonstop|jukebox|discover\s+weekly|release\s+radar)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val PLAYLIST_STRIP_REGEX = Regex("""\bplaylists?\b""", RegexOption.IGNORE_CASE)
    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]+""")

    private fun normalizeQuery(text: String): String =
        NON_ALNUM_REGEX.replace(text.lowercase(), " ").trim()

    private fun compactQuery(norm: String): String = norm.replace(" ", "")

    private fun cleanPlaylistQuery(raw: String): String =
        PLAYLIST_STRIP_REGEX.replace(raw, " ").replace(Regex("""\s+"""), " ").trim().ifBlank { raw.trim() }

    private fun looksLikePlaylistQuery(query: String, extras: Bundle? = null): Boolean {
        val focus = extras?.getString("android.intent.extra.focus").orEmpty()
        if (focus == "vnd.android.cursor.item/playlist") return true
        if (!extras?.getString("android.intent.extra.playlist").isNullOrBlank()) return true
        val userQuery = extras?.getString("android.intent.extra.user_query").orEmpty()
        return PLAYLIST_KEYWORD_REGEX.containsMatchIn(query) || PLAYLIST_KEYWORD_REGEX.containsMatchIn(userQuery)
    }

    private val DAYLIST_PLAYLIST_ID = "37i9dQZF1EP6YuccBxUcC1"
    private val SONG_RADIO_REGEX = Regex(
        """^(?:(?:start|play|turn on|open|begin) )?(?:a |the |my |this |current )?(?:song |songs |some |sound |track )?radio(?: (?:on|from|for|based on) (?:this|the current|current|the playing|playing|now playing)(?: (?:song|track))?)?$"""
    )
    private val SONG_RADIO_MISHEARD_REGEX = Regex(
        """^(?:(?:start|play|turn on|open|begin) )?(?:saavn|savan) radio$"""
    )
    private val NAMED_RADIO_REGEX = Regex(
        """^(?:(?:start|play|turn on|open|begin) )?(.+?) (?:(?:song|track|artist) )?radio$"""
    )
    private val RADIO_STOP_WORDS = setOf(
        "on", "the", "in", "to", "of", "at", "by", "up", "turn", "a", "an", "my", "this", "for", "from", "with", "under", "over", "into", "out"
    )
    private val DAYLIST_QUERY_REGEX = Regex("""^(?:my |the |spotify |spotify s )?day ?list$""")
    private val DAYLIST_WORD_REGEX = Regex("""\bday ?list\b""", RegexOption.IGNORE_CASE)
    private val YEAR_REGEX = Regex("""\b(?:19|20)\d{2}\b""")
    private val YEAR_PLAYLIST_WORD_REGEX = Regex(
        """\b(?:hits?|melodies|classics?|playlist|mix|mixes|throwbacks?|chartbusters?|songs?|music|top|best|malayalam|tamil|hindi|telugu|kannada|punjabi|bollywood|kollywood|mollywood|english|korean|kpop|pop|rock|rap|hip\s*hop|edm|indie|jazz|lofi|romance|romantic|sad|party|workout|chill|devotional|bhakti|retro|old|latest|new)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val SHUFFLE_WORD_REGEX = Regex("""\b(?:shuffle|shuffled)\b""", RegexOption.IGNORE_CASE)

    @Suppress("DEPRECATION")
    private fun extraValue(extras: Bundle, key: String): Any? = extras.get(key)

    private fun buildCompoundQuery(target: String): String? {
        val words = target.split(" ").filter { it.isNotBlank() }
        if (words.size < 2) return null
        if (words.size == 2) return words[0] + words[1]
        val bigramCounts = HashMap<String, Int>()
        for (i in 0 until words.lastIndex) {
            val pair = "${words[i]} ${words[i + 1]}"
            bigramCounts[pair] = (bigramCounts[pair] ?: 0) + 1
        }
        val repeated = bigramCounts.entries.filter { it.value >= 2 }.maxByOrNull { it.value }?.key
        if (repeated != null) return target.replace(repeated, repeated.replace(" ", ""))
        return "${words[0]}${words[1]} ${words.drop(2).joinToString(" ")}"
    }
    private val GENERIC_PLAYLIST_WORDS = setOf("hits", "hit", "songs", "song", "playlist", "mix", "top", "best", "music", "tracks", "new", "latest")

    private fun pickBestPlaylist(
        playlists: List<com.music.spotui.data.entity.LibraryEntry>,
        query: String,
        allowFallbackFirst: Boolean,
        exactOnly: Boolean = false,
    ): com.music.spotui.data.entity.LibraryEntry? {
        val valid = playlists.filter { it.spotifyId.isNotBlank() && !it.isFolder }
        if (valid.isEmpty()) return null
        val cleaned = normalizeQuery(cleanPlaylistQuery(query))
        val target = cleaned.removePrefix("my ").trim().ifBlank { cleaned }
        if (target.isEmpty()) return if (allowFallbackFirst) valid.firstOrNull() else null
        valid.firstOrNull { normalizeQuery(it.name) == target }?.let { return it }
        if (exactOnly) return null
        valid.firstOrNull { normalizeQuery(it.name).startsWith(target) }?.let { return it }
        valid.firstOrNull { normalizeQuery(it.name).contains(target) }?.let { return it }
        val tokens = target.split(" ").filter { it.length >= 2 }
        if (tokens.isNotEmpty()) {
            val requestedYears = YEAR_REGEX.findAll(target).map { it.value }.toSet()
            val coreTokens = tokens.filter { it !in requestedYears && it !in GENERIC_PLAYLIST_WORDS }
            valid.firstOrNull { p ->
                val n = normalizeQuery(p.name)
                tokens.all { n.contains(it) }
            }?.let { return it }
            val bestByOverlap = valid.maxByOrNull { p ->
                val n = normalizeQuery(p.name)
                val tokenHits = tokens.count { n.contains(it) }
                val coreHits = coreTokens.count { n.contains(it) }
                val yearHits = requestedYears.count { n.contains(it) }
                val yearBonus = if (yearHits > 0 && (coreTokens.isEmpty() || coreHits > 0)) yearHits * 100 else 0
                yearBonus + tokenHits * 10 + coreHits * 3
            }
            if (bestByOverlap != null) {
                val bn = normalizeQuery(bestByOverlap.name)
                val matched = tokens.count { bn.contains(it) }
                val yearMissing = requestedYears.isNotEmpty() && requestedYears.none { bn.contains(it) }
                val yearMatched = requestedYears.isNotEmpty() && requestedYears.any { bn.contains(it) } && (coreTokens.isEmpty() || coreTokens.any { bn.contains(it) })
                if (!yearMissing && (yearMatched || matched >= 2 || (allowFallbackFirst && matched >= 1))) return bestByOverlap
                if (yearMissing && allowFallbackFirst && matched >= 1) return bestByOverlap
            }
        }
        return if (allowFallbackFirst) valid.firstOrNull() else null
    }

    private val SHUFFLE_PREFIX_REGEX = Regex("^\\s*shuffle\\s+(.+)\\z", RegexOption.IGNORE_CASE)
    private val SHUFFLE_SUFFIX_REGEX = Regex("^(.+?)\\s+(?:on\\s+shuffle|shuffled)\\s*\\z", RegexOption.IGNORE_CASE)
    private val voicePlaylistCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    @Volatile private var pendingVoiceKey: String? = null
    @Volatile private var pendingVoiceShuffle: Boolean = false
    @Volatile private var pendingVoiceAt: Long = 0L

    private suspend fun startNode(node: String, wantsShuffle: Boolean): Boolean {
        val page = contextPage(node)?.takeIf { it.tracks.isNotEmpty() } ?: return false
        pages[page.uri] = page
        SongPlayer.registerContextName(page.uri, page.name)
        val chosen = if (wantsShuffle) page.tracks.random() else page.tracks.first()
        val prefix = if (wantsShuffle) "shuf" else "t"
        play(prefix + "|" + page.uri + "|" + chosen.url)
        return true
    }

    private suspend fun playPlaylistEntry(entry: com.music.spotui.data.entity.LibraryEntry, shuffle: Boolean = false): Boolean {
        val node = if (entry.spotifyId == com.music.spotui.data.api.Api.HomeCache.LIKED_SONGS_ID) "liked" else "pl:" + entry.spotifyId
        val loaded = contextPage(node)?.takeIf { it.tracks.isNotEmpty() } ?: return false
        val page = if (loaded.name.isBlank() && entry.name.isNotBlank()) loaded.copy(name = entry.name) else loaded
        pages[page.uri] = page
        SongPlayer.registerContextName(page.uri, page.name)
        val freshVoice = android.os.SystemClock.elapsedRealtime() - pendingVoiceAt < 15_000L
        val doShuffle = shuffle || (freshVoice && pendingVoiceShuffle)
        if (freshVoice) pendingVoiceKey?.takeIf { it.isNotBlank() }?.let { k ->
            if (voicePlaylistCache.size >= 30) voicePlaylistCache.clear()
            voicePlaylistCache[k] = node
        }
        pendingVoiceKey = null; pendingVoiceShuffle = false
        val chosen = if (doShuffle) page.tracks.random() else page.tracks.first()
        val prefix = if (doShuffle) "shuf" else "t"
        play(prefix + "|" + page.uri + "|" + chosen.url)
        return true
    }

    suspend fun search(query: String): List<MediaItem> {
        if (!awaitPlayer()) throw AudioNotReady("search")
        val searchTerm = cleanPlaylistQuery(query)
        // The last answer: the music comes first, the podcasts and episodes in a second one.
        val (r, libraryPlaylists) = kotlinx.coroutines.coroutineScope {
            val searchJob = async { lastResult { Graph.api.searchEverything(searchTerm) } }
            val libraryJob = async {
                runCatching {
                    (firstResult { Graph.api.getLibrary() } ?: emptyList())
                        .filter { it.isPlaylist && it.spotifyId.isNotBlank() && !it.isFolder }
                }.getOrDefault(emptyList())
            }
            searchJob.await() to libraryJob.await()
        }
        if (r == null && libraryPlaylists.isEmpty()) return emptyList()
        val context = Graph.app
        val target = normalizeQuery(searchTerm)
        val matchedLibrary = if (target.isNotEmpty()) {
            libraryPlaylists.filter {
                val n = normalizeQuery(it.name)
                n.isNotEmpty() && (n == target || n.contains(target) || (n.length >= 3 && target.contains(n)))
            }
        } else emptyList()
        val seenPl = HashSet<String>()
        val mergedPlaylists = ArrayList<com.music.spotui.data.entity.LibraryEntry>()
        (matchedLibrary + r?.playlists.orEmpty().filter { it.spotifyId.isNotBlank() && !it.isFolder }).forEach {
            if (seenPl.add(it.spotifyId)) mergedPlaylists += it
        }
        val playlistItems = mergedPlaylists.take(8)
        val topSongExact = r?.songs?.firstOrNull()?.let { normalizeQuery(it.title) == target } == true
        val preferPlaylists = looksLikePlaylistQuery(query) ||
            matchedLibrary.isNotEmpty() ||
            (!topSongExact && pickBestPlaylist(playlistItems, query, allowFallbackFirst = false, exactOnly = true) != null)

        val songs = r?.songs.orEmpty().take(if (preferPlaylists) 6 else 8)
        val out = ArrayList<MediaItem>()
        val playlistsTitle = context.getString(R.string.aa_playlists)
        val songsTitle = context.getString(R.string.aa_songs)

        fun addPlaylists() {
            playlistItems.forEach {
                val isLiked = it.spotifyId == com.music.spotui.data.api.Api.HomeCache.LIKED_SONGS_ID
                val id = if (isLiked) "liked" else "pl:${it.spotifyId}"
                val icon = if (isLiked) likedIcon(it.coverUri, context) else art(it.coverUri)
                out += browsable(id, it.name, icon, subtitle = it.subtitle, group = playlistsTitle)
            }
        }
        fun addSongs() {
            songs.firstOrNull()?.let { out += radioItem(context, it.url, it.url, it.title) }
            songs.forEach { out += playable("", it, songsTitle) }
        }

        if (preferPlaylists) {
            addPlaylists()
            addSongs()
        } else {
            addSongs()
            addPlaylists()
        }

        val albums = context.getString(R.string.aa_albums)
        r?.albums.orEmpty().filter { it.spotifyId.isNotBlank() }.take(6).forEach {
            out += browsable("al:${it.spotifyId}", it.name, art(it.coverUri), subtitle = it.artists, group = albums)
        }
        val artists = context.getString(R.string.aa_artists)
        r?.artists.orEmpty().filter { it.id.isNotBlank() }.take(6).forEach {
            out += browsable("ar:${it.id}|${it.name}", it.name, art(it.coverUri), group = artists)
        }
        val podcasts = context.getString(R.string.recents_filter_podcasts)
        r?.shows.orEmpty().filter { it.id.isNotBlank() }.take(6).forEach {
            out += browsable("sh:${it.id}", it.name, art(it.coverUri), subtitle = it.publisher, group = podcasts)
        }
        val episodes = context.getString(R.string.show_tab_episodes)
        r?.episodes.orEmpty().take(6).forEach { out += playable("", it, episodes) }
        return out
    }

    /** Voice search ("play X on Myspoti"): resolves matching playlists when requested, else the best track. */
    suspend fun playFromSearch(query: String, extras: Bundle? = null): Boolean {
        // A cold start asks before the page is up: waiting gives the answer, returning at
        // once would tell the driver nothing matched.
        if (!awaitPlayer()) {
            android.util.Log.w("Myspoti", "voice search dropped: the player page is not ready")
            return false
        }
        val focus = extras?.getString("android.intent.extra.focus").orEmpty()
        val playlistHint = extras?.getString("android.intent.extra.playlist")?.takeIf { it.isNotBlank() }
        val titleHint = extras?.getString("android.intent.extra.title")?.takeIf { it.isNotBlank() }
        val artistHint = extras?.getString("android.intent.extra.artist")?.takeIf { it.isNotBlank() }
        val userQuery = extras?.getString("android.intent.extra.user_query")?.takeIf { it.isNotBlank() }
        val extraSummary = extras?.keySet()?.sorted()?.joinToString(",") { k ->
            "$k=${extraValue(extras, k)?.toString()?.take(40).orEmpty()}"
        }.orEmpty()
        app.myspoti.host.android.AppLog.d(
            "voice search: q=\"$query\" focus=\"$focus\" pl=\"${playlistHint.orEmpty()}\" title=\"${titleHint.orEmpty()}\" artist=\"${artistHint.orEmpty()}\" uq=\"${userQuery.orEmpty()}\"" +
                if (extraSummary.isNotBlank()) " extras=[$extraSummary]" else ""
        )
        val rawQuery = (playlistHint ?: query).trim()
        if (rawQuery.isBlank()) return false

        val pMatch = SHUFFLE_PREFIX_REGEX.matchEntire(rawQuery)
        val sMatch = if (pMatch == null) SHUFFLE_SUFFIX_REGEX.matchEntire(rawQuery) else null
        val extraShuffle = extras?.keySet()?.any { k ->
            if (!k.contains("shuffle", ignoreCase = true)) false
            else when (val v = extraValue(extras, k)) {
                is Boolean -> v
                is Int -> v != 0
                is String -> v.equals("true", true) || v.equals("on", true) || v == "1" || v.equals("all", true)
                else -> false
            }
        } == true
        val wantsShuffle = pMatch != null || sMatch != null || extraShuffle ||
            (userQuery != null && SHUFFLE_WORD_REGEX.containsMatchIn(userQuery))
        val effectiveQuery = (pMatch?.groupValues?.get(1) ?: sMatch?.groupValues?.get(1) ?: rawQuery).trim()
        if (effectiveQuery.isBlank()) return false

        val searchTerm = cleanPlaylistQuery(effectiveQuery)
        val target = normalizeQuery(searchTerm)
        val effNorm = normalizeQuery(effectiveQuery)
        val uqNorm = userQuery?.let(::normalizeQuery).orEmpty()
        val curUriNow = SongPlayer.nowPlaying.value.uri
        val isSongRadio = artistHint == null && (
            SONG_RADIO_REGEX.matches(effNorm) ||
                SONG_RADIO_REGEX.matches(target) ||
                (titleHint == null && SONG_RADIO_REGEX.matches(uqNorm)) ||
                (curUriNow.startsWith("spotify:track:") && (SONG_RADIO_MISHEARD_REGEX.matches(effNorm) || SONG_RADIO_MISHEARD_REGEX.matches(target)))
            )
        if (isSongRadio) {
            if (!curUriNow.startsWith("spotify:track:")) {
                app.myspoti.host.android.AppLog.d("voice search: song radio requested with no active track")
                return false
            }
            app.myspoti.host.android.AppLog.d("voice search: routing to song radio for $curUriNow")
            val radioId = Graph.api.radioPlaylistId(curUriNow) ?: return false
            return startNode("pl:$radioId", wantsShuffle)
        }
        val namedRadioMatch = NAMED_RADIO_REGEX.matchEntire(effNorm)
        if (namedRadioMatch != null) {
            val seedQuery = namedRadioMatch.groupValues[1].trim()
            val seedWords = seedQuery.split(" ").filter { it.isNotBlank() }
            if (seedWords.isNotEmpty() && seedWords.any { it !in RADIO_STOP_WORDS }) {
                val seedCompact = compactQuery(seedQuery)
                val curTitle = Graph.currentSongState.title.value
                val curNorm = normalizeQuery(curTitle)
                val curBase = normalizeQuery(curTitle.substringBefore('(').substringBefore('[').substringBefore(" - "))
                val curBaseCompact = compactQuery(curBase)
                val matchesCurrentTrack = curUriNow.startsWith("spotify:track:") && curNorm.isNotBlank() && (
                    curNorm == seedQuery ||
                        curBase == seedQuery ||
                        (seedCompact.length >= 4 && (compactQuery(curNorm) == seedCompact || curBaseCompact == seedCompact)) ||
                        (seedQuery.length >= 4 && (curNorm.startsWith(seedQuery) || curBase.startsWith(seedQuery)))
                    )
                if (matchesCurrentTrack) {
                    app.myspoti.host.android.AppLog.d("voice search: named radio \"$seedQuery\" matches current track $curUriNow")
                    val radioId = Graph.api.radioPlaylistId(curUriNow)
                    if (radioId != null && startNode("pl:$radioId", wantsShuffle)) return true
                }
                val wantsArtistRadio = effNorm.endsWith(" artist radio") || artistHint != null
                val seedResults = firstResult { Graph.api.searchEverything(seedQuery) }
                val seedSongs = seedResults?.songs.orEmpty()
                val seedArtists = seedResults?.artists.orEmpty().filter { it.id.isNotBlank() }
                fun radioSongScore(s: SongsModel): Int {
                    val nt = normalizeQuery(s.title)
                    val ct = compactQuery(nt)
                    val base = normalizeQuery(s.title.substringBefore('(').substringBefore('[').substringBefore(" - "))
                    val cb = compactQuery(base)
                    return when {
                        nt == seedQuery -> 6
                        base == seedQuery -> 5
                        seedCompact.length >= 4 && (ct == seedCompact || cb == seedCompact) -> 5
                        nt.startsWith(seedQuery) -> 4
                        seedCompact.length >= 4 && (ct.startsWith(seedCompact) || cb.startsWith(seedCompact)) -> 3
                        nt.contains(seedQuery) -> 2
                        seedCompact.length >= 5 && ct.contains(seedCompact) -> 1
                        else -> 0
                    }
                }
                fun radioArtistScore(name: String): Int {
                    val na = normalizeQuery(name)
                    val ca = compactQuery(na)
                    return when {
                        na == seedQuery -> 6
                        seedCompact.length >= 4 && ca == seedCompact -> 5
                        na.startsWith(seedQuery) -> 4
                        seedCompact.length >= 4 && ca.startsWith(seedCompact) -> 3
                        na.contains(seedQuery) -> 2
                        else -> 0
                    }
                }
                var bestSong = seedSongs.take(15).maxByOrNull { radioSongScore(it) }
                var bestSongScore = bestSong?.let(::radioSongScore) ?: 0
                if (bestSongScore < 3 && !wantsArtistRadio) {
                    val altSeed = buildCompoundQuery(seedQuery)
                    if (altSeed != null && altSeed != seedQuery) {
                        val altSongs = firstResult { Graph.api.searchEverything(altSeed) }?.songs.orEmpty()
                        val altBest = altSongs.take(15).maxByOrNull { radioSongScore(it) }
                        if (altBest != null && radioSongScore(altBest) >= 3 && radioSongScore(altBest) > bestSongScore) {
                            bestSong = altBest
                            bestSongScore = radioSongScore(altBest)
                        }
                    }
                }
                val bestArtist = seedArtists.take(8).maxByOrNull { radioArtistScore(it.name) }
                val bestArtistScore = bestArtist?.let { radioArtistScore(it.name) } ?: 0
                val songSeedUri = bestSong?.let { s ->
                    s.spotifyTrackId.takeIf { it.isNotBlank() }?.let { "spotify:track:$it" }
                        ?: s.url.substringBefore('|').takeIf { it.startsWith("spotify:track:") }
                }
                val artistSeedUri = bestArtist?.id?.takeIf { it.isNotBlank() }?.let { "spotify:artist:$it" }
                val chosenSeedUri = when {
                    wantsArtistRadio && artistSeedUri != null && bestArtistScore >= 3 -> artistSeedUri
                    bestSongScore >= 5 && songSeedUri != null -> songSeedUri
                    bestArtistScore >= 5 && artistSeedUri != null -> artistSeedUri
                    bestSongScore >= 3 && songSeedUri != null -> songSeedUri
                    bestArtistScore >= 3 && artistSeedUri != null -> artistSeedUri
                    else -> null
                }
                if (chosenSeedUri != null) {
                    app.myspoti.host.android.AppLog.d("voice search: named radio \"$seedQuery\" -> seed $chosenSeedUri")
                    val radioId = Graph.api.radioPlaylistId(chosenSeedUri)
                    if (radioId != null && startNode("pl:$radioId", wantsShuffle)) return true
                }
            }
        }
        val isDaylist = artistHint == null && (
            DAYLIST_QUERY_REGEX.matches(effNorm) ||
                DAYLIST_QUERY_REGEX.matches(target) ||
                (userQuery != null && DAYLIST_WORD_REGEX.containsMatchIn(userQuery))
            )
        if (isDaylist) {
            app.myspoti.host.android.AppLog.d("voice search: routing to Spotify Daylist")
            if (startNode("pl:$DAYLIST_PLAYLIST_ID", wantsShuffle)) return true
            val libDaylist = runCatching {
                (firstResult { Graph.api.getLibrary() } ?: emptyList())
                    .firstOrNull { it.isPlaylist && !it.isFolder && DAYLIST_WORD_REGEX.containsMatchIn(it.name) }
            }.getOrNull()
            if (libDaylist != null && playPlaylistEntry(libDaylist, shuffle = wantsShuffle)) return true
            val searchedDaylist = firstResult { Graph.api.searchEverything("daylist") }
                ?.playlists.orEmpty()
                .firstOrNull { it.spotifyId.isNotBlank() && !it.isFolder && DAYLIST_WORD_REGEX.containsMatchIn(it.name) }
            if (searchedDaylist != null && playPlaylistEntry(searchedDaylist, shuffle = wantsShuffle)) return true
            app.myspoti.host.android.AppLog.d("voice search: Daylist unavailable; skipping track fallback")
            return false
        }
        val hasYearPlaylistIntent = YEAR_REGEX.containsMatchIn(effectiveQuery) && YEAR_PLAYLIST_WORD_REGEX.containsMatchIn(effectiveQuery)
        val explicitPlaylist = looksLikePlaylistQuery(effectiveQuery, extras) || wantsShuffle || hasYearPlaylistIntent
        val isTrackFocus = focus == "vnd.android.cursor.item/audio" && !explicitPlaylist
        val wantsPlaylist = explicitPlaylist

        if (!isTrackFocus && (target == "liked songs" || target == "my liked songs" || target == "liked")) {
            if (startNode("liked", wantsShuffle)) return true
        }
        if (wantsPlaylist && target.isNotBlank()) {
            val cached = voicePlaylistCache[target]
            if (cached != null) {
                if (startNode(cached, wantsShuffle)) return true else voicePlaylistCache.remove(target)
            }
        }
        pendingVoiceKey = target.takeIf { wantsPlaylist }
        pendingVoiceShuffle = wantsShuffle
        pendingVoiceAt = android.os.SystemClock.elapsedRealtime()
        val (results, libraryPlaylists) = kotlinx.coroutines.coroutineScope {
            val searchJob = async { firstResult { Graph.api.searchEverything(searchTerm) } }
            val libraryJob = async {
                if (isTrackFocus) emptyList()
                else runCatching {
                    (firstResult { Graph.api.getLibrary() } ?: emptyList())
                        .filter { it.isPlaylist && it.spotifyId.isNotBlank() && !it.isFolder }
                }.getOrDefault(emptyList())
            }
            searchJob.await() to libraryJob.await()
        }

        val songs = results?.songs.orEmpty()
        val compactTarget = compactQuery(target)
        val normArtistHint = artistHint?.let(::normalizeQuery)?.takeIf { it.isNotBlank() }
        fun songMatchScore(s: SongsModel): Int {
            val nt = normalizeQuery(s.title)
            val ct = compactQuery(nt)
            val base = normalizeQuery(s.title.substringBefore('(').substringBefore('[').substringBefore(" - "))
            val compactBase = compactQuery(base)
            val titleScore = when {
                target.isEmpty() -> 0
                nt == target -> 6
                base == target -> 5
                compactTarget.length >= 4 && (ct == compactTarget || compactBase == compactTarget) -> 5
                nt.startsWith(target) -> 4
                compactTarget.length >= 4 && (ct.startsWith(compactTarget) || compactBase.startsWith(compactTarget)) -> 3
                nt.contains(target) -> 2
                compactTarget.length >= 5 && ct.contains(compactTarget) -> 1
                else -> 0
            }
            val artistBonus = if (normArtistHint != null && normalizeQuery(s.singer).contains(normArtistHint)) 2 else 0
            return titleScore + artistBonus
        }

        if (!isTrackFocus) {
            val libMatch = pickBestPlaylist(libraryPlaylists, effectiveQuery, allowFallbackFirst = false)
            if (libMatch != null && playPlaylistEntry(libMatch)) {
                app.myspoti.host.android.AppLog.d("voice search: matched library playlist \"${libMatch.name}\" (${libMatch.spotifyId})")
                return true
            }
            val publicPlaylists = results?.playlists.orEmpty()
            val hasStrongSongMatch = target.isNotBlank() && songs.take(15).any { songMatchScore(it) >= 3 }
            val publicMatch = when {
                wantsPlaylist -> pickBestPlaylist(publicPlaylists, effectiveQuery, allowFallbackFirst = true)
                !hasStrongSongMatch -> pickBestPlaylist(publicPlaylists, effectiveQuery, allowFallbackFirst = false, exactOnly = true)
                else -> null
            }
            if (publicMatch != null && playPlaylistEntry(publicMatch)) {
                app.myspoti.host.android.AppLog.d("voice search: matched public playlist \"${publicMatch.name}\" (${publicMatch.spotifyId})")
                return true
            }
        }
        var song = if (target.isBlank() || songs.size <= 1) songs.firstOrNull() else {
            songs.take(15).maxByOrNull { songMatchScore(it) } ?: songs.firstOrNull()
        } ?: return false
        val bestScore = songMatchScore(song)
        if (bestScore < 3 && target.isNotBlank() && !normalizeQuery(song.singer).contains(target)) {
            val altQuery = buildCompoundQuery(target)
            if (altQuery != null && altQuery != target) {
                val altSongs = firstResult { Graph.api.searchEverything(altQuery) }?.songs.orEmpty()
                val altBest = altSongs.take(15).maxByOrNull { songMatchScore(it) }
                if (altBest != null && songMatchScore(altBest) >= 3 && songMatchScore(altBest) > bestScore) {
                    app.myspoti.host.android.AppLog.d("voice search: compound retry \"$altQuery\" matched \"${altBest.title}\"")
                    song = altBest
                }
            }
        }
        app.myspoti.host.android.AppLog.d("voice search: matched track \"${song.title}\" (${song.url})")
        play("t||${song.url}")
        return true
    }

    /** [MyspotiRuntime.api.ready], waited for (bounded) — the page loads after the car connects. */
    private suspend fun awaitPlayer(): Boolean =
        MyspotiRuntime.api.ready.value ||
            withTimeoutOrNull(READY_WAIT_MS) { MyspotiRuntime.api.ready.first { it } } != null

    // ── Playing ──

    fun play(mediaId: String) {
        val parts = mediaId.split("|", limit = 3)
        if (parts.size < 3) return
        when (parts[0]) {
            "t" -> playTrack(parts[1].ifBlank { null }, parts[2])
            "shuf" -> playShuffled(parts[1].ifBlank { null }, parts[2])
            "d" -> playDownloaded(parts[1], parts[2])
            "radio" -> startRadio(parts[1], parts[2])
        }
    }

    private fun playShuffled(contextUri: String?, fallbackKey: String, reread: Boolean = true) {
        val page = contextUri?.let { pages[it] }
        val node = contextUri?.takeIf { page == null && reread }?.let(::nodeOf)
        if (node != null) {
            scope.launch {
                contextPage(node)?.let { pages[it.uri] = it }
                onMain { playShuffled(contextUri, fallbackKey, reread = false) }
            }
            return
        }
        if (page != null) SongPlayer.registerContextName(page.uri, page.name)
        playTrack(contextUri, page?.tracks?.randomOrNull()?.url ?: fallbackKey, reread = false)
        onMain { SongPlayer.setShuffle(true) }
    }

    private fun onMain(block: () -> Unit) { android.os.Handler(android.os.Looper.getMainLooper()).post(block) }

    private fun playTrack(contextUri: String?, key: String, reread: Boolean = true) {
        val page = contextUri?.let { pages[it] }
        // A list the car showed before this process started (or one listed long ago): read again,
        // so the song plays on in its list and not alone, then its radio (BUG-15).
        val node = contextUri?.takeIf { page == null && reread }?.let(::nodeOf)
        if (node != null) {
            scope.launch {
                contextPage(node)?.let { pages[it.uri] = it }
                onMain { playTrack(contextUri, key, reread = false) }
            }
            return
        }
        val song = page?.tracks?.firstOrNull { it.url == key }
        // A downloaded song plays its file, not the stream (the phone's rule, see LocalPlayPlan):
        // offline or on the data saver the list's downloaded songs, online the whole list when it
        // is all downloaded; a lone downloaded song (search) always.
        val store = OfflineStore
        val id = song?.spotifyTrackId?.ifBlank { null } ?: key.removePrefix("spotify:track:")
        val ids = if (page != null) LocalPlayPlan.localIds(
            page.tracks.map { it.spotifyTrackId.ifBlank { it.url } }, id, page.complete,
            offline = !store.isOnline(Graph.app), dataSaver = DataSaver.active, isDownloaded = store::isDownloaded,
        ) else if (store.isDownloaded(id)) listOf(id) else null
        if (ids != null) {
            val local = ids.mapNotNull { store.tracks[it] }
            val at = local.indexOfFirst { it.trackId == id }
            if (at >= 0) {
                onMain { LocalPlayer.play(local.map(store::toLocalTrack), at, shuffle = Graph.currentSongState.shuffle.value, context = page?.name ?: local[at].title, contextUri = page?.uri.orEmpty()) }
                return
            }
        }
        if (page != null) {
            Graph.currentSongState.updateQueue(page.tracks)
            SongPlayer.registerContextName(page.uri, page.name)
            if (page.type == "liked") SongPlayer.registerLikedSongs(page.tracks.map { it.url })
        }
        // The list's songs: an audio-source extension then plays the list on from the song, as on
        // the phone, instead of the song alone and its radio. Spotify plays the context anyway.
        // A show's episodes play in the show, as on its screen: Spotify's queue, never the extensions'.
        SongPlayer.playSong(key, contextUri = contextUri, songs = page?.tracks?.takeIf { page.type != SHOW }, alone = contextUri == null)
        song?.let { Graph.currentSongState.updateSongState(it.coverUri, it.title, it.singer, true, it.id, 0, it.album) }
    }

    /** The Downloads tab: always the files, from the tapped song on. */
    private fun playDownloaded(listUri: String, trackId: String) {
        val store = OfflineStore
        val local = downloadedIds(listUri).mapNotNull { store.tracks[it] }
        val at = local.indexOfFirst { it.trackId == trackId }
        if (at < 0) return
        val name = OfflineCollections.collections[listUri]?.name ?: Graph.app.getString(R.string.aa_downloaded_songs)
        onMain { LocalPlayer.play(local.map(store::toLocalTrack), at, shuffle = Graph.currentSongState.shuffle.value, context = name, contextUri = listUri) }
    }

    /**
     * "Start radio": Spotify's radio playlist for the song / artist / list (the phone's "Go to song
     * radio" opens the same playlist), played from its first song. A list that has no radio of its
     * own falls back to the radio of [fallbackSong].
     */
    internal suspend fun loadPlaylistForCarQueue(playlistUri: String): Pair<String, List<SongsModel>>? {
        val id = playlistUri.removePrefix("spotify:playlist:").takeIf { it.isNotBlank() && it != playlistUri } ?: return null
        val page = runCatching { contextPage("pl:$id") }.getOrNull()?.takeIf { it.tracks.isNotEmpty() } ?: return null
        pages[page.uri] = page
        return page.name to page.tracks
    }

    private fun startRadio(seed: String, fallbackSong: String) {
        scope.launch {
            val id = Graph.api.radioPlaylistId(seed)
                ?: fallbackSong.takeIf { it.startsWith("spotify:track:") }?.let { Graph.api.radioPlaylistId(it) }
                ?: return@launch
            val page = contextPage("pl:$id")?.takeIf { it.tracks.isNotEmpty() } ?: return@launch
            pages[page.uri] = page
            play("t|${page.uri}|${page.tracks.first().url}")
        }
    }

    // ── Items ──

    private fun shuffleItem(context: Context, page: ContextPageModel): MediaItem {
        val icon = if (context.resources.getIdentifier("msp_ic_shuffle", "drawable", context.packageName) != 0) "msp_ic_shuffle" else "aa_ic_playlists"
        val desc = android.support.v4.media.MediaDescriptionCompat.Builder()
            .setMediaId("shuf|" + page.uri + "|" + page.tracks.first().url)
            .setTitle("Shuffle")
            .setSubtitle(page.name)
            .setIconUri(resource(context, icon))
            .build()
        return MediaItem(desc, MediaItem.FLAG_PLAYABLE)
    }

    private fun tracksOf(context: Context, page: ContextPageModel?): List<MediaItem> {
        page ?: return emptyList()
        pages[page.uri] = page
        val first = page.tracks.firstOrNull()
        val songs = context.getString(R.string.aa_songs)
        val shuf = if (first != null && page.tracks.size > 1) listOf(shuffleItem(context, page)) else emptyList()
        val radio = if (first == null) emptyList() else listOf(radioItem(context, page.uri.takeIf { page.type != "liked" } ?: first.url, first.url, page.name))
        return shuf + radio + page.tracks.take(MAX_ITEMS).map { playable(page.uri, it, songs) }
    }

    /** The last answer of [load] within [TIMEOUT_MS] (a flow that answers in steps); null when none came. */
    private suspend fun <T> lastResult(load: suspend () -> kotlinx.coroutines.flow.Flow<Response<T>>): T? {
        var last: T? = null
        withTimeoutOrNull(TIMEOUT_MS) { load().collect { if (it is Response.Success) last = it.data } }
        return last
    }

    /**
     * The songs of a list node ("liked", "pl:<id>", "al:<id>"): its first answer, to show at once.
     * A long playlist comes in steps; the rest keeps coming after, and the list kept for a tap
     * ([pages]) grows with it, so the song tapped queues the whole list, not its first 100 songs.
     */
    private suspend fun contextPage(node: String): ContextPageModel? {
        val load: suspend () -> kotlinx.coroutines.flow.Flow<Response<ContextPageModel>> = when {
            node == "liked" -> { { Graph.api.getLikedPage() } }
            node.startsWith("pl:") -> { { Graph.api.getPlaylistPage(node.removePrefix("pl:")) } }
            node.startsWith("al:") -> { { Graph.api.getAlbumPage(node.removePrefix("al:")) } }
            else -> return null
        }
        val first = kotlinx.coroutines.CompletableDeferred<ContextPageModel?>()
        scope.launch {
            var latest: ContextPageModel? = null
            withTimeoutOrNull(FULL_LIST_MS) {
                load().collect { r ->
                    when (r) {
                        is Response.Success -> {
                            latest = r.data
                            pages[r.data.uri] = r.data
                            if (r.data.tracks.isNotEmpty()) {
                                SongPlayer.updateCarFallbackSongs(r.data.uri, r.data.tracks)
                            }
                            if (!first.isCompleted && (r.data.tracks.isNotEmpty() || r.data.complete)) {
                                first.complete(r.data)
                            }
                        }
                        is Response.Error -> if (!first.isCompleted) first.complete(latest)
                        else -> Unit
                    }
                }
            }
            if (!first.isCompleted) first.complete(latest)
        }
        return withTimeoutOrNull(TIMEOUT_MS) { first.await() }
    }

    /** The list node of a context uri a song's media id names, to read it again ([contextPage]). */
    internal fun nodeOf(contextUri: String): String? = when {
        contextUri == LIKED_URI -> "liked"
        contextUri.startsWith("spotify:playlist:") -> "pl:" + contextUri.removePrefix("spotify:playlist:")
        contextUri.startsWith("spotify:album:") -> "al:" + contextUri.removePrefix("spotify:album:")
        else -> null
    }

    private suspend fun <T> firstResult(load: suspend () -> kotlinx.coroutines.flow.Flow<Response<T>>): T? =
        withTimeoutOrNull(TIMEOUT_MS) {
            (load().first { it !is Response.Loading } as? Response.Success)?.data
        }

    private fun art(url: String?): Uri? = ArtworkProvider.uriFor(url)

    private fun resource(context: Context, name: String): Uri = Uri.parse("android.resource://${context.packageName}/drawable/$name")

    private fun hints(style: Int, group: String?) = Bundle().apply {
        putInt(KEY_BROWSABLE, style)
        putInt(KEY_PLAYABLE, STYLE_LIST)
        if (group != null) putString(KEY_GROUP, group)
    }

    private fun browsable(id: String, title: String, icon: Uri?, subtitle: String = "", grid: Boolean = true, group: String? = null): MediaItem {
        val d = MediaDescriptionCompat.Builder().setMediaId(id).setTitle(title).setSubtitle(subtitle)
            .setIconUri(icon).setExtras(hints(if (grid) STYLE_GRID else STYLE_LIST, group)).build()
        return MediaItem(d, MediaItem.FLAG_BROWSABLE)
    }

    private fun playable(contextUri: String, s: SongsModel, group: String? = null): MediaItem {
        val d = MediaDescriptionCompat.Builder().setMediaId("t|$contextUri|${s.url}")
            .setTitle(s.title).setSubtitle(s.singer).setIconUri(art(s.coverUri)).setExtras(hints(STYLE_LIST, group)).build()
        return MediaItem(d, MediaItem.FLAG_PLAYABLE)
    }

    private fun radioItem(context: Context, seed: String, fallbackSong: String, name: String): MediaItem {
        val d = MediaDescriptionCompat.Builder().setMediaId("radio|$seed|$fallbackSong")
            .setTitle(context.getString(R.string.aa_start_radio)).setSubtitle(name)
            .setIconUri(resource(context, "aa_ic_radio")).setExtras(hints(STYLE_LIST, null)).build()
        return MediaItem(d, MediaItem.FLAG_PLAYABLE)
    }
}

/**
 * Cover art for Android Auto, which only shows local (content://) artwork: serves an
 * image from Spotify's image CDN through Glide's disk cache. Other hosts are refused.
 */
class ArtworkProvider : android.content.ContentProvider() {
    companion object {
        private val AUTHORITY = app.myspoti.engine.BuildConfig.APPLICATION_ID + ".artwork"
        private val allowedHosts = setOf("i.scdn.co", "mosaic.scdn.co", "image-cdn-ak.spotifycdn.com", "image-cdn-fa.spotifycdn.com", "thisis-images.spotifycdn.com", "seeded-session-images.scdn.co", "pickasso.spotifycdn.com")

        /** A downloaded song's cover: its file (the car is offline), else the CDN image. */
        fun uriForDownloaded(t: com.music.spotui.data.offline.OfflineTrack): Uri? {
            if (t.cover.isNotBlank() && java.io.File(com.music.spotui.data.offline.OfflineStore.coverDir, t.cover).isFile)
                return Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("cover").appendQueryParameter("f", t.cover).build()
            return uriFor(t.coverUrl)
        }

        private fun resolveUrl(url: String?): String? {
            if (url.isNullOrBlank()) return null
            return when {
                url.startsWith("spotify:image:") -> "https://i.scdn.co/image/" + url.removePrefix("spotify:image:")
                url.startsWith("spotify:mosaic:") -> "https://mosaic.scdn.co/640/" + url.removePrefix("spotify:mosaic:").split(':').joinToString("")
                else -> url
            }
        }

        fun uriFor(url: String?): Uri? {
            val resolved = resolveUrl(url) ?: return null
            if (!allowed(resolved)) return null
            return Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("img").appendQueryParameter("u", resolved).build()
        }

        /**
         * Only https URLs on Spotify's CDN hosts: a `file:` URL whose authority happens to be
         * an allowed host (`file://i.scdn.co/data/data/...`) must never reach Glide,
         * which would open the local path and hand this app's private files to any caller
         * (the provider is exported, for Android Auto).
         */
        private fun allowed(url: String): Boolean {
            val u = Uri.parse(url)
            val host = u.host?.lowercase() ?: return false
            return u.scheme == "https" && (
                host in allowedHosts ||
                    host == "scdn.co" || host.endsWith(".scdn.co") ||
                    host == "spotifycdn.com" || host.endsWith(".spotifycdn.com")
                )
        }
    }

    override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor? {
        // A downloaded song's cover: only a file that a download of the store names, never a path.
        uri.getQueryParameter("f")?.let { name ->
            if (name.isBlank()) return null
            val file = com.music.spotui.data.offline.OfflineStore.tracks.values.firstOrNull { it.cover == name }
                ?.let(com.music.spotui.data.offline.OfflineStore::coverFile)?.takeIf { it.isFile } ?: return null
            return android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
        }
        val url = uri.getQueryParameter("u") ?: return null
        if (!allowed(url)) return null
        val ctx = context ?: return null
        val online = com.music.spotui.data.offline.OfflineStore.isOnline(ctx)
        val file = runCatching {
            val req = com.bumptech.glide.Glide.with(ctx).asFile().load(url)
                .let { if (online) it else it.onlyRetrieveFromCache(true) }
            req.submit().get(if (online) 4L else 1L, java.util.concurrent.TimeUnit.SECONDS)
        }.getOrNull() ?: return null
        return android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/jpeg"
    override fun onCreate() = true
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
    override fun insert(uri: Uri, values: android.content.ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
}
