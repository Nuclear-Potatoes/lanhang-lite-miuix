package com.lanhang.miuix.moments

import android.content.Context

/**
 * 工作圈「防删除」的空实现。
 *
 * [ENABLED] 为 false：不缓存动态、不做核对，main 里对应的分支整段跳过，设置页也不显示开关。
 */
object DeletedFeedGuard {

    const val ENABLED: Boolean = false

    val enabled: Boolean get() = false

    fun init(context: Context) {}

    fun setKeepDeleted(value: Boolean) {}

    val deletedItems: List<MomentFeed> get() = emptyList()

    val deletedIds: Set<String> get() = emptySet()

    fun onLoaded(feeds: List<MomentFeed>) {}

    suspend fun verify(liveIds: Set<String>) {}

    fun merge(live: List<MomentItem>): List<MomentItem> = live

    fun clear() {}
}
