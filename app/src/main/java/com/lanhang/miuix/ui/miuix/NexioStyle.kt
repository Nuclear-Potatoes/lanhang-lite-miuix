package com.lanhang.miuix.ui.miuix

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lanhang.miuix.schedule.AppContext

/**
 * 第 122 轮：参考 NexioUI `NexioMaterial` 的四档界面材质。
 *
 * NexioUI 的四档口径（README「材质档位」）：
 * | 档位 | 口径 |
 * | Soft（默认） | 柔光玻璃：折射 + 方向光全开，模糊 6/12/16/24 |
 * | Liquid | 液态玻璃：液态位移场、清透调色，模糊 4/8/12/20 |
 * | Frosted | 清透磨砂：关折射与边光，底色不降 alpha |
 * | None | 全关：实色化，不用玻璃效果 |
 *
 * 项目仍基于 compose-miuix-ui 0.9.1（不引入 SoftGlass / RuntimeShader），
 * 因此把四档落成**全局可感知的玻璃强度、高光描边与按压反馈参数**：
 * 顶栏/底栏/对话框读 [barAlpha] / [glassHighlight] / [pressAlpha] 统一生效。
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

    /** 顶栏 / 底栏底色透明度：None 全实色，Liquid 最清透 */
    val barAlpha: Float
        get() = when (level) {
            NexioMaterialLevel.Liquid -> 0.78f
            NexioMaterialLevel.Soft -> 0.86f
            NexioMaterialLevel.Frosted -> 0.92f
            NexioMaterialLevel.None -> 1f
        }

    /** 弹窗卡片底色透明度（模态弹窗底下内容已压暗，alpha 不宜过低以免透出底栏图标） */
    val dialogAlpha: Float
        get() = when (level) {
            NexioMaterialLevel.Liquid -> 0.94f
            NexioMaterialLevel.Soft -> 0.96f
            NexioMaterialLevel.Frosted -> 0.98f
            NexioMaterialLevel.None -> 1f
        }

    /** 玻璃高光描边强度（NexioUI COUI 方向光口径） */
    val glassHighlight: Float
        get() = when (level) {
            NexioMaterialLevel.Liquid -> 0.18f
            NexioMaterialLevel.Soft -> 0.12f
            NexioMaterialLevel.Frosted -> 0f
            NexioMaterialLevel.None -> 0f
        }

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

    /** 等效模糊半径（供需要玻璃感的容器参考；None 为 0） */
    val glassBlurDp: Dp
        get() = when (level) {
            NexioMaterialLevel.Soft -> 12.dp
            NexioMaterialLevel.Liquid -> 8.dp
            NexioMaterialLevel.Frosted -> 12.dp
            NexioMaterialLevel.None -> 0.dp
        }

    /** 统一的玻璃高光色（浅色用白、深色用白，均由 alpha 控制强度） */
    val highlightColor: Color get() = Color.White
}
