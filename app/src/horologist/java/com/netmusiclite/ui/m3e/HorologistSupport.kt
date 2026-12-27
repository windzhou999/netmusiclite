package com.netmusiclite.ui.m3e

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController

internal val horologistPlayer: (@Composable (NavHostController) -> Unit)? =
    if (android.os.Build.VERSION.SDK_INT >= 26) {
        { nav -> M3eHorologistPlayer(nav) }
    } else null
