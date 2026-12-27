package com.netmusiclite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackControlPolicyTest {

    @Test
    fun directUiAndInternalAuthorizedSourcesNeverBlocked() {
        val alwaysAllowed = listOf(
            PlaybackCommandSource.UI,
            PlaybackCommandSource.TOGGLE,
            PlaybackCommandSource.FOCUS,
            PlaybackCommandSource.REMOTE_SYNC,
        )
        for (source in alwaysAllowed) {
            assertNull(
                "Source $source must never be blocked by system resume gate",
                PlaybackResumeGate.blockReason(
                    source = source,
                    nowRt = 1_100L,
                    processStartRt = 1_000L,
                    screenOnRt = 1_050L,
                    screenInteractive = false,
                    hasHeadsetOutput = false,
                    headsetResumeAllowed = false,
                ),
            )
        }
    }

    @Test
    fun coldStartWindowBlocksNonHeadsetExternalPlayAndAllowsAfterWindow() {
        val blocked = PlaybackResumeGate.blockReason(
            source = PlaybackCommandSource.NOTIFICATION,
            nowRt = 2_500L,
            processStartRt = 1_000L,
            screenOnRt = 0L,
            screenInteractive = true,
            hasHeadsetOutput = false,
            headsetResumeAllowed = false,
        )
        assertNotNull(blocked)
        assertTrue(blocked!!.startsWith("cold-start("))

        val allowed = PlaybackResumeGate.blockReason(
            source = PlaybackCommandSource.NOTIFICATION,
            nowRt = 4_000L,
            processStartRt = 1_000L,
            screenOnRt = 0L,
            screenInteractive = true,
            hasHeadsetOutput = false,
            headsetResumeAllowed = false,
        )
        assertNull(allowed)
    }

    @Test
    fun justScreenOnWindowBlocksEvenWhenHeadsetConnected() {
        val blocked = PlaybackResumeGate.blockReason(
            source = PlaybackCommandSource.MEDIA3,
            nowRt = 10_500L,
            processStartRt = 1_000L,
            screenOnRt = 10_000L,
            screenInteractive = true,
            hasHeadsetOutput = true,
            headsetResumeAllowed = false,
        )
        assertEquals("just-screen-on(500ms)", blocked)

        val allowed = PlaybackResumeGate.blockReason(
            source = PlaybackCommandSource.MEDIA3,
            nowRt = 10_800L,
            processStartRt = 1_000L,
            screenOnRt = 10_000L,
            screenInteractive = true,
            hasHeadsetOutput = true,
            headsetResumeAllowed = false,
        )
        assertNull(allowed)
    }

    @Test
    fun screenOffBlocksNotificationButExemptsPhysicalHeadsetMediaKey() {
        val blockedNotification = PlaybackResumeGate.blockReason(
            source = PlaybackCommandSource.NOTIFICATION,
            nowRt = 20_000L,
            processStartRt = 1_000L,
            screenOnRt = 0L,
            screenInteractive = false,
            hasHeadsetOutput = true,
            headsetResumeAllowed = false,
        )
        assertEquals("screen-off", blockedNotification)

        val allowedHeadsetKey = PlaybackResumeGate.blockReason(
            source = PlaybackCommandSource.MEDIA_SESSION,
            nowRt = 2_000L,
            processStartRt = 1_000L,
            screenOnRt = 0L,
            screenInteractive = false,
            hasHeadsetOutput = true,
            headsetResumeAllowed = false,
        )
        assertNull(allowedHeadsetKey)
    }

    @Test
    fun headsetResumeWindowBoundaries() {
        assertFalse(PlaybackResumeGate.isWithinHeadsetResumeWindow(0L, 1_000L))
        assertTrue(PlaybackResumeGate.isWithinHeadsetResumeWindow(1_000L, 1_000L + PlaybackResumeGate.HEADSET_RESUME_WINDOW_MS))
        assertFalse(PlaybackResumeGate.isWithinHeadsetResumeWindow(1_000L, 1_001L + PlaybackResumeGate.HEADSET_RESUME_WINDOW_MS))
    }

    @Test
    fun headsetResumeAllowanceBypassesSystemGate() {
        assertNull(
            PlaybackResumeGate.blockReason(
                source = PlaybackCommandSource.HEADSET_ROUTE,
                nowRt = 1_100L,
                processStartRt = 1_000L,
                screenOnRt = 1_050L,
                screenInteractive = false,
                hasHeadsetOutput = true,
                headsetResumeAllowed = true,
            ),
        )
    }
}
