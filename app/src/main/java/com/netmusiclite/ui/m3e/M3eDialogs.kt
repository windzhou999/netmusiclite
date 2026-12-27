package com.netmusiclite.ui.m3e

import androidx.compose.ui.text.style.TextAlign

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.*
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.components.AppIcons

@Composable
fun M3eTextInputDialog(title: String, placeholder: String, confirmText: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    AlertDialog(visible = true, onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = {
            FilledIconButton(onClick = { if (value.text.isNotBlank()) onConfirm(value.text.trim()) }, enabled = value.text.isNotBlank(), modifier = Modifier.pressStretch(enabled = value.text.isNotBlank())) {
                Icon(AppIcons.Check, confirmText)
            }
        },
        dismissButton = { IconButton(onClick = onDismiss, modifier = Modifier.pressStretch()) { Icon(AppIcons.Close, "取消") } },
        text = {
            // NO-NATIVE: Wear Material3 has no text-field component; Foundation provides Android IME editing.
            BasicTextField(value, { value = it }, singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp),
                
                decorationBox = { inner -> Box { inner() } })
        })
}

@Composable
fun M3eDialog(onDismiss: () -> Unit, showClose: Boolean = true, content: @Composable () -> Unit) {
    Dialog(visible = true, onDismissRequest = onDismiss) {
        M3eList {
            item { content() }
            if (showClose) {
                item {
                    Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().pressStretch()) {
                        Text("关闭", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
