package com.lanhang.miuix.schedule.nexio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur as glassBlur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.lanhang.miuix.ui.miuix.NexioMaterialLevel
import com.lanhang.miuix.ui.miuix.NexioStyle
import com.lanhang.miuix.ui.miuix.isDarkTheme
import top.yukonga.miuix.kmp.basic.Icon

/**
 * 第 165 轮：按 Nexio `basic/LiquidTopBarButton.kt` 复刻的 42dp 圆形液态玻璃顶栏按钮。
 *
 * 真 backdrop 管线（vibrancy + 低模糊 + lens 折射）与二级菜单、添加课程弹层同源，
 * 三档材质由 [NexioStyle] 实时驱动；图标色浅黑 85% / 深白 85%。
 */
@Composable
fun NexioLiquidTopBarButton(
    onClick: () -> Unit,
    backdrop: Backdrop?,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    iconSize: androidx.compose.ui.unit.Dp = 24.dp,
    enabled: Boolean = true,
) {
    val isDark = isDarkTheme()
    val level = NexioStyle.level
    val baseColor = if (isDark) Color(0xFF242424) else Color(0xFFFAFAFA)
    val alpha = NexioStyle.glassSurfaceAlpha(if (isDark) 0.84f else 0.76f, !isDark)
    val surface = baseColor.copy(alpha = alpha)
    val blurPx = NexioStyle.glassBlurDp.dp
    val effects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(level) {
        {
            vibrancy()
            glassBlur(blurPx.toPx())
            if (NexioStyle.chromeLensEnabled) lens(6f.dp.toPx(), 36f.dp.toPx())
        }
    }
    val tint = if (isDark) Color.White.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.85f)
    Box(
        modifier = modifier
            .clip(CircleShape)
            .then(
                if (backdrop != null && NexioStyle.level != NexioMaterialLevel.None) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { CircleShape },
                        effects = effects,
                        onDrawSurface = { drawRect(surface) },
                    )
                } else Modifier.background(surface),
            )
            .clickable(enabled = enabled, interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.38f),
            modifier = Modifier.size(iconSize),
        )
    }
}
