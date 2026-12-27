package com.netmusiclite.ui.screens.player

 
internal object LyricsDisplayMetrics {
    const val UNSUNG_BRIGHTNESS = 0.36f
    private const val SIZE_FACTOR = 0.95f
    const val MAIN_SP = 17.82f * SIZE_FACTOR
    const val TRANSLATION_SP = MAIN_SP * 0.80f
    const val ROMA_SP = 9.5f * SIZE_FACTOR
    const val ROMA_LINE_SP = 10f * SIZE_FACTOR
    const val TRACKING_EM = 0.018f
    const val ROW_PADDING_DP = 8f

    fun rowWidthDp(diameter: Float): Float {
        val padding = ROW_PADDING_DP * 2f
        val safeWidth = (diameter * 0.96f).coerceAtLeast(0f)
        val available = minOf(safeWidth - padding, (diameter * 0.68f - padding) * 1.44f)
        val previous = padding + available.coerceAtLeast(0f) * 0.81f * (1f + TRACKING_EM) + 1.5f
        return (previous * 1.10f).coerceAtMost(safeWidth)
    }

    fun lowPowerAlpha(distance: Float) = 1f - 0.28f * kotlin.math.abs(distance).coerceAtMost(1f)

    fun characterAlpha(progress: Float, dim: Float = UNSUNG_BRIGHTNESS): Float {
        val p = progress.coerceIn(0f, 1f)
        val d = dim.coerceIn(0f, 1f)
        return d + (1f - d) * p
    }

     
    fun wordProgress(startMs: Long, durationMs: Long, positionMs: Float): Float =
        if (durationMs <= 0L) {
            if (positionMs >= startMs) 1f else 0f
        } else {
            ((positionMs - startMs) / durationMs).coerceIn(0f, 1f)
        }

    fun trackProgress(positionMs: Long, durationMs: Long): Float =
        if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    

    private const val HUD_STROKE_MIN_DP = 1.6f
    private const val HUD_STROKE_MAX_DP = 6.0f

     
    private const val HUD_PLAYED_EXTRA_DP = 1.2f

    fun seekHudStrokeDp(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return HUD_STROKE_MIN_DP + (HUD_STROKE_MAX_DP - HUD_STROKE_MIN_DP) * p
    }

    fun seekHudPlayedStrokeDp(progress: Float): Float =
        seekHudStrokeDp(progress) + HUD_PLAYED_EXTRA_DP
}
