package com.netmusiclite.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

internal val messageBodyStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Normal,
)

internal fun authorNameStyle(ink: Color) = TextStyle(
    color = ink,
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.ExtraBold,
    fontSynthesis = FontSynthesis.Weight,
)

internal fun commentAuthorStyle(ink: Color) = TextStyle(
    color = ink,
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight(480),
    fontSynthesis = FontSynthesis.Weight,
)

internal fun replyText(name: String, content: String, nameColor: Color, nameStyle: TextStyle = authorNameStyle(nameColor)): AnnotatedString {
    if (name.isBlank()) return AnnotatedString(content)
    return buildAnnotatedString {
        append("回复 @")
        withStyle(nameStyle.toSpanStyle()) { append(name) }
        if (content.isNotEmpty()) {
            append("：")
            append(content)
        }
    }
}
