package com.netmusiclite.ui.screens.home

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.navigateWithMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun rememberHomeAction(nav: NavHostController, loggedIn: Boolean): (String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val epoch = SessionStore.epoch
    LaunchedEffect(loggedIn, epoch) {
        if (loggedIn) PlayerEngine.prepareRoam()
    }
    return remember(nav, epoch) {
        var pending: Job? = null
        val open: (String) -> Unit = { route ->
            if (route != Routes.PRIVATE_ROAM) {
                pending?.cancel()
                nav.navigateWithMotion(route)
            } else if (pending?.isActive != true) {
                val origin = nav.currentBackStackEntry
                pending = scope.launch {
                    val songs = PlayerEngine.takeRoamBatch()
                    if (nav.currentBackStackEntry !== origin || SessionStore.epoch != epoch) return@launch
                    if (songs.isEmpty()) {
                        Toast.makeText(context, "没有拿到推荐歌曲", Toast.LENGTH_SHORT).show()
                    } else if (nav.navigateWithMotion(Routes.PLAYER)) {
                        PlayerEngine.playQueue(songs, 0, PlayerEngine.StreamSource.FM)
                    }
                }
            }
        }
        open
    }
}
