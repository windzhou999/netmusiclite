package com.netmusiclite.ui.m3e

import com.netmusiclite.ui.components.PressStretchGroup
import com.netmusiclite.ui.components.pressStretch

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ButtonGroup
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text

data class M3eSelectionAction(val icon: ImageVector, val label: String, val onClick: () -> Unit, val primary: Boolean = false)

 
@Composable
fun M3eSelectionActions(count: Int, actions: List<M3eSelectionAction>, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        modifier
            .padding(top = 20.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            "已选择 $count 首",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val slotW = if (actions.size >= 4) 31.dp else 35.dp
        val btnH = if (actions.size >= 4) 30.dp else 32.dp
        PressStretchGroup {
            ButtonGroup(
                modifier = Modifier.width((actions.size * slotW.value).dp),
                contentPadding = PaddingValues(0.dp),
                spacing = 3.dp,
                expansionWidth = 0.dp,
            ) {
                actions.forEach { action ->
                    val source = remember { MutableInteractionSource() }
                    val btnMod = Modifier
                        .weight(1f)
                        .minWidth(1.dp)
                        .pressStretch(interactionSource = source)
                        .height(btnH)
                    if (action.primary) {
                        FilledIconButton(
                            onClick = action.onClick,
                            interactionSource = source,
                            modifier = btnMod,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) { Icon(action.icon, action.label, Modifier.size(16.dp)) }
                    } else {
                        FilledTonalIconButton(
                            onClick = action.onClick,
                            interactionSource = source,
                            modifier = btnMod,
                        ) { Icon(action.icon, action.label, Modifier.size(16.dp)) }
                    }
                }
            }
        }
    }
}
