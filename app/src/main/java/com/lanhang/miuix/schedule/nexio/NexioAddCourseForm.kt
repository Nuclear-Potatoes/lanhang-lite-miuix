package com.lanhang.miuix.schedule.nexio

import com.lanhang.miuix.ui.miuix.symbolIcon

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhang.miuix.schedule.CourseColors
import com.lanhang.miuix.schedule.ManualCourse
import com.lanhang.miuix.schedule.ManualCourseStore
import com.lanhang.miuix.schedule.MAX_WEEK
import com.lanhang.miuix.schedule.PeriodClock
import com.lanhang.miuix.schedule.compressWeeks
import com.lanhang.miuix.ui.miuix.CardReveal
import com.lanhang.miuix.ui.miuix.LocalDialogBackdrop
import com.lanhang.miuix.ui.miuix.NexioStyle
import com.lanhang.miuix.ui.miuix.g2.ContinuousRoundedRectangle
import com.lanhang.miuix.ui.miuix.g2EdgeLight
import com.lanhang.miuix.ui.miuix.isDarkTheme
import com.lanhang.miuix.ui.miuix.showMiuixDialog
import com.lanhang.miuix.ui.miuix.MiuixDialogSpec
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.UUID

/**
 * 第 165 轮：代码级复刻 NexioSchedule `ui/screens/AddCourseDialog.kt` 的添加/编辑课程表单。
 *
 * 直接移植真源的卡片结构与动效组件：
 *  - `CardReveal`（ui/miuix/NexioReveal.kt，原样移植）
 *  - `CardExpand`（nexio/NexioCardExpand.kt，原样移植）
 *  - `WeekRangeSelectGrid`（nexio/NexioWeekRangeSelectGrid.kt，原样移植，按住滑选连续周次）
 *  - `BasicInfoCard` / `WeekdayCard` / `SectionTimeCard` / `WeekSettingCard` / 删除按钮
 *  - 滚轮节次弹窗 / 自定义时间弹窗 / 删除确认弹窗
 *
 * 仅两处按项目规则偏离：
 *  1. 颜色不提供选色器，由 [CourseColors] 自动均分色相；
 *  2. 保留项目特有「备注」字段与「已添加课程」管理列表（样式与 Nexio 卡片完全一致）。
 * Miuix 0.9.4 专有的 `squircleClip` 用本项目 G2 `ContinuousRoundedRectangle(10.dp)` 等价替代。
 */

private val DAY_LABELS = listOf("一", "二", "三", "四", "五", "六", "日")
private val MINUTE_VALUES = (0..59 step 5).toList()

/** 对应 Nexio `AddCourseFormState`：父级不解引用字段，读取下沉到各卡片内部 */
private class NexioCourseFormState(course: ManualCourse?) {
    var id by mutableStateOf(course?.id ?: UUID.randomUUID().toString())
    var name by mutableStateOf(course?.name ?: "")
    var classroom by mutableStateOf(course?.room ?: "")
    var teacher by mutableStateOf(course?.teacher ?: "")
    var note by mutableStateOf(course?.note ?: "")
    // 第 168 轮修复：本表单沿用 Nexio `DayOfWeek` 口径 1..7（1=周一 … 7=周日），
    // 而 ManualCourse.dayOfWeek 是课表下标 0..6（0=周一 … 6=周日）。
    // 旧版直接把 1..7 写进 ManualCourse，导致周一课程被放到周二、周日课程越界不显示。
    // 这里读入时 +1、保存时 -1，占用周次查询也统一按 0..6 传给 occupiedWeeksOf。
    var dayOfWeek by mutableIntStateOf(
        (course?.dayOfWeek ?: (java.time.LocalDate.now().dayOfWeek.value - 1)) + 1
    )
    var startSection by mutableIntStateOf(course?.periodStart ?: 5)
    var endSection by mutableIntStateOf(course?.periodEnd ?: 5)
    var isCustomTime by mutableStateOf(course?.hasCustomTime == true)
    var customStartTime by mutableStateOf(
        if (course != null && course.hasCustomTime) fmtMinute(course.startMinute) else "",
    )
    var customEndTime by mutableStateOf(
        if (course != null && course.hasCustomTime) fmtMinute(course.endMinute) else "",
    )

    val selectedWeeks: MutableSet<Int> = mutableStateSetOf<Int>().apply {
        if (course != null) {
            if (course.weeks.isNotEmpty()) addAll(course.weeks)
            else when (course.oddEven) {
                "1" -> (1..MAX_WEEK).filter { it % 2 == 1 }.forEach { add(it) }
                "2" -> (1..MAX_WEEK).filter { it % 2 == 0 }.forEach { add(it) }
                else -> (1..MAX_WEEK).forEach { add(it) }
            }
        }
    }

    fun selectDay(day: Int) {
        dayOfWeek = day
        selectedWeeks.clear()
    }
}

/** Nexio 口径：卡片底色动态 surfaceContainerHigh，非动态亮 #FFFFFF / 暗 #303030 */
@Composable
private fun nexioCardColor(isDark: Boolean): Color =
    if (MiuixTheme.isDynamicColor) MiuixTheme.colorScheme.surfaceContainerHigh
    else if (isDark) Color(0xFF303030) else Color(0xFFFFFFFF)

@Composable
private fun NexioFormCard(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = remember { ContinuousRoundedRectangle(20.dp) }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(
            color = nexioCardColor(isDark),
            contentColor = MiuixTheme.colorScheme.onSurface,
        ),
        cornerRadius = 20.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .g2EdgeLight(shape, isDark, NexioStyle.edgeLightAlpha * 0.55f),
        ) { content() }
    }
}

/** 与 Nexio `BasicInfoCard` 一致的行，末尾额外保留项目「备注」字段 */
@Composable
private fun NexioFieldRow(
    label: String,
    value: String,
    hint: String,
    topPad: Dp,
    bottomPad: Dp,
    onValueChange: (String) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = topPad, bottom = bottomPad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(scheme.primary),
            modifier = Modifier.fillMaxWidth(0.65f),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    if (value.isEmpty()) {
                        Text(text = hint, fontSize = 17.sp, color = scheme.onSurfaceVariantSummary)
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
private fun NexioBasicInfoCard(isDark: Boolean, form: NexioCourseFormState) {
    NexioFormCard(isDark) {
        Column(Modifier.fillMaxWidth()) {
            NexioFieldRow("课程名称", form.name, "必填", 17.dp, 14.dp) { form.name = it }
            NexioFieldRow("地点", form.classroom, "非必填", 14.dp, 14.dp) { form.classroom = it }
            NexioFieldRow("教师", form.teacher, "非必填", 14.dp, 14.dp) { form.teacher = it }
            // 项目特有字段：备注（样式与前三行一致）
            NexioFieldRow("备注", form.note, "非必填", 14.dp, 17.dp) { form.note = it }
        }
    }
}

/** Nexio `WeekdayCard`：自定义时间 Checkbox + 7 个 32dp 星期按钮 */
@Composable
private fun NexioWeekdayCard(isDark: Boolean, form: NexioCourseFormState) {
    val scheme = MiuixTheme.colorScheme
    val chipShape = remember { ContinuousRoundedRectangle(10.dp) }
    NexioFormCard(isDark) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 17.dp, horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val isCustomTime = form.isCustomTime
                Text(
                    text = "上课星期",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Checkbox(
                    state = if (isCustomTime) ToggleableState.On else ToggleableState.Off,
                    onClick = { form.isCustomTime = !isCustomTime },
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "自定义时间",
                    fontSize = 15.sp,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val currentDay = form.dayOfWeek
                for (day in 1..7) {
                    val selected = day == currentDay
                    val bg = if (selected) scheme.primary else nexioChipColor(isDark)
                    val fg = if (selected) Color.White else scheme.onSurfaceVariantSummary
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(chipShape)
                            .background(bg)
                            .clickable(interactionSource = null, indication = null) {
                                form.selectDay(day)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = DAY_LABELS[day - 1],
                            fontSize = 14.sp,
                            color = fg,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun nexioChipColor(isDark: Boolean): Color =
    if (MiuixTheme.isDynamicColor) MiuixTheme.colorScheme.surfaceContainerHighest
    else if (isDark) Color(0xFF363636) else Color(0xFFF2F2F2)

/** Nexio `SectionTimeCard`：CardExpand + ArrowPreference 在「上课时间」与「上课节次」之间切换 */
@Composable
private fun NexioSectionTimeCard(
    isDark: Boolean,
    form: NexioCourseFormState,
    onShowTimeDialog: () -> Unit,
    onShowSectionDialog: () -> Unit,
) {
    NexioFormCard(isDark) {
        CardExpand(visible = form.isCustomTime) {
            ArrowPreference(
                title = "上课时间",
                endActions = {
                    Text(
                        text = "${form.customStartTime} - ${form.customEndTime}",
                        fontSize = 14.5.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        textAlign = TextAlign.End,
                    )
                },
                onClick = onShowTimeDialog,
            )
        }
        CardExpand(visible = !form.isCustomTime) {
            ArrowPreference(
                title = "上课节次",
                endActions = {
                    Text(
                        text = "第${form.startSection} - ${form.endSection}节",
                        fontSize = 14.5.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        textAlign = TextAlign.End,
                    )
                },
                onClick = onShowSectionDialog,
            )
        }
    }
}

/** Nexio `WeekSettingCard`：全部/单周/双周三态 Checkbox + WeekRangeSelectGrid（按住滑选） */
@Composable
private fun NexioWeekSettingCard(
    isDark: Boolean,
    form: NexioCourseFormState,
    currentOccupiedWeeks: Set<Int>,
    selectableWeeks: List<Int>,
    selectableOddWeeks: List<Int>,
    selectableEvenWeeks: List<Int>,
    hasOccupiedOddWeeks: Boolean,
    hasOccupiedEvenWeeks: Boolean,
) {
    val scheme = MiuixTheme.colorScheme
    val noDaySelected = form.dayOfWeek == 0
    NexioFormCard(
        isDark = isDark,
        modifier = Modifier.alpha(if (noDaySelected) 0.5f else 1f),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            val allSelectableSelected by remember(selectableWeeks) {
                derivedStateOf { selectableWeeks.isNotEmpty() && selectableWeeks.all { it in form.selectedWeeks } }
            }
            val allSelectableOddSelected by remember(selectableOddWeeks) {
                derivedStateOf { selectableOddWeeks.all { it in form.selectedWeeks } }
            }
            val allSelectableEvenSelected by remember(selectableEvenWeeks) {
                derivedStateOf { selectableEvenWeeks.all { it in form.selectedWeeks } }
            }
            val someSelectableOddSelected by remember(selectableOddWeeks) {
                derivedStateOf { selectableOddWeeks.any { it in form.selectedWeeks } }
            }
            val someSelectableEvenSelected by remember(selectableEvenWeeks) {
                derivedStateOf { selectableEvenWeeks.any { it in form.selectedWeeks } }
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val hasMixedSelection = someSelectableOddSelected && someSelectableEvenSelected
                Text(
                    text = "上课周次",
                    modifier = Modifier.weight(1f),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            state = if (allSelectableSelected) ToggleableState.On else ToggleableState.Off,
                            enabled = !noDaySelected,
                            onClick = {
                                if (allSelectableSelected) form.selectedWeeks.clear()
                                else {
                                    form.selectedWeeks.clear()
                                    form.selectedWeeks.addAll(selectableWeeks)
                                }
                            },
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("全部", fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            state = when {
                                hasMixedSelection -> ToggleableState.Off
                                allSelectableOddSelected && !hasOccupiedOddWeeks -> ToggleableState.On
                                someSelectableOddSelected -> ToggleableState.Indeterminate
                                else -> ToggleableState.Off
                            },
                            enabled = !noDaySelected,
                            onClick = {
                                if (hasMixedSelection || !allSelectableOddSelected) {
                                    form.selectedWeeks.clear()
                                    form.selectedWeeks.addAll(selectableOddWeeks)
                                } else form.selectedWeeks.clear()
                            },
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("单周", fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            state = when {
                                hasMixedSelection -> ToggleableState.Off
                                allSelectableEvenSelected && !hasOccupiedEvenWeeks -> ToggleableState.On
                                someSelectableEvenSelected -> ToggleableState.Indeterminate
                                else -> ToggleableState.Off
                            },
                            enabled = !noDaySelected,
                            onClick = {
                                if (hasMixedSelection || !allSelectableEvenSelected) {
                                    form.selectedWeeks.clear()
                                    form.selectedWeeks.addAll(selectableEvenWeeks)
                                } else form.selectedWeeks.clear()
                            },
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("双周", fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            WeekRangeSelectGrid(
                totalWeeks = MAX_WEEK,
                selectedWeeks = form.selectedWeeks.toSet(),
                occupiedWeeks = currentOccupiedWeeks,
                enabled = !noDaySelected,
                isDark = isDark,
                onToggleWeek = { week ->
                    if (week in form.selectedWeeks) form.selectedWeeks.remove(week)
                    else form.selectedWeeks.add(week)
                },
                onReplaceWeeks = { weeks ->
                    form.selectedWeeks.clear()
                    form.selectedWeeks.addAll(weeks)
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * 第 179 轮：全站唯一的「删除全部」按钮。
 *
 * 用户：「添加日程底部的删除全部按钮和添加课程的删除全部按钮样式不统一」——
 * 原来课程页用的是这个组件（图标 + 红字 + 50dp 高 + 4% 底），日程页是另写的一段
 * 纯文字 + 20dp 圆角的 Box，两处各写一份必然漂移。现在抽成同一个 internal 组件，
 * 日程页直接复用，样式由构造保证一致。
 *
 * 50dp 高、红 #F44336、白/黑 4% 底、带 Delete 图标（Nexio 口径）。
 */
@Composable
internal fun NexioDeleteAllButton(isDark: Boolean, label: String, onClick: () -> Unit) {
    Button(
        modifier = Modifier.fillMaxWidth().height(50.dp),
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            color = if (isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.04f),
        ),
    ) {
        Icon(
            imageVector = symbolIcon(MiuixIcons.Symbol.Delete),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = Color(0xFFF44336),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            label,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFFF44336),
        )
    }
}

private fun fmtMinute(minute: Int): String =
    String.format("%02d:%02d", minute / 60, minute % 60)

private fun parseTimeHour(time: String?): Int {
    if (time.isNullOrBlank()) return 8
    return time.split(":").firstOrNull()?.toIntOrNull()?.coerceIn(0, 23) ?: 8
}

private fun parseTimeMinute(time: String?): Int {
    if (time.isNullOrBlank()) return 0
    return time.split(":").getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
}

private fun formatTime(hour: Int, minute: Int): String =
    hour.toString().padStart(2, '0') + ":" + minute.toString().padStart(2, '0')

/**
 * 第 168 轮：代码级复刻 Nexio `AddCourseDialog.kt` 的 `TimeRangePickerGroup`。
 * 四个滚轮均 3 行可见、60dp 行高、0 补零标签、wrapAround=true、title2 字型。
 */
@Composable
private fun NexioTimeRangePickerGroup(
    startHour: Int,
    startMinute: Int,
    endHour: Int,
    endMinute: Int,
    onStartHourChange: (Int) -> Unit,
    onStartMinuteChange: (Int) -> Unit,
    onEndHourChange: (Int) -> Unit,
    onEndMinuteChange: (Int) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        NumberPicker(
            value = startHour,
            onValueChange = onStartHourChange,
            range = 0..23,
            visibleItemCount = 3,
            itemHeight = 60.dp,
            label = { it.toString().padStart(2, '0') },
            wrapAround = true,
            textStyle = MiuixTheme.textStyles.title2,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = ":",
            style = MiuixTheme.textStyles.paragraph,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            modifier = Modifier.offset(y = (-2).dp),
        )
        val sMinIdx = MINUTE_VALUES.indexOf(startMinute).coerceAtLeast(0)
        NumberPicker(
            value = sMinIdx,
            onValueChange = { onStartMinuteChange(MINUTE_VALUES[it]) },
            range = MINUTE_VALUES.indices,
            visibleItemCount = 3,
            itemHeight = 60.dp,
            label = { MINUTE_VALUES[it].toString().padStart(2, '0') },
            wrapAround = true,
            textStyle = MiuixTheme.textStyles.title2,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "-",
            style = MiuixTheme.textStyles.title2,
            color = scheme.onSurface,
        )
        NumberPicker(
            value = endHour,
            onValueChange = onEndHourChange,
            range = 0..23,
            visibleItemCount = 3,
            itemHeight = 60.dp,
            label = { it.toString().padStart(2, '0') },
            wrapAround = true,
            textStyle = MiuixTheme.textStyles.title2,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = ":",
            style = MiuixTheme.textStyles.paragraph,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            modifier = Modifier.offset(y = (-2).dp),
        )
        val eMinIdx = MINUTE_VALUES.indexOf(endMinute).coerceAtLeast(0)
        NumberPicker(
            value = eMinIdx,
            onValueChange = { onEndMinuteChange(MINUTE_VALUES[it]) },
            range = MINUTE_VALUES.indices,
            visibleItemCount = 3,
            itemHeight = 60.dp,
            label = { MINUTE_VALUES[it].toString().padStart(2, '0') },
            wrapAround = true,
            textStyle = MiuixTheme.textStyles.title2,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 计算某天某节次已被哪些周占用（编辑时排除自身；day 为 0..6 课表下标） */
private fun occupiedWeeksOf(
    day: Int,
    start: Int,
    end: Int,
    excludeId: String,
): Set<Int> {
    if (day == 0) return emptySet()
    val result = mutableSetOf<Int>()
    ManualCourseStore.all().forEach { c ->
        if (c.id == excludeId || c.dayOfWeek != day) return@forEach
        if (c.periodStart > end || c.periodEnd < start) return@forEach
        if (c.weeks.isNotEmpty()) result.addAll(c.weeks)
        else when (c.oddEven) {
            "1" -> (1..MAX_WEEK).filter { it % 2 == 1 }.forEach { result.add(it) }
            "2" -> (1..MAX_WEEK).filter { it % 2 == 0 }.forEach { result.add(it) }
            else -> (1..MAX_WEEK).forEach { result.add(it) }
        }
    }
    return result
}

/** Nexio 主表单：卡片结构 / 间距 / 字号 / 动效完全对齐 AddCourseDialogContent */
@Composable
fun NexioAddCourseForm(
    initial: ManualCourse?,
    listTick: Int,
    onSaved: () -> Unit,
    onEdit: (ManualCourse) -> Unit,
    onDelete: (String) -> Unit,
    onDeleteAll: () -> Unit,
    onFormState: (Boolean, () -> Unit) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val isDark = isDarkTheme()
    val context = LocalContext.current
    val hostBackdrop = LocalDialogBackdrop.current
    val form = remember { NexioCourseFormState(initial) }
    var hint by remember { mutableStateOf<String?>(null) }

    // 第 168 轮：与 Nexio AddCourseDialog 一致，弹窗暂存值提升到父级，
    // 打开弹窗时由 onShowSectionDialog / onShowTimeDialog 用当前表单值重置。
    var tempStartSection by remember { mutableIntStateOf(form.startSection) }
    var tempEndSection by remember { mutableIntStateOf(form.endSection) }
    var tempStartHour by remember { mutableIntStateOf(parseTimeHour(initial?.takeIf { it.hasCustomTime }?.let { fmtMinute(it.startMinute) })) }
    var tempStartMinute by remember { mutableIntStateOf(parseTimeMinute(initial?.takeIf { it.hasCustomTime }?.let { fmtMinute(it.startMinute) })) }
    var tempEndHour by remember { mutableIntStateOf(parseTimeHour(initial?.takeIf { it.hasCustomTime }?.let { fmtMinute(it.endMinute) })) }
    var tempEndMinute by remember { mutableIntStateOf(parseTimeMinute(initial?.takeIf { it.hasCustomTime }?.let { fmtMinute(it.endMinute) })) }
    var timeError by remember { mutableStateOf(false) }

    // 勾选自定义时间时按当前节次作息表预填（Nexio LaunchedEffect(form.isCustomTime) 同款）
    LaunchedEffect(form.isCustomTime) {
        if (form.isCustomTime && form.customStartTime.isBlank() && form.customEndTime.isBlank()) {
            val sectionStart = PeriodClock.start(form.startSection)?.toString()
            val sectionEnd = PeriodClock.end(form.endSection)?.toString()
            if (sectionStart != null && sectionEnd != null) {
                form.customStartTime = sectionStart
                form.customEndTime = sectionEnd
                tempStartHour = parseTimeHour(sectionStart)
                tempStartMinute = parseTimeMinute(sectionStart)
                tempEndHour = parseTimeHour(sectionEnd)
                tempEndMinute = parseTimeMinute(sectionEnd)
            }
        }
    }

    var currentOccupiedWeeks by remember { mutableStateOf<Set<Int>>(emptySet()) }
    LaunchedEffect(form.dayOfWeek, form.startSection, form.endSection, form.id) {
        // 表单 1..7 → ManualCourse 0..6
        val occupied = occupiedWeeksOf(form.dayOfWeek - 1, form.startSection, form.endSection, form.id)
        if (occupied != currentOccupiedWeeks) {
            form.selectedWeeks.removeAll(occupied)
            currentOccupiedWeeks = occupied
        }
    }
    val allWeeks = remember { (1..MAX_WEEK).toList() }
    val oddWeeks = remember(allWeeks) { allWeeks.filter { it % 2 == 1 } }
    val evenWeeks = remember(allWeeks) { allWeeks.filter { it % 2 == 0 } }
    val selectableWeeks = remember(allWeeks, currentOccupiedWeeks) {
        allWeeks.filter { it !in currentOccupiedWeeks }
    }
    val selectableOddWeeks = remember(selectableWeeks) { selectableWeeks.filter { it % 2 == 1 } }
    val selectableEvenWeeks = remember(selectableWeeks) { selectableWeeks.filter { it % 2 == 0 } }
    val hasOccupiedOddWeeks = remember(selectableOddWeeks, oddWeeks) { selectableOddWeeks.size != oddWeeks.size }
    val hasOccupiedEvenWeeks = remember(selectableEvenWeeks, evenWeeks) { selectableEvenWeeks.size != evenWeeks.size }

    val canSave = form.name.isNotBlank() && form.selectedWeeks.isNotEmpty()
    fun commit() {
        if (form.name.isBlank()) {
            hint = "请输入课程名称"
            return
        }
        if (form.selectedWeeks.isEmpty()) {
            hint = "请选择上课周次"
            return
        }
        val sorted = form.selectedWeeks.sorted()
        val oddEven = when {
            sorted == oddWeeks -> "1"
            sorted == evenWeeks -> "2"
            else -> ""
        }
        ManualCourseStore.upsert(
            ManualCourse(
                id = form.id,
                name = form.name.trim(),
                teacher = form.teacher.trim(),
                room = form.classroom.trim(),
                dayOfWeek = form.dayOfWeek - 1,
                periodStart = minOf(form.startSection, form.endSection),
                periodEnd = maxOf(form.startSection, form.endSection),
                weeks = sorted,
                oddEven = oddEven,
                startMinute = if (form.isCustomTime) parseTimeHour(form.customStartTime) * 60 +
                    parseTimeMinute(form.customStartTime) else -1,
                endMinute = if (form.isCustomTime) parseTimeHour(form.customEndTime) * 60 +
                    parseTimeMinute(form.customEndTime) else -1,
                note = form.note.trim(),
            ),
        )
        CourseColors.invalidate()
        onSaved()
    }
    androidx.compose.runtime.SideEffect { onFormState(canSave) { commit() } }

    // 第 168 轮：代码级复刻 Nexio `OverlayDialog` 的两个滚轮弹窗，
    // 暂存值在打开时按当前表单重置（与 Nexio onShowSectionDialog / onShowTimeDialog 一致）。
    val stableOnSection by rememberUpdatedState {
        tempStartSection = form.startSection
        tempEndSection = form.endSection
        showMiuixDialog(
            context,
            MiuixDialogSpec(
                title = "选择上课节次",
                backdrop = hostBackdrop,
                content = { dismiss ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "开始",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = scheme.onSurfaceVariantActions,
                                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                                )
                                // 结束 >= 开始 的夹取在同一快照里同步完成（Nexio 同款）
                                NumberPicker(
                                    value = tempStartSection,
                                    onValueChange = {
                                        tempStartSection = it
                                        if (tempEndSection < it) tempEndSection = it
                                    },
                                    range = 1..PeriodClock.count,
                                    visibleItemCount = 3,
                                    itemHeight = 50.dp,
                                )
                            }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "结束",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = scheme.onSurfaceVariantActions,
                                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                                )
                                NumberPicker(
                                    value = tempEndSection,
                                    onValueChange = { tempEndSection = it },
                                    range = 1..PeriodClock.count,
                                    visibleItemCount = 3,
                                    itemHeight = 50.dp,
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(top = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TextButton("取消", onClick = dismiss, modifier = Modifier.weight(1f))
                            TextButton(
                                text = "确定",
                                onClick = {
                                    if (tempStartSection <= tempEndSection) {
                                        form.startSection = tempStartSection
                                        form.endSection = tempEndSection
                                    }
                                    dismiss()
                                },
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                },
            ),
        )
    }
    val stableOnTime by rememberUpdatedState {
        tempStartHour = parseTimeHour(form.customStartTime)
        tempStartMinute = parseTimeMinute(form.customStartTime)
        tempEndHour = parseTimeHour(form.customEndTime)
        tempEndMinute = parseTimeMinute(form.customEndTime)
        timeError = false
        showMiuixDialog(
            context,
            MiuixDialogSpec(
                title = "选择上课时间",
                backdrop = hostBackdrop,
                content = { dismiss ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        NexioTimeRangePickerGroup(
                            startHour = tempStartHour,
                            startMinute = tempStartMinute,
                            endHour = tempEndHour,
                            endMinute = tempEndMinute,
                            onStartHourChange = { tempStartHour = it; timeError = false },
                            onStartMinuteChange = { tempStartMinute = it; timeError = false },
                            onEndHourChange = { tempEndHour = it; timeError = false },
                            onEndMinuteChange = { tempEndMinute = it; timeError = false },
                        )
                        if (timeError) {
                            Text(
                                text = "开始与结束时间不能相同",
                                style = MiuixTheme.textStyles.footnote1,
                                color = Color(0xFFF44336),
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(top = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TextButton(
                                text = "取消",
                                onClick = { timeError = false; dismiss() },
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                text = "确定",
                                onClick = {
                                    val start = tempStartHour * 60 + tempStartMinute
                                    val end = tempEndHour * 60 + tempEndMinute
                                    // 与 Nexio 一致：结束不晚于开始按跨午夜处理，仅起止完全相同才无效
                                    if (start != end) {
                                        form.customStartTime = formatTime(tempStartHour, tempStartMinute)
                                        form.customEndTime = formatTime(tempEndHour, tempEndMinute)
                                        timeError = false
                                        dismiss()
                                    } else timeError = true
                                },
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                },
            ),
        )
    }
    // 第 168 轮：两个入口（加号 / 课程卡片编辑）统一显示「删除全部」按钮
    val stableOnDeleteAll by rememberUpdatedState {
        showMiuixDialog(
            context,
            MiuixDialogSpec(
                title = "删除全部课程",
                summary = "确定要删除全部手动添加的课程吗？\n此操作不可撤销。",
                backdrop = hostBackdrop,
                actions = listOf(
                    "取消" to {},
                    "删除全部" to {
                        onDeleteAll()
                        CourseColors.invalidate()
                    },
                ),
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        // 第 179 轮：整页卡片（含底部「删除全部」）统一跟随宿主的 LocalRevealVisible，
        // 与日程页 SectionCard 完全同一条：退场时一起渐隐，入场按 index 依次上浮。
        val revealVisible = com.lanhang.miuix.ui.miuix.LocalRevealVisible.current
        CardReveal(visible = revealVisible, index = 0) { NexioBasicInfoCard(isDark, form) }
        CardReveal(visible = revealVisible, index = 1) { NexioWeekdayCard(isDark, form) }
        CardReveal(visible = revealVisible, index = 2) {
            NexioSectionTimeCard(
                isDark = isDark,
                form = form,
                onShowSectionDialog = { stableOnSection() },
                onShowTimeDialog = { stableOnTime() },
            )
        }
        CardReveal(visible = revealVisible, index = 3) {
            NexioWeekSettingCard(
                isDark = isDark,
                form = form,
                currentOccupiedWeeks = currentOccupiedWeeks,
                selectableWeeks = selectableWeeks,
                selectableOddWeeks = selectableOddWeeks,
                selectableEvenWeeks = selectableEvenWeeks,
                hasOccupiedOddWeeks = hasOccupiedOddWeeks,
                hasOccupiedEvenWeeks = hasOccupiedEvenWeeks,
            )
        }
        // 颜色由 CourseColors 自动均分色相，不提供 Nexio ColorCard 选色器
        hint?.let {
            Text(it, fontSize = 13.sp, color = scheme.primary, modifier = Modifier.padding(start = 8.dp))
        }
        CardReveal(visible = revealVisible, index = 4) {
            // 项目特有：已添加课程管理列表
            val saved = remember(listTick) { ManualCourseStore.all() }
            if (saved.isNotEmpty()) {
                NexioFormCard(isDark) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("已添加的课程", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
                            Spacer(Modifier.weight(1f))
                            Text("${saved.size} 门", fontSize = 13.sp, color = scheme.onSurfaceVariantSummary)
                        }
                        saved.forEach { c ->
                            Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp)
                                .background(scheme.dividerLine))
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { onEdit(c) }
                                    .padding(start = 16.dp, end = 16.dp, top = 11.dp, bottom = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(c.name, fontSize = 15.sp, color = scheme.onSurface)
                                    Text(
                                        buildString {
                                            append("周").append(DAY_LABELS.getOrElse(c.dayOfWeek) { "一" })
                                            append(" · 第 ").append(c.periodStart)
                                            if (c.periodEnd != c.periodStart) append("-").append(c.periodEnd)
                                            append(" 节")
                                            if (c.weeks.isNotEmpty()) append(" · ").append(compressWeeks(c.weeks)).append(" 周")
                                            if (c.room.isNotBlank()) append(" · ").append(c.room)
                                        },
                                        fontSize = 13.sp,
                                        color = scheme.onSurfaceVariantSummary,
                                    )
                                }
                                Text(
                                    "删除",
                                    fontSize = 13.sp,
                                    color = scheme.primary,
                                    modifier = Modifier.clip(ContinuousRoundedRectangle(50.dp))
                                        .clickable { onDelete(c.id); CourseColors.invalidate() }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        CardReveal(visible = revealVisible, index = 5) {
            NexioDeleteAllButton(isDark, "删除全部") { stableOnDeleteAll() }
        }
        Spacer(Modifier.height(65.dp))
    }
}
