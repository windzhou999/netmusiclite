package com.netmusiclite.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.netmusiclite.ui.nav.NavMotionKind

internal object CommunityInk {
    val primary = Color(0xFF17181D)
    val secondary = Color(0xFF555962)
    val accent = Color(0xFFBE2044)
    val gold = Color(0xFF895200)
}

@Composable
internal fun ClassicCommunityCard(
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    StackedCard(
        modifier = modifier,
        onClick = onOpen,
        navMotionKind = NavMotionKind.Pill,
        containerColor = Color.White,
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}
