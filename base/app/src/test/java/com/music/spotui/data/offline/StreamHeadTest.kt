package com.music.spotui.data.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StreamHeadTest {
    @Before fun reset() { StreamHead.clear() }

    private fun head(key: String, url: String = "https://cdn.example.com/$key.flac", until: Long = 1_000) =
        StreamHead.Head(key, url, ByteArray(4), 100, until)

    @Test fun aHeadIsServedOnceToItsSongAndAddress() {
        val h = head("a")
        StreamHead.put(h)
        assertNull(StreamHead.take("b", "https://cdn.example.com/b.flac", now = 10))
        assertSame(h, StreamHead.take("a", "https://cdn.example.com/a.flac", now = 10))
        assertNull(StreamHead.take("a", "https://cdn.example.com/a.flac", now = 10))
    }

    @Test fun aStaleOrMovedHeadIsDropped() {
        StreamHead.put(head("a"))
        // The song got another address (asked again): the head is of the old one.
        assertNull(StreamHead.take("a", "https://cdn.example.com/other.flac", now = 10))
        assertNull(StreamHead.take("a", "https://cdn.example.com/a.flac", now = 10))
        StreamHead.put(head("a", until = 100))
        assertNull(StreamHead.take("a", "https://cdn.example.com/a.flac", now = 100))
        StreamHead.put(head("a", until = 100))
        assertNull(StreamHead.take("b", "https://cdn.example.com/b.flac", now = 200))
        assertNull(StreamHead.take("a", "https://cdn.example.com/a.flac", now = 50))
    }

    @Test fun keepsMultipleHeadsUpToLruCap() {
        val h1 = head("t1")
        val h2 = head("t2")
        val h3 = head("t3")
        val h4 = head("t4")
        val h5 = head("t5")
        StreamHead.put(h1)
        StreamHead.put(h2)
        StreamHead.put(h3)
        StreamHead.put(h4)
        assertTrue(StreamHead.hasFresh("t1", "https://cdn.example.com/t1.flac", now = 10))
        StreamHead.put(h5)
        // t1 was touched by hasFresh, so t2 is evicted first.
        assertFalse(StreamHead.hasFresh("t2", "https://cdn.example.com/t2.flac", now = 10))
        assertSame(h1, StreamHead.take("t1", "https://cdn.example.com/t1.flac", now = 10))
        assertSame(h3, StreamHead.take("t3", "https://cdn.example.com/t3.flac", now = 10))
        assertSame(h4, StreamHead.take("t4", "https://cdn.example.com/t4.flac", now = 10))
        assertSame(h5, StreamHead.take("t5", "https://cdn.example.com/t5.flac", now = 10))
    }

    @Test fun theTotalIsReadFromTheRange() {
        assertEquals(9_876_543L, StreamHead.total("bytes 0-524287/9876543"))
        assertNull(StreamHead.total("bytes 0-524287/*"))
        assertNull(StreamHead.total("bytes 10-20/30"))
        assertNull(StreamHead.total(null))
    }
}
