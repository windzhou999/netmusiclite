package com.netmusiclite.ui.components

 
internal const val CLASSIC_MIN_ICON_BUTTON_DP = 44f

internal fun effectiveClassicControlSizeDp(requestedSizeDp: Float): Float =
    maxOf(CLASSIC_MIN_ICON_BUTTON_DP, requestedSizeDp)

internal fun effectiveClassicIconSizeDp(requestedSizeDp: Float, requestedIconDp: Float): Float {
    if (requestedSizeDp <= 0f) return requestedIconDp
    return requestedIconDp * (effectiveClassicControlSizeDp(requestedSizeDp) / requestedSizeDp)
}
