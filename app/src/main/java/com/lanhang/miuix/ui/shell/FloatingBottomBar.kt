package com.lanhang.miuix.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.backdrop.effects.blur as glassBlur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.lanhang.miuix.schedule.nexio.NexioDampedDragAnimation
import com.lanhang.miuix.ui.miuix.NexioMaterialLevel
import com.lanhang.miuix.ui.miuix.NexioStyle
import com.lanhang.miuix.ui.miuix.g2.ContinuousCapsule
import com.lanhang.miuix.ui.miuix.g2EdgeLight
import com.lanhang.miuix.ui.miuix.isDarkTheme
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 第 186 轮：悬浮底栏（用户：「加一种新的底栏样式，名为悬浮底栏，具体悬浮底栏样式，你可以借鉴
 * Nexio课程表的底栏设计，注意要做到三种材质的完全同步，但是在学习 nexio 底栏的过程中，
 * 不要出现某个图标和其他图标分离的情况，将四个图标放在一起」）。
 *
 * 借鉴 Nexio `LiquidBottomTabs` 的**观感**，但不照搬它的结构：
 *
 *  · Nexio 是「Tab 胶囊 + 一颗独立圆按钮」两块玻璃，设置那颗圆钮和三个 Tab 是分家的；
 *    这里四个 Tab 一律在**同一块**胶囊里等宽排列，选中的那个不会单独浮出来，也不会和别的图标分离。
 *  · 选中态是胶囊内部一块滑动的指示块（Nexio 的做法），不是「图标自己飞出去」。
 *  · 材质只走全局材质档 [NexioStyle]：底色 alpha 用 `barAlpha`（液态 0.76 / 柔光 0.86 /
 *    磨砂 0.92 / 实色 1），边光用 `edgeLightAlpha`，所以四种材质与顶栏、贴边底栏、弹窗完全同步，
 *    设置页切一次全站一起变。
 *
 * 尺寸口径：与贴边底栏同高同宽（56dp 图标行左右，整条 64dp 胶囊 + 18dp 侧边留白），
 * 悬浮感由侧边/底部留白 + 阴影 + 方向光边光三者提供，不靠缩小内容。
 */

/** 胶囊本体高度（含选中指示块的上下留白） */
private val FLOATING_BAR_HEIGHT = 64.dp

/** 左右留白：胶囊两侧离屏幕边缘的距离，是「悬浮」最主要的视觉来源 */
private val FLOATING_SIDE_MARGIN = 18.dp

/** 底部留白：胶囊下沿离系统导航条的距离 */
private val FLOATING_BOTTOM_MARGIN = 10.dp

/** 顶部留白：胶囊上沿与内容区之间的呼吸空间 */
private val FLOATING_TOP_MARGIN = 6.dp

/** 选中指示块相对胶囊内壁的缩进 */
private val FLOATING_INDICATOR_INSET = 6.dp

/** 图标边长 */
private val FLOATING_ICON_SIZE = 22.dp

@Composable
internal fun LanhangFloatingBottomBar(
    selectedIndex: Int,
    items: List<BottomBarItem>,
    onTabClick: (Int) -> Unit,
    /** 内容录制层：只有液态玻璃档才非空，见 [ContentBackdropRecorder] */
    backdrop: Backdrop? = null,
) {
    val isDark = isDarkTheme()
    val shape = remember { ContinuousCapsule() }
    // 第 188 轮（用户：「液态玻璃底栏样式完全照搬nexio课程表……上面那块玻璃也应该是全透明而不是白色」）：
    // 液态档的面板直接吃 Nexio `LiquidBottomTabs` 的 `containerColor` / `containerAlpha`：
    // 亮色 #FAFAFA @0.5、暗色 #242424 @0.6 —— 数值逐字对齐，不自己再算一遍 `glassSurfaceAlpha`。
    // 柔光 / 磨砂 / 实色仍走 `barAlpha`（0.86 / 0.92 / 1），与顶栏、贴边底栏、弹窗同源。
    val glassBackdrop = backdrop?.takeIf { NexioStyle.level == NexioMaterialLevel.Liquid }
    // 第 189 轮（用户：「上层玻璃样式对底栏的内容没有折射反射效果，导致不明显，重做上层玻璃」）：
    // 只折射页面内容时，胶囊在浅色背景上几乎看不出折光 —— 因为背景是平的。
    // Nexio `LiquidBottomTabs` 里专门有一层「透明捕获层」把图标/文字录下来喂给胶囊，
    // 胶囊折射的就是**底栏自己的内容**，所以边缘能看到图标的弯折影像。
    // 这里照做：`iconBackdrop` 录图标/文字层，滑块再与页面内容层合成采样。
    // 第 193 轮（用户：「现在没有重影了，但是对底部图标的折射也没有了，并且色散光带与原来的光带也不一致了」）：
    // 恢复图标折射 + 用回 lens 自己的色散，重影靠**层次顺序**解决而不是"不采样图标"。
    //
    // 第 195 轮（用户：「要图标折射，你再做一下重录」）：内容层改成按需重录之后，
    // 每帧两张全屏离屏合成的开销已经降下来了，图标层重新接回来：
    //   · 捕获层排在滑块**之前** → 滑块采到的是本帧图标（不是上一帧，拖动不滞后）；
    //   · 捕获层里先铺**不透明的面板色**（照 Nexio 的 containerColor 实底）→
    //     滑块里的影像是「面板色 + 图标」，与外面的「面板色 + 图标」同色同位置，
    //     叠加后只剩 lens 造成的弯折；透明底的影像压在页面上对比太强，那才会看成两个图标。
    val iconBackdrop = rememberLayerBackdrop()
    val indicatorBackdrop = if (glassBackdrop != null) {
        rememberCombinedBackdrop(glassBackdrop, iconBackdrop)
    } else {
        null
    }
    val surface = (if (isDark) Color(0xFF242424) else Color(0xFFFAFAFA))
        .copy(
            alpha = if (glassBackdrop != null) {
                if (isDark) 0.6f else 0.5f
            } else {
                NexioStyle.barAlpha
            },
        )
    // 指示块（非液态档）：胶囊内部一层浅色/浅深色，跟随深浅色
    val indicatorColor =
        if (isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.06f)
    // 选中色照 Nexio：只有黑与白（`accentColor = if (isDark) White else Black`），不再用主题蓝。
    val selectedTint = if (isDark) Color.White else Color.Black
    val idleTint = MiuixTheme.colorScheme.onSurfaceVariantSummary

    // 按压发光（Nexio `InteractiveHighlight` 的简化版）：按住胶囊时，从手指位置向外发一圈白光，
    // 松手淡出。亮度只认全局材质档的 `pressLightAlpha`（液态 0.10 / 柔光 0.06 / 磨砂与实色 0），
    // 所以只有玻璃档会发光 —— 与顶栏、弹窗用的是同一个材质口径，不会自己发明一套强度。
    val glow = remember { Animatable(0f) }
    val glowSpot = remember { mutableStateOf(Offset.Zero) }
    val glowScope = rememberCoroutineScope()
    // 第 186 轮补充（用户）：「光晕机制在材质为柔光玻璃或清透磨砂时才启用，如果在液态玻璃材质，
    // 则参考 nexio 课程表的液态玻璃样式，完全复刻一块玻璃的折射等材质」。
    // 所以这里不再直接吃 `pressLightAlpha`（它对液态档也给 0.10）：
    // 液态档的按压亮度交给玻璃本体（backdrop 的 vibrancy / lens），自绘光晕会把它糊掉；
    // 实色档没有玻璃，也不发光。
    val glowLight = when (NexioStyle.level) {
        NexioMaterialLevel.Soft -> 0.06f
        NexioMaterialLevel.Frosted -> 0.10f
        else -> 0f
    }
    // 光色：深色底用白光（#242424 上很跳），浅色底胶囊本身已经接近纯白，
    // 再叠白光等于什么都没叠 —— 改用主题色冷光，观感就是玻璃被按出来的那层折射亮边
    val glowTint = if (isDark) Color.White else MiuixTheme.colorScheme.primary

    // 选中胶囊的位移/缩放**完整复用** Nexio 的 `NexioDampedDragAnimation`
    //（`schedule/nexio/NexioDampedDragAnimation.kt`，与 `NexioLiquidTabs` 用的是同一份实现）：
    // 按压放大、跟手拖动、松手吸附、按速度拉伸压缩 —— 所以滑动与切换的手感与 Nexio 课程表一致。
    val damped = remember {
        NexioDampedDragAnimation(
            animationScope = glowScope,
            initialValue = selectedIndex.toFloat(),
            valueRange = 0f..(items.size - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            // 与 Nexio 的 LiquidBottomTabs 同比例（78/56）
            pressedScale = 78f / 56f,
        )
    }
    // 外部切页（手势、双击、深链跳转）时把胶囊同步过去
    LaunchedEffect(selectedIndex) {
        val target = selectedIndex.toFloat()
        if (damped.value != target) damped.animateToValue(target)
    }

    // 玻璃效果：逐行照 `LiquidBottomTabs` 的 `panelEffects`（面板 / 捕获层那一档）：
    // `vibrancy()` + `blur(glassBlurDp, Mirror)` + 恒定 `lens(6dp, 36dp)`。
    // 注意面板的 lens **不乘 pressProgress** —— 面板是常驻的玻璃底，折射恒定。
    val glassEffects: BackdropEffectScope.() -> Unit = remember(NexioStyle.level) {
        {
            vibrancy()
            glassBlur(NexioStyle.glassBlurDp.dp.toPx())
            lens(6.dp.toPx(), 36.dp.toPx())
        }
    }
    // 玻璃表面：按下时整块提亮一档（Nexio 用 pressProgress 抬 surface alpha）。
    val glassSurface: DrawScope.() -> Unit = remember(surface) {
        {
            val press = 0.16f * glow.value
            drawRect(surface.copy(alpha = (surface.alpha + press).coerceAtMost(1f)))
        }
    }

    // 选中滑块的表面 —— 逐行照 Nexio 胶囊的 `onDrawSurface`：
    // 静止时是一层淡底（浅色 Black@0.06 / 深色 White@0.10），**按住时淡出到 0**，
    // 同时补一层 Black@0.03×progress。也就是说：静止看到的是灰底，按下去折射接管、底色退场。
    val indicatorSurface: DrawScope.() -> Unit = remember(isDark) {
        {
            val progress = damped.pressProgress
            drawRect(
                if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f),
                alpha = 1f - progress,
            )
            drawRect(Color.Black.copy(alpha = 0.03f * progress))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = FLOATING_SIDE_MARGIN)
            .padding(top = FLOATING_TOP_MARGIN, bottom = FLOATING_BOTTOM_MARGIN)
            .height(FLOATING_BAR_HEIGHT),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val slotWidth = maxWidth / items.size

            // 四个 Tab 的图标 + 文字，抽成一份内容给两处用：
            // ①′ 捕获层（alpha 0，只负责录进 iconBackdrop）和 ③ 可见层（真正显示）。
            // 两份必须是同一份内容、同一个 Modifier，图层的坐标才对得上。
            val tabContent: @Composable RowScope.() -> Unit = {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val tint by animateColorAsState(
                        targetValue = if (selected) selectedTint else idleTint,
                        animationSpec = tween(durationMillis = 180),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(ContinuousCapsule())
                            .semantics { role = Role.Tab },
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier.size(FLOATING_ICON_SIZE),
                        )
                        Text(
                            text = item.label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            color = tint,
                            maxLines = 1,
                        )
                    }
                }
            }

            // （第 191 轮去掉了 alpha 0 的图标捕获层：滑块不再折射图标，见 indicatorBackdrop 那段的说明）
            // ① 胶囊面板：整条底栏就是这一块，圆角/阴影/边光都由它一个人负责。
            //    液态玻璃档走 `drawBackdrop`（背后是内容区实时录制层 → 真折射），
            //    其余档仍是一块带 alpha 的实色面板 + 自绘光晕。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(elevation = 12.dp, shape = shape, clip = false)
                    .then(
                        if (glassBackdrop != null) {
                            Modifier.drawBackdrop(
                                backdrop = glassBackdrop,
                                shape = { shape },
                                effects = glassEffects,
                                highlight = null,
                                shadow = null,
                                layerBlock = { alpha = 1f },
                                onDrawSurface = glassSurface,
                            )
                        } else {
                            Modifier.clip(shape).background(surface)
                        },
                    )
                    .g2EdgeLight(shape, isDark),
            )

            val indicatorShape = remember { ContinuousCapsule() }

            // ①′ 捕获层：与 ③ 同一份图标内容，只负责录进 `iconBackdrop`。
            //     alpha 用 0.01 不能写 0f —— alpha == 0 时 Compose 整棵子树跳过绘制，
            //     layerBackdrop 一个字节都录不到；且 alpha 层必须在 layerBackdrop **外面**，
            //     否则录进去的内容已经乘过 alpha，等于录了一片透明。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.01f }
                    .layerBackdrop(iconBackdrop),
            ) {
                // 不透明面板底：让滑块里的影像与外部同色（Nexio 的捕获层同样自带 containerColor 实底）
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(if (isDark) Color(0xFF242424) else Color(0xFFFAFAFA)),
                )
                Row(
                    modifier = Modifier.fillMaxSize().clearAndSetSemantics {},
                    content = tabContent,
                )
            }

            // ② 选中滑块（玻璃片）：排在图标**之间**——上面有捕获层录好的本帧图标，
            //    下面有清晰可见的图标，所以采样与真实图标严丝合缝，只会在边缘被 lens 弯折。
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = damped.value * slotWidth.toPx()
                        // 刻意**不做放大**（Nexio 的 78/56 按压缩放这里去掉）。
                        // 一旦放大，滑块采样到的图标影像就跟着放大，与画在上面的真实图标错开，
                        // 无论捕获层怎么处理都会被看成"两个图标"—— 这就是用户反复说的重影。
                        // 保持 1:1 之后，lens 的偏移只发生在边缘，图标呈现的是"压在一块玻璃下面"的
                        // 轻微弯折，而不是多出来一份。按压反馈改由底色/高光/内阴影承担。
                    }
                    .padding(FLOATING_INDICATOR_INSET)
                    .width(slotWidth - FLOATING_INDICATOR_INSET * 2)
                    .fillMaxHeight()
                    .then(
                        if (indicatorBackdrop != null) {
                            Modifier.drawBackdrop(
                                backdrop = indicatorBackdrop,
                                shape = { indicatorShape },
                                effects = {
                                    // 照 Nexio 胶囊：只有 lens，强度 = 10dp/14dp × pressProgress，
                                    // 并开 `chromaticAberration` —— 色散来自真实的折射采样，
                                    // 在图标/彩色内容边缘自然显出彩虹，不是描边画上去的。
                                    val progress = damped.pressProgress
                                    lens(
                                        10f.dp.toPx() * progress,
                                        14f.dp.toPx() * progress,
                                        chromaticAberration = true,
                                    )
                                },
                                highlight = {
                                    Highlight.Default.copy(alpha = damped.pressProgress)
                                },
                                shadow = {
                                    Shadow(alpha = damped.pressProgress)
                                },
                                innerShadow = {
                                    InnerShadow(
                                        radius = 8f.dp * damped.pressProgress,
                                        alpha = damped.pressProgress,
                                    )
                                },
                                layerBlock = { alpha = 1f },
                                onDrawSurface = indicatorSurface,
                            )
                        } else {
                            Modifier.clip(indicatorShape).background(indicatorColor)
                        },
                    )
                    .g2EdgeLight(
                        indicatorShape,
                        isDark,
                        NexioStyle.edgeLightAlpha * if (glassBackdrop != null) 1f else 0.7f,
                    ),
            )

            // ③ 四个 Tab：等宽排在同一行，图标 + 文字，选中项只改颜色与字重。
            //    不再各自 clickable —— 整条胶囊共用 ④ 那一层手势（与 Nexio LiquidBottomTabs 同构），
            //    否则「按住指示块可直接拖动」这个交互做不出来。
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    // 裁剪成同一颗胶囊：下面的光晕是整块画满的，不裁会溢出胶囊
                    .clip(shape)
                    .drawWithContent {
                        drawContent()
                        val progress = glow.value
                        if (progress <= 0.01f || glowLight <= 0f) return@drawWithContent
                        // 中心最亮、边缘透明；最外层用 alpha=0 的同色而不是 Color.Transparent，
                        // 否则插值到黑，胶囊边缘会起一圈灰边
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    glowTint.copy(
                                        alpha = (glowLight * 1.9f * progress).coerceAtMost(0.30f),
                                    ),
                                    glowTint.copy(alpha = glowLight * 0.5f * progress),
                                    glowTint.copy(alpha = 0f),
                                ),
                                center = glowSpot.value,
                                radius = size.minDimension * 1.5f,
                            ),
                        )
                    },
                content = tabContent,
            )

            // ④ 手势层：整条胶囊一块（移植 Nexio `LiquidBottomTabs` 的判定逻辑）
            //   · 按在指示块上 → 直接拖动指示块（跟手 1:1，松手吸附到最近一格）
            //   · 按在别的 Tab 上 → 指示块先飞过去并保持按压高亮，松手才真正切页
            //   · 单击 / 双击（回顶）仍走 rememberTabClick
            //   · 光晕也在这里点亮：按下从指尖向外发光、移动跟手、抬起淡出
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(items.size, slotWidth) {
                        val slotPx = slotWidth.toPx()
                        val maxIndex = (items.size - 1).toFloat()
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            // 交互期间让内容录制层保持全速（其余静止时刻是 1/4 频率，见 ContentBackdrop）
                            GlassInteraction.active = true
                            glowSpot.value = down.position
                            glowScope.launch { glow.animateTo(1f, tween(110)) }
                            val downX = down.position.x
                            val capsuleCenter = (damped.value + 0.5f) * slotPx
                            var dragging = abs(downX - capsuleCenter) <= slotPx * 0.55f
                            var pressedTab = -1
                            if (dragging) {
                                damped.press()
                            } else {
                                pressedTab = floor(downX / slotPx).toInt().coerceIn(0, items.size - 1)
                                damped.animateToValueKeepingPress(pressedTab.toFloat())
                            }
                            var lastX = downX
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    val target = if (dragging) {
                                        damped.targetValue.roundToInt().coerceIn(0, items.size - 1)
                                    } else {
                                        pressedTab.coerceIn(0, items.size - 1)
                                    }
                                    damped.animateToValue(target.toFloat())
                                    damped.release()
                                    GlassInteraction.active = false
                                    glowScope.launch { glow.animateTo(0f, tween(240)) }
                                    onTabClick(target)
                                    break
                                }
                                glowSpot.value = change.position
                                val dx = change.position.x - lastX
                                val totalDx = change.position.x - downX
                                if (!dragging && abs(totalDx) > touchSlop) {
                                    dragging = true
                                    damped.press()
                                    lastX = change.position.x
                                }
                                if (dragging && abs(dx) > 0.01f) {
                                    lastX = change.position.x
                                    damped.updateValue(
                                        (damped.targetValue + dx / slotPx).coerceIn(0f, maxIndex),
                                    )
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
}
