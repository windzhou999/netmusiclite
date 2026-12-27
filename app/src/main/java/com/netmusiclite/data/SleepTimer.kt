package com.netmusiclite.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

 
enum class SleepMode(val label: String) {
    OFF("关闭定时"),
    MIN15("15 分钟后暂停"),
    MIN30("30 分钟后暂停"),
    MIN60("60 分钟后暂停"),
    END_OF_SONG("播完本歌暂停"),
}

object SleepTimer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var endOfSongArmed = false

    var mode by mutableStateOf(SleepMode.OFF)
        private set
    var remainingSec by mutableIntStateOf(0)
        private set

    fun start(m: SleepMode) {
        job?.cancel()
        job = null
        mode = m
        when (m) {
            SleepMode.OFF -> {
                endOfSongArmed = false
                remainingSec = 0
                PlayerEngine.restorePlayerVolume()
            }
            SleepMode.END_OF_SONG -> {
                endOfSongArmed = true
                remainingSec = 0
            }
            else -> {
                remainingSec = when (m) {
                    SleepMode.MIN15 -> 900
                    SleepMode.MIN30 -> 1800
                    else -> 3600
                }
                job = scope.launch {
                    while (remainingSec > 0) {
                        delay(1000)
                        remainingSec--
                        // 最后 10 秒渐弱（播放器私有音量）
                        PlayerEngine.setPlayerVolume((remainingSec / 10f).coerceIn(0.05f, 1f))
                    }
                    finish()
                }
            }
        }
    }

     
    fun finish() {
        PlayerEngine.restorePlayerVolume()
        PlayerEngine.pauseAction(PlaybackCommandSource.SLEEP_TIMER)
        mode = SleepMode.OFF
        remainingSec = 0
    }

     
    fun consumeEndOfSong(): Boolean {
        if (!endOfSongArmed) return false
        endOfSongArmed = false
        mode = SleepMode.OFF
        return true
    }
}
