package com.lanhang.miuix.ui.motion

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset

/**
 * 全应用动效 token。
 *
 * 参考 NexioSchedule 的动效体系：**连续性 / 可打断 / 稳态零成本**，曲线和弹簧只从这里取，
 * 不在各页面里手写 `tween(260, ...)` 这类魔法数。
 *
 * 分工：
 *  · 位移、页面转场用「强减速曲线」（QuartOut / CubicOut），起步有速度、落点稳；
 *  · 按压、拖拽用临界阻尼弹簧（无回弹），手感是「压下去、松开弹回」；
 *  · 长距离落页用更低的刚度，避免长距离按同一刚度显得急。
 */
object Motion {
    /** 内容入场（卡片、行、区块） */
    const val ENTER_MS = 260

    /** 内容退场：比入场快，避免「拖泥带水」 */
    const val EXIT_MS = 200

    /** 文字换值（标题、周次、数字）的交叉模糊时长 */
    const val TEXT_MS = 320

    /** 列表/宫格错峰入场，单步间隔 */
    const val STAGGER_MS = 56

    /** 入场模糊半径（仅 API 31+ 生效，低版本自动退化为纯透明度） */
    const val ENTER_BLUR_DP = 8f

    /** 文字换值的模糊半径 */
    const val TEXT_BLUR_DP = 6f

    val QuartOut = CubicBezierEasing(0.25f, 1f, 0.5f, 1f)
    val CubicOut = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

    /** 页面/内容落位：起步更柔，落点稳（Nexio 的 QuartOutSoftStart 观感） */
    val SoftOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    /** 按压缩放：临界阻尼附近，松手不抖 */
    val PressSpring = spring<Float>(dampingRatio = 0.8f, stiffness = 600f)

    /** 内容入场：无回弹，稍软 */
    val RevealSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 320f,
    )

    /** 弹层（对话框 / 底部卡片）入场：轻微回弹，落到位置即停 */
    val SheetSpring = spring<Float>(dampingRatio = 0.9f, stiffness = 380f)

    /** 弹层位移版（`slideInVertically` 用） */
    val SheetSpringOffset = spring<IntOffset>(dampingRatio = 0.9f, stiffness = 380f)
}
