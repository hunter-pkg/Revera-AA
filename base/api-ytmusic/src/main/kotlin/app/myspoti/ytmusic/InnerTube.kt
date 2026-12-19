/* SPDX-License-Identifier: GPL-3.0-only
 *
 * The request shape (the WEB_REMIX client, the X-Origin and auth headers) follows InnerTune
 * (https://github.com/z-huang/InnerTune, GPL-3.0, innertube/.../InnerTube.kt). No API key is sent.
 */
package app.myspoti.ytmusic

import app.myspoti.api.account.SignedOut
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The web app's own API (`music.youtube.com/youtubei/v1/…`) on the user's session: the cookies of
 * their sign-in ([cookies], read from the host's browser when asked) and the auth header made from
 * them. Reads browse, search and watch-next, and applies supported menu commands on explicit user actions.
 * It does not extract media streams. [clientVersion] is the web app's own, read from the page when it is up.
 */
class InnerTube(
    private val http: OkHttpClient,
    private val cookies: suspend () -> String?,
    private val clientVersion: () -> String = { DEFAULT_CLIENT_VERSION },
    private val language: () -> String = { "en" },
    private val country: () -> String = { "US" },
    private val userAgent: String = DESKTOP_USER_AGENT,
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    private val cookieLock = Mutex()
    @Volatile private var cachedCookie: String? = null
    @Volatile private var cachedCookieAtMs: Long = 0L

    /** Incremented on library/rating mutations so [YtmLibrary] drops stale pagination cursors. */
    internal val mutationVersion = AtomicLong(0L)

    /** Drops the cached cookie header (e.g. on sign-out or account switch). */
    fun invalidateCookies() {
        cachedCookie = null
        cachedCookieAtMs = 0L
    }

    private suspend fun cookieHeader(): String? {
        val now = System.currentTimeMillis()
        cachedCookie?.takeIf { now - cachedCookieAtMs < COOKIE_CACHE_MS }?.let { return it }
        return cookieLock.withLock {
            val t = System.currentTimeMillis()
            cachedCookie?.takeIf { t - cachedCookieAtMs < COOKIE_CACHE_MS }?.let { return@withLock it }
            val fresh = cookies()
            if (fresh != null && Ytm.sapisid(fresh) != null) {
                cachedCookie = fresh
                cachedCookieAtMs = System.currentTimeMillis()
            } else {
                cachedCookie = null
                cachedCookieAtMs = 0L
            }
            fresh
        }
    }

    private fun context() = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", "WEB_REMIX")
                put("clientVersion", clientVersion())
                put("hl", language())
                put("gl", country())
            }
        }
    }

    suspend fun browse(browseId: String, params: String? = null): JsonObject = post("browse", body {
        put("browseId", browseId)
        if (!params.isNullOrBlank()) put("params", params)
    })

    /** Execute only the supported service commands supplied by YTM's own item menus. */
    suspend fun execute(command: JsonObject) {
        val feedback = command["feedbackEndpoint"] as? JsonObject
        val like = command["likeEndpoint"] as? JsonObject
        val edit = command["playlistEditEndpoint"] as? JsonObject
        when {
            feedback != null -> {
                val token = (feedback["feedbackToken"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: throw IllegalArgumentException("YTM feedback token missing")
                val answer = post("feedback", body { put("feedbackTokens", JsonArray(listOf(JsonPrimitive(token)))) })
                val responses = answer["feedbackResponses"] as? JsonArray
                check(responses?.any { (it as? JsonObject)?.get("isProcessed")?.jsonPrimitive?.booleanOrNull == true } == true &&
                    responses.none { (it as? JsonObject)?.get("isProcessed")?.jsonPrimitive?.booleanOrNull == false }) { "YouTube Music did not apply the action" }
            }
            like != null -> {
                val status = (like["status"] as? JsonPrimitive)?.contentOrNull
                val endpoint = when (status) { "LIKE" -> "like/like"; "INDIFFERENT" -> "like/removelike"; "DISLIKE" -> "like/dislike"; else -> throw IllegalArgumentException("Unsupported YTM rating") }
                val target = like["target"] as? JsonObject ?: throw IllegalArgumentException("YTM rating target missing")
                require(target.keys.any { it == "videoId" || it == "playlistId" }) { "Unsupported YTM rating target" }
                post(endpoint, body { put("target", target); like["likeParams"]?.let { put("params", it) } })
            }
            edit != null -> {
                require(!edit["playlistId"]?.jsonPrimitive?.contentOrNull.isNullOrBlank())
                val answer = post("browse/edit_playlist", body { edit.forEach { (k, v) -> put(k, v) } })
                check(answer["status"]?.jsonPrimitive?.contentOrNull in listOf(null, "STATUS_SUCCEEDED")) { "YouTube Music refused playlist edit" }
            }
            else -> throw IllegalArgumentException("Unsupported YouTube Music action")
        }
        mutationVersion.incrementAndGet()
    }

    /** The next page of a list, by the token its previous page gave. */
    suspend fun browseMore(token: String): JsonObject = post("browse", body { put("continuation", token) }, mapOf("ctoken" to token, "continuation" to token, "type" to "next"))

    suspend fun search(query: String): JsonObject = post("search", body { put("query", query) })

    /** The watch-next list of a song: its own row first (title, artists, album, length). */
    suspend fun next(videoId: String): JsonObject = post("next", body { put("videoId", videoId); put("isAudioOnly", true) })

    internal suspend fun request(endpoint: String, payload: JsonObject): JsonObject =
        post(endpoint, body { payload.forEach { (k, v) -> put(k, v) } }).also {
            if (endpoint.contains("edit") || endpoint.startsWith("like/") || endpoint == "feedback") {
                mutationVersion.incrementAndGet()
            }
        }

    private inline fun body(fill: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): JsonObject {
        val base = context()
        return buildJsonObject { base.forEach { (k, v) -> put(k, v) }; fill() }
    }

    private suspend fun post(endpoint: String, body: JsonObject, query: Map<String, String> = emptyMap()): JsonObject {
        val cookie = cookieHeader()
        val sapisid = Ytm.sapisid(cookie) ?: throw SignedOut(Ytm.PROVIDER)
        val request = Request.Builder()
            .url("${Ytm.ORIGIN}/youtubei/v1/$endpoint".toHttpUrl().newBuilder().addQueryParameter("prettyPrint", "false")
                .apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build())
            .post(body.toString().toRequestBody(JSON))
            .header("User-Agent", userAgent)
            .header("Origin", Ytm.ORIGIN)
            .header("X-Origin", Ytm.ORIGIN)
            .header("Referer", Ytm.HOME_URL)
            .header("X-Goog-AuthUser", "0")
            .header("X-YouTube-Client-Name", CLIENT_NAME_NUMBER)
            .header("X-YouTube-Client-Version", clientVersion())
            .header("Cookie", cookie!!)
            .header("Authorization", Ytm.authorization(sapisid, nowSeconds()))
            .build()
        val call = http.newCall(request)
        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val answer = response.use { r ->
                            if (r.code == 401 || r.code == 403) {
                                invalidateCookies()
                                throw SignedOut(Ytm.PROVIDER)
                            }
                            if (!r.isSuccessful) throw IOException("${Ytm.PROVIDER}: $endpoint answered ${r.code}")?.toLongOrNull()?.times(1000))
                            val text = r.body.string()
                            val parsed = runCatching { json.parseToJsonElement(text).jsonObject }
                                .getOrElse { throw IOException("${Ytm.PROVIDER}: $endpoint answer is not JSON") }
                            if (parsed["error"] != null) throw IOException("${Ytm.PROVIDER}: $endpoint rejected the action")
                            parsed
                        }
                        if (cont.isActive) cont.resume(answer)
                    } catch (e: Throwable) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }
                }
            })
        }
    }

    companion object {
        private const val COOKIE_CACHE_MS = 30_000L
        /** The web app's version when the page has not said its own yet (it answers older ones too). */
        const val DEFAULT_CLIENT_VERSION = "1.20251103.01.00"
        /** WEB_REMIX's number in the client-name header. */
        private const val CLIENT_NAME_NUMBER = "67"
        const val DESKTOP_USER_AGENT = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
        private val JSON = "application/json".toMediaType()
        private val json = Json { ignoreUnknownKeys = true }
    }
}
