package com.netmusiclite.ui.components

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

@Composable
fun rememberStableVisibility(
    target: Boolean,
    minOnMs: Long = 260L,
    minOffMs: Long = 320L,
): Boolean {
    var shown by remember { mutableStateOf(target) }
    var changedAt by remember { mutableStateOf(SystemClock.uptimeMillis()) }

    LaunchedEffect(target) {
        if (target == shown) return@LaunchedEffect
        val holdMs = if (shown) minOnMs else minOffMs
        val elapsed = SystemClock.uptimeMillis() - changedAt
        if (elapsed < holdMs) delay(holdMs - elapsed)
        // 等待期间 target 若再次翻转，LaunchedEffect 会被取消重启，不会执行到这里
        shown = target
        changedAt = SystemClock.uptimeMillis()
    }

    return shown
}
