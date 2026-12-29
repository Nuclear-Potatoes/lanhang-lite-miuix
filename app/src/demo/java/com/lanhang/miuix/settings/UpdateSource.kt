package com.lanhang.miuix.settings

/**
 * 检查更新的目标仓库（演示版）。
 *
 * 演示版已停止发版：不连任何外部服务，检查更新直接返回「已是最新」。
 */
object UpdateSource {

    const val ENABLED: Boolean = false

    const val FLAVOR: String = "demo"

    const val REPO: String = "Nuclear-Potatoes/lanhang-lite-miuix"

    const val TOKEN: String = ""

    fun apiUrl(url: String): String = url
}
