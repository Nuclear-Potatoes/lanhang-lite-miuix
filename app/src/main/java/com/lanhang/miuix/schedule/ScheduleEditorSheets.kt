package com.lanhang.miuix.schedule

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.lanhang.miuix.ui.miuix.LocalDialogBackdrop
import com.lanhang.miuix.ui.miuix.NexioMotion
import com.lanhang.miuix.ui.miuix.nexioDialogSurface
import com.lanhang.miuix.ui.miuix.g2.ContinuousRoundedRectangle
import com.lanhang.miuix.ui.miuix.g2EdgeLight
import com.lanhang.miuix.ui.miuix.isDarkTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.time.YearMonth

/**
 * 第 131 轮：添加课程 / 添加日程页共用的底部弹窗与选择器。
 *
 * 全部按参考录屏复刻：灰遮罩淡入 + 28dp 圆角卡片从底部升起（260ms FastOutSlowIn），
 * 取消为浅灰胶囊、确定为蓝色胶囊；滚轮沿用 [WheelColumn] 的无限循环与连续字号插值。
 */
@Composable
internal fun EditorBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String? = null,
    headerLeading: (@Composable () -> Unit)? = null,
    headerTrailing: (@Composable () -> Unit)? = null,
    confirmLabel: String? = "确定",
    onConfirm: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 第 133 轮：Animatable 只在 graphicsLayer 绘制期读，整段进出场零重组；
    // 时长与曲线对齐 Nexio（进场 360ms QuartOut、退场 260ms CubicOut）
    val p = remember { Animatable(0f) }
    var mounted by remember { mutableStateOf(visible) }
    if (visible) mounted = true
    // 第 162 轮：与 Nexio BlurBottomSheet 同一套时间轴 —— 进场 480ms CubicBezierEasing(0.34,1.12,0.3,1)
    // （带回弹上浮），退场 320ms CubicBezierEasing(0.34,1,0.3,1)
    val enterEase = remember { androidx.compose.animation.core.CubicBezierEasing(0.34f, 1.12f, 0.3f, 1f) }
    val exitEase = remember { androidx.compose.animation.core.CubicBezierEasing(0.34f, 1f, 0.3f, 1f) }
    LaunchedEffect(visible) {
        if (visible) {
            p.animateTo(1f, tween(480, easing = enterEase))
        } else {
            p.animateTo(0f, tween(320, easing = exitEase))
            mounted = false
        }
    }
    if (!mounted) return
    val scheme = MiuixTheme.colorScheme
    // 第 164 轮：与添加课程页共享宿主 backdrop，按用户材质档切换三档真玻璃弹层
    val isDark = isDarkTheme()
    val backdrop = LocalDialogBackdrop.current
    val sheetShape = remember { ContinuousRoundedRectangle(36.dp) }
    // Popup 浮在顶栏与分段控件之上，遮罩覆盖整张编辑卡片（与参考录屏一致）
    androidx.compose.ui.window.Popup(alignment = Alignment.TopStart) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = p.value.coerceIn(0f, 1f) }
            .background(Color.Black.copy(alpha = 0.18f))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = (1f - p.value.coerceIn(0f, 1.12f)) * size.height
                }
                .clip(sheetShape)
                .nexioDialogSurface(
                    backdrop = backdrop,
                    shape = sheetShape,
                    baseColor = com.lanhang.miuix.ui.miuix.NexioStyle.sheetBg(isDark),
                    isDark = isDark,
                )
                .clickable(interactionSource = null, indication = null) {}
                // 与 Nexio `DialogContentLayout` 的 insideMargin = 24dp 对齐，按钮不贴边
                .padding(horizontal = 24.dp, vertical = 24.dp),
        ) {
            if (title != null || headerLeading != null || headerTrailing != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(32.dp), contentAlignment = Alignment.CenterStart) {
                        headerLeading?.invoke()
                    }
                    if (title != null) {
                        Text(
                            text = title,
                            style = MiuixTheme.textStyles.title4.copy(fontSize = 17.sp),
                            fontWeight = FontWeight.Medium,
                            color = scheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Box(Modifier.size(32.dp), contentAlignment = Alignment.CenterEnd) {
                        headerTrailing?.invoke()
                    }
                }
            }
            content()
            if (confirmLabel != null && onConfirm != null) {
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SheetButton(
                        text = "取消",
                        primary = false,
                        modifier = Modifier.weight(1f),
                        onClick = onDismiss,
                    )
                    SheetButton(
                        text = confirmLabel,
                        primary = true,
                        modifier = Modifier.weight(1f),
                        onClick = onConfirm,
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun SheetButton(
    text: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(ContinuousRoundedRectangle(16.dp))
            .background(if (primary) Color(0xFF3482FF) else scheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body1.copy(fontSize = 16.sp),
            fontWeight = FontWeight.Medium,
            color = if (primary) Color.White else scheme.onSurface,
        )
    }
}

/** 「选择上课节次」双列滚轮 */
@Composable
internal fun PeriodPickerSheet(
    visible: Boolean,
    start: Int,
    end: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
) {
    var s by remember(visible, start, end) { mutableIntStateOf(start) }
    var e by remember(visible, start, end) { mutableIntStateOf(end) }
    EditorBottomSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "选择上课节次",
        onConfirm = { onConfirm(minOf(s, e), maxOf(s, e)) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "开始",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                WheelColumn(
                    PeriodClock.count,
                    (s - 1).coerceIn(0, PeriodClock.count - 1),
                    labelOffset = 1,
                    pad2 = false,
                ) { s = it + 1 }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "结束",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                WheelColumn(
                    PeriodClock.count,
                    (e - 1).coerceIn(0, PeriodClock.count - 1),
                    labelOffset = 1,
                    pad2 = false,
                ) { e = it + 1 }
            }
        }
    }
}

/** 「选择上课时间」/「时间」四列时:分 - 时:分滚轮（5 分钟一格） */
@Composable
internal fun TimePickerSheet(
    visible: Boolean,
    title: String,
    startMinute: Int,
    endMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
) {
    var sh by remember(visible, startMinute, endMinute) { mutableIntStateOf(startMinute / 60) }
    var sm by remember(visible, startMinute, endMinute) { mutableIntStateOf((startMinute % 60) / 5) }
    var eh by remember(visible, startMinute, endMinute) { mutableIntStateOf(endMinute / 60) }
    var em by remember(visible, startMinute, endMinute) { mutableIntStateOf((endMinute % 60) / 5) }
    EditorBottomSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = title,
        onConfirm = {
            val st = sh * 60 + sm * 5
            val et = eh * 60 + em * 5
            onConfirm(st, if (et <= st) (st + 45).coerceAtMost(23 * 60 + 55) else et)
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WheelColumn(24, sh, Modifier.weight(1f)) { sh = it }
            WheelText(":")
            WheelColumn(12, sm, Modifier.weight(1f), step = 5) { sm = it }
            WheelText("-")
            WheelColumn(24, eh, Modifier.weight(1f)) { eh = it }
            WheelText(":")
            WheelColumn(12, em, Modifier.weight(1f), step = 5) { em = it }
        }
    }
}

/** 日历弹窗：月历点选即确认，左右箭头翻月 */
@Composable
internal fun DatePickerSheet(
    visible: Boolean,
    initial: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    var month by remember(visible, initial) { mutableStateOf(YearMonth.from(initial)) }
    val scheme = MiuixTheme.colorScheme
    EditorBottomSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "${month.year}年${month.monthValue}月",
        headerLeading = {
            Text(
                "‹",
                fontSize = 26.sp,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.clip(CircleShape).clickable { month = month.minusMonths(1) }
                    .padding(horizontal = 8.dp),
            )
        },
        headerTrailing = {
            Text(
                "›",
                fontSize = 26.sp,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.clip(CircleShape).clickable { month = month.plusMonths(1) }
                    .padding(horizontal = 8.dp),
            )
        },
        confirmLabel = null,
    ) {
        val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            weekLabels.forEach {
                Text(
                    text = it,
                    fontSize = 13.sp,
                    color = scheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        val first = month.atDay(1)
        val leading = (first.dayOfWeek.value - 1).coerceIn(0, 6)
        val cells = leading + month.lengthOfMonth()
        val rows = (cells + 6) / 7
        Column {
            for (r in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    for (c in 0 until 7) {
                        val day = r * 7 + c - leading + 1
                        val date = if (day in 1..month.lengthOfMonth()) month.atDay(day) else null
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(CircleShape)
                                .then(
                                    if (date == initial && visible) {
                                        Modifier.background(Color(0xFF3482FF))
                                    } else Modifier
                                )
                                .clickable(enabled = date != null) {
                                    if (date != null) onConfirm(date)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (date != null) {
                                Text(
                                    text = "${date.dayOfMonth}",
                                    fontSize = 15.sp,
                                    color = if (date == initial && visible) Color.White else scheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 「重复」「提醒」单选列表弹窗 */
@Composable
internal fun OptionPickerSheet(
    visible: Boolean,
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var picked by remember(visible, selected) { mutableStateOf(selected) }
    val scheme = MiuixTheme.colorScheme
    EditorBottomSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = title,
        onConfirm = { onConfirm(picked) },
    ) {
        Column(Modifier.fillMaxWidth()) {
            options.forEach { (code, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { picked = code }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = MiuixTheme.textStyles.body1.copy(fontSize = 16.sp),
                        color = if (code == picked) Color(0xFF3482FF) else scheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (code == picked) {
                        Box(
                            Modifier.size(18.dp).clip(CircleShape).background(Color(0xFF3482FF)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
                        }
                    }
                }
            }
        }
    }
}
