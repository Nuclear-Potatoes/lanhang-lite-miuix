package com.lanhang.miuix.ui.miuix

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 第 132 轮：预测性返回动画开关（设置 → 外观 → 预测性返回动画）。
 *
 * Manifest 里 `android:enableOnBackInvokedCallback="true"` 全量打开系统预测性返回，
 * Android 14+（API 34）生效；这个开关控制 Compose 页面栈是否跟着返回手势
 * 实时回放转场（[MiuiNavStack] 的 `PredictiveBackHandler`），关掉后退回普通返回动画。
 */
object PredictiveBack {
    private const val PREF = "lanhang_ui_prefs"
    private const val KEY_ENABLED = "predictive_back"

    /** 系统是否具备预测性返回能力 */
    val supported: Boolean get() = Build.VERSION.SDK_INT >= 34

    var enabled by mutableStateOf(true)
        private set

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        enabled = prefs?.getBoolean(KEY_ENABLED, true) ?: true
    }

    fun setPredictiveBackEnabled(value: Boolean) {
        if (value == enabled) return
        enabled = value
        prefs?.edit()?.putBoolean(KEY_ENABLED, value)?.apply()
    }
}
