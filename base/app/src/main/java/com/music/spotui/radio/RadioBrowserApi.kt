package com.music.spotui.radio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * One station, as the public radio-browser.info directory (https://www.radio-browser.info,
 * API at https://api.radio-browser.info) describes it. Only the fields this module actually
 * shows are kept; the server sends many more.
 */
data class RadioStation(
    val stationUuid: String,
    val name: String,
    val streamUrl: String,
    val homepage: String,
    val favicon: String,
    val tags: List<String>,
    val country: String,
    val countryCode: String,
    val language: String,
    val codec: String,
    val bitrateKbps: Int,
    val votes: Int,
    val clickCount: Int,
    val lastCheckOk: Boolean,
    /** An HLS (.m3u8) stream: the player is told so, as its address does not always end in .m3u8. */
    val hls: Boolean = false,
)

data class RadioTag(val name: String, val stationCount: Int)

/**
 * A search's answer: the stations the app plays, and how many more matched that it cannot (an
 * unencrypted stream, see [RadioBrowserApi.playable]). Without that count a station listed
 * on the directory's site looked missing (BUG-40).
 */
data class RadioResults(val stations: List<RadioStation>, val unplayable: Int)

/**
 * A thin client for the radio-browser.info directory: a free, community-run index of public
 * internet radio streams (no account, no key). This module is the only place in the app that
 * talks to it, so it stays easy to replace or remove.
 *
 * The directory has no single server: a pool of community-hosted mirrors answers under
 * `all.api.radio-browser.info` (round-robin DNS). Resolving a hostname needs no extra
 * permission the app doesn't already have (INTERNET is granted), so the mirror list is read
 * once, shuffled, and tried in order; the first one that answers is kept for the session.
 */
object RadioBrowserApi {
    private const val DISCOVERY_HOST = "all.api.radio-browser.info"
    private const val MIRROR_SUFFIX = ".api.radio-browser.info"
    /** Used only if the DNS discovery above fails (a captive portal, a DNS block, …). */
    private val FALLBACK_HOSTS = listOf(
        "https://de1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
    )
    /** Stations saved before the curated picks were dropped still carry this id: the directory does not know them. */
    private const val CURATED_PREFIX = "curated-"
    private const val RANDOM_OFFSET_MAX = 3000
    private const val SHUFFLE_ATTEMPTS = 5
    private const val SHUFFLE_DRAWS = 2
    private const val SHUFFLE_POOL = 30
    private const val SHUFFLE_MIN_VOTES = 5
    private const val USER_AGENT = "IMA/1.0 (Live Radio module; +https://github.com/hunter-pkg/ima-music)"
    private val UUID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

    private val json = Json { ignoreUnknownKeys = true }
    private val http by lazy { OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build() }
    /** For asking a stream whether it answers: a station that takes longer than this to is not worth waiting for. */
    private val probe by lazy { http.newBuilder().callTimeout(6, TimeUnit.SECONDS).build() }

    @Volatile private var resolvedHost: String? = null
    private val hostLock = Any()

    private suspend fun host(): String {
        resolvedHost?.let { return it }
        return withContext(Dispatchers.IO) {
            synchronized(hostLock) {
                resolvedHost?.let { return@withContext it }
                // DISCOVERY_HOST's round-robin DNS hands out bare IPs. A mirror's TLS cert is
                // issued for its real hostname (e.g. "de1.api.radio-browser.info"), not for that
                // IP, so calling "https://<ip>" directly fails hostname verification on every
                // request. A reverse (PTR) lookup on each IP recovers the real hostname first.
                // Only a name of the directory itself is kept: a reverse lookup answers whatever
                // its DNS says, and the app is not to be sent to some other https host by it.
                val found = runCatching { java.net.InetAddress.getAllByName(DISCOVERY_HOST) }
                    .getOrNull()
                    ?.mapNotNull { addr ->
                        val canonical = addr.canonicalHostName.trimEnd('.')
                        if (canonical.endsWith(MIRROR_SUFFIX) && canonical != addr.hostAddress) "https://$canonical" else null
                    }
                    ?.distinct()?.shuffled()
                val chosen = found?.firstOrNull() ?: FALLBACK_HOSTS.random()
                resolvedHost = chosen
                chosen
            }
        }
    }

    /** A mirror turned out unreachable: the next call resolves again instead of retrying it. */
    private fun forgetHost() { resolvedHost = null }

    /**
     * Stations matching [query] (name search) and/or [tag]; [limit] at most, ordered by vote
     * count (the directory's own measure of a station's popularity), broken streams and the
     * ones this app cannot play (see [playable]) left out. An empty [query] with a [tag] browses
     * that tag. Throws an [java.io.IOException] when no mirror of the directory answers.
     */
    suspend fun search(
        query: String = "",
        tag: String = "",
        limit: Int = 40,
        order: String = "votes",
    ): RadioResults = withContext(Dispatchers.IO) {
        // Not is_https=true: the stations the app cannot play are counted (see RadioResults), so
        // twice as many are asked for to still fill the list with the ones it can.
        val params = buildString {
            append("hidebroken=true&limit=${limit * 2}&order=${enc(order)}&reverse=true")
            if (query.isNotBlank()) append("&name=${enc(query)}")
            if (tag.isNotBlank()) append("&tag=${enc(tag)}")
        }
        results(getArray("/json/stations/search?$params"), limit)
    }

    /**
     * [limit] stations drawn at random from the whole directory (the server's own `order=random`), only
     * working ones this app can play, none twice (by id nor by name). A new draw each call. Throws an
     * [java.io.IOException] when no mirror of the directory answers.
     */
    suspend fun randomStations(limit: Int = 20): List<RadioStation> = withContext(Dispatchers.IO) {
        // is_https: only what plays is asked for, a few more than shown to make up for the duplicates dropped.
        val array = getArray(randomPath(limit + 15))
        stations(array).distinctBy { it.stationUuid }.distinctBy { it.name.trim().lowercase() }.take(limit)
    }

    /**
     * The address of one random draw. The directory's servers answer the same address with the same
     * (cached) draw for a while, so every draw asks with another `offset` - a different address, hence a new draw.
     */
    private fun randomPath(limit: Int): String =
        "/json/stations/search?hidebroken=true&is_https=true&order=random&limit=$limit&offset=${kotlin.random.Random.nextInt(0, RANDOM_OFFSET_MAX)}"

    /**
     * A random working station of the whole directory that answers right now, or null when none does
     * within [attempts] streams tried (so a bad run ends instead of looping). Stations in [tried] are not
     * picked again, and each one tried is added to it. Directory errors are thrown as [java.io.IOException].
     */
    suspend fun randomReachable(tried: MutableSet<String> = HashSet(), attempts: Int = SHUFFLE_ATTEMPTS): RadioStation? {
        var left = attempts
        repeat(SHUFFLE_DRAWS) {
            // A station with a few votes at least has been listened to by someone; the unvoted only when nothing else is left.
            val drawn = withContext(Dispatchers.IO) {
                stations(getArray(randomPath(SHUFFLE_POOL)))
            }.filter { it.stationUuid !in tried }.shuffled()
            for (station in drawn.sortedByDescending { it.votes >= SHUFFLE_MIN_VOTES }) {
                if (left <= 0) return null
                left--
                tried += station.stationUuid
                if (reachable(station.streamUrl)) return station
            }
        }
        return null
    }

    /**
     * Whether [streamUrl] answers like a stream: a success status and an audio (or HLS playlist)
     * content type. Only the headers are read; the body of a live stream is never.
     */
    internal suspend fun reachable(streamUrl: String): Boolean = withContext(Dispatchers.IO) {
        if (!playable(streamUrl)) return@withContext false
        try {
            val req = Request.Builder().url(streamUrl.trim()).header("User-Agent", USER_AGENT).header("Icy-MetaData", "0").build()
            probe.newCall(req).execute().use { r -> r.isSuccessful && audioContentType(r.header("Content-Type")) }
        } catch (e: java.io.IOException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    /** Whether a Content-Type names something a radio player plays (a missing one is not trusted). */
    internal fun audioContentType(contentType: String?): Boolean {
        val type = contentType?.substringBefore(';')?.trim()?.lowercase() ?: return false
        return type.startsWith("audio/") || type == "application/ogg" || type == "application/vnd.apple.mpegurl" ||
            type == "application/x-mpegurl" || type == "application/octet-stream" || type == "binary/octet-stream"
    }

    /** The station [uuid] names (the id the directory's site shows); none if it has no such station. */
    suspend fun byUuid(uuid: String): RadioResults = withContext(Dispatchers.IO) {
        results(getArray("/json/stations/byuuid?uuids=${enc(uuid)}"), limit = 1)
    }

    /** [query], trimmed, when it is a station's uuid, pasted from the directory's site. */
    fun asStationUuid(query: String): String? = query.trim().takeIf { UUID.matches(it) }

    /** Every tag (genre, mood, format…) the directory knows, most used first. */
    suspend fun tags(limit: Int = 60): List<RadioTag> = withContext(Dispatchers.IO) {
        getArray("/json/tags?order=stationcount&reverse=true&limit=$limit").map {
            val o = it.jsonObject
            RadioTag(o.str("name").orEmpty(), o.int("stationcount") ?: 0)
        }.filter { it.name.isNotBlank() }
    }

    /**
     * Tells the directory a station was played (its "click count", how it ranks stations by
     * popularity). Best-effort: a station someone actually listens to should count even if this
     * single call fails, so errors are swallowed. The curated stations are not in the directory.
     */
    suspend fun reportClick(stationUuid: String) {
        if (stationUuid.isBlank() || stationUuid.startsWith(CURATED_PREFIX)) return
        withContext(Dispatchers.IO) { runCatching { get("/json/url/${enc(stationUuid)}") } }
    }

    /**
     * Whether this app can play [streamUrl]: https only (the app allows no cleartext traffic,
     * and a station is no reason to relax that). HLS plays too (media3-exoplayer-hls).
     */
    internal fun playable(streamUrl: String): Boolean {
        val uri = runCatching { java.net.URI(streamUrl.trim()) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
    }

    /** Whether [streamUrl] is an HLS playlist by its address alone (.m3u8, any case, query left aside). */
    internal fun looksHls(streamUrl: String): Boolean =
        runCatching { java.net.URI(streamUrl.trim()).path.orEmpty() }.getOrDefault("").endsWith(".m3u8", ignoreCase = true)

    /** The directory's station list, without the ones [playable] turns down. */
    internal fun stations(array: JsonArray): List<RadioStation> = array.mapNotNull(::station)

    /** [array]'s first [limit] playable stations, and how many it holds that the app cannot play. */
    internal fun results(array: JsonArray, limit: Int): RadioResults {
        val kept = stations(array)
        return RadioResults(kept.take(limit), unplayable = array.count { it is JsonObject } - kept.size)
    }

    private fun station(e: JsonElement): RadioStation? {
        val o = e as? JsonObject ?: return null
        // url_resolved follows redirects already; url is the directory's raw entry.
        val streamUrl = o.str("url_resolved")?.takeIf { it.isNotBlank() } ?: o.str("url").orEmpty()
        if (!playable(streamUrl)) return null
        return RadioStation(
            stationUuid = o.str("stationuuid").orEmpty(),
            name = o.str("name").orEmpty().ifBlank { "?" },
            streamUrl = streamUrl,
            homepage = o.str("homepage").orEmpty(),
            favicon = o.str("favicon").orEmpty(),
            tags = o.str("tags").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() },
            country = o.str("country").orEmpty(),
            countryCode = o.str("countrycode").orEmpty(),
            language = o.str("language").orEmpty(),
            codec = o.str("codec").orEmpty(),
            bitrateKbps = o.int("bitrate") ?: 0,
            votes = o.int("votes") ?: 0,
            clickCount = o.int("clickcount") ?: 0,
            lastCheckOk = o.bool("lastcheckok") ?: true,
            hls = o.bool("hls") == true || looksHls(streamUrl),
        )
    }

    private suspend fun getArray(path: String): JsonArray =
        get(path) as? JsonArray ?: throw java.io.IOException("radio-browser.info: $path is not a list")

    /**
     * One GET, tried once more against a freshly resolved mirror if the first one fails; throws
     * the last failure when neither answers, so a screen can say the directory is unreachable.
     */
    private suspend fun get(path: String): JsonElement {
        var failure: Exception? = null
        repeat(2) {
            val base = host()
            val req = Request.Builder().url(base + path)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            try {
                http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code}")
                    return json.parseToJsonElement(r.body.string())
                }
            } catch (e: java.io.IOException) {
                failure = e
            } catch (e: IllegalArgumentException) {
                // Not JSON (a captive portal's page): kotlinx' SerializationException is one.
                failure = e
            }
            forgetHost()
        }
        throw java.io.IOException("radio-browser.info did not answer", failure)
    }

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
    private fun JsonObject.str(name: String): String? = (this[name] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(name: String): Int? = (this[name] as? kotlinx.serialization.json.JsonPrimitive)?.let {
        it.intOrNull ?: it.contentOrNull?.toIntOrNull()
    }
    private fun JsonObject.bool(name: String): Boolean? = (this[name] as? kotlinx.serialization.json.JsonPrimitive)?.let {
        it.booleanOrNull ?: it.contentOrNull?.let { s -> s == "true" || s == "1" }
    }
}
