package com.netmusiclite.data

import org.junit.Assert.*
import org.junit.Test

class ArchitectureTest {
    @Test fun shuffleMatchesPrefetch() {
        val q = PlaybackQueue { it.last() }
        q.seed(5, 2, true, listOf(2, 1, 1, 99))
        assertEquals(listOf(1, 4), q.upcoming(5, 2, true, false, 2))
        assertEquals(1, q.advance(5, 2, true))
    }
    @Test fun shuffleCoversEachRoundAndHonorsPinnedTracks() {
        for (size in 2..32) {
            val queue = PlaybackQueue()
            var current = 0
            val pinned = (1 until minOf(size, 5)).toList()
            queue.seed(size, current, true, pinned)
            val played = mutableListOf(current)
            repeat(size * 5 - 1) {
                val expected = queue.upcoming(size, current, true, false, 2).first()
                val next = queue.advance(size, current, true)
                assertEquals(expected, next)
                assertNotEquals(current, next)
                played.add(next)
                current = next
            }
            assertEquals(pinned, played.drop(1).take(pinned.size))
            played.chunked(size).forEach { assertEquals(size, it.distinct().size) }
        }
    }

    @Test fun streamingDoesNotWrapPrefetch() {
        val q = PlaybackQueue()
        assertTrue(q.upcoming(0, -1, false, false, 2).isEmpty())
        assertTrue(q.upcoming(3, 2, false, true, 2).isEmpty())
        assertEquals(0, q.advance(3, 2, false))
        assertEquals(0, q.advance(1, 0, true))
    }
    @Test fun cacheIsScopedAndExpires() {
        var now = 10L
        val cache = PlaybackUrlCache({ now }, 2, 15)
        cache.put(1, 7, "high", "a")
        assertNull(cache.get(1, 8, "high"))
        assertNull(cache.get(1, 7, "low"))
        assertEquals("a", cache.get(1, 7, "high"))
        now = 25
        assertNull(cache.get(1, 7, "high"))
    }
    @Test fun cacheIsBounded() {
        val cache = PlaybackUrlCache({ 0L }, 1)
        cache.put(1, 7, "high", "a")
        cache.put(2, 7, "high", "b")
        assertNull(cache.get(1, 7, "high"))
        assertEquals("b", cache.get(2, 7, "high"))
    }
    @Test fun recommendationOrder() {
        fun song(id: Long) = Song(id,"","",0,"",0,0,null)
        val items = SongRepository.freshSongs(listOf(song(1)), listOf(2L, 1L, 0L, 2L, 3L).map(::song))
        assertEquals(listOf(2L,3L), items.map { it.id })
    }

    @Test fun sourceUrlPolicy() {
        assertEquals("http://cdn/a",playbackUrl("http://cdn/a",true))
        assertEquals("https://cdn/a",playbackUrl("http://cdn/a",false))
        assertEquals("https://cdn/b",playbackUrl("https://cdn/b",true))
    }
}
