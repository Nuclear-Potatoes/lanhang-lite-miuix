package com.lanhang.miuix.ui.miuix

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lanhang.miuix.schedule.AppContext

/**
 * 第 163 轮：按 NexioUI 使用手册 §2.5 与 NexioSchedule `AppMaterialSettings.kt` 重做材质口径。
 *
 * 之前（第 162 轮）把「玻璃」理解成「大面积半透明 + 背景模糊」，导致添加课程页透出底下课表、
 * 卡片发灰糊团。Nexio 的真实规范是：
 *
 * 1. **大面积面是实色**：`BlurBottomSheet` 源码明确注释「弹窗本体不做壁纸玻璃模糊，纯实色」，
 *    底色亮 `#F2F2F2` / 暗 `#1E1E1E`，G2 连续圆角 36dp，配 `rememberDefaultEdgeLight` 边光；
 *    表单卡片亮 `#FFFFFF` / 暗 `#303030`（`AddCourseDialog`），圆角 20dp。
 * 2. **玻璃只属于浮在内容之上的小控件**：顶栏/底栏、就地二级菜单、分段控件、下拉浮层；
 *    玻璃节点必须在录制层 (`rememberLayerBackdrop` + `layerBackdrop`) 的兄弟或更外层，
 *    且「玻璃叠玻璃导致糊团」（NexioUI §14.9）。
 * 3. **Liquid（通透玻璃）不是「更糊」**，而是「低模糊 4dp + `lens(6dp, 36dp)` 折射 +
 *    降底色 alpha（浅 -0.20 / 深 -0.32）」；Soft / Frosted 才是 8dp 控件 / 24dp 面板磨砂。
 * 4. **材质档全站生效**：大面积容器通过 [edgeLightAlpha] 与 [glassHighlight] 响应档位，
 *    浮层玻璃控件通过 [glassBlurDp] / [glassPanelBlurDp] / [chromeLensEnabled] /
 *    [glassSurfaceAlpha] 响应同一档位，不再把底色随便调半透明。
 */
enum class NexioMaterialLevel(val labelZh: String, val labelEn: String) {
    Soft("柔光玻璃", "Soft glass"),
    Liquid("液态玻璃", "Liquid glass"),
    Frosted("清透磨砂", "Frosted"),
    None("实色", "Solid"),
}

object NexioStyle {
    private const val PREF_FILE = "lanhang_session"
    private const val PREF_KEY = "uiMaterial"

    /** 全局材质档位，设置页改一次全站生效（与 NexioMaterial.level 同为进程级状态） */
    var level by mutableStateOf(NexioMaterialLevel.Soft)
        private set

    /** 按压指示器的主题前景色，由 [LanhangMiuixTheme] 在组合期同步（供 DrawModifierNode 读取） */
    var pressTint: Color by mutableStateOf(Color.Black)
        private set

    fun syncPressTint(color: Color) {
        if (pressTint != color) pressTint = color
    }

    /** 冷启动时调用，从与 Session 相同的 SharedPreferences 读回档位 */
    fun init() {
        val app = runCatching { AppContext.instance }.getOrNull() ?: return
        val name = runCatching {
            app.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).getString(PREF_KEY, "")
        }.getOrNull().orEmpty()
        level = runCatching { NexioMaterialLevel.valueOf(name) }.getOrDefault(NexioMaterialLevel.Soft)
    }

    fun apply(newLevel: NexioMaterialLevel) {
        if (level == newLevel) return
        level = newLevel
        runCatching {
            AppContext.instance
                .getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
                .edit().putString(PREF_KEY, newLevel.name).apply()
        }
    }

    /** 顶栏 / 底栏玻璃底色透明度（仅用于浮在内容之上的 chrome 控件） */
    val barAlpha: Float
        get() = when (level) {
            NexioMaterialLevel.Liquid -> 0.76f
            NexioMaterialLevel.Soft -> 0.86f
            NexioMaterialLevel.Frosted -> 0.92f
            NexioMaterialLevel.None -> 1f
        }

    /** 模态对话框本体：与 Nexio `OverlayDialog` 一致，实色 + 高光描边 */
    const val dialogAlpha: Float = 1f

    /** 玻璃高光描边强度（Liquid 最亮，Frosted 降级为普通细描边） */
    val glassHighlight: Float
        get() = when (level) {
            NexioMaterialLevel.Liquid -> 0.26f
            NexioMaterialLevel.Soft -> 0.16f
            NexioMaterialLevel.Frosted -> 0.08f
            NexioMaterialLevel.None -> 0f
        }

    /** 大面积实色容器边缘方向光强度（与 [glassHighlight] 同源） */
    val edgeLightAlpha: Float get() = glassHighlight

    /** 整行淡色按压指示器强度（替代 Material 水波纹） */
    val pressAlpha: Float
        get() = when (level) {
            NexioMaterialLevel.Liquid -> 0.14f
            NexioMaterialLevel.Soft -> 0.10f
            NexioMaterialLevel.Frosted -> 0.08f
            NexioMaterialLevel.None -> 0.06f
        }

    /** 按压高光叠加比例（COUI 光照反馈） */
    val pressLightAlpha: Float
        get() = when (level) {
            NexioMaterialLevel.Liquid -> 0.10f
            NexioMaterialLevel.Soft -> 0.06f
            else -> 0f
        }

    /** 小玻璃件采样模糊（dp）：对应 `AppMaterialSettings.glassBlurDp()` */
    val glassBlurDp: Float
        get() = when (level) {
            NexioMaterialLevel.Liquid -> 4f
            NexioMaterialLevel.Soft -> 8f
            NexioMaterialLevel.Frosted -> 8f
            NexioMaterialLevel.None -> 0f
        }

    /** 下拉面板采样模糊（dp）：对应 `AppMaterialSettings.glassPanelBlurDp()` */
    val glassPanelBlurDp: Float
        get() = when (level) {
            NexioMaterialLevel.Liquid -> 4f
            NexioMaterialLevel.Soft -> 24f
            NexioMaterialLevel.Frosted -> 24f
            NexioMaterialLevel.None -> 0f
        }

    /** 对话框 / 贴底弹层玻璃采样模糊（dp）：对应 `AppMaterialSettings.glassDialogBlurDp()` */
    val glassDialogBlurDp: Float
        get() = when (level) {
            NexioMaterialLevel.Liquid -> 6f
            NexioMaterialLevel.Soft -> 24f
            NexioMaterialLevel.Frosted -> 24f
            NexioMaterialLevel.None -> 0f
        }

    /** 折射开关：仅 Liquid（通透玻璃）档保留 `lens(6dp, 36dp)` */
    val chromeLensEnabled: Boolean get() = level == NexioMaterialLevel.Liquid

    /** 等效模糊半径（供需要玻璃感的容器参考；None 为 0） */
    val glassBlur: Dp
        get() = glassBlurDp.dp

    /** 统一的高光色（方向光近似：浅深都朝白，靠 alpha 控制强度） */
    val highlightColor: Color get() = Color.White

    /**
     * 对应 Nexio `AppMaterialSettings.glassSurfaceAlpha`：
     * 通透档降底色 alpha 让折射与背后内容透出来，实色档不透明。
     */
    fun glassSurfaceAlpha(milledAlpha: Float, isLight: Boolean): Float = when (level) {
        NexioMaterialLevel.Liquid -> (milledAlpha - if (isLight) 0.20f else 0.32f).coerceAtLeast(0f)
        NexioMaterialLevel.None -> 1f
        else -> milledAlpha
    }

    /** Nexio `BlurBottomSheet` 弹层本体底色：纯实色，绝不做壁纸玻璃模糊 */
    fun sheetBg(isDark: Boolean): Color =
        if (isDark) Color(0xFF1E1E1E) else Color(0xFFF2F2F2)

    /** Nexio `AddCourseDialog` 表单卡片底色：纯实色 */
    fun cardBg(isDark: Boolean): Color =
        if (isDark) Color(0xFF303030) else Color(0xFFFFFFFF)

    /**
     * 兼容第 162 轮调用点：大面积弹层与卡片恒为实色（alpha = 1），
     * 材质档通过 [edgeLightAlpha] 影响边缘高光，而不是把整张面板调半透明。
     */
    val sheetSurfaceAlpha: Float get() = 1f
    val cardSurfaceAlpha: Float get() = 1f
    fun sheetSurface(base: Color): Color = base.copy(alpha = 1f)
    fun cardSurface(base: Color): Color = base.copy(alpha = 1f)
}

/**
 * Nexio `rememberDefaultEdgeLight` 的本地等价实现：沿 G2 路径画一圈方向性高光描边。
 * 浅色高光朝白略压低、深色提亮；材质档由 [strength] 控制，None 档直接跳过。
 */
fun Modifier.g2EdgeLight(
    shape: Shape,
    isDark: Boolean,
    strength: Float = NexioStyle.edgeLightAlpha,
): Modifier = drawWithContent {
    drawContent()
    if (strength <= 0f) return@drawWithContent
    val outline = shape.createOutline(size, layoutDirection, this)
    // G2 连续圆角 createOutline 一律返回 Outline.Generic
    val path = (outline as? Outline.Generic)?.path ?: return@drawWithContent
    val base = if (isDark) Color.White.copy(alpha = strength * 0.85f)
    else Color.White.copy(alpha = strength * 1.2f)
    val dim = base.copy(alpha = base.alpha * 0.3f)
    val brush = Brush.linearGradient(
        colors = listOf(base, dim, base.copy(alpha = base.alpha * 0.7f)),
        start = Offset(0f, 0f),
        end = Offset(size.width, size.height),
    )
    drawPath(path, brush, style = Stroke(width = 1.1f, cap = StrokeCap.Round))
}
