package com.netmusiclite.data
import org.junit.Assert.assertEquals
import org.junit.Test
class RoomSelectionTest {
    private fun songs(vararg ids: Long) = ids.map { Song(it, "test", "", 0L, "", 0L, 0, null) }
    @Test fun mergeInSourceOrder() {
        assertEquals(listOf(7L,3L), roomAdditions(songs(2,4),songs(7,2,7,3,4)).map { it.id })
    }
    @Test fun repeatedClickAddsNothing() {
        assertEquals(0,roomAdditions(songs(2),songs(2)).size)
    }
    @Test fun onlyOnlineIds() {
        assertEquals(listOf(5L),roomAdditions(emptyList(),songs(-1,0,5)).map { it.id })
    }
}
