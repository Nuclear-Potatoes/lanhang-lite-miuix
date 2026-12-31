package com.lanhang.miuix.ui.miuix

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur as glassBlur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.lanhang.miuix.ui.miuix.g2.ContinuousRoundedRectangle
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/** 就地二级菜单的一项；[hasSubmenu] 为 true 时右侧显示「›」而非对勾 */
data class InlineMenuItem(
    val key: String,
    val label: String,
    val hasSubmenu: Boolean = false,
)

private val ButtonDiameter = 42.dp
private val PanelWidth = 200.dp
private val PanelCornerRadius = 25.dp

/**
 * 第 161 轮：把 Nexio 课程表 `LiquidGlassDropdownMenu`（ui-shared/.../basic）的代码原样移植，
 * 动效与材质与其保持一致：
 *
 * 动效（逐字照搬 Nexio 的 spring / tween 参数）：
 * - 展开：fraction `spring(0.77, 220)`、锚点迁移 originProgress `spring(0.77, 420)`（比尺寸更快到 1，
 *   先「移向面板中心」再放大）；
 * - 收起：fraction `spring(0.85, 650)`、originProgress `tween(340, CubicBezierEasing(0,0,0,1))`、
 *   退出回弹 settleBounce `spring(0.52, 220)`（沿收回方向越过终点再弹回，幅度 12dp）；
 * - 面板从触发区大小长大到 200dp 面板，内容随容器等比缩放（保留 spring 过冲），
 *   内容可见窗口 f<0.3 全隐、f>0.7 全显，中途内容模糊 `6dp * (1 - |2f-1|)`。
 *
 * 材质（照搬 Nexio `LiquidGlassDropdownMenu` 的材质层）：
 * - 用 Nexio 同款 `com.kyant.backdrop` 液态玻璃：`vibrancy()` + `blur()` + `lens(6dp, 36dp)`，
 *   `ContinuousRoundedRectangle(25.dp)` 形状（com.kyant.capsule，与 Nexio 同源）；
 * - 底色浅 `#FAFAFA` / 深 `#242424`，透明度按材质档：通透（Liquid）档降 alpha（浅 -0.20 / 深 -0.32）、
 *   模糊恒定 4dp；其余档 0.76 / 0.84，模糊 8dp + 16dp * 展开档；实色档不挂玻璃、纯色；
 * - 菜单项与 Nexio `LiquidGlassDropdownMenuItem` 同规格：左右 8dp 外边距、17dp 连续圆角、
 *   内边距 14×10.5dp、15.6sp Medium、文字色浅 `#1A1A1A` / 深 `#E8E4DE`。
 */
@Composable
fun NexioInlineMenu(
    visible: Boolean,
    items: List<InlineMenuItem>,
    selectedKey: String,
    backdrop: Backdrop,
    anchorRect: Rect,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val fraction = remember { Animatable(0f) }
    val originProgress = remember { Animatable(0f) }
    val settleBounce = remember { Animatable(1f) }
    // 收起专用（第 196 轮）：模糊 0→1（160ms，先糊住）、淡出 1→0（180ms）；展开时复位
    val exitBlur = remember { Animatable(0f) }
    val exitFade = remember { Animatable(1f) }
    var hasOpened by remember { mutableStateOf(false) }
    var mounted by remember { mutableStateOf(visible) }
    if (visible) mounted = true

    LaunchedEffect(visible) {
        if (visible) {
            hasOpened = true
            exitBlur.snapTo(0f)
            exitFade.snapTo(1f)
            launch {
                fraction.animateTo(
                    1f,
                    spring(dampingRatio = 0.77f, stiffness = 220f, visibilityThreshold = 0.0001f),
                )
            }
            launch {
                originProgress.animateTo(
                    1f,
                    spring(dampingRatio = 0.77f, stiffness = 420f, visibilityThreshold = 0.0001f),
                )
            }
            settleBounce.snapTo(1f)
        } else if (mounted) {
            if (!hasOpened) {
                fraction.snapTo(0f)
                originProgress.snapTo(0f)
                settleBounce.snapTo(0f)
                mounted = false
            } else {
                // 用户（第 196 轮）：「我只要你修改收缩动画，收缩动画和nexio也不一致」。
                // 展开分支保持原样，只把**收起**对齐 Nexio `CardExpand` 的 exit：
                //   shrinkVertically + `CardDefaults.SizeAnimation` = spring(0.9, 400)
                //   + fadeOut 180ms + 模糊 0→12dp 160ms（先糊住、再收）
                // 因此不再飞回触发点（originProgress 停在 1）、也不再越过终点回弹（settleBounce 停在 1）。
                launch { exitBlur.animateTo(1f, tween(160, easing = FastOutSlowInEasing)) }
                launch { exitFade.animateTo(0f, tween(180)) }
                fraction.animateTo(
                    0f,
                    spring(dampingRatio = 0.9f, stiffness = 400f, visibilityThreshold = 0.0001f),
                )
                mounted = false
            }
        }
    }
    if (!mounted) return

    val isLightTheme = MiuixTheme.colorScheme.background.luminance() >= 0.5f
    val level = NexioStyle.level
    val solid = level == NexioMaterialLevel.None
    // 第 164 轮：三档菜单底色 alpha 分开（Liquid 最透、Frosted 最实），Liquid 手感保持不变
    val containerAlpha = when (level) {
        NexioMaterialLevel.Liquid -> NexioStyle.glassSurfaceAlpha(0.76f, isLightTheme)
        NexioMaterialLevel.Soft -> if (isLightTheme) 0.80f else 0.86f
        NexioMaterialLevel.Frosted -> 0.92f
        NexioMaterialLevel.None -> 1f
    }
    val containerColor = (if (isLightTheme) Color(0xFFFAFAFA) else Color(0xFF242424))
        .copy(alpha = containerAlpha)
    val itemText = if (isLightTheme) Color(0xFF1A1A1A) else Color(0xFFE8E4DE)
    val accent = Color(0xFF3482FF)

    // 读 fraction 驱动尺寸；不钳到 1，保留 spring 过冲（末尾回弹）
    val f = fraction.value
    val blurStep = (f.coerceIn(0f, 1f) * 8f).roundToInt()
    val expandStep = blurStep / 8f
    // 第 163 轮：统一读 NexioStyle（对应 AppMaterialSettings），不在调用点硬编码模糊半径
    val blurDp = when (level) {
        NexioMaterialLevel.Liquid -> NexioStyle.glassPanelBlurDp // 4dp，折射接管厚度
        NexioMaterialLevel.Soft -> 8f + 6f * expandStep          // 8→14dp 柔光磨砂
        NexioMaterialLevel.Frosted -> 8f + 16f * expandStep      // 8→24dp 清透磨砂
        NexioMaterialLevel.None -> 0f
    }
    val lensOn = NexioStyle.chromeLensEnabled

    var panelHeightPx by remember { mutableIntStateOf(0) }
    val panelW = PanelWidth.value
    val targetH = if (panelHeightPx > 0) {
        with(density) { panelHeightPx.toDp().value }
    } else {
        ButtonDiameter.value
    }
    val anchorW = with(density) { anchorRect.width.toDp().value }.coerceAtLeast(ButtonDiameter.value)
    val anchorH = with(density) { anchorRect.height.toDp().value }.coerceAtLeast(ButtonDiameter.value)
    val width = (anchorW + (panelW - anchorW) * f).dp.coerceAtLeast(0.dp)
    val height = (anchorH + (targetH - anchorH) * f).dp.coerceAtLeast(0.dp)
    // 内容随容器等比缩放（还原 Nexio「内容有缩放」的手感），同样保留过冲
    val contentScale = (width.value / panelW).coerceAtLeast(0f)
    // 内容可见窗口：f<0.3 全隐、f>0.7 全显；收起时再叠加 180ms 淡出（Nexio CardExpand 的 fadeOut）
    val baseAlpha = ((f - 0.3f) / 0.4f).coerceIn(0f, 1f)
    val contentAlpha = if (baseAlpha < exitFade.value) baseAlpha else exitFade.value
    // 内容模糊：清晰(0)→模糊(中途)→清晰(1)；收起时叠加 0→12dp（160ms，先糊住再收）
    val contentBlur = 6.dp * (1f - abs(2f * f - 1f)).coerceIn(0f, 1f) +
        12.dp * exitBlur.value.coerceIn(0f, 1f)
    // 材质可见度：f*5 → 0.2 饱和，出现早、消失晚
    val materialVisible = (f * 5f).coerceIn(0f, 1f)
    // 退出位移回弹：沿收回方向（右上）越过终点再弹回，进入为 0
    val pulse = (-settleBounce.value).coerceAtLeast(0f)
    val bouncePx = pulse * 12f * density.density

    val glassShape = remember { ContinuousRoundedRectangle(PanelCornerRadius) }
    val glassEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit =
        remember(blurStep, blurDp, lensOn, solid) {
            {
                if (!solid) {
                    vibrancy()
                    glassBlur(blurDp.dp.toPx())
                    if (lensOn) lens(6f.dp.toPx(), 36f.dp.toPx())
                }
            }
        }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        val screenWidthPx = constraints.maxWidth.toFloat()
        val screenHeightPx = constraints.maxHeight.toFloat()
        val widthPx = with(density) { width.toPx() }
        val heightPx = with(density) { height.toPx() }
        val gapX = with(density) { 7.dp.toPx() }
        val gapY = with(density) { 5.dp.toPx() }
        val margin = with(density) { 12.dp.toPx() }
        val targetRight = (anchorRect.right + gapX).coerceAtMost(screenWidthPx - margin)
        val targetTop = (anchorRect.top - gapY)
            .coerceAtMost((screenHeightPx - heightPx - margin).coerceAtLeast(margin))
            .coerceAtLeast(margin)
        // 锚点迁移：originProgress 比尺寸更快到 1，面板先从触发区原地起步，再移到面板位长大
        // （收起时 originProgress 停在 1，所以不再飞回触发点 —— 与 Nexio 的原地收缩一致）
        val p = originProgress.value
        val x = lerp(anchorRect.left, targetRight - widthPx, p) + bouncePx
        val y = lerp(anchorRect.top, targetTop, p) - bouncePx

        Box(
            modifier = Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .width(width)
                .height(height)
                .clip(glassShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            // 材质层：只有它跟材质 alpha；实色档不走 backdrop，直接纯色
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = materialVisible }
                    .then(
                        if (solid) {
                            Modifier.background(containerColor)
                        } else {
                            Modifier.drawBackdrop(
                                backdrop = backdrop,
                                shape = { glassShape },
                                effects = glassEffects,
                                onDrawSurface = { drawRect(containerColor) },
                            )
                        }
                            .g2EdgeLight(glassShape, isLightTheme),
                    ),
            )
            // 菜单内容：全尺寸居中、按中心缩放，随容器长大被裁出
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .requiredWidth(PanelWidth)
                    .wrapContentHeight(align = Alignment.CenterVertically, unbounded = true)
                    .onSizeChanged { panelHeightPx = it.height }
                    .graphicsLayer {
                        alpha = contentAlpha
                        scaleX = contentScale
                        scaleY = contentScale
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    }
                    .blur(contentBlur)
                    .padding(vertical = 8.dp),
            ) {
                items.forEach { item ->
                    val selected = item.key == selectedKey
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .clip(ContinuousRoundedRectangle(17.dp))
                            .pressableRow(
                                onClick = {
                                    onSelect(item.key)
                                    onDismiss()
                                },
                                corner = 17.dp,
                            )
                            .padding(horizontal = 14.dp, vertical = 10.5.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.label,
                                fontSize = 15.6.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (selected) accent else itemText,
                                maxLines = 1,
                            )
                            Spacer(Modifier.weight(1f))
                            if (item.hasSubmenu) {
                                Text(
                                    text = "›",
                                    fontSize = 18.sp,
                                    color = if (isLightTheme) Color(0xFF7A7A7A) else Color(0xFF9A9A9A),
                                )
                            } else if (selected) {
                                Text(
                                    text = "✓",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
