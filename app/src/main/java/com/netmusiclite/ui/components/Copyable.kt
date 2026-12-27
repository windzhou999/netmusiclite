package com.netmusiclite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

object CopySheet {
     
    var text by mutableStateOf<String?>(null)
        private set
     
    var selecting by mutableStateOf(false)
        private set
     
    var copied by mutableStateOf(false)
        private set

    fun show(t: String) {
        if (t.isBlank()) return
        text = t; selecting = false; copied = false
    }

    fun pick() { selecting = true }
    fun back() { selecting = false }
    fun markCopied() { copied = true }
    fun close() { text = null; selecting = false; copied = false }
}

@Composable
fun Modifier.copyOnLongPress(text: String, onClick: (() -> Unit)? = null): Modifier =
    combinedClickable(
        onClick = { onClick?.invoke() },
        onLongClick = { CopySheet.show(text) },
    )

 
@Composable
private fun SheetButton(label: String, accent: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.width(150.dp).height(30.dp)
            .clip(RoundedCornerShape(50))
            .background(if (accent) Color(0xFF1DB954) else Color(0xFF2A2A31))
            .combinedClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = androidx.compose.ui.text.TextStyle(
                fontSize = 11.sp,
                color = if (accent) Color.Black else Color(0xFFEAEAEA),
                textAlign = TextAlign.Center,
            ),
        )
    }
}

@Composable
fun CopySheetHost() {
    val t = CopySheet.text ?: return
    val clip = LocalClipboardManager.current
    LaunchedEffect(CopySheet.copied) {
        if (CopySheet.copied) {
            delay(800)
            CopySheet.close()
        }
    }
    Box(
        Modifier.fillMaxSize()
            .background(Color(0xBB000000))
            .pointerInput(Unit) { detectTapGestures { CopySheet.close() } },
        contentAlignment = Alignment.Center,
    ) {
        if (CopySheet.copied) {
            BasicText(
                "已复制",
                style = androidx.compose.ui.text.TextStyle(
                    fontSize = 13.sp, color = Color.White, textAlign = TextAlign.Center,
                ),
                modifier = Modifier.padding(horizontal = 30.dp),
            )
            return@Box
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(172.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xF2151519))
                .padding(horizontal = 10.dp, vertical = 9.dp)
                // 面板本体不吃遮罩的「点空白关闭」：卡片内的空白也归关闭
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            if (!CopySheet.selecting) {
                // 原文预览：最多两行，长消息看不全也有下面的「选文字」
                BasicText(
                    t,
                    style = androidx.compose.ui.text.TextStyle(
                        fontSize = 9.5.sp, color = Color(0xFFB6B6BE), textAlign = TextAlign.Center,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                SheetButton("复制全文", accent = true) {
                    clip.setText(AnnotatedString(t))
                    CopySheet.markCopied()
                }
                Spacer(Modifier.height(5.dp))
                SheetButton("选文字", accent = false) { CopySheet.pick() }
            } else {
                SelectionContainer {
                    BasicText(
                        t,
                        style = androidx.compose.ui.text.TextStyle(
                            fontSize = 11.sp, color = Color.White, textAlign = TextAlign.Center,
                        ),
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicText(
                    "长按正文选中要复制的字",
                    style = androidx.compose.ui.text.TextStyle(
                        fontSize = 8.sp, color = Color(0xFF8C8C96), textAlign = TextAlign.Center,
                    ),
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )
                SheetButton("复制全文", accent = true) {
                    clip.setText(AnnotatedString(t))
                    CopySheet.markCopied()
                }
                Spacer(Modifier.height(5.dp))
                SheetButton("返回", accent = false) { CopySheet.back() }
            }
        }
    }
}
