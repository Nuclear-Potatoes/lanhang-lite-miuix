package com.lanhang.miuix.schedule

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.lanhang.miuix.ui.miuix.NexioMotion
import com.lanhang.miuix.ui.miuix.g2.ContinuousRoundedRectangle
import top.yukonga.miuix.kmp.basic.Text
import kotlin.math.roundToInt

/**
 * 第 173 轮：曲线全部回到 Nexio 源码口径（此前第 156 轮按本机 90 帧录屏拟合过 CubicOut，
 * 与源码不符，本轮按用户要求以源码为准）。
 *
 * Nexio `ui/effects/motion/MorphTransition.kt`：
 * `MorphOpenEase = OobeQuartOutEasing`（= 1-(1-t)^4.5）、`MorphExitEase = OobeCubicOutEasing`；
 * 时长 `MORPH_OPEN_MILLIS = 540` / `MORPH_EXIT_MILLIS = 320`（见 [NexioMotion]）。
 */
private fun morphX(t: Float): Float = NexioMotion.QuartOut.transform(t.coerceIn(0f, 1f))

/**
 * 纵向几何进度：同一条展开曲线，时间仅提前 10%，与实测「高度略领先宽度」一致。
 * 必须先把时间夹到 1：`1-(1-t)^4.5` 里 `1-t` 一旦为负，Float.pow(4.5) 会返回 NaN。
 */
private fun morphY(t: Float): Float =
    NexioMotion.QuartOut.transform((t * 1.10f).coerceIn(0f, 1f))

/** 卡片每帧的几何参数（目标尺寸 + 源尺寸 + 两端圆角，px） */
private data class MorphGeom(
    val srcW: Float,
    val srcH: Float,
    val cardW: Float,
    val cardH: Float,
    val srcRadiusPx: Float,
    val targetRadiusPx: Float,
)

/**
 * 椭圆角路径：在目标布局坐标里按 `r / scaleX`、`r / scaleY` 分别补偿，
 * 经过外层非等比缩放后，四角在屏幕上仍是半径一致的真圆角，
 * 不会像「取两轴最大补偿」那样在源尺寸阶段变成夸张的椭圆大圆角。
 */
private class MorphCornerShape(
    private val progress: State<Float>,
    private val closing: State<Boolean>,
    private val closeBase: State<CourseDetailCloseBase>,
    private val geomState: State<MorphGeom>,
) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val t = progress.value
        val g = geomState.value
        val px = effectiveX(t, closing.value, closeBase.value)
        val py = effectiveY(t, closing.value, closeBase.value)
        val sx = (lerp(g.srcW, g.cardW, px).coerceAtLeast(1f) / g.cardW).coerceAtLeast(0.05f)
        val sy = (lerp(g.srcH, g.cardH, py).coerceAtLeast(1f) / g.cardH).coerceAtLeast(0.05f)
        val r = lerp(g.srcRadiusPx, g.targetRadiusPx, minOf(px, py))
        val rx = (r / sx).coerceAtMost(size.width / 2f)
        val ry = (r / sy).coerceAtMost(size.height / 2f)
        val k = 0.55228475f
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(rx, 0f)
            lineTo(w - rx, 0f)
            cubicTo(w - rx + k * rx, 0f, w, ry - k * ry, w, ry)
            lineTo(w, h - ry)
            cubicTo(w, h - ry + k * ry, w - rx + k * rx, h, w - rx, h)
            lineTo(rx, h)
            cubicTo(rx - k * rx, h, 0f, h - ry + k * ry, 0f, h - ry)
            lineTo(0f, ry)
            cubicTo(0f, ry - k * ry, rx - k * rx, 0f, rx, 0f)
            close()
        }
        return Outline.Generic(path)
    }
}

/** 备注正文上限（与 Nexio Course.NOTE_MAX_LENGTH 同口径，避免撑爆详情卡） */
private const val COURSE_NOTE_MAX_LENGTH = 200

/**
 * 第 154 轮：课程详情「共享元素原地放大 + 课程之下的真备注」。
 *
 * - 展开/收起形变全部沿用第 146~153 轮单一时钟，绘制期读值、零重组；
 * - 备注改为 Nexio `CourseNoteBlock` 口径：点一下就地编辑、自动聚焦/弹出键盘、
 *   回车或失焦保存、可清空、草稿在浮层关闭时兜底落盘；`note` 由宿主 Compose state 驱动，
 *   输入即刻回显并持久化到 [ManualCourseStore] / [ScheduleEventStore]；
 * - 用 `SubcomposeLayout` 按卡片宽度实测详情内容固有高度，`cardH = max(150dp, contentH)`，
 *   短备注时固定 150dp（第 157 轮按用户要求由 102dp 纵向拉长），长备注/编辑态自动长高，绝不裁切或压扁。
 */
@Composable
fun CourseDetailOverlay(
    progress: State<Float>,
    closing: State<Boolean>,
    closeBase: State<CourseDetailCloseBase>,
    srcRect: Rect,
    containerSize: IntSize,
    fill: Color,
    tint: Color,
    title: String,
    weekText: String,
    periodText: String,
    location: String,
    teacher: String,
    canEdit: Boolean,
    note: String,
    onNoteChange: (String) -> Unit,
    onEdit: () -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
    /** 原课程块圆角（dp）：收起末帧按此半径收拢，与原位置圆角矩形紧密衔接 */
    anchorRadiusDp: Float = 14f,
    /** 文档 §3.4 MorphIn：点按瞬间截的源卡位图，形变前段/后段承接内容 */
    sourceShot: android.graphics.Bitmap? = null,
) {
    val density = LocalDensity.current.density
    val widthPx = containerSize.width.coerceAtLeast(1)
    val heightPx = containerSize.height.coerceAtLeast(1)
    val cardW = (widthPx - 48f * density).coerceAtLeast(100f)
    val targetCx = widthPx / 2f
    // 第 156 轮：实测终态卡中心 y = 457/1062 ≈ 0.43 屏高（原 0.455 偏下）
    val targetCy = heightPx * 0.43f

    // 备注草稿与编辑态提升到浮层顶层：measure slot 与 main slot 共享同一份状态
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(note) }
    val latestDraft by rememberUpdatedState(draft)
    val latestNote by rememberUpdatedState(note)
    val latestEditing by rememberUpdatedState(editing)
    val latestSave by rememberUpdatedState(onNoteChange)

    fun commitNote() {
        if (!editing) return
        val text = draft.trim().take(COURSE_NOTE_MAX_LENGTH)
        editing = false
        if (text != note) latestSave(text)
    }

    // 浮层被关闭（返回键 / 点空白）而没走失焦回调时，兜底保存草稿
    DisposableEffect(Unit) {
        onDispose {
            if (!latestEditing) return@onDispose
            val text = latestDraft.trim().take(COURSE_NOTE_MAX_LENGTH)
            if (text != latestNote) latestSave(text)
        }
    }

    val body: @Composable (Boolean) -> Unit = { forMeasure ->
        CourseDetailBody(
            solidFill = fill.copy(alpha = 1f),
            tint = tint,
            title = title,
            weekText = weekText,
            periodText = periodText,
            location = location,
            teacher = teacher,
            canEdit = canEdit,
            note = note,
            editing = editing,
            draft = draft,
            autoFocus = !forMeasure,
            onStartEdit = {
                draft = note
                editing = true
            },
            onDraftChange = { draft = it.take(COURSE_NOTE_MAX_LENGTH) },
            onCommit = { commitNote() },
            onCancel = {
                draft = note
                editing = false
            },
            onEdit = onEdit,
        )
    }

    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val measured = subcompose("courseDetailMeasure") {
            Box(Modifier.width(Dp(cardW / density))) { body(true) }
        }.first().measure(Constraints(maxWidth = cardW.roundToInt()))
        // 第 157 轮：用户要求「展开的卡片纵向拉长一些」——最小高度 102 → 150dp
        val cardH = maxOf(150f * density, measured.height.toFloat() + 1f)

        val main = subcompose("courseDetailMain") {
            CourseDetailContent(
                progress = progress,
                closing = closing,
                closeBase = closeBase,
                srcRect = srcRect,
                containerSize = containerSize,
                cardW = cardW,
                cardH = cardH,
                targetCx = targetCx,
                targetCy = targetCy,
                anchorRadiusDp = anchorRadiusDp,
                fill = fill,
                tint = tint,
                sourceShot = sourceShot,
                onDismiss = {
                    commitNote()
                    onDismiss()
                },
                body = { body(false) },
                onAdd = {
                    commitNote()
                    onAdd()
                },
            )
        }.first().measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) {
            main.place(0, 0)
        }
    }
}

/** 详情卡外层几何 + 背景点击 + 底部悬浮「+」，形变逻辑与第 146~153 轮完全一致 */
@Composable
private fun CourseDetailContent(
    progress: State<Float>,
    closing: State<Boolean>,
    closeBase: State<CourseDetailCloseBase>,
    srcRect: Rect,
    containerSize: IntSize,
    cardW: Float,
    cardH: Float,
    targetCx: Float,
    targetCy: Float,
    anchorRadiusDp: Float,
    fill: Color,
    tint: Color,
    sourceShot: android.graphics.Bitmap?,
    onDismiss: () -> Unit,
    body: @Composable () -> Unit,
    onAdd: () -> Unit,
) {
    val density = LocalDensity.current.density
    val targetLeft = (targetCx - cardW / 2f).roundToInt()
    val targetTop = (targetCy - cardH / 2f).roundToInt()
    val geomState = rememberUpdatedState(
        MorphGeom(
            srcW = srcRect.width.coerceAtLeast(1f),
            srcH = srcRect.height.coerceAtLeast(1f),
            cardW = cardW,
            cardH = cardH,
            srcRadiusPx = anchorRadiusDp * density,
            targetRadiusPx = 20f * density,
        )
    )
    val morphShape = remember(progress, closing, closeBase) {
        MorphCornerShape(progress, closing, closeBase, geomState)
    }
    val solidFill = fill.copy(alpha = 1f)
    val shotBitmap = remember(sourceShot) { sourceShot?.asImageBitmap() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 第 153 轮：禁用整屏点击的默认按压反馈（Miuix 会在按下~抬起的 2 帧内
            // 铺一层全屏暗色高光，90 帧录屏 f41/f100/f153 的「异常压暗」即来源于此）
            .clickable(interactionSource = null, indication = null, onClick = onDismiss),
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(targetLeft, targetTop) }
                .size(Dp(cardW / density), Dp(cardH / density))
                // 外层只做平移与尺寸缩放，几何严格落在源矩形与目标矩形之间
                .graphicsLayer {
                    val t = progress.value
                    val px = effectiveX(t, closing.value, closeBase.value)
                    val py = effectiveY(t, closing.value, closeBase.value)
                    val visualW = lerp(srcRect.width, cardW, px).coerceAtLeast(1f)
                    val visualH = lerp(srcRect.height, cardH, py).coerceAtLeast(1f)
                    val visualCx = lerp(srcRect.center.x, targetCx, px)
                    val visualCy = lerp(srcRect.center.y, targetCy, py)
                    translationX = visualCx - targetCx
                    translationY = visualCy - targetCy
                    scaleX = visualW / cardW
                    scaleY = visualH / cardH
                    transformOrigin = TransformOrigin.Center
                }
                .graphicsLayer {
                    shape = morphShape
                    clip = true
                    // 仅当形变已回到源矩形 7% 以内才淡出，由已恢复的原课程块同色承接
                    val p = effectiveP(progress.value, closing.value, closeBase.value)
                    alpha = (p / COURSE_DETAIL_HANDOFF).coerceIn(0f, 1f)
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                }
                .background(solidFill)
                .clickable(interactionSource = null, indication = null) {},
        ) {
            // 文档 §3.4 MorphIn / MorphOut：3 倍超采样源卡位图在 p=0 精确还原源卡，
            // 形变前段随卡片承接真实课程名，p=0.33 前淡完；收起时按同一进度淡回。
            if (shotBitmap != null) {
                Image(
                    bitmap = shotBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = effectiveP(progress.value, closing.value, closeBase.value)
                            // Nexio `MorphAnimState.snapshotAlpha = (1 - p * 3)`：源卡像素在 p≈1/3 淡完
                            alpha = (1f - p * 3f).coerceIn(0f, 1f)
                        },
                )
            }

            // 详情内容在形变卡**内部**反向缩放：屏幕字号始终固定为最终尺寸，
            // 同时被外层卡片的 G2 连续圆角裁切，胶囊 / 备注框绝不被压扁或溢出卡片外。
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = progress.value
                        val px = effectiveX(t, closing.value, closeBase.value)
                        val py = effectiveY(t, closing.value, closeBase.value)
                        val sx = (lerp(srcRect.width, cardW, px).coerceAtLeast(1f) / cardW)
                            .coerceAtLeast(0.05f)
                        val sy = (lerp(srcRect.height, cardH, py).coerceAtLeast(1f) / cardH)
                            .coerceAtLeast(0.05f)
                        scaleX = 1f / sx
                        scaleY = 1f / sy
                        transformOrigin = TransformOrigin(0f, 0f)
                        val p = effectiveP(t, closing.value, closeBase.value)
                        // Nexio `MorphAnimState.contentAlpha = ((p - 0.1) / 0.5)`：p=0.1 起淡入、p=0.6 全显。
                        // 展开/收起共用同一条公式（Nexio 也是按 p 单向取值，不区分方向）。
                        alpha = ((p - 0.1f) / 0.5f).coerceIn(0f, 1f)
                    },
            ) { body() }
        }

        // 底部悬浮「+」：与详情内容同一条淡入曲线，不触发重组
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 92.dp)
                .size(56.dp)
                .graphicsLayer {
                    val p = effectiveP(progress.value, closing.value, closeBase.value)
                    alpha = ((p - 0.1f) / 0.5f).coerceIn(0f, 1f)
                }
                .clip(ContinuousRoundedRectangle(28.dp))
                .drawBehind {
                    drawCircle(
                        brush = androidx.compose.ui.graphics.Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.95f),
                                Color(0xFFDCEFD9).copy(alpha = 0.95f),
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height),
                        ),
                    )
                }
                .clickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "+",
                fontSize = 28.sp,
                fontWeight = FontWeight.Light,
                color = Color(0xFF1A1C1B),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 课程详情卡正文：课程信息 + 位于课程之下的备注块 */
@Composable
private fun CourseDetailBody(
    solidFill: Color,
    tint: Color,
    title: String,
    weekText: String,
    periodText: String,
    location: String,
    teacher: String,
    canEdit: Boolean,
    note: String,
    editing: Boolean,
    draft: String,
    autoFocus: Boolean,
    onStartEdit: () -> Unit,
    onDraftChange: (String) -> Unit,
    onCommit: () -> Unit,
    onCancel: () -> Unit,
    onEdit: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (weekText.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(ContinuousRoundedRectangle(7.dp))
                        .background(androidx.compose.ui.graphics.lerp(solidFill, tint, 0.06f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(text = weekText, fontSize = 11.sp, color = tint, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val meta = buildString {
                append(periodText)
                if (location.isNotBlank()) append(" | ").append(location)
                if (teacher.isNotBlank()) append(" | ").append(teacher)
            }
            Text(
                text = meta,
                fontSize = 13.sp,
                color = tint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (canEdit) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "编辑",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = tint,
                    modifier = Modifier.clickable(onClick = onEdit),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        CourseNoteBlock(
            modifier = Modifier.weight(1f),
            solidFill = solidFill,
            tint = tint,
            note = note,
            editing = editing,
            draft = draft,
            autoFocus = autoFocus,
            onStartEdit = onStartEdit,
            onDraftChange = onDraftChange,
            onCommit = onCommit,
            onCancel = onCancel,
        )
    }
}

/**
 * Nexio `CourseNoteBlock`：卡片底部、课程信息之下的浅底便签。
 * 点一下就地输入，不跳转、不弹二级窗；回车 / 失焦保存，取消丢弃草稿。
 */
@Composable
private fun CourseNoteBlock(
    modifier: Modifier,
    solidFill: Color,
    tint: Color,
    note: String,
    editing: Boolean,
    draft: String,
    autoFocus: Boolean,
    onStartEdit: () -> Unit,
    onDraftChange: (String) -> Unit,
    onCommit: () -> Unit,
    onCancel: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val noteBg = androidx.compose.ui.graphics.lerp(solidFill, tint, if (editing || note.isNotBlank()) 0.10f else 0.08f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(ContinuousRoundedRectangle(12.dp))
            .background(noteBg)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        // 第 157 轮：卡片拉长后备注块变高，空备注时「添加备注」垂直居中，不再顶在左上角
        contentAlignment = if (editing || note.isNotBlank()) Alignment.TopStart else Alignment.CenterStart,
    ) {
        if (editing) {
            Column(modifier = Modifier.fillMaxWidth()) {
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    textStyle = TextStyle(fontSize = 13.sp, color = tint),
                    cursorBrush = SolidColor(tint),
                    keyboardActions = KeyboardActions(onDone = { onCommit() }),
                    singleLine = false,
                    maxLines = 4,
                    decorationBox = { inner ->
                        if (draft.isEmpty()) {
                            Text(
                                text = "临时通知、要带的东西…",
                                fontSize = 13.sp,
                                color = tint.copy(alpha = 0.55f),
                            )
                        }
                        inner()
                    },
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "完成",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = tint,
                        modifier = Modifier.clickable(interactionSource = null, indication = null) { onCommit() },
                    )
                    Text(
                        text = "取消",
                        fontSize = 12.sp,
                        color = tint.copy(alpha = 0.65f),
                        modifier = Modifier.clickable(interactionSource = null, indication = null) { onCancel() },
                    )
                    Text(
                        text = "${draft.length}/$COURSE_NOTE_MAX_LENGTH",
                        fontSize = 11.sp,
                        color = tint.copy(alpha = 0.45f),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                    )
                }
            }
            if (autoFocus) {
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    focusRequester.requestFocus()
                    keyboard?.show()
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = null, indication = null, onClick = onStartEdit),
                verticalAlignment = Alignment.Top,
            ) {
                if (note.isBlank()) {
                    Text(
                        text = "添加备注",
                        fontSize = 13.sp,
                        color = tint.copy(alpha = 0.55f),
                    )
                } else {
                    Text(
                        text = "备注",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = tint,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = note,
                        fontSize = 13.sp,
                        color = tint,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** 收起起点快照：记下点击收起那一刻的时钟与形变进度，保证打断续播零跳变 */
data class CourseDetailCloseBase(
    val t0: Float,
    val px0: Float,
    val py0: Float,
)

/** 展开曲线（供宿主计算收起起点） */
fun courseDetailOpenProgressX(t: Float): Float = morphX(t)
fun courseDetailOpenProgressY(t: Float): Float = morphY(t)

/** 收起归一化耗时 0→1 */
private fun closeElapsed(t: Float, base: CourseDetailCloseBase): Float =
    ((base.t0 - t) / base.t0.coerceAtLeast(1e-4f)).coerceIn(0f, 1f)

/**
 * 第 173 轮：收起曲线回到 Nexio 源码的 `MorphExitEase = OobeCubicOutEasing`，时长 320ms。
 * 第 156 轮曾按本机录屏改判为 FastOutSlowIn，源码里没有这条曲线，本轮撤销。
 */
private fun closeProgressX(t: Float, base: CourseDetailCloseBase): Float =
    base.px0 * (1f - NexioMotion.CubicOut.transform(closeElapsed(t, base)))

private fun closeProgressY(t: Float, base: CourseDetailCloseBase): Float =
    base.py0 * (1f - NexioMotion.CubicOut.transform(closeElapsed(t, base)))

/** 卡片横向几何进度（供宿主判断何时落位并恢复原课程块） */
fun courseDetailCardProgress(t: Float, closing: Boolean, base: CourseDetailCloseBase): Float =
    if (closing) closeProgressX(t, base) else morphX(t)

/**
 * 背景模糊半径 / 缩放 / 压暗与卡片几何**严格共用同一进度**（第 173 轮对齐 Nexio：
 * 展开 `tween(540, OobeQuartOutEasing)`、收起 `tween(320, OobeCubicOutEasing)`，
 * 背景与卡片同拍，不存在独立的快速淡出段）。
 */
fun courseDetailBackdropProgress(t: Float, closing: Boolean, base: CourseDetailCloseBase): Float =
    if (closing) closeProgressX(t, base) else morphX(t)

/** 收起末段交接窗口：卡片几何回到源矩形 7% 以内才恢复源卡并淡出浮层 */
const val COURSE_DETAIL_HANDOFF = 0.07f

private fun effectiveX(t: Float, closing: Boolean, base: CourseDetailCloseBase): Float =
    if (closing) closeProgressX(t, base) else morphX(t)

private fun effectiveY(t: Float, closing: Boolean, base: CourseDetailCloseBase): Float =
    if (closing) closeProgressY(t, base) else morphY(t)

/** 当前帧卡片主形变进度（供绘制期读） */
private fun effectiveP(t: Float, closing: Boolean, base: CourseDetailCloseBase): Float =
    effectiveX(t, closing, base)
