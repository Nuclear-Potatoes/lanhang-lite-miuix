package com.lanhang.miuix.schedule.nexio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur as glassBlur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.lanhang.miuix.ui.miuix.NexioStyle
import com.lanhang.miuix.ui.miuix.g2.ContinuousCapsule
import com.lanhang.miuix.ui.miuix.g2EdgeLight
import com.lanhang.miuix.ui.miuix.isDarkTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sign

/**
 * 第 168 轮：代码级复刻 NexioSchedule `ui/components/LiquidBottomTabs.kt` 的液态胶囊切换，
 * 用于「课程 | 日程」分段切换。
 *
 * 与 Nexio 同源的机制：
 * 1. [NexioDampedDragAnimation] 逐字移植的阻尼弹簧：按压放大、跟手 1:1 拖动、松手吸附；
 * 2. 按下非当前 tab 时胶囊先飞过去并保持按压高光；继续拖动超过 touchSlop 接管为胶囊拖动；
 * 3. 松手立刻通知宿主切页，不等 snapshotFlow 下一拍，减少胶囊与内容错帧；
 * 4. 面板随手势位移 `panelOffset`（4dp 阻尼），胶囊带速度拉伸/压缩形变；
 * 5. 材质走 `vibrancy + blur + lens(6dp,36dp)` + G2 连续胶囊 + 方向边光，随 [NexioStyle] 实时切换。
 */
@Composable
fun NexioLiquidTabs(
    tabs: List<String>,
    selectedTabIndex: () -> Int,
    onTabSelected: (Int) -> Unit,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    containerHeight: Dp = 48.dp,
    selectorHeight: Dp = 44.dp,
) {
    val tabsCount = tabs.size
    val isDark = isDarkTheme()
    val scheme = MiuixTheme.colorScheme
    val accentColor = if (isDark) Color.White else Color.Black
    val containerColor = if (isDark) Color(0xFF242424) else Color(0xFFFAFAFA)
    val containerAlpha = if (isDark) 0.6f else 0.5f
    val density = LocalDensity.current
    val viewConfiguration = LocalViewConfiguration.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            // Nexio 的 LiquidBottomTabs 放在有界底栏里；本页 Column 高度无界，
            // 必须显式给 BoxWithConstraints 定高，否则内部 fillMaxSize() 手势层会把布局撑爆。
            .height(containerHeight + 20.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val padPx = with(density) { 4f.dp.toPx() }
        val tabWidth = (constraints.maxWidth.toFloat() - padPx * 2f) / tabsCount
        val maxIndex = (tabsCount - 1).toFloat()

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) { 4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction)) }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val ltrSign = if (isLtr) 1f else -1f
        val animationScope = rememberCoroutineScope()
        var currentIndex by remember { mutableIntStateOf(selectedTabIndex()) }
        val dampedDragAnimation = remember(animationScope) {
            NexioDampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedTabIndex().toFloat(),
                valueRange = 0f..maxIndex,
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                // 56dp 底栏对应 78/56，这里 48dp 胶囊按同比例 78/56 保持跟手幅度
                pressedScale = 78f / 56f,
            )
        }
        val latestSelectedTabIndex by rememberUpdatedState(selectedTabIndex)
        val latestOnTabSelected by rememberUpdatedState(onTabSelected)
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { latestSelectedTabIndex() }
                .collectLatest { index -> if (index != currentIndex) currentIndex = index }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dampedDragAnimation.animateToValue(index.toFloat())
                    latestOnTabSelected(index)
                }
        }

        val chromeLens = NexioStyle.chromeLensEnabled
        val blurPx = NexioStyle.glassBlurDp.dp
        val capsuleEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit =
            remember(chromeLens, blurPx) {
                {
                    vibrancy()
                    glassBlur(blurPx.toPx())
                    if (chromeLens) lens(6f.dp.toPx(), 36f.dp.toPx())
                }
            }
        val panelSurface: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
            remember(containerColor, containerAlpha) {
                { drawRect(containerColor.copy(alpha = containerAlpha)) }
            }
        val capsuleSurface: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
            remember(isDark) {
                {
                    drawRect(
                        if (isDark) Color.White.copy(alpha = 0.10f)
                        else Color.Black.copy(alpha = 0.06f),
                    )
                }
            }

        // 外框底栏（玻璃面板）
        Row(
            Modifier
                .graphicsLayer { translationX = panelOffset }
                .let { m ->
                    if (backdrop != null && NexioStyle.level != com.lanhang.miuix.ui.miuix.NexioMaterialLevel.None) {
                        m.drawBackdrop(
                            backdrop = backdrop,
                            shape = { ContinuousCapsule() },
                            effects = capsuleEffects,
                            highlight = null,
                            shadow = null,
                            layerBlock = { alpha = 1f },
                            onDrawSurface = panelSurface,
                        )
                    } else m
                }
                .g2EdgeLight(ContinuousCapsule(), isDark, NexioStyle.edgeLightAlpha * 0.4f)
                .height(containerHeight)
                .fillMaxWidth()
                .padding(4f.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 文字层：透明捕获层在 Nexio 里用于给胶囊折射提供图标快照，
            // 这里文字为不透明前景，直接按选中态绘制，避免文字被折射模糊。
        }

        // 液态胶囊（纯视觉，位于文字下方、底栏上方）
        Box(
            Modifier
                .padding(horizontal = 4f.dp)
                .graphicsLayer {
                    translationX = if (isLtr) {
                        dampedDragAnimation.value * tabWidth + panelOffset
                    } else {
                        size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                    }
                }
                .let { m ->
                    if (backdrop != null && NexioStyle.level != com.lanhang.miuix.ui.miuix.NexioMaterialLevel.None) {
                        m.drawBackdrop(
                            backdrop = backdrop,
                            shape = { ContinuousCapsule() },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                vibrancy()
                                glassBlur(blurPx.toPx())
                                if (chromeLens) lens(10f.dp.toPx() * progress, 14f.dp.toPx() * progress)
                            },
                            highlight = null,
                            shadow = null,
                            layerBlock = {
                                scaleX = dampedDragAnimation.scaleX
                                scaleY = dampedDragAnimation.scaleY
                                val velocity = dampedDragAnimation.velocity / 10f
                                scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                                scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                            },
                            onDrawSurface = {
                                val progress = dampedDragAnimation.pressProgress
                                drawRect(
                                    if (isDark) Color.White.copy(alpha = 0.10f + 0.06f * progress)
                                    else Color.White.copy(alpha = 0.92f + 0.08f * progress),
                                )
                            },
                        )
                    } else m
                }
                .g2EdgeLight(ContinuousCapsule(), isDark, NexioStyle.edgeLightAlpha * 0.7f)
                .height(selectorHeight)
                .fillMaxWidth(1f / tabsCount),
        )

        // 文字层（在胶囊之上）
        Row(
            Modifier.height(containerHeight).fillMaxWidth().padding(4f.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics { role = Role.Tab }
                        .clip(ContinuousCapsule()),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 16.sp,
                        fontWeight = if (selectedTabIndex() == index) androidx.compose.ui.text.font.FontWeight.Medium
                        else androidx.compose.ui.text.font.FontWeight.Normal,
                        color = if (selectedTabIndex() == index) accentColor
                        else scheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        // 统一手势层：按下 tab / 拖胶囊 / 松手选中
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(tabsCount, tabWidth, isLtr, padPx) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downX = down.position.x
                        val capsuleCenterX = if (isLtr) {
                            padPx + (dampedDragAnimation.value + 0.5f) * tabWidth
                        } else {
                            size.width - padPx - (dampedDragAnimation.value + 0.5f) * tabWidth
                        }
                        val capsuleHalf = tabWidth * 0.55f
                        var dragging = abs(downX - capsuleCenterX) <= capsuleHalf
                        var pressedTab = -1

                        if (dragging) {
                            dampedDragAnimation.press()
                        } else {
                            pressedTab = if (isLtr) {
                                floor((downX - padPx) / tabWidth).toInt()
                            } else {
                                floor((size.width - padPx - downX) / tabWidth).toInt()
                            }.fastCoerceIn(0, tabsCount - 1)
                            dampedDragAnimation.animateToValueKeepingPress(pressedTab.toFloat())
                        }

                        var lastX = downX
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                val target = if (dragging) {
                                    dampedDragAnimation.targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                                } else {
                                    pressedTab.fastCoerceIn(0, tabsCount - 1)
                                }
                                currentIndex = target
                                dampedDragAnimation.animateToValue(target.toFloat())
                                dampedDragAnimation.release()
                                latestOnTabSelected(target)
                                animationScope.launch {
                                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                                }
                                break
                            }
                            val dx = change.position.x - lastX
                            val totalDx = change.position.x - downX
                            if (!dragging && abs(totalDx) > touchSlop) {
                                dragging = true
                                lastX = change.position.x
                            }
                            if (dragging && abs(dx) > 0.01f) {
                                lastX = change.position.x
                                dampedDragAnimation.updateValue(
                                    (dampedDragAnimation.targetValue + dx / tabWidth * ltrSign)
                                        .fastCoerceIn(0f, maxIndex),
                                )
                                animationScope.launch {
                                    offsetAnimation.snapTo(offsetAnimation.value + dx)
                                }
                            } else {
                                lastX = change.position.x
                            }
                            change.consume()
                        }
                    }
                },
        )
    }
}
