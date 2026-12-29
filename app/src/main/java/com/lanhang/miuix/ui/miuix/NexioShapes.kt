package com.lanhang.miuix.ui.miuix

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lanhang.miuix.ui.miuix.g2.ContinuousCapsule
import com.lanhang.miuix.ui.miuix.g2.ContinuousRoundedRectangle

/**
 * 第 122 轮：按 NexioUI 设计规范统一圆角与容器形状。
 *
 * NexioUI 要求「圆角只有一个来源：G2 连续圆角」——肩部贝塞尔 → 圆弧 → 肩部贝塞尔，
 * 曲率连续，不用 Compose 原生 `RoundedCornerShape` 的四分之一圆近似。几何实现来自
 * SoftGlass 0.1.13（Apache-2.0），已移植到 [com.lanhang.miuix.ui.miuix.g2]。
 *
 * 尺寸口径（NexioUI §2.3）：
 * - 卡片 20dp；按钮 16dp；行内按压高亮 16dp；胶囊/圆形图标按钮走 G2 Capsule。
 * - 对话框圆角跟随屏幕物理圆角（[rememberDialogCornerDp]，24~40dp）。
 */
object NexioShapes {
    val Card = ContinuousRoundedRectangle(20.dp)
    val Button = ContinuousRoundedRectangle(16.dp)
    val Row = ContinuousRoundedRectangle(16.dp)
    val Chip = ContinuousRoundedRectangle(10.dp)
    val Capsule = ContinuousCapsule

    fun dialog(corner: Dp): ContinuousRoundedRectangle = ContinuousRoundedRectangle(corner)
}

/** G2 连续圆角裁剪。 */
fun Modifier.continuousClip(corner: Dp): Modifier = clip(ContinuousRoundedRectangle(corner))

/** G2 连续圆角裁剪 + 填充。 */
fun Modifier.continuousSurface(color: Color, corner: Dp): Modifier = this
    .clip(ContinuousRoundedRectangle(corner))
    .background(color)
