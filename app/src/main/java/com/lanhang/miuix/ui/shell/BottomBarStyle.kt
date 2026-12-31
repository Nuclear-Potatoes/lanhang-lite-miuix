package com.lanhang.miuix.ui.shell

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lanhang.miuix.schedule.AppContext

/**
 * 第 186 轮：底栏形态（用户：「加一种新的底栏样式，名为悬浮底栏……贴边底栏的样式依旧保留，
 * 在设置外观中可以自由选择」）。
 *
 * - [Edge]：原来的贴边底栏，Miuix `NavigationBar` 直接贴在屏幕底边；
 * - [Floating]：悬浮底栏，四个 Tab 收在**同一块**浮起胶囊里（不像 Nexio 那样把设置拆成独立圆钮，
 *   也不是「选中项单独浮出」），胶囊与全局材质档同源。
 *
 * 两档共用同一套 Tab 数据与双击逻辑（见 `ShellBars.kt` 的 `bottomBarItems` / `rememberTabClick`），
 * 所以切形态只是换了一层外壳，行为完全一致。
 */
enum class BottomBarStyle(val labelZh: String, val labelEn: String) {
    Edge("贴边底栏", "Edge bar"),
    Floating("悬浮底栏", "Floating bar"),
}

/**
 * 第 187 轮：底栏「压住内容」的高度。
 *
 * 悬浮底栏下内容铺满到屏幕底（液态玻璃要折射背后的内容），于是胶囊会压住页面最下面一截。
 * 各页的滚动区在 `contentPadding` 里加上 [extra]，最后一屏内容就能滚到胶囊之上；
 * 滚动过程中经过胶囊背后的内容，正好被玻璃折射。
 *
 * 贴边档恒为 0 —— 那种形态下内容底边本来就停在底栏上方，不需要再让。
 */
object BottomBarInset {
    /** 悬浮胶囊的实际占用：64dp 胶囊 + 10dp 底距 + 6dp 顶距的呼吸空间 */
    val floating: Dp = 80.dp

    /** 当前形态下需要额外让出的底部高度 */
    val extra: Dp
        get() = if (BottomBarStyleStore.style == BottomBarStyle.Floating) floating else 0.dp
}

/**
 * 底栏形态的进程级状态 + 持久化。
 *
 * 与 [com.lanhang.miuix.ui.miuix.NexioStyle] 同一套写法：设置页改一次，
 * 外壳那棵树读到 Compose 状态立刻重组，不需要重建 Activity。
 */
object BottomBarStyleStore {
    private const val PREF_FILE = "lanhang_session"
    private const val PREF_KEY = "bottomBarStyle"

    /** 当前底栏形态，默认贴边（老用户的观感不变） */
    var style by mutableStateOf(BottomBarStyle.Edge)
        private set

    /** 冷启动时读回上次选的形态 */
    fun init() {
        val app = runCatching { AppContext.instance }.getOrNull() ?: return
        val name = runCatching {
            app.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).getString(PREF_KEY, "")
        }.getOrNull().orEmpty()
        style = runCatching { BottomBarStyle.valueOf(name) }.getOrDefault(BottomBarStyle.Edge)
    }

    fun apply(newStyle: BottomBarStyle) {
        if (style == newStyle) return
        style = newStyle
        runCatching {
            AppContext.instance
                .getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
                .edit().putString(PREF_KEY, newStyle.name).apply()
        }
    }
}
