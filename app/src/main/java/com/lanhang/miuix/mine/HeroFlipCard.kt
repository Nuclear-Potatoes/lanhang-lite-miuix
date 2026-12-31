package com.lanhang.miuix.mine

import com.lanhang.miuix.ui.miuix.symbolIcon

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.lanhang.miuix.ui.miuix.drawGrid
import com.lanhang.miuix.ui.miuix.g2.ContinuousRoundedRectangle
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 第 160 轮：按 Nexio `UpdateSettingsScreen.HeroOpenCard` + 第 152 轮做法重排翻转，
 * 去掉「翻完再单独长高 / 收起先突然缩小」的分段，全程一条连续时间轴：
 *
 * - Nexio 参数：`HeroFlipDegrees = 180f`、`HeroFlipCamera = 40f`（`cameraDistance = 40 * density`）、
 *   `HeroFlipDipRatio = 0.65f`、`HeroOpenMotionMs = 560` / `HeroCloseMotionMs = 420`，
 *   统一 `FastOutSlowInEasing`；正面 `rotationX = deg`、背面 `rotationX = deg + 180`，90° 换面；
 *   外层 `translationY = startTop + (centerTop - startTop) * p + rect.height * 0.65 * sin(πp)` 的 U 型下潜；
 *   轴心在卡片中心，整张卡面（底色/网格/描边/内容）画在各自面片里一起旋转。
 * - 第 152 轮口径：背面从 90° 翻起开始长高（`grow = ((p - 0.5) / 0.5)`，同样是 FastOutSlowIn），
 *   与背面旋转同一条时钟——翻到 180° 时高度刚好长到全部日志内容高度，收起时也同步缩回，
 *   不再出现「旋转时很小、转完突然展开」的突兀过程。
 */
private const val HERO_FLIP_DEGREES = 180f

/** Nexio `HeroFlipCamera = 40f`，必须乘 density 才是 graphicsLayer 的像素单位 */
private const val HERO_FLIP_CAMERA = 40f

/** Nexio `HeroFlipDipRatio`：翻面时整卡先下潜 0.65 倍卡高再回位的 U 型轨迹 */
private const val HERO_FLIP_DIP_RATIO = 0.65f

/** 背面开始长高的翻面进度：90°（背面刚出现）起随翻起同步长大 */
private const val HERO_GROW_START = 0.5f

/** 翻面进度 = Nexio 的 heroProgress（FastOutSlowIn，0..1 对应 0°→180°） */
private fun heroFlip(t: Float): Float = FastOutSlowInEasing.transform(t.coerceIn(0f, 1f))

/** 背面长高进度：与翻面同一时钟，从 90° 到 180° 连续长大（第 152 轮口径） */
private fun heroGrow(t: Float): Float = FastOutSlowInEasing.transform(
    ((t - HERO_GROW_START) / (1f - HERO_GROW_START)).coerceIn(0f, 1f)
)

/** 当前可见卡片高度（正面高度 → 背面全部内容高度） */
private fun heroVisibleH(t: Float, frontH: Float, backH: Float): Float =
    lerp(frontH, backH, heroGrow(t))

/** 背面卡片可见高度随内容增长的形状：绘制期读进度，不触发逐帧重组/重测 */
private class HeroVisibleShape(
    private val progress: State<Float>,
    private val frontH: Float,
    private val backH: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val h = heroVisibleH(progress.value, frontH, backH).coerceAtMost(size.height)
        val r = with(density) { 20.dp.toPx() }.coerceAtMost(minOf(size.width, h) / 2f)
        val cr = CornerRadius(r, r)
        return Outline.Rounded(
            RoundRect(0f, 0f, size.width, h, cr, cr, cr, cr)
        )
    }
}

/**
 * 第 149 轮：按 Nexio `UpdateSettingsScreen.HeroOpenCard` 重做 Hero 版本卡翻面，
 * 并解决「背面内容被固定卡片高度截断」与「进入完整日志时翻转和推入叠加」两个问题。
 *
 * - 背面卡片用 `SubcomposeLayout` 实测该版本**全部**更新内容的固有高度 `backH`，
 *   翻过 180° 后再从正面高度 `frontH` 平滑长到 `backH`（卡面底色/网格/描边按实时可见高度绘制，
 *   内容不压扁、不滚动、不截断，圆角始终完整）。
 * - 第 158 轮重写翻转动效：前 55% 时间用 FastOutSlowIn 走 0°→180°（中段 90° 有清晰梯形透视），
 *   后 45% 长高；翻转中段叠加随 sin 变化的投影与面片压暗，相机距离取约 2.8 倍卡高。
 *   关闭 `dip = 0`，不额外缩放卡片（参考视频里卡片宽度全程不变，只做旋转与长高）。
 * - 背景静态模糊快照 + 浅 0.16 / 深 0.34 遮罩，与翻面共用同一进度。
 * - 浮层挂在「关于」页内部；点「查看全部更新日志」不触发关卡翻转，
 *   浮层保持翻开态随关于页一起被横向推入的新页盖住（见 MineScreen）。
 */
@Composable
fun HeroFlipOverlay(
    rect: Rect,
    rootHeightPx: Float,
    progress: State<Float>,
    closing: State<Boolean>,
    interactive: Boolean,
    onClose: () -> Unit,
    front: @Composable () -> Unit,
    back: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    val cardW = rect.width.coerceAtLeast(1f)
    val frontH = rect.height.coerceAtLeast(1f)
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        // 先按卡片宽度实测背面全部内容的固有高度，整段动画零重组
        val measuredBack = subcompose("heroBackMeasure") {
            Box(Modifier.width(Dp(cardW / density))) { back() }
        }.first().measure(Constraints(maxWidth = cardW.roundToInt()))
        val backH = maxOf(frontH, measuredBack.height.toFloat())
        val main = subcompose("heroFlipMain") {
            HeroFlipContent(
                rect = rect,
                rootHeightPx = rootHeightPx,
                frontH = frontH,
                backH = backH,
                progress = progress,
                closing = closing,
                interactive = interactive,
                onClose = onClose,
                front = front,
                back = back,
            )
        }.first().measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) {
            main.place(0, 0)
        }
    }
}

@Composable
private fun HeroFlipContent(
    rect: Rect,
    rootHeightPx: Float,
    frontH: Float,
    backH: Float,
    progress: State<Float>,
    closing: State<Boolean>,
    interactive: Boolean,
    onClose: () -> Unit,
    front: @Composable () -> Unit,
    back: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    val cardW = rect.width.coerceAtLeast(1f)
    val startTop = rect.top
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val scrimMax = if (isDark) 0.34f else 0.16f
    val gridColor = if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFF3482FF).copy(alpha = 0.06f)
    val cardBg = if (isDark) Color(0xFF1A2638) else Color(0xFFF1F6FF)
    val borderColor = if (isDark) Color(0xFF4C8DFF).copy(alpha = 0.35f) else Color(0xFFB8D3FF)
    val visibleShape = remember(progress, frontH, backH) {
        HeroVisibleShape(progress, frontH, backH)
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = scrimMax * progress.value }
                .background(Color.Black)
                .then(if (interactive) Modifier.clickable(onClick = onClose) else Modifier),
        )

        Box(
            modifier = Modifier
                .offset {
                    val t = progress.value
                    val visibleH = heroVisibleH(t, frontH, backH)
                    val centerTop = (rootHeightPx - visibleH) / 2f
                    // Nexio U 型轨迹：verticalTranslation = startTop + (centerTop - startTop) * p
                    //                               + rect.height * 0.65 * sin(πp)
                    val flip = heroFlip(t)
                    val dipPx = frontH * HERO_FLIP_DIP_RATIO
                    val shiftY = (centerTop - startTop) * t + dipPx * sin(PI.toFloat() * flip)
                    IntOffset(rect.left.roundToInt(), (startTop + shiftY).roundToInt())
                }
                .size(Dp(cardW / density), Dp(backH / density))
                // 外层不画卡片底、不裁剪：卡面整体画在正反两个面片里随 rotationX 一起翻
                .then(
                    if (interactive) {
                        Modifier.clickable(
                            interactionSource = null, indication = null, onClick = onClose,
                        )
                    } else Modifier,
                ),
        ) {
            val cameraPx = HERO_FLIP_CAMERA * density
            val shadeAlpha = { 0.12f * sin(PI.toFloat() * heroFlip(progress.value)) }
            val cornerPx = 20.dp
            // 正面：整张卡面绕横轴 0° → 90°（角度走 S 曲线，慢起 → 快翻 → 慢收）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dp(frontH / density))
                    .graphicsLayer {
                        val angle = heroFlip(progress.value) * HERO_FLIP_DEGREES
                        cameraDistance = cameraPx
                        rotationX = angle
                        // Nexio：轴心在卡片中心，不挪铰链
                        transformOrigin = TransformOrigin.Center
                        clip = true
                        shape = ContinuousRoundedRectangle(cornerPx)
                        alpha = if (angle < 90f) 1f else 0f
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .drawWithContent {
                        drawContent()
                        val shade = shadeAlpha()
                        if (shade > 0.005f) drawRect(Color.Black.copy(alpha = shade))
                    }
                    .drawBehind {
                        drawHeroCardSurface(cardW, frontH, cardBg, gridColor, borderColor, cornerPx)
                    },
                contentAlignment = Alignment.TopStart,
            ) { front() }

            // 背面：自身再转 180°，落定时正立；高度由 SubcomposeLayout 实测，显示该版本全部内容
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val t = progress.value
                        val angle = heroFlip(t) * HERO_FLIP_DEGREES
                        val visibleH = heroVisibleH(t, frontH, backH)
                        cameraDistance = cameraPx
                        rotationX = angle + 180f
                        // 旋转支点放在「当前可见卡片」中心；背面比正面高，若绕整张内容中心转，
                        // 翻面时可见部分会绕着下方很远的点甩出去
                        transformOrigin = TransformOrigin(
                            0.5f,
                            ((visibleH * 0.5f) / backH.coerceAtLeast(1f)).coerceIn(0.05f, 0.5f),
                        )
                        clip = true
                        shape = visibleShape
                        alpha = if (angle >= 90f) 1f else 0f
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .drawWithContent {
                        drawContent()
                        val shade = shadeAlpha()
                        if (shade > 0.005f) drawRect(Color.Black.copy(alpha = shade))
                    }
                    .drawBehind {
                        drawHeroCardSurface(
                            cardW,
                            heroVisibleH(progress.value, frontH, backH),
                            cardBg,
                            gridColor,
                            borderColor,
                            cornerPx,
                        )
                    },
                contentAlignment = Alignment.TopStart,
            ) { back() }
        }
    }
}

/** 卡面：底色 + 网格 + 描边，正反两面各自绘制，随面片一起参与 3D 旋转 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeroCardSurface(
    cardW: Float,
    h: Float,
    bg: Color,
    grid: Color,
    border: Color,
    radius: Dp,
) {
    val r = radius.toPx()
    val cr = CornerRadius(r, r)
    val path = Path().apply {
        addRoundRect(RoundRect(0f, 0f, cardW, h, cr, cr, cr, cr))
    }
    drawPath(path, color = bg)
    clipPath(path) { drawGrid(grid, 24.dp.toPx()) }
    drawPath(path, color = border, style = Stroke(width = 1.dp.toPx()))
}

@Composable
private fun MiuixThemeIsDark(): Boolean =
    MiuixTheme.colorScheme.background.luminance() < 0.5f

/**
 * Nexio `UpdateSettingsScreen.CurrentChangelogBack` 背面内容：完整展示该版本所有更新条目，
 * 不截断、不滚动，卡片高度由内容决定；底部「查看全部更新日志」进入独立 [UpdateLogScreen]。
 */
@Composable
fun HeroChangelogBackContent(
    version: String,
    dateText: String,
    items: List<String>,
    interactive: Boolean,
    onOpenFullChangelog: () -> Unit,
) {
    val onCard = MiuixTheme.colorScheme.onSurface
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 18.dp),
        ) {
            Text(
                text = "更新日志",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = onCard,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (dateText.isNotBlank()) "V$version · $dateText · 共 ${items.size} 项" else "V$version · 共 ${items.size} 项",
                fontSize = 12.sp,
                color = onCard.copy(alpha = 0.45f),
                maxLines = 1,
            )
            Spacer(Modifier.height(14.dp))
            items.forEach { change ->
                Row(Modifier.padding(bottom = 10.dp)) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(4.dp)
                            .clip(ContinuousRoundedRectangle(2.dp))
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.7f)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = change,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = onCard.copy(alpha = 0.82f),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(0.8.dp)
                    .background(onCard.copy(alpha = 0.10f)),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = interactive, onClick = onOpenFullChangelog)
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "查看全部更新日志",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.primary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = symbolIcon(MiuixIcons.Symbol.ChevronForward),
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
