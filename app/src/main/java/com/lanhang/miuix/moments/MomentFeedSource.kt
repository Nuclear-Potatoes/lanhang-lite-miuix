package com.lanhang.miuix.moments

import com.lanhang.miuix.BuildConfig
import com.lanhang.miuix.net.MomentsApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 拉某一串动态（公共时间线 / 某个人的时间线）。
 *
 * 协议依据官方 App：
 *  · 公共流  GET /timeline?from_feed_id=&size=
 *  · 个人流  GET /timeline/{user_id}?from_feed_id=&size=
 * 拿到 id 列表后统一走 POST /feed/batch 取内容（带评论与点赞）。
 *
 * 我的「相册」、我的「个人主页」、他人的「个人主页」全都走这里；
 * 「工作圈」Tab 自己的翻页逻辑仍留在 MomentsFragment（它还要管发表）。
 */
/**
 * 一页动态 + 「还有没有更早的」判定。
 *
 * 第 181 轮：翻页结束原来靠调用方写 `fetched.size < PAGE_SIZE`，而
 * `/feed/batch` 现在会**静默跳过已删除的 id**（tolerateAllBad），一页 10 个 id 里坏两个
 * 就只剩 8 条 —— 调用方据此误判「到底了」，个人主页/相册再也翻不出更早的动态。
 * 判定必须看**时间线给回几个 id**，所以把它一起带出来。
 */
data class FeedPage(val items: List<MomentItem>, val hasMore: Boolean)

object MomentFeedSource {

    /** [userId] 为空 = 公共时间线 */
    suspend fun loadPage(
        userId: String?,
        fromFeedId: String?,
        size: Int = MomentsApi.PAGE_SIZE,
    ): FeedPage = withContext(Dispatchers.IO) {
        // 演示版：直接给本地测试帖子，不请求 /timeline 与 /feed/batch
        if (BuildConfig.DEMO) {
            val demo = com.lanhang.miuix.demo.DemoData.feedPage(userId, fromFeedId)
                .map { MomentItem(it) }
            return@withContext FeedPage(demo, demo.size >= size)
        }
        val ids = if (userId.isNullOrEmpty()) {
            MomentsApi.getTimeLine(fromFeedId, size)
        } else {
            MomentsApi.getUserTimeLine(userId, fromFeedId, size)
        }
        if (ids.isEmpty()) {
            FeedPage(emptyList(), hasMore = false)
        } else {
            // 第 180 轮：同工作圈，坏 id 只跳过、不整页报错
            val feeds = MomentsApi.getFeeds(ids, tolerateAllBad = true)
            // 姓名/头像走 POST /staffs/batch。除了作者，点赞和评论的人也要解析，
            // 否则个人主页、相册里全是「用户 赞了」「用户 回复 用户」。
            UserInfoCache.resolve(
                feeds.flatMap { feed ->
                    val list = ArrayList<String>()
                    feed.user_id?.takeIf { it.isNotEmpty() }?.let(list::add)
                    feed.likes.orEmpty().forEach { like ->
                        like.user_id?.takeIf { it.isNotEmpty() }?.let(list::add)
                    }
                    feed.comments.orEmpty().forEach { comment ->
                        comment.user_id?.takeIf { it.isNotEmpty() }?.let(list::add)
                        // reply_to 有时是用户 id，有时是昵称；只把纯数字的当 id 去查
                        comment.reply_to?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
                            ?.let(list::add)
                    }
                    list
                }
            )
            // 一页 id 全都取不到（全被删）：当成到底，避免翻页空转
            FeedPage(
                items = feeds.map { MomentItem(it) },
                hasMore = ids.size >= size && feeds.isNotEmpty(),
            )
        }
    }

    /** 只要这一页的动态（不关心是否到底的调用方用这个） */
    suspend fun load(
        userId: String?,
        fromFeedId: String?,
        size: Int = MomentsApi.PAGE_SIZE,
    ): List<MomentItem> = loadPage(userId, fromFeedId, size).items
}

/** 点赞 / 评论 / 删除：三个宿主（工作圈、相册、个人主页）共用，避免三份实现漂移 */
object MomentActions {

    /** 返回操作后的点赞状态 */
    suspend fun toggleLike(item: MomentItem): Boolean = withContext(Dispatchers.IO) {
        val feedId = item.feed.feed_id
        // 演示版：只在本地翻转，不发点赞请求
        if (BuildConfig.DEMO) return@withContext !item.likedByMe
        if (feedId.isNullOrEmpty()) {
            item.likedByMe
        } else if (item.likedByMe) {
            MomentsApi.cancelLike(feedId)
            false
        } else {
            MomentsApi.like(feedId)
            true
        }
    }

    suspend fun comment(item: MomentItem, replyTo: String?, text: String) {
        val feedId = item.feed.feed_id
        // 演示版：只在本机追加一条评论
        if (BuildConfig.DEMO) {
            if (!feedId.isNullOrEmpty()) item.comments.add(MomentsApi.localComment(feedId, text))
            return
        }
        if (!feedId.isNullOrEmpty()) MomentsApi.postComment(feedId, text, replyTo)
    }

    suspend fun deleteComment(item: MomentItem, comment: CommentEntry) {
        val feedId = item.feed.feed_id
        val commentId = comment.comment_id
        // 演示版：只从本机列表移除
        if (BuildConfig.DEMO) {
            item.comments.removeIf { it.comment_id == commentId }
            return
        }
        if (!feedId.isNullOrEmpty() && !commentId.isNullOrEmpty()) {
            MomentsApi.deleteComment(feedId, commentId)
        }
    }

    suspend fun deleteFeed(item: MomentItem) {
        // 演示版：由调用方从列表里移除，不发删除请求
        if (BuildConfig.DEMO) return
        val feedId = item.feed.feed_id
        if (!feedId.isNullOrEmpty()) MomentsApi.deleteFeed(feedId)
    }
}
