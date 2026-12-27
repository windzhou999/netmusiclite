package com.netmusiclite.data

enum class PlaybackCommandSource(
    val tag: String,
    val isDirectUi: Boolean = false,
    val isSystemMediaChannel: Boolean = false,
    val preservesHeadsetResumeState: Boolean = false,
) {
    UI("ui", isDirectUi = true),
    TOGGLE("toggle", isDirectUi = true),
    MEDIA_SESSION("mediaSession", isSystemMediaChannel = true, preservesHeadsetResumeState = true),
    MEDIA3("media3", isSystemMediaChannel = true, preservesHeadsetResumeState = true),
    NOTIFICATION("notification"),
    GESTURE("gesture"),
    FOCUS("focus", preservesHeadsetResumeState = true),
    HEADSET_ROUTE("headset-route", preservesHeadsetResumeState = true),
    REMOTE_SYNC("remote-sync"),
    SLEEP_TIMER("sleep-timer"),
}

enum class PreparePlayIntent {
     
    PLAY,

     
    HOLD,
}

internal object PlaybackResumeGate {
    const val SCREEN_ON_GATE_MS = 800L
    const val COLD_START_GATE_MS = 3_000L
    const val HEADSET_RESUME_WINDOW_MS = 10 * 60_000L

    

    fun blockReason(
        source: PlaybackCommandSource,
        nowRt: Long,
        processStartRt: Long,
        screenOnRt: Long,
        screenInteractive: Boolean,
        hasHeadsetOutput: Boolean,
        headsetResumeAllowed: Boolean,
    ): String? {
        if (source.isDirectUi) return null
        if (source == PlaybackCommandSource.FOCUS) return null
        if (source == PlaybackCommandSource.REMOTE_SYNC) return null
        if (headsetResumeAllowed) return null

        val headsetKey = source.isSystemMediaChannel && hasHeadsetOutput
        return when {
            !headsetKey && processStartRt > 0L && nowRt - processStartRt < COLD_START_GATE_MS ->
                "cold-start(${nowRt - processStartRt}ms)"
            screenOnRt > 0L && nowRt - screenOnRt < SCREEN_ON_GATE_MS ->
                "just-screen-on(${nowRt - screenOnRt}ms)"
            !headsetKey && !screenInteractive -> "screen-off"
            else -> null
        }
    }

     
    fun isWithinHeadsetResumeWindow(armedAtRt: Long, nowRt: Long): Boolean =
        armedAtRt > 0L && nowRt - armedAtRt <= HEADSET_RESUME_WINDOW_MS
}
