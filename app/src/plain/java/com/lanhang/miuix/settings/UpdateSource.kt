package com.lanhang.miuix.settings

/**
 * 检查更新的目标仓库（保守版）。
 *
 * 只查公开仓库，且只接受附件名以 `-plain.apk` 结尾的 release ——
 * 这样即使某个 release 只挂了别的变体的包，也不会把用户引到包名不同的应用上。
 */
object UpdateSource {

    const val ENABLED: Boolean = true

    const val FLAVOR: String = "plain"

    const val REPO: String = "Nuclear-Potatoes/lanhang-lite-miuix"

    const val TOKEN: String = ""

    /** 公开仓库直连，无需中转 */
    fun apiUrl(url: String): String = url
}
