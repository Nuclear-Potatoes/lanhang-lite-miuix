package com.lanhang.miuix.settings

import android.content.Context

/** 保守版：公开仓库直链，交浏览器下载（第 119 轮） */
internal object PrivateUpdateDownloader {
    fun download(context: Context, release: UpdateChecker.Release) {
        val url = release.apkUrl ?: release.pageUrl
        runCatching {
            context.startActivity(
                android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse(url),
                ),
            )
        }
    }
}
