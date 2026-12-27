package com.netmusiclite.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay

object AppToast {
    var message: String? by mutableStateOf(null)
        private set

    internal var tick by mutableIntStateOf(0)
        private set

    internal fun show(text: String) {
        
        message = com.netmusiclite.data.ReasonCode.decorate(text) ?: text
        tick++
    }

    internal fun clear(text: String) {
        if (message == text) message = null
    }
}

 
@Composable
fun AppToastHost() {
    val msg = AppToast.message
    // 读一次 tick 建立订阅：同文案重复 show 时也能重新计时
    val stamp = AppToast.tick
    LaunchedEffect(msg, stamp) {
        if (msg != null) {
            delay(2000)
            AppToast.clear(msg)
        }
    }
    if (msg != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AppNoticeToast(msg)
        }
    }
}
