package com.music.spotui.data.offline

import com.music.spotui.extensions.MediaHttp

/**
 * The first bytes of upcoming songs an extension streams (an `audio-source` answer with a url),
 * read ahead while the current one plays: the player starts on them at once and asks the rest of
 * the file from where they end (an HTTP range). Up to [MAX_HEADS] songs are kept in memory in an
 * LRU map and dropped once served or stale. Anything unusual (no range support, a short file, an
 * error) leaves no head, and the song opens as before.
 */
internal object StreamHead {
    /** How much is read ahead per track. */
    const val BYTES = 512 * 1024
    /** Maximum prefetched track heads retained in memory at once (2 MB total). */
    const val MAX_HEADS = 4

    class Head(val key: String, val url: String, val bytes: ByteArray, val total: Long, val until: Long)

    private val heads = object : LinkedHashMap<String, Head>(MAX_HEADS + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Head>?): Boolean = size > MAX_HEADS
    }

    @Synchronized fun put(head: Head) {
        heads[head.key] = head
    }

    /** True when a non-expired head for [key] matching [url] is already buffered in memory. */
    @Synchronized fun hasFresh(key: String, url: String, now: Long = System.currentTimeMillis()): Boolean {
        pruneLocked(now)
        val h = heads[key] ?: return false
        return h.url == url && now < h.until
    }

    /** Drops all buffered heads (e.g. when audio sources or streaming policies change). */
    @Synchronized fun clear() {
        heads.clear()
    }

    /**
     * The head of the song [key] read from [url], given once; null when there is none, it is of
     * another address, or it went stale ([Head.until]).
     */
    @Synchronized fun take(key: String, url: String, now: Long = System.currentTimeMillis()): Head? {
        pruneLocked(now)
        val h = heads.remove(key) ?: return null
        return h.takeIf { it.url == url && now < it.until }
    }

    private fun pruneLocked(now: Long) {
        val it = heads.values.iterator()
        while (it.hasNext()) {
            if (now >= it.next().until) it.remove()
        }
    }

    /** The total of a `Content-Range: bytes 0-524287/9876543`, or null. */
    fun total(contentRange: String?): Long? =
        contentRange?.takeIf { it.trim().startsWith("bytes 0-") }?.substringAfter('/')?.trim()?.toLongOrNull()

    /**
     * Reads the first [BYTES] of [url] (with the extension's [headers]) and keeps them for the
     * song [key] until [until]. Stops early, keeping nothing, once [active] says the song changed.
     * Returns the number of bytes transferred from the network.
     */
    fun fetch(key: String, url: String, headers: Map<String, String>, until: Long, active: () -> Boolean): Long {
        // The safe client: no local address, redirects re-checked, the extension's headers kept on its own host only.
        MediaHttp.open(url, headers = headers, fixed = mapOf("Range" to "bytes=0-${BYTES - 1}")).use { c ->
            if (c.response.code != 206) return 0L
            val total = total(c.response.header("Content-Range")) ?: return 0L
            if (total <= BYTES) return 0L
            val buf = ByteArray(BYTES)
            var at = 0
            c.response.body.byteStream().use { s ->
                while (at < BYTES) {
                    if (!active()) return at.toLong()
                    val n = s.read(buf, at, BYTES - at)
                    if (n < 0) break
                    at += n
                }
            }
            if (at == BYTES && active()) put(Head(key, url, buf, total, until))
            return at.toLong()
        }
    }
}
