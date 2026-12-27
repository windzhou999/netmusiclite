package com.netmusiclite.ui.screens.library

import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.netmusiclite.data.DailyDate
import com.netmusiclite.data.DailyHistory
import com.netmusiclite.data.SessionStore
import com.netmusiclite.ui.components.rotaryCustom
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.OnAccent
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.isLightTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun DailyHistoryPicker(
    today: DailyDate,
    current: DailyDate?,
    onDismiss: () -> Unit,
    onSelect: (DailyDate?) -> Unit,
) {
    var dates by remember { mutableStateOf<List<DailyDate>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val loggedIn = SessionStore.loggedIn
    LaunchedEffect(today, loggedIn, attempt) {
        if (!loggedIn) return@LaunchedEffect
        failed = false
        try {
            dates = DailyHistory.dates(today)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(if (isLightTheme) Color(0xFFF7F7FA) else Color(0xFF111216)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(Modifier.fillMaxWidth(.68f), verticalAlignment = Alignment.CenterVertically) {
                Text("返回今天", color = Accent, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button) {
                        onSelect(null)
                    }.padding(horizontal = 8.dp, vertical = 9.dp))
            }
            val available = dates.orEmpty()
            if (available.isNotEmpty()) {
                DateWheels(available, current ?: available.last(), onSelect)
            } else {
                val message = when {
                    !loggedIn -> "登录后可查看历史日推"
                    failed -> "历史日推加载失败"
                    else -> "暂无历史日推"
                }
                Box(Modifier.height(96.dp), contentAlignment = Alignment.Center) {
                    if (loggedIn && !failed && dates == null) WatchLoading()
                    else Text(message, color = TextPrimary, fontSize = 14.sp)
                }
                PickerButton(if (failed) "重试" else "返回") {
                    if (failed) attempt++ else onDismiss()
                }
            }
        }
    }
}

private class Wheel(val values: List<Int>, initial: Int) {
    val state = LazyListState(values.indices.minBy { abs(values[it] - initial) })
    val index by derivedStateOf {
        val layout = state.layoutInfo
        val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
        layout.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index
            ?: state.firstVisibleItemIndex
    }
    val value get() = values[index]
}

@Composable
internal fun DateWheels(dates: List<DailyDate>, initial: DailyDate, onSelect: (DailyDate) -> Unit) {
    val year = remember(dates) { Wheel(dates.map { it.year }.distinct(), initial.year) }
    val months = remember(dates, year.value) { dates.filter { it.year == year.value } }
    val month = remember(months) { Wheel(months.map { it.month }.distinct(), initial.month) }
    val days = remember(months, month.value) { months.filter { it.month == month.value } }
    val day = remember(days) { Wheel(days.map { it.day }, initial.day) }
    val wheels = listOf(year, month, day)
    var active by remember { mutableIntStateOf(2) }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth(.87f).height(96.dp).rotaryCustom { delta ->
        val wheel = wheels[active]
        val next = wheel.index + if (delta > 0) 1 else -1
        if (next in wheel.values.indices) scope.launch { wheel.state.scrollToItem(next) }
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(32.dp).background(Accent.copy(alpha = .16f), RoundedCornerShape(50)))
        Row(Modifier.fillMaxSize()) {
            wheels.forEachIndexed { column, wheel ->
                val state = wheel.state
                LazyColumn(
                    modifier = Modifier.weight(if (column == 0) 1.38f else 1f).fillMaxHeight()
                        .pointerInput(column) {
                            awaitPointerEventScope {
                                while (true) {
                                    if (awaitPointerEvent().changes.any { it.pressed }) active = column
                                }
                            }
                        },
                    state = state, contentPadding = PaddingValues(vertical = 32.dp),
                    flingBehavior = rememberSnapFlingBehavior(state),
                ) {
                    itemsIndexed(wheel.values) { index, number ->
                        val selected = wheel.index == index
                        val suffix = when (column) {
                            0 -> "年"
                            1 -> "月"
                            else -> "日"
                        }
                        Box(Modifier.fillMaxWidth().height(32.dp).clickable {
                            active = column
                            scope.launch { state.animateScrollToItem(index) }
                        }, contentAlignment = Alignment.Center) {
                            Text(number.toString().padStart(2, '0') + suffix, maxLines = 1,
                                color = when {
                                    !selected -> TextPrimary.copy(alpha = .46f)
                                    active == column -> Accent
                                    else -> TextPrimary
                                },
                                fontSize = if (selected) 16.sp else 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    }
    PickerButton("确认", wheels.none { it.state.isScrollInProgress }) { onSelect(days[day.index]) }
}

@Composable
private fun PickerButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.padding(top = 7.dp).width(104.dp).height(37.dp).clip(RoundedCornerShape(50))
        .background(Accent.copy(alpha = if (enabled) 1f else .5f))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = OnAccent)
    }
}
