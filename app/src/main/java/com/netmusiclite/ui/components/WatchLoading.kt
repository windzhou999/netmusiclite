package com.netmusiclite.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.netmusiclite.ui.theme.Accent

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WatchLoading(
    modifier: Modifier = Modifier.fillMaxWidth(),
    size: Dp = 28.dp,
    color: Color = Accent,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        LoadingIndicator(
            modifier = Modifier.size(size).semantics { contentDescription = "正在加载" },
            color = color,
        )
    }
}
