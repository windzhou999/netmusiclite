package com.netmusiclite.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer

// 拖动时栈顶仍是播放器。预览与正式页的 LocalLifecycleOwner 指向同一个列表条目，
// 但各自需要独立的 LazyListState，避免两个布局同时测量同一状态。
@Composable
internal fun rememberMusicListState(): LazyListState {
    val entry = LocalLifecycleOwner.current as? NavBackStackEntry
    if (entry == null || AppearancePrefs.isM3e) return rememberLazyListState()
    val handle = entry.savedStateHandle
    val state = remember(handle) {
        LazyListState(
            handle.get<Int>("list_restore_index") ?: 0,
            handle.get<Int>("list_restore_offset") ?: 0,
        )
    }
    if (!LocalClassicIsPreviewLayer.current) {
        LaunchedEffect(state) {
            snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
                .collect { (index, offset) ->
                    handle["list_restore_index"] = index
                    handle["list_restore_offset"] = offset
                }
        }
    }
    return state
}

 
@Composable
internal fun <T : Any> rememberListValue(key: String, initial: T): MutableState<T> {
    val entry = LocalLifecycleOwner.current as? NavBackStackEntry
    if (entry == null || AppearancePrefs.isM3e) return rememberSaveable { mutableStateOf(initial) }
    val handle = entry.savedStateHandle
    val value = remember(handle, key) { mutableStateOf(handle.get<T>(key) ?: initial) }
    if (!LocalClassicIsPreviewLayer.current) {
        val current = value.value
        SideEffect { handle[key] = current }
    }
    return value
}
