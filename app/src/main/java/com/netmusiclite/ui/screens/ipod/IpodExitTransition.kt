package com.netmusiclite.ui.screens.ipod

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun IpodExitHost(
    onExitFinished: () -> Unit,
    content: @Composable (requestExit: () -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // 0 = 常态，1 = 退出动画终点。只被 graphicsLayer 的延迟读 lambda 读取 → 逐帧播动画时零重组。
    val progress = remember { Animatable(0f) }
    var exiting by remember { mutableStateOf(false) }
    // 收尾回调经 rememberUpdatedState 读取：动画 400ms 内万一外层重组，拿到的永远是最新闭包
    val exitFinished by rememberUpdatedState(onExitFinished)

    val requestExit: () -> Unit = {
        if (!exiting) {
            exiting = true
            scope.launch {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(IPOD_EXIT_MS, easing = IpodExitEasing),
                )
                exitFinished()
            }
        }
    }

    val round = com.netmusiclite.ui.components.isRoundScreen()
    val exitShape = if (round) CircleShape else RoundedCornerShape(24.dp)
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = progress.value
                if (p > 0f) {
                    // 整页（含背景）一起缩、一起淡：圆屏圆形裁切，方屏圆弧倒角
                    val scale = 1f - (1f - IPOD_EXIT_SCALE) * p
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - (1f - IPOD_EXIT_ALPHA) * p
                    shape = exitShape
                    clip = true
                }
            },
    ) {
        content(requestExit)
    }
}

 
internal const val IPOD_EXIT_MS = 400

 
private const val IPOD_EXIT_SCALE = 0.75f

 
private const val IPOD_EXIT_ALPHA = 0.1f

internal val IpodExitEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
