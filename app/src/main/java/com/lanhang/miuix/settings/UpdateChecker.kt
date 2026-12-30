package com.lanhang.miuix.settings

import com.google.gson.JsonParser
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 「检查更新」（2026-11-03 第六十轮，用户第 3 条「参考上游项目，做一下检查更新功能」）。
 *
 * 上游 lanhang-lite 的发版方式是 GitHub Releases：Action 打好 APK、写 tag、附上 SHA256。
 * 本项目 fork 之后沿用同一套（`Nuclear-Potatoes/lanhang-lite-miuix`），所以检查更新就是
 * 拉一次 GitHub 的 `releases/latest`，把 `tag_name` 里的版本号和本机 `versionName` 比一比。
 *
 * 设计上的三个取舍：
 *  · **不引新依赖**：OkHttp + Gson 项目里本来就有（IM 与课表接口在用），够用就不再拉别的库；
 *  · **不自动下载、不自动安装**：Android 装 APK 要 `REQUEST_INSTALL_PACKAGES` 还要用户逐次点
 *    「仍要安装」，与其做一个半残的静默更新，不如把「下载页」交给浏览器 —— 和上游一致；
 *  · **同步阻塞**：这里只发一次请求、只读一次 JSON，没有任何回调嵌套，
 *    放进 `Dispatchers.IO` 里跑最省事。调用方负责切线程（见 `MineScreen` 的 `onCheckUpdate`）。
 *
 * 网络不通、被墙、GitHub 限流（403）都只返回 [Result.Failed]，绝不抛异常给 UI 层，
 * 也绝不把「查不到」说成「已是最新」—— 这两件事对用户的意义完全不同。
 */
object UpdateChecker {

    /** 兜底入口：API 挂了也能让用户自己去看（公开仓库的 release 列表） */
    const val RELEASES_PAGE = "https://github.com/Nuclear-Potatoes/lanhang-lite-miuix/releases"

    private fun releasesApi(repo: String): String =
        "https://api.github.com/repos/$repo/releases?per_page=30"

    private val client by lazy {
        OkHttpClient.Builder()
            // 第 126 轮：鉴权更新源经国内中转，偶发慢响应；
            // 原来 8/8/12s 会提前判失败，放宽到 15/20/30s 并配合一次重试。
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /** 一条 release 里我们真正要用的字段（其余 JSON 一概不解析） */
    data class Release(
        /** 原始 tag，形如 `v1.1.21` */
        val tag: String,
        /** 去掉前缀 v 的版本号，形如 `1.1.21` */
        val version: String,
        /** 发版标题；没写标题时退回 tag */
        val title: String,
        /** release 正文（更新说明），可能很长，弹窗里截断展示 */
        val notes: String,
        /** 附件里的 APK 直链（无需鉴权的直链可直接浏览器打开；鉴权源浏览器会 404）；没有本变体的包时为 null */
        val apkUrl: String?,
        /**
         * 附件的 GitHub API 地址（第 119 轮）：鉴权源下载必须带 `Authorization: Bearer <token>`
         * 与 `Accept: application/octet-stream`，只能在 App 内下载，不能交给系统浏览器。
         */
        val assetApiUrl: String?,
        /** release 的网页地址，永远可用 */
        val pageUrl: String,
    )

    sealed interface Result {
        /** 有新版 */
        data class Available(val release: Release) : Result

        /** 已经是最新（或远端还没有任何 release） */
        data object Latest : Result

        /** 查不到 —— 网络异常 / 服务器错误 / 返回的 JSON 不像 release */
        data class Failed(val message: String) : Result
    }

    /**
     * 查一次最新版本。**必须在线程外调用**（内部是阻塞 IO）。
     *
     * 目标仓库与变体由 [UpdateSource] 提供（各变体一份）：只接受附件名以
     * `-<flavor>.apk` 结尾的 release，避免某个 release 只挂了别的变体的包时
     * 把用户引到包名不同的应用上。
     *
     * @param currentVersion 本机的 `versionName`，例如 `1.6.0`
     */
    fun check(currentVersion: String): Result {
        if (!UpdateSource.ENABLED) return Result.Latest
        val repo = UpdateSource.REPO.trim()
        // 第 119 轮：未配置更新源时不能静默装成「已是最新」，否则用户永远查不到问题
        if (repo.isBlank()) return Result.Failed("未配置更新源")

        val builder = Request.Builder()
            // 第 119 轮：允许变体配置国内 API 中转；未配置的变体原样直连
            .url(UpdateSource.apiUrl(releasesApi(repo)))
            // GitHub 对没有 User-Agent 的请求直接 403
            .header("User-Agent", "lanhang-miuix/$currentVersion")
            .header("Accept", "application/vnd.github+json")
        val token = UpdateSource.TOKEN.trim()
        if (token.isNotBlank()) builder.header("Authorization", "Bearer $token")
        val flavor = UpdateSource.FLAVOR
        val first = requestOnce(builder, currentVersion, flavor, token)
        // 第 126 轮：国内中转偶发超时/502，网络类失败自动重试一次；
        // 404/403 是鉴权或仓库问题，重试无意义，直接返回明确原因。
        if (first is Result.Failed && !first.message.contains("token") &&
            !first.message.contains("频繁")
        ) {
            Thread.sleep(400L)
            return requestOnce(builder, currentVersion, flavor, token)
        }
        return first
    }

    private fun requestOnce(
        builder: Request.Builder,
        currentVersion: String,
        flavor: String,
        token: String,
    ): Result = runCatching {
        client.newCall(builder.build()).execute().use { response ->
            when {
                // 带 token 的鉴权源 404 时 GitHub 也回 404（隐藏仓库存在性），
                // 不能像公开仓库那样当成「还没发过 release」——那会再次静默成「已是最新」
                response.code == 404 -> if (token.isNotBlank()) {
                    Result.Failed("更新源不可访问，请检查只读 token")
                } else {
                    Result.Latest
                }
                response.code == 403 -> Result.Failed("请求太频繁，稍后再试")
                !response.isSuccessful -> Result.Failed("服务器返回 ${response.code}")
                else -> parseList(currentVersion, flavor, response.body?.string().orEmpty())
            }
        }
    }.getOrElse { error ->
        Result.Failed(error.message?.takeIf { it.isNotBlank() } ?: "网络连接失败")
    }

    /**
     * 从 release 列表里挑「带本变体附件、且版本比本机新」的最高版本。
     *
     * 附件名不匹配的 release 一律跳过（不是当作失败）：这样即使某条 release 只挂了别的变体，
     * 也不会挡住它后面那条真正属于本变体的更新。
     */
    private fun parseList(currentVersion: String, flavor: String, body: String): Result {
        if (body.isBlank()) return Result.Failed("返回内容为空")
        val array = runCatching { JsonParser.parseString(body).asJsonArray }.getOrNull()
            ?: return Result.Failed("返回内容无法解析")
        val suffix = "-$flavor.apk"
        val fallbackPage = "https://github.com/${UpdateSource.REPO.trim()}/releases"
        var best: Release? = null
        array.forEach { element ->
            val item = runCatching { element.asJsonObject }.getOrNull() ?: return@forEach
            val tag = item.get("tag_name")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            if (tag.isBlank()) return@forEach
            val version = tag.trimStart('v', 'V')
            // 版本不比本机新的先跳过：省掉后面解析附件的活
            if (!isNewer(version, currentVersion)) return@forEach
            val matchedAsset = item.getAsJsonArray("assets")
                ?.asSequence()
                ?.mapNotNull { assetElement ->
                    val asset = runCatching { assetElement.asJsonObject }.getOrNull()
                        ?: return@mapNotNull null
                    val name = asset.get("name")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                    if (!name.endsWith(suffix, ignoreCase = true)) return@mapNotNull null
                    val url = asset.get("browser_download_url")
                        ?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                    val apiUrl = asset.get("url")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                    if (url.isBlank()) null else Pair(url, apiUrl.ifBlank { null })
                }
                ?.firstOrNull()
                ?: return@forEach
            val title = item.get("name")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                .ifBlank { tag }
            val notes = item.get("body")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val pageUrl = item.get("html_url")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                .ifBlank { fallbackPage }
            val candidate = Release(
                tag = tag,
                version = version,
                title = title,
                notes = notes,
                apkUrl = matchedAsset.first,
                assetApiUrl = matchedAsset.second,
                pageUrl = pageUrl,
            )
            val current = best
            if (current == null || isNewer(candidate.version, current.version)) {
                best = candidate
            }
        }
        return best?.let { Result.Available(it) } ?: Result.Latest
    }

    /**
     * [latest] 是否比 [current] 新。逐段比数字，缺的段按 0 算。
     *
     * 不能直接比字符串：`1.1.9` > `1.1.20` 会判断成「前者更新」，而实际相反。
     * 也刻意不引入 `BigDecimal` 之类的 —— 版本号就是点分隔的整数，够用了。
     */
    fun isNewer(latest: String, current: String): Boolean {
        val a = numbers(latest)
        val b = numbers(current)
        if (a.isEmpty()) return false
        for (index in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(index) { 0 }
            val y = b.getOrElse(index) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** 抽出版本号里的前四段数字（`v1.1.21` → `[1, 1, 21]`） */
    private fun numbers(version: String): List<Int> = Regex("\\d+")
        .findAll(version)
        .mapNotNull { it.value.toIntOrNull() }
        .take(4)
        .toList()
}
