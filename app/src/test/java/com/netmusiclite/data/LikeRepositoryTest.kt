package com.netmusiclite.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LikeRepositoryTest {
    @Test fun refreshPreservesFinishedLikeAndUnlikeWithoutLosingRemoteChanges() {
        val oldRead = listOf(1L, 2L, 4L)
        val local = setOf(1L, 3L)
        assertEquals(setOf(1L, 3L, 4L), mergeLikes(oldRead, setOf(2L, 3L), local))
    }

    @Test fun pendingLikeOnlyAppearsInUiUntilConfirmed() {
        val fresh = listOf(1L)
        val confirmed = mergeLikes(fresh, emptySet(), emptySet())
        val visible = mergeLikes(fresh, setOf(2L), setOf(2L))
        assertEquals(setOf(1L), confirmed)
        assertEquals(setOf(1L, 2L), visible)
    }

    @Test fun laterEmptyRefreshClearsOldLikes() {
        assertEquals(emptySet<Long>(), mergeLikes(emptyList(), emptySet(), setOf(1L)))
    }

    @Test fun playlistDeterminesOrderButCannotRestoreUnlikedSongs() {
        val result = orderLikedIds(listOf(1L, 2L, 3L), linkedSetOf(2L, 4L, 1L))
        assertEquals(listOf(3L, 2L, 1L), result)
    }

    @Test fun missingSpecialPlaylistKeepsAllLikes() {
        val ids = listOf(2L, 1L)
        assertEquals(ids, orderLikedIds(ids, emptySet()))
    }
}
