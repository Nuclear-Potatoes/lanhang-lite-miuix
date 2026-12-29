package com.lanhang.miuix.moments

/**
 * 工作圈「防删除」的空实现（演示版）。
 *
 * 演示数据全部由 [com.lanhang.miuix.demo.DemoData] 本地生成，不存在「被服务端删掉」的情况，
 * 因此这里同样不启用。
 */
object DeletedFeedGuard {

    const val ENABLED: Boolean = false

    val deletedItems: List<MomentFeed> get() = emptyList()

    val deletedIds: Set<String> get() = emptySet()

    fun onLoaded(feeds: List<MomentFeed>) {}

    suspend fun verify(liveIds: Set<String>) {}

    fun merge(live: List<MomentItem>): List<MomentItem> = live

    fun clear() {}
}
