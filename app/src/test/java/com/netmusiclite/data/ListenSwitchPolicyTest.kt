package com.netmusiclite.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ListenSwitchPolicyTest {
    private val policy = ListenSwitchPolicy()
    private val a = 30064004L
    private val b = 2045878962L
    private val c = 2034314487L

    @Test fun sendAbsoluteTargets() {
        assertEquals("GOTO", policy.local("NEXT", a, b))
        assertEquals("GOTO", policy.local("PREVIOUS", b, a))
    }

    @Test fun oldPauseAndPlayAfterTwoSwitchesRepairOnlyOnce() {
        policy.local("NEXT", a, b)
        policy.local("NEXT", b, c)
        assertEquals(SwitchAction.REPAIR, policy.remote("PAUSE", a, c))
        assertEquals(SwitchAction.DROP, policy.remote("PLAY", a, c))
        assertEquals(SwitchAction.DROP, policy.remote("PROGRESS", b, c))
        assertEquals(SwitchAction.APPLY, policy.remote("PAUSE", c, c))
        assertEquals(SwitchAction.APPLY, policy.remote("PLAY", c, c))
    }

    @Test fun explicitReturnToPreviousTrackWins() {
        for (type in listOf("GOTO", "NEXT", "PREVIOUS", "PREV")) {
            policy.local("GOTO", a, b)
            assertEquals(SwitchAction.APPLY, policy.remote(type, a, b))
            assertEquals(SwitchAction.APPLY, policy.remote("PLAY", a, a))
        }
    }

    @Test fun resetAndUnrelatedSongsAllowResync() {
        policy.local("NEXT", a, b)
        assertEquals(SwitchAction.APPLY, policy.remote("PLAY", c, b))
        policy.local("NEXT", a, b)
        policy.reset()
        assertEquals(SwitchAction.APPLY, policy.remote("PAUSE", a, b))
    }

    @Test fun networkLossAndSecondSwitchKeepOriginalSong() {
        policy.local("GOTO", a, b)
        policy.local("GOTO", 0L, c)
        assertEquals(SwitchAction.REPAIR, policy.remote("PLAY", a, c))
        assertEquals(SwitchAction.DROP, policy.remote("PAUSE", b, c))
    }

    @Test fun sameSongHeartbeatDoesNotAcknowledgePeer() {
        policy.local("GOTO", a, b)
        assertEquals(SwitchAction.APPLY, policy.remote("PLAY", b, b))
        assertEquals(SwitchAction.REPAIR, policy.remote("PAUSE", a, b))
    }

    @Test fun phonePlayIsNotWatchEchoEvenWhenSeqAndPositionCollide() {
        assertEquals(false, policy.mayEcho(2, 1))
        assertEquals(true, policy.mayEcho(1, 1))
        assertEquals(true, policy.mayEcho(0, 1))
    }

    @Test fun restoredRoomContinuesAboveServerVersion() {
        assertEquals(14, policy.nextSequence(0, 13))
        assertEquals(17, policy.nextSequence(16, 13))
    }

    @Test fun onlyRefreshExactConfirmedQueueAndTarget() {
        val ids = listOf(a, b, c)
        assertEquals(1, policy.anchor(ids, ids, b, b, 4, 4))
        assertEquals(-1, policy.anchor(ids, ids, b, a, 4, 4))
        assertEquals(-1, policy.anchor(ids, ids, b, b, 4, 5))
        assertEquals(-1, policy.anchor(ids, listOf(a, b), b, b, 4, 4))
        assertEquals(-1, policy.anchor(ids, ids, 321L, 321L, 4, 4))
    }
}
