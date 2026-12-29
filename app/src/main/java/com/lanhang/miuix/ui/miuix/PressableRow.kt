package com.lanhang.miuix.ui.miuix

import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lanhang.miuix.ui.miuix.g2.ContinuousRoundedRectangle

/**
 * 卡片里「整行可点」的统一按压效果。
 *
 * 直接用 `Modifier.clickable { }` 时，按压高亮是按**行本身那个矩形**画的：
 * 四个角是直角，而外面的 `Card` 是圆角，于是屏幕上会浮出一个灰方块，
 * 边缘还跟卡片对不齐（用户第十九轮原话：「阴影没完全覆盖这一栏，而是呈现一个正方形」）。
 *
 * 第 122 轮按 NexioUI 规范升级：
 * - 裁剪几何改用 G2 连续圆角 [ContinuousRoundedRectangle]（不再是 `RoundedCornerShape` 近似）；
 * - 按压反馈由 [LanhangMiuixTheme] 下发的 [NexioIndication] 统一提供（整块淡色指示器，
 *   不使用 Material 水波纹），强度跟随 [NexioStyle] 四档材质。
 *
 * 约定：行内 padding 写在 `pressableRow` **之后**（这样高亮能覆盖 padding 与整行宽度），
 * `onClick` 传 `null` 表示这一行不可点（此时只裁剪、不挂点击）。
 */
fun Modifier.pressableRow(
    onClick: (() -> Unit)?,
    corner: Dp = 16.dp,
): Modifier = this
    .clip(ContinuousRoundedRectangle(corner))
    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
