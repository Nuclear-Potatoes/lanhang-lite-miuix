package com.lanhang.miuix.ui.miuix

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhang.miuix.ui.miuix.g2.ContinuousRoundedRectangle
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.launch

/**
 * 第 124 轮：按 Nexio 课程表设置页四张截图复刻的视觉组件。
 *
 * 对齐要点：G2 连续圆角、纯白/深灰分组卡片（行间无分割线）、36dp 彩色图标块、
 * 13sp 灰字分组标题、浅灰胶囊搜索栏、浅/深双主题预览卡、蓝色渐变胶囊主按钮、
 * 浅蓝网格背景的版本 Hero 卡。
 */

/** 第 125 轮：与「我的」页 MineRow 完全同款的图标块 —— 30dp 浅彩底 + 19dp 彩色线性图标 */
@Composable
internal fun NexioIconTile(icon: ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(ContinuousRoundedRectangle(9.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

/** 13sp 灰色分组标题（对应 Nexio「提醒内容」「应用设置」） */
@Composable
internal fun NexioSectionLabel(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 6.dp),
    )
}

/** G2 20dp 圆角分组卡片，底色与 Miuix Card 默认一致（surfaceContainer） */
@Composable
internal fun NexioSettingCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedRectangle(20.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer),
        content = content,
    )
}

/** 浅灰胶囊搜索栏 */
@Composable
internal fun NexioSettingSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(44.dp)
            .clip(ContinuousRoundedRectangle(22.dp))
            .background(colors.surfaceContainerHigh)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = symbolIcon(MiuixIcons.Symbol.Search),
            contentDescription = null,
            tint = colors.onSurfaceVariantSummary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = hint,
                    style = MiuixTheme.textStyles.body1,
                    color = colors.onSurfaceVariantSummary,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 16.sp,
                    color = colors.onSurface,
                ),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 蓝色渐变胶囊主按钮（对应「测试小米超级岛」「检查更新」） */
@Composable
internal fun NexioPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = ContinuousRoundedRectangle(24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .height(48.dp)
            .clip(shape)
            .background(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF4C8DFF), Color(0xFF3482FF)),
                ),
                shape = shape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.headline2,
            color = Color.White,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** 浅色 / 深色模式双预览卡（对应「应用个性化」顶部两张卡片） */
@Composable
internal fun NexioThemePreviewCards(
    dark: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    val blueTop = Color(0xFF5B9BFF)
    val blueBottom = Color(0xFF3478F6)
    val labelColor = MiuixTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ThemePreviewCard(
            selected = !dark,
            gradient = Brush.verticalGradient(listOf(blueTop, blueBottom)),
            barColor = Color(0xFF9CC2FA),
            onClick = { onSelect(false) },
            modifier = Modifier.weight(1f),
        )
        ThemePreviewCard(
            selected = dark,
            gradient = Brush.verticalGradient(listOf(blueTop, blueBottom)),
            barColor = Color(0xFF2B4E8C),
            onClick = { onSelect(true) },
            modifier = Modifier.weight(1f),
        )
    }
    Spacer(Modifier.height(4.dp))
    // 单独一行标签，避免文字随卡片高度错位
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "浅色模式",
            style = MiuixTheme.textStyles.body2,
            color = if (!dark) MiuixTheme.colorScheme.primary else labelColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "深色模式",
            style = MiuixTheme.textStyles.body2,
            color = if (dark) MiuixTheme.colorScheme.primary else labelColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ThemePreviewCard(
    selected: Boolean,
    gradient: Brush,
    barColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val outer = ContinuousRoundedRectangle(20.dp)
    Box(
        modifier = modifier
            .height(148.dp)
            .clip(outer)
            .background(
                if (selected) MiuixTheme.colorScheme.primary else Color.Transparent,
                outer,
            )
            .padding(3.dp)
            .clip(ContinuousRoundedRectangle(17.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .padding(3.dp)
            .clip(ContinuousRoundedRectangle(15.dp))
            .background(gradient)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(ContinuousRoundedRectangle(10.dp))
                        .background(barColor)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .height(6.dp)
                            .clip(ContinuousRoundedRectangle(3.dp))
                            .background(Color.White.copy(alpha = 0.45f)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(6.dp)
                            .clip(ContinuousRoundedRectangle(3.dp))
                            .background(Color.White.copy(alpha = 0.28f))
                            .align(Alignment.BottomStart),
                    )
                }
            }
        }
    }
}

/** 浅蓝网格描边的版本 Hero 卡（对应 Nexio「更新」页顶部大卡片） */
@Composable
internal fun NexioUpdateHeroCard(
    appName: String,
    version: String,
    dateText: String,
    badgeText: String,
    onBadgeClick: () -> Unit,
    /** 第 147 轮：点卡片 / 更新日志入口触发 Nexio Hero 卡 180° 翻面 */
    onFlip: () -> Unit,
    appIcon: @Composable () -> Unit,
    /** 第 129 轮：每次新进入关于页播一次大数字上浮；从更新日志返回时为 false，直接显示完整版本号 */
    animateVersion: Boolean = true,
    /** 浮层打开时原位留坑只隐藏内容、不改布局，关闭时精确回到这里 */
    alpha: () -> Float = { 1f },
    onBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    interactive: Boolean = true,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .graphicsLayer { this.alpha = alpha() }
            .clickable(enabled = interactive, onClick = onFlip),
    ) {
        NexioUpdateHeroCardFace(
            appName = appName,
            version = version,
            dateText = dateText,
            badgeText = badgeText,
            onBadgeClick = onBadgeClick,
            onFlip = onFlip,
            appIcon = appIcon,
            animateVersion = animateVersion,
            onBoundsChanged = onBoundsChanged,
        )
    }
}

/** Hero 卡正反两面共用的纯卡面（不带外边距 / 点击），供翻面浮层直接复用 */
@Composable
internal fun NexioUpdateHeroCardFace(
    appName: String,
    version: String,
    dateText: String,
    badgeText: String,
    onBadgeClick: () -> Unit,
    onFlip: () -> Unit,
    appIcon: @Composable () -> Unit,
    animateVersion: Boolean = true,
    onBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit = {},
) {
    val shape = ContinuousRoundedRectangle(20.dp)
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val gridColor = if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFF3482FF).copy(alpha = 0.06f)
    val cardBg = if (isDark) Color(0xFF1A2638) else Color(0xFFF1F6FF)
    val borderColor = if (isDark) Color(0xFF4C8DFF).copy(alpha = 0.35f) else Color(0xFFB8D3FF)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
            .clip(shape)
            .background(cardBg)
            .drawBehind { drawGrid(gridColor, 24.dp.toPx()) }
            .border(1.dp, borderColor, shape),
    ) {
        NexioUpdateHeroCardContent(
            appName = appName,
            version = version,
            dateText = dateText,
            badgeText = badgeText,
            onBadgeClick = onBadgeClick,
            onFlip = onFlip,
            appIcon = appIcon,
            animateVersion = animateVersion,
        )
    }
}

/** Hero 卡正面内容（不含底色/圆角/描边，供翻面浮层复用） */
@Composable
internal fun NexioUpdateHeroCardContent(
    appName: String,
    version: String,
    dateText: String,
    badgeText: String,
    onBadgeClick: () -> Unit,
    onFlip: () -> Unit,
    appIcon: @Composable () -> Unit,
    animateVersion: Boolean = true,
) {
    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            appIcon()
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = appName,
                    style = MiuixTheme.textStyles.headline2,
                    color = MiuixTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = version,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        // 第 129 轮：大版本号逐字符从下向上浮现（参考 Nexio 更新页录屏）
        RisingVersionNumber(version, animateVersion)
        Spacer(Modifier.height(2.dp))
        Text(
            text = dateText,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val pill = ContinuousRoundedRectangle(16.dp)
            Row(
                modifier = Modifier
                    .clip(pill)
                    .background(Color(0xFF4C8DFF))
                    .clickable(onClick = onBadgeClick)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(ContinuousRoundedRectangle(3.dp))
                        .background(Color.White),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = badgeText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.clickable(onClick = onFlip),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "更新日志",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Icon(
                    imageVector = symbolIcon(MiuixIcons.Symbol.ChevronForward),
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * 第 129 轮：Hero 卡大版本号逐字符「从下向上浮现」。
 *
 * 每个字符各自从固定高度的裁切框下方升入基线（translationY + alpha 同步），
 * 按字符顺序错峰 70ms，进入页面时播一次；退出再进会重新组合，动画自然重播。
 */
@Composable
private fun RisingVersionNumber(version: String, animate: Boolean) {
    val chars = remember(version) { listOf('V') + version.trimStart('v', 'V').toList() }
    val progresses = remember(version, animate) {
        chars.map { Animatable(if (animate) 0f else 1f) }
    }
    LaunchedEffect(version, animate) {
        if (!animate) return@LaunchedEffect
        progresses.forEachIndexed { index, anim ->
            launch {
                anim.animateTo(
                    1f,
                    tween(
                        durationMillis = 420,
                        delayMillis = index * 70,
                        easing = FastOutSlowInEasing,
                    ),
                )
            }
        }
    }
    Row(verticalAlignment = Alignment.Bottom) {
        chars.forEachIndexed { index, ch ->
            val p by progresses[index].asState()
            val prefix = index == 0
            val boxHeight = if (prefix) 44.dp else 80.dp
            Box(
                modifier = Modifier
                    .height(boxHeight)
                    .clipToBounds(),
                contentAlignment = Alignment.BottomStart,
            ) {
                Text(
                    text = ch.toString(),
                    fontSize = if (prefix) 34.sp else 58.sp,
                    fontWeight = if (prefix) FontWeight.Light else FontWeight.Normal,
                    color = if (prefix) {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    } else {
                        MiuixTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.graphicsLayer {
                        translationY = (1f - p) * (boxHeight + 2.dp).toPx()
                        alpha = p
                    },
                )
            }
            if (prefix) Spacer(Modifier.width(2.dp))
        }
    }
}

internal fun DrawScope.drawGrid(color: Color, step: Float) {
    var x = 0f
    while (x < size.width) {
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = 0f
    while (y < size.height) {
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}
