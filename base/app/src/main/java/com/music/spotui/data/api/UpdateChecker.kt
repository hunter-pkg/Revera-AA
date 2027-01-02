package com.music.spotui.data.api

import android.content.Context
import app.myspoti.engine.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Checks Forgejo releases on the direct update host.
 * Automatic checks at most once an hour (launch/resume) and every 6 h while open. The release's
 * APK is downloaded and installed in the app ([AppUpdater]).
 */
object UpdateChecker {
    /** [apkUrl]: the release's signed APK; blank when the release has none (then its page opens). */
    data class Release(val version: String, val pageUrl: String, val notes: String = "", val apkUrl: String = "")

    /** Launch / resume check: not more often than this (releases can come several a day). */
    const val INTERVAL_MS = 15 * 60_000L
    /** While the app stays open, the check runs again this often. */
    const val PERIODIC_MS = 6 * 3_600_000L
    /** After a failed automatic check (offline, rate limit), wait this long before trying again. */
    private const val RETRY_MS = 10 * 60_000L
    private val http by lazy { OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).addInterceptor(com.music.spotui.data.DataSaver.interceptor).build() }
    private val httpNoRedirect by lazy { http.newBuilder().followRedirects(false).followSslRedirects(false).build() }
    private val ALLOWED_GITHUB_REPOS = setOf("revera-aa", "ima-music")

    /** Answer of [refresh]: the check always asks GitHub, whatever was cached. */
    sealed interface Outcome {
        data class Found(val release: Release) : Outcome
        data object UpToDate : Outcome
        /** [rateLimited]: GitHub refused for too many requests (about an hour on a shared network). */
        data class Failed(val rateLimited: Boolean) : Outcome
    }

    private sealed interface Fetch {
        data class Ok(val release: Release?) : Fetch
        data class Err(val rateLimited: Boolean) : Fetch
    }

    /** When the last successful check ran (epoch ms), 0 if never. */
    fun lastChecked(context: Context): Long =
        context.getSharedPreferences("updates", Context.MODE_PRIVATE).getLong("checked_at", 0L)

    /**
     * Automatic check (launch, resume, periodic). [manual]: a release dismissed with "Later" is
     * offered again (the automatic check stays quiet about it). Skipped when the last
     * successful check is less than [INTERVAL_MS] old; a failed one is retried after [RETRY_MS]
     * and never erases the release already known.
     */
    @Volatile private var checkedThisLaunch = false

    suspend fun check(context: Context, manual: Boolean = false): Release? = withContext(Dispatchers.IO) {
        val repo = BuildConfig.UPDATE_BASE_URL
        if (repo.isBlank()) return@withContext null
        val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val sameSource = prefs.getString("source", null) == repo
        val freshEnough = sameSource && checkedThisLaunch && (now - prefs.getLong("checked_at", 0L) < INTERVAL_MS || now - prefs.getLong("tried_at", 0L) < RETRY_MS)
        if (freshEnough) return@withContext pending(prefs, manual)
        val result = fetch(repo, force = !checkedThisLaunch, repackaged = AppUpdater.isRepackagedInstall(context))
        if (result is Fetch.Ok) checkedThisLaunch = true
        store(prefs, result, now)
        pending(prefs, manual)
    }

    /**
     * "Check now" from Settings: bypasses the throttle, the stored answer and every HTTP/CDN
     * cache, and says what happened.
     */
    suspend fun refresh(context: Context): Outcome = withContext(Dispatchers.IO) {
        val repo = BuildConfig.UPDATE_BASE_URL
        if (repo.isBlank()) return@withContext Outcome.UpToDate
        val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
        val result = fetch(repo, force = true, repackaged = AppUpdater.isRepackagedInstall(context))
        store(prefs, result, System.currentTimeMillis())
        when (result) {
            is Fetch.Err -> Outcome.Failed(result.rateLimited)
            is Fetch.Ok -> pending(prefs, manual = true)?.let { Outcome.Found(it) } ?: Outcome.UpToDate
        }
    }

    private fun store(prefs: android.content.SharedPreferences, result: Fetch, now: Long) {
        val e = prefs.edit()
        if (prefs.getString("source", null) != BuildConfig.UPDATE_BASE_URL) {
            e.remove("version").remove("url").remove("notes").remove("apk")
                .remove("checked_at").putString("source", BuildConfig.UPDATE_BASE_URL)
        }
        when (result) {
            // A failure keeps the last answer: "up to date" must not come from a failed request.
            is Fetch.Err -> e.putLong("tried_at", now)
            is Fetch.Ok -> e.putLong("checked_at", now).putLong("tried_at", 0L)
                .putString("version", result.release?.version).putString("url", result.release?.pageUrl)
                .putString("notes", result.release?.notes).putString("apk", result.release?.apkUrl)
        }
        e.apply()
    }

    private fun fetch(repo: String, force: Boolean, repackaged: Boolean = false): Fetch = try {
        // Stable builds follow "latest", which never includes pre-releases. A beta build
        // reads the list: the newest beta, compared with [isNewer].
        // Both channels read the list: the repository also carries Myspoti's releases (2.x, whose
        // "latest" is one of them), never this app's.
        val url = "$repo/releases?per_page=30"
        val request = Request.Builder().url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "IMA/${BuildConfig.VERSION_NAME}")
            .apply { if (force) { header("Cache-Control", "no-cache, no-store, max-age=0"); header("Pragma", "no-cache") } }.build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) return@use Fetch.Err(r.code == 429 || (r.code == 403 && r.header("x-ratelimit-remaining") == "0"))
            val text = r.body.string()
            val list = org.json.JSONArray(text).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
            // Betas and releases are two apps (different package names, one cannot update the
            // other): each one is offered its own channel only.
            // A pre-release that is not a version of the app (a test build's tag) is never offered.
            val found = newest(list, directBase = BuildConfig.PROJECT_URL)
            if (found != null && repackaged && isNewer(found.version, BuildConfig.VERSION_NAME) &&
                (!morpheSupports(found.version, force) || !morpheDownloadReady(found.version, force))) Fetch.Ok(null) else Fetch.Ok(found)
        }
    } catch (e: Exception) { Fetch.Err(false) }

    private fun morpheSupports(version: String, force: Boolean): Boolean = try {
        val req = Request.Builder()
            .url("https://api.github.com/repos/hunter-pkg/revera-aa-morphe-patches/releases?per_page=10")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "IMA/${BuildConfig.VERSION_NAME}")
            .apply { if (force) { header("Cache-Control", "no-cache, no-store, max-age=0"); header("Pragma", "no-cache") } }
            .build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return@use false
            val arr = org.json.JSONArray(r.body.string())
            val pat = Regex("\\bv?${Regex.escape(version)}\\b")
            (0 until arr.length()).any { i ->
                val obj = arr.getJSONObject(i)
                !obj.optBoolean("draft") && pat.containsMatchIn(obj.optString("body") + " " + obj.optString("name"))
            }
        }
    } catch (_: Exception) { false }

    private fun morpheDownloadReady(version: String, force: Boolean): Boolean {
        val cleanVersion = version.trim().removePrefix("v").removePrefix("V")
        val abi = deviceAbis.firstOrNull { it in RELEASE_ABIS } ?: "arm64-v8a"
        var current = "https://api.morphe.software/v2/web-search/${BuildConfig.APPLICATION_ID}~$cleanVersion~$abi".toHttpUrl()
        var hops = 0
        repeat(6) {
            val next = resolveHeadRedirect(current, force)
            if (next == null) return hops > 0 && isMorpheDirectLocation(current.toString(), cleanVersion)
            if (next.host.equals("google.com", ignoreCase = true) || next.host.endsWith(".google.com", ignoreCase = true)) {
                return false
            }
            current = next
            hops++
        }
        return false
    }

    private fun resolveHeadRedirect(url: okhttp3.HttpUrl, force: Boolean): okhttp3.HttpUrl? = try {
        val req = Request.Builder()
            .url(url)
            .head()
            .apply {
                if (url.host.equals("api.morphe.software", ignoreCase = true)) {
                    header("User-Agent", "Morphe")
                }
                if (force) {
                    header("Cache-Control", "no-cache, no-store, max-age=0")
                    header("Pragma", "no-cache")
                }
            }
            .build()
        httpNoRedirect.newCall(req).execute().use { r ->
            if (r.code in 300..399) {
                r.header("Location")?.trim()?.takeIf { it.isNotEmpty() }?.let { url.resolve(it) }
            } else {
                null
            }
        }
    } catch (_: Exception) { null }

    internal fun isMorpheDirectLocation(location: String, expectedVersion: String? = null): Boolean {
        val trimmed = location.trim()
        if (trimmed.isBlank()) return false
        if (trimmed.contains("web-search-fallback", ignoreCase = true) ||
            trimmed.contains("google.com", ignoreCase = true)) return false
        val target = trimmed.toHttpUrlOrNull() ?: return false
        if (target.scheme != "https") return false
        val host = target.host.lowercase()
        if (host == "uptodown.com" || host.endsWith(".uptodown.com")) {
            return target.encodedPath.trimEnd('/').endsWith("-x")
        }
        return host == "github.com" && target.pathSegments.size >= 2 &&
            target.pathSegments[0].equals("hunter-pkg", ignoreCase = true) &&
            target.pathSegments[1].lowercase() in ALLOWED_GITHUB_REPOS &&
            (expectedVersion == null || target.pathSegments.size < 5 ||
                !target.pathSegments[2].equals("releases", ignoreCase = true) ||
                !target.pathSegments[3].equals("tag", ignoreCase = true) ||
                target.pathSegments[4].removePrefix("v").removePrefix("V") == expectedVersion)
    }

    /**
     * The newest release of this app and channel in [releases] (GitHub's list): a stable build takes
     * releases, a beta pre-releases, and only those that carry this app's APK for this phone. The
     * repository also holds Myspoti's releases (2.x, numbered above this app's 1.x, with Myspoti APKs
     * this app cannot install): read as this app's, they were offered as updates opening their page.
     */
    internal fun newest(releases: List<JSONObject>, beta: Boolean = isBeta, abis: List<String> = deviceAbis, name: String = BuildConfig.APK_NAME, directBase: String? = null): Release? =
        releases.filter { !it.optBoolean("draft") && it.optBoolean("prerelease") == beta && isVersionTag(it.optString("tag_name")) }
            .map { release ->
                val tag = release.getString("tag_name")
                val asset = apkAsset(release, beta, abis, name)
                Release(tag.removePrefix("v"), release.optString("html_url"), cleanNotes(release.optString("body")),
                    if (directBase == null) asset else directAsset(asset, tag, directBase))
            }
            .filter { it.apkUrl.isNotEmpty() }
            .reduceOrNull { best, next -> if (isNewer(next.version, best.version)) next else best }

    private fun matchesProjectPrefix(path: List<String>, project: okhttp3.HttpUrl): Int? {
        val primary = project.pathSegments.filter { it.isNotEmpty() }
        if (project.host.equals("github.com", ignoreCase = true) &&
            primary.size == 2 &&
            primary[0].equals("hunter-pkg", ignoreCase = true) &&
            primary[1].lowercase() in ALLOWED_GITHUB_REPOS) {
            return if (path.size >= 2 &&
                path[0].equals("hunter-pkg", ignoreCase = true) &&
                path[1].lowercase() in ALLOWED_GITHUB_REPOS) 2 else null
        }
        return if (path.size >= primary.size && path.take(primary.size) == primary) primary.size else null
    }

    internal fun directAsset(asset: String, tag: String, directBase: String): String {
        val url = asset.toHttpUrlOrNull() ?: return ""
        val project = BuildConfig.PROJECT_URL.toHttpUrl()
        val path = url.pathSegments
        val prefixLen = matchesProjectPrefix(path, project) ?: return ""
        val rest = path.drop(prefixLen)
        if (url.scheme != project.scheme || url.host != project.host || url.port != project.port ||
            rest.size != 4 || rest[0] != "releases" || rest[1] != "download" || rest[2] != tag ||
            !Regex("[A-Za-z0-9._-]+\\.apk").matches(rest[3])) return ""
        return directBase.toHttpUrl().newBuilder().encodedPath(url.encodedPath).build().toString()
    }

    internal fun validateDirectApkUrl(apkUrl: String, version: String, directBase: String = BuildConfig.PROJECT_URL): String {
        if (apkUrl.isBlank() || directBase.isBlank()) return ""
        val url = apkUrl.toHttpUrlOrNull() ?: return ""
        val base = directBase.toHttpUrlOrNull() ?: return ""
        val project = BuildConfig.PROJECT_URL.toHttpUrlOrNull() ?: return ""
        if (url.scheme != "https" || base.scheme != "https") return ""
        if (url.host != base.host || url.port != base.port) return ""
        val path = url.pathSegments
        val prefixLen = matchesProjectPrefix(path, project) ?: return ""
        val rest = path.drop(prefixLen)
        if (rest.size != 4 || rest[0] != "releases" || rest[1] != "download") return ""
        val tag = rest[2]
        if (tag != version && tag != "v$version") return ""
        if (!Regex("[A-Za-z0-9._-]+\\.apk").matches(rest[3])) return ""
        return url.toString()
    }

    /** The newer release last seen, dismissed or not (no request): what Settings > About shows. */
    fun known(context: Context): Release? =
        pending(context.getSharedPreferences("updates", Context.MODE_PRIVATE), true)

    /** The latest release known, if newer than this build and (unless [manual]) not dismissed. */
    private fun pending(prefs: android.content.SharedPreferences, manual: Boolean = false): Release? {
        if (prefs.getString("source", null) != BuildConfig.UPDATE_BASE_URL) return null
        val version = prefs.getString("version", null) ?: return null
        val url = prefs.getString("url", null) ?: return null
        return Release(version, url, prefs.getString("notes", null).orEmpty(), prefs.getString("apk", null).orEmpty()).takeIf { isNewer(version, BuildConfig.VERSION_NAME) }
    }

    /** The ABIs a release carries one APK for, and their names in it (as app/build.gradle.kts `collectApks`). */
    internal val RELEASE_ABIS = mapOf("arm64-v8a" to "ARMv8", "armeabi-v7a" to "ARMv7")

    /** "v2.4.0", "2.5.0-beta.1": a version of the app, not some other tag ("automix2-build205"). */
    internal fun isVersionTag(tag: String): Boolean = Regex("v?\\d+(\\.\\d+)+(-[0-9A-Za-z.]+)?(\\+[0-9A-Za-z.-]+)?").matches(tag)

    /**
     * The release's APK download link for this app's channel and this phone. A release carries
     * `<name>-<version>-ARMv8.apk`, `-ARMv7.apk`, `-universal.apk` and `-TV.apk` (betas:
     * `<name>-Beta-<version>-...`), [name] following the app id (see APK_NAME in
     * app/build.gradle.kts), and the first of [abis] (the phone's, most preferred first) that has
     * one wins, so a 64-bit phone that also runs armeabi-v7a takes ARMv8. Only this app's and this
     * channel's APK: another one (the other channel, or Myspoti's own `Myspoti-...` builds) is a
     * different package that Android cannot install over this one, so a name that matches none
     * (or no APK for this phone's ABIs) gives no link, and the release page opens instead.
     */
    internal fun apkAsset(release: JSONObject, beta: Boolean = isBeta, abis: List<String> = deviceAbis, name: String = BuildConfig.APK_NAME): String {
        val assets = release.optJSONArray("assets") ?: return ""
        val version = release.optString("tag_name").removePrefix("v")
        val named = "${if (beta) "$name-Beta" else name}-$version"
        val byName = (0 until assets.length()).map { assets.getJSONObject(it) }.associateBy { it.optString("name") }
        return abis.filter { it in RELEASE_ABIS }.map { "$named-${RELEASE_ABIS.getValue(it)}.apk" }
            .firstNotNullOfOrNull { byName[it] }?.optString("browser_download_url").orEmpty()
    }

    /** This phone's ABIs, most preferred first. */
    private val deviceAbis: List<String> get() = android.os.Build.SUPPORTED_ABIS.toList()

    fun dismiss(context: Context, release: Release) {
        context.getSharedPreferences("updates", Context.MODE_PRIVATE).edit()
            .remove("dismissed").apply()
    }

    /**
     * The release description as plain lines for the update window: the CHANGELOG section,
     * without GitHub's generated part, Markdown emphasis or link syntax.
     */
    fun cleanNotes(body: String): String = body
        .substringBefore("**Full Changelog**").substringBefore("## What's Changed").substringBefore("### Which file should I download?")
        .lines().map { it.trimEnd() }
        .filter { it.isNotBlank() }
        .joinToString("\n") { line ->
            line.replace("**", "").replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
                .replace(Regex("^(\\s*)[-*] "), "$1• ")
        }
        .trim()

    /** This build is a beta ("2.0.0-beta.1"). */
    val isBeta get() = BuildConfig.VERSION_NAME.contains("-beta")

    /**
     * "1.10.0" > "1.9.2". A release is newer than its betas ("2.0.0" > "2.0.0-beta.3"), and
     * betas compare by number ("2.0.0-beta.2" > "2.0.0-beta.1").
     */
    fun isNewer(candidate: String, current: String): Boolean {
        // A debug build's commit identifies its source, without changing version ordering.
        val candidate = candidate.substringBefore('+')
        val current = current.substringBefore('+')
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        fun revision(v: String) = v.substringAfter('-', "").toLongOrNull() ?: 0L
        val ra = revision(candidate); val rb = revision(current)
        if (ra != rb) return ra > rb
        fun beta(v: String) = if (!v.contains('-')) Int.MAX_VALUE else Regex("(\\d+)$").find(v)?.value?.toIntOrNull() ?: 0
        return beta(candidate) > beta(current)
    }
}
