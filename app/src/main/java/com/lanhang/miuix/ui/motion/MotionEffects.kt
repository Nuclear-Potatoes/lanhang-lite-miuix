package com.lanhang.miuix.ui.motion

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Indication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect

/**
 * 按压反馈：按下去缩到 [scale]，松手用临界阻尼弹簧弹回。
 *
 * 用 [interactionSource] 跟点击层共享同一个 source（点击层自己传
 * `interactionSource = source`），这样水波纹/点击域与缩放严格同步，不会出现
 * 「手已经松开、缩放还在」的割裂。
 */
@Composable
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    scale: Float = 0.96f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val value by animateFloatAsState(
        targetValue = if (pressed) scale else 1f,
        animationSpec = Motion.PressSpring,
        label = "pressScale",
    )
    return this.graphicsLayer {
        scaleX = value
        scaleY = value
    }
}

/**
 * 自带按压缩放的点击层（替代裸 `Modifier.clickable`）。
 *
 * [indication] 传 null 时没有水波纹，但仍有缩放 —— 与 Miuix「卡片没有水波纹」的语法一致；
 * 需要涟漪的场景传 `LocalIndication.current`。
 */
fun Modifier.pressable(
    onClick: () -> Unit,
    scale: Float = 0.96f,
    enabled: Boolean = true,
    indication: Indication? = null,
    haptic: Boolean = false,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            if (haptic && interaction is androidx.compose.foundation.interaction.PressInteraction.Press) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }
    this
        .pressScale(source, scale)
        .clickable(
            interactionSource = source,
            indication = indication,
            enabled = enabled,
            onClick = onClick,
        )
}

/**
 * 入场：透明度 + 上浮 + 轻微缩放 + 模糊（API 31+）。
 *
 * 只给**静态内容**用（设置页卡片、详情页区块、对话框内容）。Lazy 列表不要用这个 ——
 * 列表项滚出再滚回来会重新组合、动画重播；列表的增删/换位请用 `Modifier.animateItem()`。
 *
 * @param index 同屏多个元素时错峰，避免「整块一起糊一下」
 */
fun Modifier.revealOnEnter(
    index: Int = 0,
    enabled: Boolean = true,
    translateY: Dp = 10.dp,
    fromScale: Float = 0.97f,
): Modifier = composed {
    val progress = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!enabled) return@LaunchedEffect
        if (index > 0) delay((index.coerceAtMost(12) * Motion.STAGGER_MS).toLong())
        progress.animateTo(1f, tween(Motion.ENTER_MS, easing = Motion.QuartOut))
    }
    val ty = translateY
    this.graphicsLayer {
        val p = progress.value
        alpha = 0.01f + 0.99f * p
        translationY = ty.toPx() * (1f - p)
        val s = fromScale + (1f - fromScale) * p
        scaleX = s
        scaleY = s
        renderEffect = if (Build.VERSION.SDK_INT >= 31 && p < 0.999f) {
            val radius = Motion.ENTER_BLUR_DP * density * (1f - p)
            if (radius > 0.5f) {
                RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
                    .asComposeRenderEffect()
            } else {
                null
            }
        } else {
            null
        }
    }
}

/**
 * 图片/骨架占位的高光扫过。
 *
 * 读动画值放在 `drawBehind` 里（绘制期），不会逐帧触发布局或重组。
 */
fun Modifier.shimmer(
    base: Color,
    corner: Dp = 10.dp,
): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val phase by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "shimmerPhase",
    )
    val highlight = lerp(base, Color.White, 0.32f)
    this
        .clip(RoundedCornerShape(corner))
        .drawBehind {
            val travel = size.width
            val startX = phase * travel
            drawRect(
                Brush.linearGradient(
                    colors = listOf(base, highlight, base),
                    start = Offset(startX, 0f),
                    end = Offset(startX + travel, size.height),
                )
            )
        }
}
