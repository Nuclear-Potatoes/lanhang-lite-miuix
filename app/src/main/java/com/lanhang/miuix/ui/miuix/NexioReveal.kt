package com.lanhang.miuix.ui.miuix

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.isRenderEffectSupported
import kotlinx.coroutines.delay

/**
 * 第 162 轮：原样移植 Nexio 课程表 `ui/components/CardReveal.kt`。
 *
 * 全局卡片「出现 / 消失」动效：
 * - 入场：透明度 + 上浮 8dp + 缩放 0.97→1 + 12dp 散焦，同一条进度，260ms FastOutSlowIn；
 * - 退场：200ms FastOutSlowIn 反向走（自然淡出变糊下沉）；
 * - 多张卡按 index 错开：延迟 = 120ms + index × 56ms（只在首次入场生效）；
 * - 稳态零代价：停稳后撤掉 graphicsLayer；进度只在绘制期读，整段零重组。
 */
object CardRevealSpec {
    const val ENTER_MILLIS = 260
    const val EXIT_MILLIS = 200
    const val START_DELAY_MILLIS = 120L
    const val STEP_DELAY_MILLIS = 56L
    const val OFFSET_DP = 8f
    const val SCALE_FROM = 0.97f
    const val BLUR_DP = 12f
    fun scaleOf(progress: Float): Float = SCALE_FROM + (1f - SCALE_FROM) * progress
}

class CardRevealState internal constructor(
    private val progress: Animatable<Float, AnimationVector1D>,
    private val animating: State<Boolean>,
) {
    val value: Float get() = progress.value
    val isAnimating: Boolean get() = animating.value
}

fun Modifier.cardRevealLayer(
    reveal: CardRevealState,
    alphaMultiplier: Float = 1f,
): Modifier = graphicsLayer {
    val p = reveal.value
    alpha = alphaMultiplier * p
    translationY = (1f - p) * CardRevealSpec.OFFSET_DP.dp.toPx()
    val scale = CardRevealSpec.scaleOf(p)
    scaleX = scale
    scaleY = scale
    clip = false
    val blurPx = CardRevealSpec.BLUR_DP.dp.toPx() * (1f - p)
    renderEffect = if (p > 0.01f && blurPx > 0.01f && isRenderEffectSupported()) {
        BlurEffect(blurPx, blurPx, TileMode.Decal)
    } else null
}

@Composable
fun rememberCardRevealState(
    visible: Boolean = true,
    index: Int = 0,
    animateEnter: Boolean = true,
): CardRevealState {
    val startValue = if (visible && !animateEnter) 1f else 0f
    val progress = remember { Animatable(startValue) }
    val animating = remember { mutableStateOf(visible && animateEnter) }
    var firstEnter by remember { mutableStateOf(animateEnter) }

    LaunchedEffect(visible) {
        if (!visible) {
            if (progress.value > 0f) {
                animating.value = true
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(CardRevealSpec.EXIT_MILLIS, easing = FastOutSlowInEasing),
                )
            }
            animating.value = true
            return@LaunchedEffect
        }
        if (!animateEnter) {
            progress.snapTo(1f)
            animating.value = false
            return@LaunchedEffect
        }
        animating.value = true
        if (firstEnter) {
            firstEnter = false
            val delayMillis = CardRevealSpec.START_DELAY_MILLIS + index * CardRevealSpec.STEP_DELAY_MILLIS
            if (delayMillis > 0L) delay(delayMillis)
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(CardRevealSpec.ENTER_MILLIS, easing = FastOutSlowInEasing),
        )
        animating.value = progress.value < 1f
    }
    return remember(progress, animating) { CardRevealState(progress, animating) }
}

@Composable
fun CardReveal(
    visible: Boolean = true,
    index: Int = 0,
    animateEnter: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reveal = rememberCardRevealState(visible = visible, index = index, animateEnter = animateEnter)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (reveal.isAnimating) Modifier.cardRevealLayer(reveal) else Modifier),
    ) {
        content()
    }
}

/** 页面内卡片按出现顺序自动取 index 的计数器（挂给 CompositionLocal 即可，调用方不用手写序号） */
class RevealIndexCounter {
    var index = 0
}

val LocalRevealIndexCounter = compositionLocalOf<RevealIndexCounter?> { null }

/** 整页卡片的显隐：退出时置 false，让所有 CardReveal 一起渐隐 */
val LocalRevealVisible = compositionLocalOf { true }
