package com.netmusiclite.ui.theme

import android.content.Context
import androidx.compose.ui.text.font.FontFamily

 
val FONT_WEIGHT_SHIFTS: IntArray = intArrayOf(-100, 0, 100, 200)

 
val FONT_WEIGHT_LABELS: List<String> = listOf("细", "标准", "加粗", "特粗")

fun shiftedFontFamilyResolver(context: Context, shift: Int): FontFamily.Resolver =
    FontWeightBridge.shiftedResolver(context.applicationContext, shift)
