package com.lanhang.miuix.schedule

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhang.miuix.ui.miuix.MiuiNavStack
import com.lanhang.miuix.ui.miuix.NavMotion
import com.lanhang.miuix.ui.miuix.pressableRow
import com.lanhang.miuix.ui.miuix.nexioDialogSurface
import com.lanhang.miuix.ui.miuix.g2EdgeLight
import com.lanhang.miuix.ui.miuix.g2.ContinuousRoundedRectangle
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur as glassBlur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Ok
import androidx.compose.ui.platform.LocalDensity
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.util.UUID

/**
 * 「添加课程」全屏页（2026-10-30 用户：「在课表的右上角添加一个加号键，作为添加课程的按钮，
 * 点击即进入，不需要二次确认，参照这个添加课程的页面做你的ui」）。
 *
 * 结构照参考图：顶部 ✕ / 标题 / ✓，下面按「名称与地点」「星期」「节次」「周次」分卡，
 * 每张卡片是一块浅底圆角块，字段行内是「标签 + 右对齐输入（空时显示必填/非必填占位）」。
 *
 * **不做课程颜色选择**（用户明确：「课程颜色不需要配置，按照你的取色逻辑保证不要与现有课程重复」）——
 * 颜色统一由 [CourseColors] 按整学期课程名均分 360° 色相，手动课名参与同一张表（见
 * `ScheduleRepository#allCachedCourseNames`），所以既不会跟教务课撞色，也不用手动挑。
 *
 * 页面底部带「已添加的课程」区：点行可载入编辑，右侧「删除」。
 */
/**
 * 第 131 轮：按参考截图与录屏原样复刻「添加课程 / 添加日程」页。
 *
 * 顶栏 ✕ / 标题 / ✓ 之下是「课程 | 日程」分段控件（胶囊滑动指示），
 * 课程页与日程页各自完整表单、底部滚轮 / 日历 / 单选弹窗、编辑态删除按钮；
 * 课程颜色与日程颜色仍由 [CourseColors] 自动均分色相，不提供手动选色。
 */
object ManualCourseNav {
    var onBack: (() -> Boolean)? = null
    var pendingEditId: String? = null
    var pendingEventId: String? = null
    /** 第 162 轮：退出动画开始时置 true，页内卡片随 CardReveal 一起渐隐（Nexio CardReveal 口径） */
    val closing = androidx.compose.runtime.mutableStateOf(false)
}

/** 第 165 轮：保存日程后通知课表跳到该日程所在周，避免「存了却看不到」 */
object ScheduleEventNav {
    var jumpToDate: LocalDate? = null
}

private object AddPageKey
private data class EditPageKey(val id: String)
private object AddEventPageKey
private data class EditEventPageKey(val id: String)

@Composable
fun ManualCoursePage(
    onClose: () -> Unit,
    onChanged: () -> Unit,
    /** 第 164 轮：背后课表画面的 backdrop，供弹层本体做与二级菜单同款真液态玻璃 */
    backdrop: Backdrop? = null,
) {
    val scheme = MiuixTheme.colorScheme
    val initialEditing = remember {
        ManualCourseNav.pendingEditId?.let { id ->
            ManualCourseNav.pendingEditId = null
            ManualCourseStore.all().firstOrNull { it.id == id }
        }
    }
    val initialEvent = remember {
        ManualCourseNav.pendingEventId?.let { id ->
            ManualCourseNav.pendingEventId = null
            ScheduleEventStore.byId(id)
        }
    }
    var tab by remember { mutableIntStateOf(if (initialEvent != null) 1 else 0) }
    var editing by remember { mutableStateOf<ManualCourse?>(initialEditing) }
    var editingEvent by remember { mutableStateOf<ScheduleEvent?>(initialEvent) }
    var formKey by remember { mutableIntStateOf(0) }
    var listTick by remember { mutableIntStateOf(0) }
    var canSave by remember { mutableStateOf(true) }
    var commitAction by remember { mutableStateOf<() -> Unit>({}) }
    val onFormState: (Boolean, () -> Unit) -> Unit = { ok, commit ->
        canSave = ok
        commitAction = commit
    }
    // 第 168 轮：两处入口统一「删除全部」——课程页清空手动课程，日程页清空日程（含系统日历）
    val deleteAllCourses: () -> Unit = {
        ManualCourseStore.clear()
        CourseColors.invalidate()
        onChanged()
        listTick++
        editing = null
        onClose()
    }
    val deleteAllEvents: () -> Unit = {
        ScheduleEventStore.clear()
        CourseColors.invalidate()
        onChanged()
        listTick++
        editingEvent = null
        onClose()
    }

    DisposableEffect(editing != null || editingEvent != null) {
        ManualCourseNav.onBack = {
            if (tab == 0 && editing != null) {
                editing = null
                true
            } else if (tab == 1 && editingEvent != null) {
                editingEvent = null
                true
            } else {
                false
            }
        }
        onDispose { ManualCourseNav.onBack = null }
    }

    val revealCounter = remember { com.lanhang.miuix.ui.miuix.RevealIndexCounter() }
    val cardsVisible = !ManualCourseNav.closing.value
    // 第 164 轮：按用户要求，添加课程页本体用与二级菜单同款 kyant backdrop 真液态玻璃
    // （vibrancy + 低模糊 + lens(6dp,36dp) 折射），卡片保持实色避免玻璃叠玻璃、文字重叠；
    // 实色档（None）或拿不到 backdrop 时退回 Nexio BlurBottomSheet 实色。
    val isDark = com.lanhang.miuix.ui.miuix.isDarkTheme()
    val sheetShape = remember { ContinuousRoundedRectangle(36.dp) }
    // 第 164 轮：三档弹窗材质统一从 NexioDialogSurface 读取，随用户设置实时切换；
    // 同时把宿主 backdrop 透给内部底部选择器，保证同一套材质。
    val sheetSurface = Modifier.nexioDialogSurface(
        backdrop = backdrop,
        shape = sheetShape,
        baseColor = com.lanhang.miuix.ui.miuix.NexioStyle.sheetBg(isDark),
        isDark = isDark,
    )
    // 第 161/162 轮：卡片入场按 Nexio CardReveal 依次上浮渐显，退出统一渐隐
    refreshRevealCounter(revealCounter)
    androidx.compose.runtime.CompositionLocalProvider(
        com.lanhang.miuix.ui.miuix.LocalRevealIndexCounter provides revealCounter,
        com.lanhang.miuix.ui.miuix.LocalRevealVisible provides cardsVisible,
        com.lanhang.miuix.ui.miuix.LocalDialogBackdrop provides backdrop,
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 48.dp)
            .clip(sheetShape)
            .then(sheetSurface),
    ) {
        // 顶部拖动手柄
        Box(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(scheme.onSurfaceVariantSummary.copy(alpha = 0.28f)),
            )
        }
        // 顶栏在分段控件之上（与参考截图顺序一致）
        // 第 165 轮：标题与分段滑块、内容页共用同一时钟，切换课程/日程时平滑过渡而非瞬变
        val titleTarget = if (tab == 0) {
            if (editing != null) "编辑课程" else "添加课程"
        } else {
            if (editingEvent != null) "编辑日程" else "添加日程"
        }
        EditorTopBar(
            title = titleTarget,
            canSave = canSave,
            onClose = onClose,
            // 第 168 轮：点击对号保存后自动收起整个弹窗
            onSave = { commitAction(); onClose() },
        )
        // 第 168 轮：课程/日程切换代码级复刻 NexioSchedule LiquidBottomTabs
        com.lanhang.miuix.schedule.nexio.NexioLiquidTabs(
            tabs = listOf("课程", "日程"),
            selectedTabIndex = { tab },
            onTabSelected = { tab = it },
            backdrop = backdrop,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            // 第 165 轮：课程/日程切换用统一时钟做「滑块 + 内容横移淡入淡出」，
            // 与分段控件方向一致；MiuiNavStack 只负责同一 tab 内的编辑页推入/弹出，
            // 不再把 tab 变化当成一次导航，避免两套动画打架、内容瞬间跳变。
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(
                        animationSpec = AddTabMotion.spec(),
                        initialOffsetX = { it * dir },
                    ) + fadeIn(animationSpec = AddTabMotion.spec())) togetherWith
                        (slideOutHorizontally(
                            animationSpec = AddTabMotion.spec(),
                            targetOffsetX = { -it * dir },
                        ) + fadeOut(animationSpec = AddTabMotion.spec()))
                },
                label = "courseEventTabContent",
            ) { activeTab ->
                val tabFormState: (Boolean, () -> Unit) -> Unit = { ok, commit ->
                    if (activeTab == tab) onFormState(ok, commit)
                }
                MiuiNavStack(
                    key = if (activeTab == 0) {
                        editing?.let { EditPageKey(it.id) } ?: AddPageKey
                    } else {
                        editingEvent?.let { EditEventPageKey(it.id) } ?: AddEventPageKey
                    },
                    depthOf = {
                        if (it is EditPageKey || it is EditEventPageKey) 1 else 0
                    },
                    // 第 165 轮：页面本身透明，直接透出外层弹层的三档真玻璃材质；
                    // 原先写 scheme.background 会把整块玻璃盖成不透明实色。
                    pageBackground = Color.Transparent,
                ) { page ->
                when (page) {
                    is EditPageKey -> {
                        val target = ManualCourseStore.all().firstOrNull { it.id == page.id }
                        if (target != null) {
                            ManualCourseEditor(
                                initial = target,
                                listTick = listTick,
                                onClose = { editing = null },
                                onFormState = tabFormState,
                                onSaved = {
                                    CourseColors.invalidate()
                                    onChanged()
                                    editing = null
                                    listTick++
                                    formKey++
                                },
                                onEdit = { c -> editing = c },
                                onDelete = { id ->
                                    ManualCourseStore.remove(id)
                                    CourseColors.invalidate()
                                    onChanged()
                                    listTick++
                                    if (editing?.id == id) editing = null
                                },
                                onDeleteAll = deleteAllCourses,
                            )
                        }
                    }
                    is EditEventPageKey -> {
                        val target = ScheduleEventStore.byId(page.id)
                        if (target != null) {
                            ScheduleEventEditor(
                                initial = target,
                                onClose = { editingEvent = null },
                                onFormState = tabFormState,
                                onEdit = { e -> editingEvent = e },
                                onSaved = {
                                    CourseColors.invalidate()
                                    onChanged()
                                    editingEvent = null
                                    listTick++
                                },
                                onDelete = { id ->
                                    ScheduleEventStore.remove(id)
                                    CourseColors.invalidate()
                                    onChanged()
                                    listTick++
                                    if (editingEvent?.id == id) editingEvent = null
                                },
                                onDeleteAll = deleteAllEvents,
                            )
                        }
                    }
                    AddEventPageKey -> key(formKey) {
                        ScheduleEventEditor(
                            initial = null,
                            onClose = onClose,
                            onFormState = tabFormState,
                            onEdit = { e -> editingEvent = e },
                            onSaved = {
                                CourseColors.invalidate()
                                onChanged()
                                editingEvent = null
                                listTick++
                                formKey++
                            },
                            onDelete = { id ->
                                ScheduleEventStore.remove(id)
                                CourseColors.invalidate()
                                onChanged()
                                listTick++
                            },
                            onDeleteAll = deleteAllEvents,
                        )
                    }
                    else -> key(formKey) {
                        ManualCourseEditor(
                            initial = null,
                            listTick = listTick,
                            onClose = onClose,
                            onFormState = tabFormState,
                            onSaved = {
                                CourseColors.invalidate()
                                onChanged()
                                editing = null
                                listTick++
                                formKey++
                            },
                            onEdit = { c -> editing = c },
                            onDelete = { id ->
                                ManualCourseStore.remove(id)
                                CourseColors.invalidate()
                                onChanged()
                                listTick++
                                if (editing?.id == id) editing = null
                            },
                            onDeleteAll = deleteAllCourses,
                        )
                    }
                }
            }
            }
        }
    }
    }
}

/** 第 165 轮：课程/日程切换的同一时钟（320ms，与 Nexio 弹层退场同一条缓动曲线） */
private object AddTabMotion {
    val Easing = CubicBezierEasing(0.34f, 1f, 0.3f, 1f)
    fun <T> spec(): androidx.compose.animation.core.FiniteAnimationSpec<T> =
        tween<T>(320, easing = Easing)
}

private sealed interface EditorSheet {
    data object Period : EditorSheet
    data object Time : EditorSheet
    data object Date : EditorSheet
    data object Repeat : EditorSheet
    data object Reminder : EditorSheet
}

/** 课程编辑页（对齐参考截图：字段卡 / 上课星期 / 上课节次 / 上课周次） */
@Composable
private fun ManualCourseEditor(
    initial: ManualCourse?,
    listTick: Int,
    onClose: () -> Unit,
    onSaved: () -> Unit,
    onEdit: (ManualCourse) -> Unit,
    onDelete: (String) -> Unit,
    onDeleteAll: () -> Unit,
    onFormState: (Boolean, () -> Unit) -> Unit,
) {
    // 第 165 轮：代码级复刻 NexioSchedule AddCourseDialog.kt 的完整表单与弹窗
    com.lanhang.miuix.schedule.nexio.NexioAddCourseForm(
        initial = initial,
        listTick = listTick,
        onSaved = onSaved,
        onEdit = onEdit,
        onDelete = onDelete,
        onDeleteAll = onDeleteAll,
        onFormState = onFormState,
    )
}

private val REPEAT_OPTIONS = listOf(
    "none" to "不重复",
    "daily" to "每天",
    "weekly" to "每周",
    "monthly" to "每月",
    "yearly" to "每年",
)

private val REMINDER_OPTIONS = listOf(
    "none" to "不提醒",
    "ontime" to "准时提醒",
    "5" to "提前 5 分钟",
    "15" to "提前 15 分钟",
    "30" to "提前 30 分钟",
    "60" to "提前 1 小时",
    "1440" to "提前 1 天",
)

/** 日程编辑页（对齐参考录屏：名称/地点/备注、日期、时间、重复、提醒） */
@Composable
private fun ScheduleEventEditor(
    initial: ScheduleEvent?,
    onClose: () -> Unit,
    onSaved: () -> Unit,
    onEdit: (ScheduleEvent) -> Unit,
    onDelete: (String) -> Unit,
    onDeleteAll: () -> Unit,
    onFormState: (Boolean, () -> Unit) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    var id by remember { mutableStateOf(initial?.id ?: UUID.randomUUID().toString()) }
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var location by remember { mutableStateOf(initial?.location.orEmpty()) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    var date by remember { mutableStateOf(initial?.startDate ?: LocalDate.now()) }
    // 第 165 轮：新增日程默认落在下一个整点，避免下午添加时还停在已过的 09:00 导致提醒不响
    val defaultStart by remember {
        mutableIntStateOf(java.time.LocalDateTime.now().plusHours(1).hour.coerceAtMost(22) * 60)
    }
    var startMinute by remember { mutableIntStateOf(initial?.startMinute ?: defaultStart) }
    var endMinute by remember { mutableIntStateOf(initial?.endMinute ?: (defaultStart + 60)) }
    var repeat by remember { mutableStateOf(initial?.repeat ?: "none") }
    var reminder by remember { mutableStateOf(initial?.reminder ?: "none") }
    var sheet by remember { mutableStateOf<EditorSheet?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    val canSave = name.isNotBlank()
    val weekdayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    // 第 165 轮：提醒要真能响，Android 13+ 必须先拿到通知权限
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val notifyPermission = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) hint = "系统未授予通知权限，日程提醒不会弹出"
    }
    // 第 168 轮：日程同步到手机系统日历需要写日历权限
    val calendarPermission = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) hint = "系统未授予日历权限，日程不会同步到手机日历"
    }
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 23 &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                ctx, android.Manifest.permission.WRITE_CALENDAR,
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            calendarPermission.launch(android.Manifest.permission.WRITE_CALENDAR)
        }
    }
    fun askNotifyPermissionIfNeeded(value: String) {
        if (value == "none") return
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                ctx, android.Manifest.permission.POST_NOTIFICATIONS,
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun commit() {
        if (name.isBlank()) {
            hint = "先填日程名称"
            return
        }
        ScheduleEventNav.jumpToDate = date
        ScheduleEventStore.upsert(
            ScheduleEvent(
                id = id,
                name = name.trim(),
                date = date.toString(),
                startMinute = startMinute,
                endMinute = endMinute,
                location = location.trim(),
                note = note.trim(),
                repeat = repeat,
                reminder = reminder,
            )
        )
        onSaved()
    }
    androidx.compose.runtime.SideEffect { onFormState(canSave) { commit() } }

    // 日程颜色由算法自动分配（整学期均分色相），与课程颜色同一套规则
    val editorContext = androidx.compose.ui.platform.LocalContext.current
    val autoColor = remember(name) {
        androidx.compose.ui.graphics.Color(
            ScheduleStyle.fromTheme(editorContext)
                .courseFill(ScheduleStyle.courseColor(name.ifBlank { "日程" }))
        )
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                FormRow("名称", name, "必填", topPad = 17.dp) { name = it; hint = null }
                FormRow("地点", location, "非必填", bottomPad = 14.dp) { location = it }
                FormRow("备注", note, "非必填", bottomPad = 17.dp) { note = it }
            }
            SectionCard {
                EditorValueRow(
                    label = "日期",
                    value = "${date.monthValue}月${date.dayOfMonth}日 ${weekdayNames[date.dayOfWeek.value - 1]}",
                    onClick = { sheet = EditorSheet.Date },
                )
                EditorValueRow(
                    label = "时间",
                    value = "${fmtMinute(startMinute)} - ${fmtMinute(endMinute)}",
                    onClick = { sheet = EditorSheet.Time },
                )
            }
            SectionCard {
                EditorValueRow(
                    label = "重复",
                    value = REPEAT_OPTIONS.firstOrNull { it.first == repeat }?.second ?: "不重复",
                    onClick = { sheet = EditorSheet.Repeat },
                )
            }
            SectionCard {
                EditorValueRow(
                    label = "提醒",
                    value = REMINDER_OPTIONS.firstOrNull { it.first == reminder }?.second ?: "不提醒",
                    onClick = { sheet = EditorSheet.Reminder },
                )
            }
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "日程颜色",
                        style = MiuixTheme.textStyles.body2.copy(fontSize = 17.sp),
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(width = 40.dp, height = 28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(autoColor),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("自动分配", style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                }
            }
            hint?.let {
                Text(it, style = MiuixTheme.textStyles.footnote1, color = scheme.primary, modifier = Modifier.padding(start = 8.dp))
            }
            val savedEvents = ScheduleEventStore.all()
            if (savedEvents.isNotEmpty()) {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("已添加的日程", style = MiuixTheme.textStyles.body2, fontWeight = FontWeight.Medium, color = scheme.onSurface)
                        Spacer(Modifier.weight(1f))
                        Text("${savedEvents.size} 项", style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                    }
                    savedEvents.forEach { e ->
                        Divider()
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clickable { onEdit(e) }
                                .padding(start = 16.dp, end = 16.dp, top = 11.dp, bottom = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name, style = MiuixTheme.textStyles.body2, color = scheme.onSurface)
                                Text(
                                    "${e.startDate.monthValue}月${e.startDate.dayOfMonth}日 · ${fmtMinute(e.startMinute)}-${fmtMinute(e.endMinute)}",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = scheme.onSurfaceVariantSummary,
                                )
                            }
                            Text(
                                "删除",
                                style = MiuixTheme.textStyles.footnote1,
                                color = scheme.primary,
                                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onDelete(e.id) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
            // 第 168 轮：与课程页统一，始终显示「删除全部」并清空全部日程（含系统日历）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        if (com.lanhang.miuix.ui.miuix.isDarkTheme()) Color.White.copy(alpha = 0.04f)
                        else Color.Black.copy(alpha = 0.04f),
                    )
                    .clickable { confirmDeleteAll = true },
                contentAlignment = Alignment.Center,
            ) {
                Text("删除全部", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = Color(0xFFF44336))
            }
            Spacer(Modifier.height(24.dp))
        }

        if (confirmDeleteAll) {
            LaunchedEffect(Unit) {
                com.lanhang.miuix.ui.miuix.showMiuixDialog(
                    ctx,
                    com.lanhang.miuix.ui.miuix.MiuixDialogSpec(
                        title = "删除全部日程",
                        summary = "确定要删除全部日程吗？\n系统日历中对应的日程也会一并删除，此操作不可撤销。",
                        actions = listOf(
                            "取消" to {},
                            "删除全部" to { onDeleteAll() },
                        ),
                    ),
                )
                confirmDeleteAll = false
            }
        }

        DatePickerSheet(
            visible = sheet is EditorSheet.Date,
            initial = date,
            onDismiss = { sheet = null },
            onConfirm = { date = it; sheet = null },
        )
        TimePickerSheet(
            visible = sheet is EditorSheet.Time,
            title = "时间",
            startMinute = startMinute,
            endMinute = endMinute,
            onDismiss = { sheet = null },
            onConfirm = { s, e -> startMinute = s; endMinute = e; sheet = null },
        )
        OptionPickerSheet(
            visible = sheet is EditorSheet.Repeat,
            title = "重复",
            options = REPEAT_OPTIONS,
            selected = repeat,
            onDismiss = { sheet = null },
            onConfirm = { repeat = it; sheet = null },
        )
        OptionPickerSheet(
            visible = sheet is EditorSheet.Reminder,
            title = "提醒",
            options = REMINDER_OPTIONS,
            selected = reminder,
            onDismiss = { sheet = null },
            onConfirm = { reminder = it; askNotifyPermissionIfNeeded(it); sheet = null },
        )
    }
}

@Composable
private fun EditorTopBar(
    title: String,
    canSave: Boolean,
    onClose: () -> Unit,
    onSave: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val isDark = com.lanhang.miuix.ui.miuix.isDarkTheme()
    val iconTint = if (isDark) Color.White.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.85f)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 第 168 轮：移除叉号/对号背后的白色圆形底，保留 42dp 点击热区与纯图标
        Box(
            modifier = Modifier
                .padding(start = 12.dp)
                .size(42.dp)
                .clip(CircleShape)
                .clickable(interactionSource = null, indication = null, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            top.yukonga.miuix.kmp.basic.Icon(
                imageVector = top.yukonga.miuix.kmp.icon.MiuixIcons.Normal.Close,
                contentDescription = "关闭",
                tint = iconTint,
                modifier = Modifier.size(24.dp),
            )
        }
        // 第 165 轮：标题与滑块、内容页同步过渡，避免切换课程/日程时文字硬跳
        AnimatedContent(
            targetState = title,
            transitionSpec = {
                (fadeIn(animationSpec = AddTabMotion.spec()) +
                    slideInVertically(animationSpec = AddTabMotion.spec()) { it / 5 }) togetherWith
                    (fadeOut(animationSpec = AddTabMotion.spec()) +
                        androidx.compose.animation.slideOutVertically(animationSpec = AddTabMotion.spec()) { -it / 5 })
            },
            contentAlignment = Alignment.Center,
            label = "editorTitle",
            modifier = Modifier.weight(1f),
        ) { t ->
            Text(
                text = t,
                style = MiuixTheme.textStyles.title4,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        Box(
            modifier = Modifier
                .padding(end = 12.dp)
                .size(42.dp)
                .clip(CircleShape)
                .alpha(if (canSave) 1f else 0.38f)
                .clickable(enabled = canSave, interactionSource = null, indication = null, onClick = onSave),
            contentAlignment = Alignment.Center,
        ) {
            top.yukonga.miuix.kmp.basic.Icon(
                imageVector = top.yukonga.miuix.kmp.icon.MiuixIcons.Ok,
                contentDescription = "确定",
                tint = iconTint,
                modifier = Modifier.size(25.dp),
            )
        }
    }
}

@Composable
private fun EditorValueRow(label: String, value: String, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2.copy(fontSize = 17.sp),
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
        )
        Spacer(Modifier.weight(1f))
        Text(text = value, style = MiuixTheme.textStyles.body2, color = scheme.onSurfaceVariantSummary)
        Spacer(Modifier.width(6.dp))
        Text("›", style = MiuixTheme.textStyles.body1, color = scheme.onSurfaceVariantSummary)
    }
}

private val DAY_LABELS = listOf("一", "二", "三", "四", "五", "六", "日")

@Composable
private fun refreshRevealCounter(counter: com.lanhang.miuix.ui.miuix.RevealIndexCounter) {
    // 每次父作用域（重新）组合前清零，子 SectionCard 按组合顺序从 0 递增取 index
    counter.index = 0
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    val counter = com.lanhang.miuix.ui.miuix.LocalRevealIndexCounter.current
    val idx = counter?.let { it.index++ } ?: 0
    val visible = com.lanhang.miuix.ui.miuix.LocalRevealVisible.current
    com.lanhang.miuix.ui.miuix.CardReveal(
        visible = visible,
        index = idx,
    ) {
        // 第 163 轮：Nexio `AddCourseDialog` 卡片规范 —— 实色底 + G2 20dp 连续圆角 + 轻边光
        val isDark = com.lanhang.miuix.ui.miuix.isDarkTheme()
        val cardShape = remember { ContinuousRoundedRectangle(20.dp) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(com.lanhang.miuix.ui.miuix.NexioStyle.cardBg(isDark))
                .g2EdgeLight(cardShape, isDark, com.lanhang.miuix.ui.miuix.NexioStyle.edgeLightAlpha * 0.55f),
        ) {
            content()
        }
    }
}

@Composable
private fun Divider() {
    val scheme = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(1.dp)
            .background(scheme.dividerLine),
    )
}

/**
 * 「标签 + 右对齐输入」一行；空值时右侧显示灰色占位（必填/非必填）。
 *
 * 第七十轮按 NexioSchedule 的行规范重做：
 *  · 左侧标签 17sp / Medium / onSurface，占满剩余宽度（不再钉死 88dp）；
 *  · 右侧输入区固定占 65% 宽、右对齐，值字号同为 17sp；
 *  · 行高靠上下内边距拉开，**不加分隔线** —— 分隔线会把一行行切成表格。
 *    topPad / bottomPad 用来凑「首行 17、中间 14、末行 17」的等差。
 */
@Composable
internal fun FormRow(
    label: String,
    value: String,
    placeholder: String,
    topPad: Dp = 14.dp,
    bottomPad: Dp = 14.dp,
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
            style = MiuixTheme.textStyles.body2.copy(fontSize = 17.sp),
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        // weight 1 : 1.86 约等于 35% : 65% —— 与规范里的 fillMaxWidth(0.65f) 等价，
        // 但不会和左侧 weight(1f) 争抢同一套测量规则。
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MiuixTheme.textStyles.body2.copy(
                fontSize = 17.sp,
                color = scheme.onSurface,
                textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(scheme.primary),
            modifier = Modifier.weight(1.86f),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MiuixTheme.textStyles.body2.copy(fontSize = 17.sp),
                            color = scheme.onSurfaceVariantSummary,
                        )
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
private fun MiniLabel(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 4.dp),
    )
}

/** 1~12 节的选择格（6 列两行） */
@Composable
private fun PeriodGrid(selected: Int, onPick: (Int) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        (1..PeriodClock.count).chunked(6).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { p ->
                    Chip(
                        text = "$p",
                        selected = selected == p,
                        onClick = { onPick(p) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * 网格选项格（上课星期、上课周次、节次共用）。
 *
 * 第七十轮按 NexioSchedule 的规范统一成：**32dp 高 + 10dp 圆角 + 13sp 字**，
 * 并且 indication = null —— 只有底色变化，没有涟漪。
 * 高度由组件自己钉住，调用侧只负责 weight(1f) 均分，不再一个个传 height。
 */
@Composable
private fun Chip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MiuixTheme.colorScheme
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) scheme.primary else scheme.surfaceContainerHighest)
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body2.copy(fontSize = 13.sp),
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) Color.White else scheme.onSurfaceVariantSummary,
        )
    }
}

/** 三态方框的三种状态 */
private enum class TriState { OFF, ON, PARTIAL }

/**
 * 三态方框（对应 Material 的 Checkbox + ToggleableState.Indeterminate）。
 *
 * 第七十轮按 NexioSchedule 把「全部 / 单周 / 双周」从圆形单选改成三态方框：
 * 圆形只能表达「选了哪一档」，方框才能表达「这一档只选了一部分」——
 * 而「部分」正是用户在网格里手动改过之后的状态。
 *
 * 不直接用 Miuix 的 Checkbox：它自带 48dp 行高与横向留白，塞进标题行会把卡片顶爆；
 * 这里自绘 20dp 方框，视觉与 HyperOS 复选框一致。点击由外层可点行统一处理。
 */
@Composable
private fun TriBox(state: TriState, modifier: Modifier = Modifier) {
    val scheme = MiuixTheme.colorScheme
    val on = state != TriState.OFF
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (on) scheme.primary else scheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            TriState.ON -> Text(
                text = "\u2713",
                style = MiuixTheme.textStyles.body2.copy(fontSize = 13.sp),
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            TriState.PARTIAL -> Box(
                modifier = Modifier
                    .width(10.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(Color.White),
            )
            TriState.OFF -> Unit
        }
    }
}

/**
 * 「圆形选择框 + 文字」的单选项（2026-11-03 第六十轮，用户：「选项旁边应有圆形选择框」）。
 *
 * 参考图里「自定义时间」「全部 / 单周 / 双周」都是这种形态：左边一个圆点、右边跟标签，
 * 整组横向排在标题行右侧 —— 比原来的胶囊 [Chip] 更安静，也不会把标题行挤满。
 * 未选中是浅灰实心圆，选中是主色圆 + 白色内点（不是描边环，深色主题下更容易看清）。
 *
 * 语义有两种用法，本页都用到：
 *  · 开关（只有一个，如「自定义时间」）—— 点一下取反；
 *  · 单选组（如三档周次）—— 点已选中的那一项就是「一档都不选」，由调用侧处理。
 */
@Composable
private fun RadioTag(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (selected) scheme.primary else scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariantSummary,
        )
    }
}
/** 当天第几分钟 -> `HH:mm` */
private fun fmtMinute(minute: Int): String {
    val m = minute.coerceIn(0, 1439)
    return String.format(java.util.Locale.US, "%02d:%02d", m / 60, m % 60)
}

/**
 * 行内小开关（「自定义时间」用）。
 *
 * 不用 Miuix 的 `Switch`：它自带 48dp 的行高与外部留白，塞进「上课星期」标题行会把高度顶爆。
 * 这里只画 42×24 的胶囊 + 20dp 白色滑块，颜色全走页面令牌。
 */
@Composable
private fun MiniSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val scheme = MiuixTheme.colorScheme
    val knob by animateDpAsState(
        targetValue = if (checked) 19.dp else 3.dp,
        label = "miniSwitchKnob",
    )
    Box(
        modifier = Modifier
            .width(42.dp)
            .height(24.dp)
            .clip(RoundedCornerShape(50))
            .background(if (checked) scheme.primary else scheme.surfaceContainerHighest)
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = knob)
                .size(19.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White),
        )
    }
}

/**
 * 页面内的「时:分」滚轮行 —— 与 [PeriodGrid] 同一个层级：长在卡片里、随行一起展开收起。
 *
 * 「自定义时间也应在页面内调整，而不应该再弹出对话框」：
 * 原来那个「全屏 35% 遮罩 + 底部 20dp 圆角面板 + 取消/确定」的 TimeSheetDialog 整体删除，
 * 只留下滚轮本体，改成和节次网格同构的两行（开始时间 / 结束时间）。
 */
@Composable
private fun TimeWheelRow(minute: Int, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 小时：00..23 共 24 格，一格一小时，滚到 23 之后接着是 00（无限循环）
        WheelColumn(24, minute / 60, Modifier.weight(1f)) { h -> onChange(h * 60 + (minute % 60)) }
        WheelText(":")
        // 分钟：「五分钟一格，5 10 15 20 以此类推」
        // → 只出 00/05/10/…/55 共 12 格，step 5；滚到 55 之后接着是 00
        WheelColumn(12, (minute % 60) / 5, Modifier.weight(1f), step = 5) { m ->
            onChange((minute / 60) * 60 + m)
        }
    }
}

@Composable
internal fun WheelText(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.title4,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(horizontal = 6.dp),
    )
}

/**
 * 单列滚轮。
 *
 * 需求演进：
 *  · 「五分钟一格，5 10 15 20 以此类推」→ 分钟列 12 格、`step = 5`；
 *  · 「无限滚动，23 点与 0 点衔接，55 与 00 衔接」→ 复制 1000 圈、初始钉在正中；
 *  · 「上下的待选数字改为一个」→ 只露三行；
 *  · 「重点标号会到最上面或最下面的数字」→ 用滚动偏移算中心项，见下；
 *  · 「重点不够突出，可以再调大字号」→ 选中 34sp Bold，未选 16sp Normal；
 *  · 「数字之间的切换不连贯流畅，设计一个过渡动画」→ 按距离连续插值，见下。
 *
 * **高亮为什么会跳到最上面/最下面**：
 * 上一版用 `i == state.firstVisibleItemIndex` 判高亮。`firstVisibleItemIndex` 是「第一个可见项」，
 * 手指一拖、内容上移超过一整行，它就跳到下一项 —— 但视觉上「中间那一行」是**按滚动偏移量**
 * 精确落在视口中心的那一项，两者不同步。于是拖动过程中高亮会突然跳到最上面那一行，
 * 快速滑动时甚至完全跑出可见区（看起来「没有高亮了」）。
 *
 * 正确算法：中心项索引 = `首项索引 + round(滚动偏移 / 行高)`。
 * 用 `derivedStateOf` 包起来，只在「高亮切换的那一帧」触发重组。
 */
@Composable
internal fun WheelColumn(
    count: Int,
    initial: Int,
    modifier: Modifier = Modifier,
    step: Int = 1,
    /** 显示值偏移：节次是 1..N（0-based 索引 +1），时间是 0..23 / 0..55 */
    labelOffset: Int = 0,
    pad2: Boolean = true,
    onChanged: (Int) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val itemH = 46.dp
    val itemPx = with(LocalDensity.current) { itemH.toPx() }.coerceAtLeast(1f)
    val loop = 1000
    val total = count * loop
    val base = count * (loop / 2)
    val safeInitial = initial.coerceIn(0, (count - 1).coerceAtLeast(0))
    val state = rememberLazyListState(initialFirstVisibleItemIndex = base + safeInitial)
    // 视觉中心那一项：跟着滚动偏移走，不是跟着「第一个可见项」走
    val centerHeld = remember(itemPx) {
        derivedStateOf {
            state.firstVisibleItemIndex +
                ((state.firstVisibleItemScrollOffset + itemPx / 2f) / itemPx).toInt()
        }
    }
    val centerIdx by centerHeld

    // 2026-11-01 第五十七轮（用户第 4 条「右上角的时间与下面的时间不同步」）：
    // 这里踩的是 Compose 的经典坑 —— `LaunchedEffect(state, count, step)` 的 key 不含 onChanged，
    // 协程里持有的是**首次组合时**那个 lambda，它捕获的 `minute` 永远停在初始值。
    // 于是滚分钟时 `(minute / 60) * 60 + m` 用的是旧的小时：23:55 往下滚一格，
    // 小时变 00 之后分钟仍按旧 hour 拼出「00:55」而不是「00:00」——凌晨交界处最刺眼。
    // rememberUpdatedState 保证回调永远是最新闭包。
    val latestOnChanged by rememberUpdatedState(onChanged)
    LaunchedEffect(state, count, step) {
        snapshotFlow { centerHeld.value }
            .collect { center ->
                val idx = (((center - base) % count) + count) % count
                latestOnChanged(idx * step)
            }
    }

    // 2026-11-01 第五十七轮（同一条）：外部值被程序改动时（开始时间越过结束时间后
    // 结束时间被自动推后 45 分钟、或从「已添加的课程」点进编辑页换了另一门课），
    // 滚轮必须跟着滚过去，否则出现「右上角已经写着 23:59、滚轮还停在 8:45」。
    // 只在「滚轮实际值 ≠ 外部值」时滚；用户正在拖动（isScrollInProgress）时不抢。
    LaunchedEffect(safeInitial, count, step) {
        if (state.isScrollInProgress) return@LaunchedEffect
        val curMod = (((state.firstVisibleItemIndex - base) % count) + count) % count
        if (curMod != safeInitial) state.animateScrollToItem(base + safeInitial)
    }

    Box(modifier = modifier.height(itemH * 3), contentAlignment = Alignment.Center) {
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = itemH),
            flingBehavior = rememberSnapFlingBehavior(lazyListState = state),
        ) {
            items(total) { i ->
                // 2026-11-01 第五十七轮（用户第 3 条「数字之间的切换不连贯流畅，设计一个过渡动画」）：
                // 原来用 `i == centerIdx` 硬切 16sp↔34sp，滚动时数字是"跳"变大小的。
                // 改成按「这一项中心离视口中心有多远」算一个 0..1 的连续权重，
                // 字号 / 字重 / 颜色全部按权重插值，滚动过程中数字连续放大缩小。
                val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }
                val frac = if (info == null) {
                    if (i == centerIdx) 1f else 0f
                } else {
                    val vp = state.layoutInfo
                    val vpCenter = (vp.viewportStartOffset + vp.viewportEndOffset) / 2f
                    val itemCenter = info.offset + info.size / 2f
                    (1f - kotlin.math.abs(itemCenter - vpCenter) / itemPx).coerceIn(0f, 1f)
                }
                // smoothstep 缓动：边缘更软、中间更实，不会出现"贴边还在大字"
                val k = frac * frac * (3f - 2f * frac)
                Box(
                    modifier = Modifier.fillMaxWidth().height(itemH),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (pad2) {
                            String.format(java.util.Locale.US, "%02d", (i % count) * step + labelOffset)
                        } else {
                            "${(i % count) * step + labelOffset}"
                        },
                        style = MiuixTheme.textStyles.body2.copy(
                            fontSize = (16f + 18f * k).sp,
                            fontWeight = if (k > 0.5f) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = lerp(scheme.onSurfaceVariantSummary, scheme.onSurface, k),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
