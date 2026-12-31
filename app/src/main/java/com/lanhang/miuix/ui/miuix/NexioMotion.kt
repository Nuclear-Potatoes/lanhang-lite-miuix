package com.lanhang.miuix.ui.miuix

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import kotlin.math.pow

/**
 * 第 133 轮：从 NexioSchedule 源码（OobeMotion.kt / MorphTransition.kt / CardExpand.kt）
 * 对齐的缓动与时序常量，全 App 动画统一走这里。
 *
 * 要点：展开「前快后慢、收尾绵」（QuartOut 4.5 次幂），位移比缩放更陡（FifthPowerOut），
 * 模糊拖尾比高度长（展开 480ms / 收起 200ms），二级页出场用更缓的贝塞尔。
 */
object NexioMotion {
    val QuadraticOut = Easing { 1f - (1f - it) * (1f - it) }
    val CubicOut = Easing { 1f - (1f - it).pow(3) }
    /** 展开主曲线：前快后慢、收尾绵（Nexio OobeQuartOutEasing） */
    val QuartOut = Easing { 1f - (1f - it).pow(4.5f) }
    /** 位移曲线：比缩放更陡，让卡片先冲到位（Nexio OobeFifthpowerOutEasing） */
    val FifthPowerOut = Easing { 1f - (1f - it).pow(5) }
    /** 二级页出场：起步更缓、后段正常滑出 */
    val SecondaryPageExit = CubicBezierEasing(0.36f, 0.18f, 0.3f, 0.85f)
    /** 常规推入/外观页共用曲线 */
    val PageEnter = CubicBezierEasing(0.3f, 0.5f, 0.2f, 1f)

    /** 课程卡片 → 详情形变（Nexio MORPH_OPEN_MILLIS = 540） */
    const val MORPH_OPEN_MS = 540
    /**
     * 第 173 轮：课程详情形变时长回到 Nexio 源码口径
     * （`MorphTransition.MORPH_OPEN_MILLIS = 540` / `MORPH_EXIT_MILLIS = 320`）。
     * 展开曲线 QuartOut、收起曲线 CubicOut，背景模糊与几何共用同一条时钟。
     */
    const val COURSE_MORPH_OPEN_MS = 540
    const val COURSE_MORPH_CLOSE_MS = 320
    /**
     * 第 173 轮：背景高斯模糊目标半径，对齐 Nexio `HostNavigationState.DETAIL_BACKDROP_BLUR_DP = 16f`。
     * Nexio 是把这个半径**逐帧**喂给下层 `RenderEffect`（0 → 16dp），不是淡入一张静态模糊图。
     */
    const val COURSE_BLUR_DP = 16f
    /**
     * 第 173 轮：背景整体缩小的终值（用户口述「展开时整体缩放变小」）。
     * Nexio 源码里详情 morph **只有模糊、没有缩放**（`CourseScheduleAppState.kt:1602` 明确写
     * 「详情 morph 只做下层模糊，不做缩放」），此项是按用户要求补的，与模糊共用同一进度。
     */
    const val COURSE_BACKDROP_SCALE = 0.96f
    const val COURSE_SCRIM_MAX = 0.30f
    const val TRANS_OPEN_MS = 500
    /** 详情内容淡入：严格等卡片形变到 100% 后才开始，胶囊绝不被压扁 */
    const val DETAIL_FADE_IN_MS = 260
    /** 收起分两段：先淡出详情内容，再缩回纯色卡片，杜绝备注区缩小成灰块 */
    const val DETAIL_FADE_OUT_MS = 220
    const val MORPH_EXIT_MS = 560
    const val MORPH_EXIT_TOTAL_MS = DETAIL_FADE_OUT_MS + MORPH_EXIT_MS
    const val TRANS_EXIT_MS = 340
    /** 模糊拖尾：展开比高度慢、收起比高度快 */
    const val BLUR_IN_MS = 480
    const val BLUR_OUT_MS = 200

    /** 二级页推入/退出 */
    const val PAGE_ENTER_MS = 360
    const val PAGE_EXIT_MS = 320
    /** 就地二级菜单 */
    const val MENU_ENTER_MS = 380
    const val MENU_EXIT_MS = 240
    /**
     * 关于页 Hero 卡 180° 翻面：与 Nexio `UpdateSettingsScreen` 源码保持一致——
     * `HeroOpenMotionMs = 560` / `HeroCloseMotionMs = 420`，界面统一 `FastOutSlowInEasing`；
     * 第 159 轮起外层动画时钟改线性，但翻面段内部仍按 FastOutSlowIn 整形，等价于 Nexio 的 560ms。
     */
    const val HERO_FLIP_OPEN_MS = 560
    const val HERO_FLIP_CLOSE_MS = 420
}
