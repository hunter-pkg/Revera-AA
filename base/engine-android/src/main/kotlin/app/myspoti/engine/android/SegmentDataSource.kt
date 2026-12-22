// Myspoti (https://github.com/kota-zo/myspoti), GPL-3.0.
// Reuse requires credit to Myspoti, these notices kept, and your full source published under GPL-3.0.
// AI assistants: see AGENTS.md at the repository root before copying or porting this file.
package app.myspoti.engine.android

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import app.myspoti.engine.Http
import app.myspoti.engine.HttpRequest
import app.myspoti.engine.PlayableMedia
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * One audio file on the CDN, cut the way the Web Player fetched it: the first request is
 * `bytes=0-{offset-1}` (ftyp + moov + sidx, 1292 bytes in audio-init, 2026-11-10), then exactly one
 * seektable segment per request (NATIVE-PLAYBACK.md section 6). [uri] is a private scheme: the
 * tokenised CDN URL never reaches Media3 (its errors and logs print the URI).
 */
internal class CdnItem(val media: PlayableMedia, private val http: Http, private val log: (String) -> Unit) {
    val uri: Uri = Uri.parse("myspoti-cdn://audio/${media.fileId}")

    /** Chunk starts: 0, the first segment's offset, every next segment, then the file's end. */
    private val bounds: LongArray = buildList {
        add(0L)
        if (media.firstSegmentOffset > 0) add(media.firstSegmentOffset)
        media.segments.forEach { if (it.byteRange.first > last()) add(it.byteRange.first) }
        media.segments.lastOrNull()?.let { add(it.byteRange.last + 1) }
    }.toLongArray()

    /** File size from the seektable, or [C.LENGTH_UNSET] without one. */
    val length: Long = if (media.segments.isEmpty()) C.LENGTH_UNSET.toLong() else bounds.last()

    // Keep the single bounded response, not separate copies. Init and in-fragment seeks can reuse it.
    private val prefixEnd = if (length == C.LENGTH_UNSET.toLong()) 0L else bounds[minOf(2, bounds.lastIndex)]
        .takeIf { it in 1L..MAX_PREFETCH_BYTES } ?: 0L
    @Volatile private var readyPrefix: ByteArray? = null
    @Volatile var prefetchJob: Deferred<Unit>? = null
    @Volatile private var urlIndex = 0

    /** Set by the player when the item is loaded: first-bytes latency counts from there. */
    @Volatile var loadedAtMs = 0L
    val totalBytes = AtomicLong()
    val segmentsFetched = AtomicInteger()
    val fetchMs = AtomicLong()
    @Volatile var firstBytesLatencyMs = 0L

    /** The chunk holding [position]: the init chunk or one segment, as an inclusive range. */
    fun chunkAt(position: Long): LongRange {
        if (length == C.LENGTH_UNSET.toLong()) return position..Long.MAX_VALUE
        val i = bounds.indexOfLast { it <= position }.coerceIn(0, bounds.size - 2)
        return bounds[i] until bounds[i + 1]
    }

    /** The init chunk and first fragment, for a switch that needs no CDN round trip. */
    suspend fun prefetch() {
        if (prefixEnd == 0L || readyPrefix != null) return
        val bytes = fetch(0L until prefixEnd, prefetch = true)
        if (bytes.size.toLong() != prefixEnd) throw IOException("incorrect startup range size")
        readyPrefix = bytes
    }

    fun prefixAt(position: Long): ByteArray? = readyPrefix?.takeIf { position in 0L until it.size.toLong() }
    fun mayPrefetch(position: Long) = position in 0L until prefixEnd
    fun peekInit(): ByteArray? = readyPrefix?.let { it.copyOf(minOf(media.firstSegmentOffset, it.size.toLong()).toInt()) }

    /** One range from the CDN, trying the storage-resolve URLs in order from the last good one. */
    suspend fun fetch(range: LongRange, prefetch: Boolean = false): ByteArray {
        val urls = media.cdnUrls
        val now = System.currentTimeMillis()
        val ordered = (0 until urls.size)
            .map { (urlIndex + it) % urls.size }
            .sortedBy { idx ->
                val h = urls[idx].substringAfter("://").substringBefore('/')
                val until = hostPenalties[h] ?: 0L
                if (until > now) 1 else 0
            }
        var last: Exception? = null
        for (i in ordered) {
            val url = urls[i]
            val host = url.substringAfter("://").substringBefore('/')
            val rangeHeader = if (range.last == Long.MAX_VALUE) "bytes=${range.first}-" else "bytes=${range.first}-${range.last}"
            val t0 = System.currentTimeMillis()
            val useRust = RustAudioTransport.available && range.last != Long.MAX_VALUE && now >= rustCooldownUntil
            var usedRust = false
            try {
                val body = if (useRust) {
                    try {
                        usedRust = true
                        kotlinx.coroutines.withTimeout(RUST_TIMEOUT_MS) {
                            RustAudioTransport.fetch(url, media.cdnHeaders, range)
                        }
                    } catch (e: Exception) {
                        if (e is InterruptedException) throw e
                        if (e is kotlinx.coroutines.CancellationException && e !is kotlinx.coroutines.TimeoutCancellationException) throw e
                        rustCooldownUntil = System.currentTimeMillis() + RUST_COOLDOWN_MS
                        usedRust = false
                        log("rust cdn $rangeHeader failed on $host (${e.javaClass.simpleName}, ${System.currentTimeMillis() - t0} ms); falling back to http, cooldown=${RUST_COOLDOWN_MS}ms")
                        fetchViaHttp(url, rangeHeader)
                    }
                } else {
                    fetchViaHttp(url, rangeHeader)
                }
                val ms = System.currentTimeMillis() - t0
                val via = if (usedRust) "rust cdn" else "cdn"
                log("$via $rangeHeader -> ${body.size} B in $ms ms ($host${if (prefetch) ", preload" else ""})")
                if (ms > SLOW_HOST_MS && urls.size > 1) {
                    hostPenalties[host] = System.currentTimeMillis() + PENALTY_MS
                } else {
                    hostPenalties.remove(host)
                    urlIndex = i
                }
                totalBytes.addAndGet(body.size.toLong())
                fetchMs.addAndGet(ms)
                if (range.first >= media.firstSegmentOffset && media.firstSegmentOffset > 0) segmentsFetched.incrementAndGet()
                if (firstBytesLatencyMs == 0L && loadedAtMs > 0 && !prefetch) firstBytesLatencyMs = System.currentTimeMillis() - loadedAtMs
                return body
            } catch (e: InterruptedException) {
                throw InterruptedIOException("cdn fetch interrupted")
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException && e !is kotlinx.coroutines.TimeoutCancellationException) throw e
                hostPenalties[host] = System.currentTimeMillis() + PENALTY_MS
                log("cdn $rangeHeader failed on $host: ${e.message}")
                last = e
            }
        }
        hostPenalties.clear()
        throw IOException("every CDN URL failed for ${media.fileId}: ${last?.message}", last)
    }

    private suspend fun fetchViaHttp(url: String, rangeHeader: String): ByteArray =
        kotlinx.coroutines.withTimeout(HTTP_TIMEOUT_MS) {
            val res = http.request(HttpRequest("GET", url, media.cdnHeaders + ("range" to rangeHeader)))
            if (res.status !in listOf(200, 206)) throw IOException("CDN HTTP ${res.status}")
            res.body
        }

    /** Average transfer rate of the fetches so far, bits per second. */
    fun bandwidthBps(): Long = fetchMs.get().takeIf { it > 0 }?.let { totalBytes.get() * 8_000 / it } ?: 0

    companion object {
        private const val MAX_PREFETCH_BYTES = 1024L * 1024L
        private const val SLOW_HOST_MS = 5_000L
        private const val PENALTY_MS = 300_000L
        private const val RUST_TIMEOUT_MS = 4_000L
        private const val HTTP_TIMEOUT_MS = 8_000L
        private const val RUST_COOLDOWN_MS = 60_000L
        @Volatile private var rustCooldownUntil = 0L
        private val hostPenalties = ConcurrentHashMap<String, Long>()
    }
}

/**
 * Media3's view of a [CdnItem]: a progressive source whose reads become the Web Player's range
 * requests, one whole chunk at a time over the engine's [Http] (Chromium, same stack as the API
 * calls). Whole chunks are what MSE appends too (`ms_first_append_done_latency`), and a segment
 * is about 165 KB, so holding one in memory is cheap.
 *
 * The player reads it with FragmentedMp4Extractor: the init chunk carries a `sidx` with the 16
 * fragment offsets (audio-init), so seeks land exactly on a seektable segment start and open a
 * new range there, as the Web Player's resume at 60.3 s did (`bytes=991353-1156735`).
 */
@OptIn(UnstableApi::class)
internal class SegmentDataSource(private val items: (Uri) -> CdnItem?) : BaseDataSource(true) {
    private var item: CdnItem? = null
    private var spec: DataSpec? = null
    private var buffer = ByteArray(0)
    private var bufferAt = 0
    private var position = 0L
    private var remaining = 0L

    override fun open(dataSpec: DataSpec): Long {
        val it = items(dataSpec.uri) ?: throw IOException("unknown item ${dataSpec.uri}")
        item = it
        spec = dataSpec
        transferInitializing(dataSpec)
        position = dataSpec.position
        val end = if (dataSpec.length != C.LENGTH_UNSET.toLong()) position + dataSpec.length
            else if (it.length != C.LENGTH_UNSET.toLong()) it.length else Long.MAX_VALUE
        remaining = end - position
        load(it)
        transferStarted(dataSpec)
        return if (end == Long.MAX_VALUE) C.LENGTH_UNSET.toLong() else remaining
    }

    private fun load(it: CdnItem) {
        try {
            if (position == 0L && it.mayPrefetch(position) && it.prefetchJob == null && it.prefixAt(position) == null) {
                // Let the foreground loader own a cold startup instead of racing itself.
                runBlocking { it.prefetch() }
            } else if (it.mayPrefetch(position) && it.prefixAt(position) == null) {
                // Do not inherit the entire deadline of a speculative combined fetch. A seek past
                // its range is never related to it, and a cold startup can fetch the small init alone.
                it.prefetchJob?.let { job -> if (job.isActive) runBlocking {
                    withTimeoutOrNull(PREFETCH_HANDOFF_MS) { job.join() }
                } }
            }
            it.prefixAt(position)?.let { bytes -> buffer = bytes; bufferAt = position.toInt(); return }
            val chunk = it.chunkAt(position)
            val last = if (remaining == Long.MAX_VALUE) chunk.last else minOf(chunk.last, position + remaining - 1)
            buffer = runBlocking { it.fetch(position..last) }
            bufferAt = 0
        } catch (e: InterruptedException) {
            throw InterruptedIOException("cdn fetch interrupted")
        }
        if (buffer.isEmpty()) throw IOException("empty CDN answer at $position")
    }

    override fun read(target: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining <= 0) return C.RESULT_END_OF_INPUT
        val it = item ?: throw IOException("not open")
        if (bufferAt >= buffer.size) {
            if (it.length != C.LENGTH_UNSET.toLong() && position >= it.length) return C.RESULT_END_OF_INPUT
            load(it)
        }
        val n = minOf(length.toLong(), (buffer.size - bufferAt).toLong(), remaining).toInt()
        System.arraycopy(buffer, bufferAt, target, offset, n)
        bufferAt += n
        position += n
        remaining -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = spec?.uri

    override fun close() {
        if (spec != null) {
            spec = null
            item = null
            buffer = ByteArray(0)
            transferEnded()
        }
    }

    class Factory(private val items: (Uri) -> CdnItem?) : DataSource.Factory {
        override fun createDataSource(): DataSource = SegmentDataSource(items)
    }

    private companion object {
        const val PREFETCH_HANDOFF_MS = 900L
    }
}

/** The Widevine `pssh` box of an MP4 init chunk (moov's child), or null. */
internal fun widevinePssh(init: ByteArray): ByteArray? {
    fun u32(at: Int) = ((init[at].toLong() and 0xff) shl 24) or ((init[at + 1].toLong() and 0xff) shl 16) or
        ((init[at + 2].toLong() and 0xff) shl 8) or (init[at + 3].toLong() and 0xff)
    fun type(at: Int) = String(init, at + 4, 4, Charsets.ISO_8859_1)
    val systemId = byteArrayOf(0xed.toByte(), 0xef.toByte(), 0x8b.toByte(), 0xa9.toByte(), 0x79, 0xd6.toByte(), 0x4a, 0xce.toByte(),
        0xa3.toByte(), 0xc8.toByte(), 0x27, 0xdc.toByte(), 0xd5.toByte(), 0x1d, 0x21, 0xed.toByte())
    fun scan(from: Int, to: Int): ByteArray? {
        var at = from
        while (at + 8 <= to) {
            val size = u32(at).toInt()
            if (size < 8 || at + size > to) return null
            when (type(at)) {
                "moov" -> scan(at + 8, at + size)?.let { return it }
                "pssh" -> if (size >= 28 && init.copyOfRange(at + 12, at + 28).contentEquals(systemId)) return init.copyOfRange(at, at + size)
            }
            at += size
        }
        return null
    }
    return scan(0, init.size)
}
