package com.lanhang.miuix.settings

import android.content.Context

/** 演示版：不检查更新，这里只留同 FQN 的占位实现（第 119 轮） */
internal object PrivateUpdateDownloader {
    fun download(context: Context, release: UpdateChecker.Release) = Unit
}
